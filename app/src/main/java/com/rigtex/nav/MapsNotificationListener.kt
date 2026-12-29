package com.rigtex.nav

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.lang.ref.WeakReference

class MapsNotificationListener : NotificationListenerService() {

    private var lastSentSignature: String? = null
    private var lastDirection: DirectionArt.Type? = null
    private var lastRoad: String? = null
    private var lastDistanceMeters: Int? = null
    private var lastSentAtMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        NavigationNotificationHelper.ensureChannel(this)
        NavKeepAliveService.ensureServiceChannel(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = WeakReference(this)
        NavigationStateHolder.setListenerConnected(true)
        if (NavPreferences.isForwardingEnabled(this)) {
            NavKeepAliveService.start(this)
        }
        syncActiveMapsNotification()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        activeInstance = null
        resetCache()
        NavigationStateHolder.setListenerConnected(false)
        if (NavPreferences.isForwardingEnabled(this)) {
            requestRebindIfNeeded(this)
        }
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != GOOGLE_MAPS_PACKAGE) return

        // Jika sistem sempat membekukan proses lalu melepas antrean notifikasi lama, langsung baca kondisi terbaru saja agar tidak spam.
        val ageMs = System.currentTimeMillis() - sbn.postTime
        if (ageMs > STALE_EVENT_THRESHOLD_MS) {
            syncActiveMapsNotification(forceForward = false)
            return
        }

