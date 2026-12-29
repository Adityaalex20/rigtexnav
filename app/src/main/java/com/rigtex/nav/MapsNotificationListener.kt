package com.rigtex.nav

import android.app.Notification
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
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = WeakReference(this)
        NavigationStateHolder.setListenerConnected(true)
        syncActiveMapsNotification()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        activeInstance = null
        resetCache()
        NavigationStateHolder.setListenerConnected(false)
    }

    override fun onDestroy() {
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != GOOGLE_MAPS_PACKAGE) return
        processMapsNotification(sbn, forceForward = false)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName != GOOGLE_MAPS_PACKAGE) return
        resetCache()
        NavigationStateHolder.clearNavigation()
        NavigationNotificationHelper.cancelNavigationNotification(this)
    }

    fun syncActiveMapsNotification(forceForward: Boolean = false) {
        val currentNotifications = try {
            activeNotifications
        } catch (_: SecurityException) {
            return
        } ?: return

        val mapsSbn = currentNotifications.firstOrNull { it.packageName == GOOGLE_MAPS_PACKAGE }
        if (mapsSbn != null) {
            processMapsNotification(mapsSbn, forceForward = forceForward)
        } else {
            resetCache()
            NavigationStateHolder.clearNavigation()
        }
    }

    private fun processMapsNotification(sbn: StatusBarNotification, forceForward: Boolean) {
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim().orEmpty()

        val primaryTitle = if (title.isNotEmpty()) title else bigTitle
        val primaryText = if (text.isNotEmpty()) text else bigText
        if (primaryTitle.isEmpty() && primaryText.isEmpty()) return

        val combinedForDirection = "$primaryTitle $primaryText $bigText $subText"
        val direction = DirectionArt.resolve(combinedForDirection)
        val distance = extractDistance(primaryTitle)
            ?: extractDistance(primaryText)
            ?: extractDistance(bigText)

        // Lewati notifikasi Google Maps non-navigasi (ulasan, promo, pengingat lokasi).
        if (distance == null && direction == DirectionArt.Type.DEFAULT) return

        val etaSummary = extractEtaSummary(subText, infoText, bigText)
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
            return
        }

        val signature = "${formatted.title}|${formatted.body}"
        val isDuplicate = !forceForward && signature == lastSentSignature
        val allowedByPolicy = forceForward || shouldForwardNow(direction, detailLine, distanceMeters, nowMs)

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
            return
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

    private fun resetCache() {
        lastSentSignature = null
        lastDirection = null
        lastRoad = null
        lastDistanceMeters = null
        lastSentAtMs = 0L
    }

    companion object {
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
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

        fun syncNow(forceForward: Boolean = false) {
            activeInstance?.get()?.syncActiveMapsNotification(forceForward = forceForward)
        }

        private fun extractDistance(source: String): String? =
            DISTANCE_REGEX.find(source)?.groupValues?.get(1)?.trim()

        // Google Maps menempatkan sisa waktu, total jarak, dan jam tiba di EXTRA_SUB_TEXT.
        private fun extractEtaSummary(subText: String, infoText: String, bigText: String): String {
            val candidates = buildList {
                if (subText.isNotBlank()) add(subText)
                if (infoText.isNotBlank()) add(infoText)
                bigText.lines().drop(1).forEach { line ->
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
