package com.rigtex.nav

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object AppUpdater {

    private const val REPO_OWNER = "Adityaalex20"
    private const val REPO_NAME = "rigtexnav"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val USER_AGENT = "RIGTEXNAV-Android"
    private const val UPDATES_DIR = "updates"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5

    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val notes: String,
        val apkUrl: String,
        val apkSizeBytes: Long
    )

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : CheckResult()
        data class UpToDate(val currentVersion: String, val latestVersion: String) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    sealed class DownloadResult {
        data class Success(val apkFile: File) : DownloadResult()
        data class Error(val message: String) : DownloadResult()
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getCurrentVersionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.trim().orEmpty().ifBlank { "1.0" }
        } catch (_: Exception) {
            "1.0"
        }
    }

    fun cleanupOldUpdates(context: Context) {
        val dir = File(context.cacheDir, UPDATES_DIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    fun checkForUpdate(context: Context, onResult: (CheckResult) -> Unit) {
        val currentVersion = getCurrentVersionName(context)
        executor.execute {
            val result = try {
                fetchLatestRelease(currentVersion)
            } catch (_: IOException) {
                CheckResult.Error("Gagal terhubung ke GitHub. Periksa koneksi internet lalu coba lagi.")
            } catch (e: Exception) {
                CheckResult.Error("Gagal membaca info update: ${e.message ?: "kesalahan tidak dikenal"}")
            }
            mainHandler.post { onResult(result) }
        }
    }

    fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit,
        onFinished: (DownloadResult) -> Unit
    ) {
        val appContext = context.applicationContext
        executor.execute {
            val result = try {
                performDownload(appContext, release, onProgress)
            } catch (_: IOException) {
                DownloadResult.Error("Unduhan terputus. Periksa koneksi internet lalu coba lagi.")
            } catch (e: Exception) {
                DownloadResult.Error("Gagal mengunduh APK: ${e.message ?: "kesalahan tidak dikenal"}")
            }
            mainHandler.post { onFinished(result) }
        }
    }

    fun createInstallIntent(context: Context, apkFile: File): Intent {
        val apkUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun fetchLatestRelease(currentVersion: String): CheckResult {
        val conn = openWithRedirects(LATEST_RELEASE_API, acceptJson = true)
        return try {
            val code = conn.responseCode
            when {
                code == 404 -> CheckResult.Error(
                    "Rilis publik belum ditemukan. Pastikan repo $REPO_OWNER/$REPO_NAME sudah disetel Public di GitHub."
                )
                code == 403 -> CheckResult.Error(
                    "Batas permintaan GitHub sementara penuh. Coba lagi beberapa menit lagi."
                )
                code !in 200..299 -> CheckResult.Error(
                    "Server GitHub mengembalikan kode $code. Coba lagi nanti."
                )
                else -> {
                    val raw = conn.inputStream.bufferedReader().use { it.readText() }
                    parseReleaseJson(raw, currentVersion)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseReleaseJson(rawJson: String, currentVersion: String): CheckResult {
        val json = JSONObject(rawJson)
        val tagName = json.optString("tag_name").trim()
        val latestVersion = normalizeVersion(tagName)
        if (latestVersion.isBlank()) {
            return CheckResult.Error("Tag versi pada rilis GitHub tidak valid.")
        }

        val assets = json.optJSONArray("assets")
        var apkUrl = ""
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
        }

        if (compareVersions(latestVersion, normalizeVersion(currentVersion)) > 0) {
            if (apkUrl.isBlank()) {
                return CheckResult.Error("Versi $tagName ditemukan, tetapi file APK belum tersedia.")
            }
            val notes = json.optString("body").trim()
            return CheckResult.UpdateAvailable(
                release = ReleaseInfo(
                    tagName = tagName,
                    versionName = latestVersion,
                    notes = notes,
                    apkUrl = apkUrl,
                    apkSizeBytes = apkSize
                ),
                currentVersion = currentVersion
            )
        }

        return CheckResult.UpToDate(
            currentVersion = currentVersion,
            latestVersion = latestVersion
        )
    }

    private fun performDownload(
        appContext: Context,
        release: ReleaseInfo,
        onProgress: (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): DownloadResult {
        val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
        val tempFile = File(updatesDir, "RIGTEXNAV-update.apk.tmp")
        val targetFile = File(updatesDir, "RIGTEXNAV-update.apk")
        if (tempFile.exists()) tempFile.delete()
        if (targetFile.exists()) targetFile.delete()

        val conn = openWithRedirects(release.apkUrl, acceptJson = false)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                return DownloadResult.Error("Gagal mengunduh file APK (kode HTTP $code).")
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastReportedPercent = -1

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val percent = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            -1
                        }
                        if (percent != lastReportedPercent) {
                            lastReportedPercent = percent
                            val d = downloaded
                            mainHandler.post { onProgress(percent, d, totalBytes) }
                        }
                    }
                    output.flush()
                }
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            DownloadResult.Success(targetFile)
        } finally {
            conn.disconnect()
        }
    }

    private fun openWithRedirects(initialUrl: String, acceptJson: Boolean): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                if (acceptJson) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect tanpa alamat tujuan")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }
            return conn
        }
        throw IOException("Terlalu banyak pengalihan URL")
    }

    internal fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    internal fun compareVersions(a: String, b: String): Int {
        val partsA = a.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = b.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
