package com.rigtex.nav

import android.app.Notification
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Mendengarkan notifikasi aktif dari Google Maps dan meneruskannya sebagai
 * notifikasi ringkas berikon panah besar untuk Huawei Band 11 Pro,
 * dilengkapi filter anti-spam jarak agar Band tidak bergetar terus-menerus.
 */
class MapsNotificationListener : NotificationListenerService() {

    private var lastSentText: String? = null
    private var lastDirection: DirectionArt.Type? = null
    private var lastRoad: String? = null
    private var lastDistanceMeters: Int? = null
    private var lastSentAtMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        NavigationNotificationHelper.ensureChannel(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != GOOGLE_MAPS_PACKAGE) return
        if (!NavPreferences.isForwardingEnabled(this)) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        if (title.isEmpty() && text.isEmpty()) return

        val combinedForDirection = "$title $text $subText"
        val direction = DirectionArt.resolve(combinedForDirection)
        val distance = extractDistance(title) ?: extractDistance(text)

        // Lewati notifikasi Google Maps non-navigasi
        if (distance == null && direction == DirectionArt.Type.DEFAULT) return

        val detailLine = cleanDetailText(title, text, distance)
        val distanceMeters = parseDistanceMeters(distance)
        val nowMs = SystemClock.elapsedRealtime()

        if (!shouldNotify(direction, detailLine, distanceMeters, nowMs)) return

        val (formattedTitle, formattedBody) = DirectionArt.formatNotification(
            context = this,
            distance = distance,
            direction = direction,
            roadOrDetail = detailLine
        )

        val signature = "$formattedTitle|$formattedBody"
        if (signature == lastSentText) return

        lastSentText = signature
        lastDirection = direction
        lastRoad = detailLine
        lastDistanceMeters = distanceMeters
        lastSentAtMs = nowMs

        NavigationNotificationHelper.showNavigationNotification(
            context = this,
            title = formattedTitle,
            body = formattedBody
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName != GOOGLE_MAPS_PACKAGE) return
        lastSentText = null
        lastDirection = null
        lastRoad = null
        lastDistanceMeters = null
        lastSentAtMs = 0L
        NavigationNotificationHelper.cancelNavigationNotification(this)
    }

    private fun shouldNotify(
        direction: DirectionArt.Type,
        road: String,
        distanceMeters: Int?,
        nowMs: Long
    ): Boolean {
        if (lastSentAtMs == 0L) return true
        if (direction != lastDirection) return true
        if (road.isNotEmpty() && road != lastRoad) return true

        // Tetap kirim saat masuk titik belok kritis (<= 100 m atau <= 50 m)
        val prevMeters = lastDistanceMeters
        if (distanceMeters != null && prevMeters != null) {
            if (prevMeters > 100 && distanceMeters <= 100) return true
            if (prevMeters > 50 && distanceMeters <= 50) return true
        }

        val cooldownMs = NavPreferences.getCooldownSeconds(this) * 1_000L
        return cooldownMs <= 0L || (nowMs - lastSentAtMs) >= cooldownMs
    }

    companion object {
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        private val DISTANCE_REGEX = Regex(
            """\b(\d+(?:[.,]\d+)?\s*(?:m|km|ft|mi|yd))\b""",
            RegexOption.IGNORE_CASE
        )

        private fun extractDistance(source: String): String? =
            DISTANCE_REGEX.find(source)?.groupValues?.get(1)?.trim()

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
            if (text.isNotEmpty()) return text
            if (distance == null) return title
            return title.replace(distance, "", ignoreCase = true)
                .trim(' ', '-', '•', ',')
        }
    }
}
