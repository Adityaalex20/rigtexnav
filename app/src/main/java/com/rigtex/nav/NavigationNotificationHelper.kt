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
    private const val NOTIFICATION_ID = 1001

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingCancelRunnable: Runnable? = null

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

        // setOnlyAlertOnce(false) memastikan Huawei Health meneruskan tiap pembaruan belokan ke Band.
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_arrow)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(false)
            .setWhen(System.currentTimeMillis())
            .setAutoCancel(false)

        if (body.isNotEmpty()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
            scheduleAutoDismiss(context.applicationContext)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelNavigationNotification(context: Context) {
        pendingCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingCancelRunnable = null
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun scheduleAutoDismiss(appContext: Context) {
        pendingCancelRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingCancelRunnable = null

        val delaySeconds = NavPreferences.getAutoDismissSeconds(appContext)
        if (delaySeconds <= 0) return

        val runnable = Runnable {
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
            pendingCancelRunnable = null
        }
        pendingCancelRunnable = runnable
        mainHandler.postDelayed(runnable, delaySeconds * 1_000L)
    }
}