        val handled = processMapsNotification(sbn, forceForward = false)
        if (handled && NavPreferences.isForwardingEnabled(this)) {
            NavKeepAliveService.start(this)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName != GOOGLE_MAPS_PACKAGE) return
        // Cek ulang notifikasi aktif karena Maps bisa punya lebih dari satu notifikasi sekaligus.
        val stillNavigating = hasActiveMapsNavigation()
        if (!stillNavigating) {
            resetCache()
            NavigationStateHolder.clearNavigation()
            NavigationNotificationHelper.cancelNavigationNotification(this)
        }
    }

    @Synchronized
    fun syncActiveMapsNotification(forceForward: Boolean = false) {
        val currentNotifications = try {
            activeNotifications
        } catch (_: SecurityException) {
            return
        } ?: return

        val mapsNotifications = currentNotifications
            .filter { it.packageName == GOOGLE_MAPS_PACKAGE }
            .sortedByDescending { it.postTime }

        for (mapsSbn in mapsNotifications) {
            if (processMapsNotification(mapsSbn, forceForward = forceForward)) {
                return
            }
        }

        resetCache()
        NavigationStateHolder.clearNavigation()
    }

    private fun hasActiveMapsNavigation(): Boolean {
        val currentNotifications = try {
            activeNotifications
        } catch (_: SecurityException) {
            return false
        } ?: return false

        return currentNotifications
            .filter { it.packageName == GOOGLE_MAPS_PACKAGE }
            .any { isNavigationNotification(it) }
    }

    private fun isNavigationNotification(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification?.extras ?: return false
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(" ") { it.toString().trim() }
            .orEmpty()
        val combined = "$title $bigTitle $text $bigText $subText $textLines"
        val direction = DirectionArt.resolve(combined)
        val distance = extractDistance(title)
            ?: extractDistance(bigTitle)
            ?: extractDistance(text)
            ?: extractDistance(bigText)
            ?: extractDistance(textLines)
        return distance != null || direction != DirectionArt.Type.DEFAULT
    }

    @Synchronized
    private fun processMapsNotification(sbn: StatusBarNotification, forceForward: Boolean): Boolean {
        val extras = sbn.notification?.extras ?: return false
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim().orEmpty()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString("\n") { it.toString().trim() }
            .orEmpty()
        val ticker = sbn.notification?.tickerText?.toString()?.trim().orEmpty()

        val primaryTitle = when {
            title.isNotEmpty() -> title
            bigTitle.isNotEmpty() -> bigTitle
            else -> ticker
        }
        val primaryText = when {
            text.isNotEmpty() -> text
            bigText.isNotEmpty() -> bigText
            else -> textLines
        }
        if (primaryTitle.isEmpty() && primaryText.isEmpty()) return false

        val combinedForDirection = "$primaryTitle $primaryText $bigText $subText $textLines $ticker"
        val direction = DirectionArt.resolve(combinedForDirection)
        val distance = extractDistance(primaryTitle)
            ?: extractDistance(primaryText)
            ?: extractDistance(bigText)
            ?: extractDistance(textLines)

        // Lewati notifikasi Google Maps non-navigasi (ulasan, promo, pengingat lokasi).
        if (distance == null && direction == DirectionArt.Type.DEFAULT) return false

        val etaSummary = extractEtaSummary(subText, infoText, bigText, textLines)
        val detailLine = cleanDetailText(primaryTitle, primaryText, distance)
        val distanceMeters = parseDistanceMeters(distance)
        val nowMs = SystemClock.elapsedRealtime()

        val formatted = DirectionArt.formatParts(
            context = this,
            distance = distance,
            direction = direction,
            roadOrDetail = detailLine,
            etaSummary = etaSummary
        )

        if (!NavPreferences.isForwardingEnabled(this)) {
            NavigationStateHolder.onNavigationTick(
                direction = direction,
                distance = distance,
                distanceMeters = distanceMeters,
                road = detailLine,
                etaSummary = etaSummary,
                formatted = formatted,
                forwardedToBand = false,
                deliveryNote = "Penerusan sedang dimatikan"
            )
            return true
        }

        val signature = "${formatted.title}|${formatted.body}"
        val isDuplicate = !forceForward && signature == lastSentSignature
        val hitBurstFloor = !forceForward && lastSentAtMs > 0L && (nowMs - lastSentAtMs) < MIN_BURST_GUARD_MS
        val allowedByPolicy = forceForward || (!hitBurstFloor && shouldForwardNow(direction, detailLine, distanceMeters, nowMs))

        if (isDuplicate || !allowedByPolicy) {
            val note = if (isDuplicate) "Sudah tampil di Band" else "Menunggu jeda update"
            NavigationStateHolder.onNavigationTick(
                direction = direction,
                distance = distance,
                distanceMeters = distanceMeters,
                road = detailLine,
                etaSummary = etaSummary,
                formatted = formatted,
                forwardedToBand = false,
                deliveryNote = note
            )
            return true
        }

        val sent = NavigationNotificationHelper.showNavigationNotification(
            context = this,
            title = formatted.title,
            body = formatted.body
        )

        if (sent) {
            lastSentSignature = signature
            lastDirection = direction
            lastRoad = detailLine
            lastDistanceMeters = distanceMeters
            lastSentAtMs = nowMs
        }

        NavigationStateHolder.onNavigationTick(
            direction = direction,
            distance = distance,
            distanceMeters = distanceMeters,
            road = detailLine,
            etaSummary = etaSummary,
            formatted = formatted,
            forwardedToBand = sent,
            deliveryNote = if (sent) "Terkirim ke Band" else "Izin notifikasi belum aktif"
        )
        return true
    }

    private fun shouldForwardNow(
        direction: DirectionArt.Type,
        road: String,
        distanceMeters: Int?,
        nowMs: Long
    ): Boolean {
        if (lastSentAtMs == 0L) return true
        if (direction != lastDirection) return true
        if (road.isNotEmpty() && road != lastRoad) return true

        // Tetap kirim seketika saat melewati titik mendekati belokan agar terasa responsif.
        val prevMeters = lastDistanceMeters
        if (distanceMeters != null && prevMeters != null) {
            for (milestone in APPROACH_MILESTONES_METERS) {
                if (prevMeters > milestone && distanceMeters <= milestone) {
                    return true
                }
            }
        }

        val cooldownMs = NavPreferences.getCooldownSeconds(this) * 1_000L
        return cooldownMs <= 0L || (nowMs - lastSentAtMs) >= cooldownMs
    }

    @Synchronized
    private fun resetCache() {
        lastSentSignature = null
        lastDirection = null
        lastRoad = null
        lastDistanceMeters = null
        lastSentAtMs = 0L
    }

    companion object {
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        private const val STALE_EVENT_THRESHOLD_MS = 6_000L
        private const val MIN_BURST_GUARD_MS = 900L
        private val APPROACH_MILESTONES_METERS = intArrayOf(200, 100, 50, 20)
        private val DISTANCE_REGEX = Regex(
            """\b(\d+(?:[.,]\d+)?\s*(?:m|km|ft|mi|yd))\b""",
            RegexOption.IGNORE_CASE
        )
        private val DURATION_REGEX = Regex(
            """\b(\d+\s*(?:jam|j|hr|hrs|h)(?:\s*\d+\s*(?:mnt|menit|min|m))?|\d+\s*(?:mnt|menit|min))\b""",
            RegexOption.IGNORE_CASE
        )
        private val CLOCK_ETA_REGEX = Regex(
            """\b(\d{1,2}[:.]\d{2}(?:\s*(?:AM|PM))?)\b""",
            RegexOption.IGNORE_CASE
        )

        @Volatile
        private var activeInstance: WeakReference<MapsNotificationListener>? = null

        fun isConnected(): Boolean = activeInstance?.get() != null

        fun syncNow(forceForward: Boolean = false) {
            activeInstance?.get()?.syncActiveMapsNotification(forceForward = forceForward)
        }

        fun requestRebindIfNeeded(context: Context) {
            if (activeInstance?.get() != null) return
            runCatching {
                requestRebind(ComponentName(context, MapsNotificationListener::class.java))
            }
        }

        private fun extractDistance(source: String): String? =
            DISTANCE_REGEX.find(source)?.groupValues?.get(1)?.trim()

        // Google Maps menempatkan sisa waktu, total jarak, dan jam tiba di EXTRA_SUB_TEXT.
        private fun extractEtaSummary(
            subText: String,
            infoText: String,
            bigText: String,
            textLines: String
        ): String {
            val candidates = buildList {
                if (subText.isNotBlank()) add(subText)
                if (infoText.isNotBlank()) add(infoText)
                bigText.lines().drop(1).forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotBlank()) add(trimmed)
                }
                textLines.lines().forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotBlank()) add(trimmed)
                }
            }

            for (candidate in candidates) {
                val durationMatch = DURATION_REGEX.find(candidate)
                val duration = durationMatch?.groupValues?.get(1)?.trim()
                val withoutDuration = if (durationMatch != null) {
                    candidate.removeRange(durationMatch.range)
                } else {
                    candidate
                }
                val totalDistance = DISTANCE_REGEX.find(withoutDuration)?.groupValues?.get(1)?.trim()
                val clockEta = CLOCK_ETA_REGEX.find(withoutDuration)?.groupValues?.get(1)?.trim()

                val parts = listOfNotNull(duration, totalDistance, clockEta)
                    .distinct()
                if (parts.isNotEmpty() && (duration != null || clockEta != null)) {
                    return parts.joinToString(" · ")
                }
            }
            return ""
        }

        private fun parseDistanceMeters(distance: String?): Int? {
            if (distance.isNullOrBlank()) return null
            val match = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m)""", RegexOption.IGNORE_CASE)
                .find(distance) ?: return null
            val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            return if (match.groupValues[2].equals("km", ignoreCase = true)) {
                (value * 1000).toInt()
            } else {
                value.toInt()
            }
        }

        private fun cleanDetailText(title: String, text: String, distance: String?): String {
            val firstLine = text.lineSequence().firstOrNull()?.trim().orEmpty()
            if (firstLine.isNotEmpty()) return firstLine
            if (distance == null) return title
            return title.replace(distance, "", ignoreCase = true)
                .trim(' ', '-', '•', ',')
        }
    }
}
