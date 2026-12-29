package com.rigtex.nav

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NavigationNotificationHelper {

    const val CHANNEL_ID = "rigtexnav_channel"
    private const val CHANNEL_NAME = "Navigasi RIGTEXNAV"
    private const val BASE_NOTIFICATION_ID = 1001
    private const val MAX_NOTIFICATION_ID = 1099

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingCancelRunnable: Runnable? = null

    @Volatile
    private var activeNotificationId: Int = BASE_NOTIFICATION_ID

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Meneruskan instruksi arah Google Maps ke Huawei Band 11 Pro"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showNavigationNotification(context: Context, title: String, body: String): Boolean {
        if (!hasPostNotificationPermission(context)) return false
        ensureChannel(context)

        val manager = NotificationManagerCompat.from(context)
        val prevId = activeNotificationId
        val nextId = if (prevId >= MAX_NOTIFICATION_ID) BASE_NOTIFICATION_ID else prevId + 1

        // Hapus ID lama lalu kirim ID baru agar Huawei Health selalu memicu pop-up dan getar di Band.
        pendingCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingCancelRunnable = null
        manager.cancel(prevId)
        activeNotificationId = nextId

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_arrow)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(false)
            .setWhen(System.currentTimeMillis())
            .setAutoCancel(false)

        if (body.isNotEmpty()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        return try {
            manager.notify(nextId, builder.build())
            scheduleAutoDismiss(context.applicationContext, nextId)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelNavigationNotification(context: Context) {
        pendingCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingCancelRunnable = null
        NotificationManagerCompat.from(context).cancel(activeNotificationId)
    }

    private fun scheduleAutoDismiss(appContext: Context, notificationId: Int) {
        val delaySeconds = NavPreferences.getAutoDismissSeconds(appContext)
        if (delaySeconds <= 0) return

        val runnable = Runnable {
            NotificationManagerCompat.from(appContext).cancel(notificationId)
            pendingCancelRunnable = null
        }
        pendingCancelRunnable = runnable
        mainHandler.postDelayed(runnable, delaySeconds * 1_000L)
    }
}
