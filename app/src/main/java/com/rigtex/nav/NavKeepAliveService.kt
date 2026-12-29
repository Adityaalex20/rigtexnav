package com.rigtex.nav

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

class NavKeepAliveService : Service() {

    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var isPolling = false

    // Jalan di HandlerThread terpisah agar sinkronisasi latar belakang tidak tergantung UI.
    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!NavPreferences.isForwardingEnabled(this@NavKeepAliveService)) {
                stopSelf()
                return
            }
            if (!MapsNotificationListener.isConnected()) {
                MapsNotificationListener.requestRebindIfNeeded(this@NavKeepAliveService)
            } else {
                MapsNotificationListener.syncNow(forceForward = false)
            }
            NavigationStateHolder.onKeepAliveHeartbeat()
            workerHandler?.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureServiceChannel(this)
        val thread = HandlerThread("rigtexnav-bg-sync").apply { start() }
        workerThread = thread
        workerHandler = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !NavPreferences.isForwardingEnabled(this)) {
            stopPolling()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildServiceNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, SERVICE_NOTIFICATION_ID, notification, fgsType)
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        NavigationStateHolder.setKeepAliveRunning(true)
        startPolling()
        return START_STICKY
    }

    override fun onDestroy() {
        stopPolling()
        NavigationStateHolder.setKeepAliveRunning(false)
        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startPolling() {
        if (isPolling) return
        isPolling = true
        workerHandler?.post(pollRunnable)
    }

    private fun stopPolling() {
        isPolling = false
        workerHandler?.removeCallbacks(pollRunnable)
    }

    private fun buildServiceNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // IMPORTANCE_LOW menjaga prioritas FGS tetap diakui OEM, sedangkan setLocalOnly(true) mencegah ikut terkirim ke Band.
        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_arrow)
            .setContentTitle("RIGTEXNAV memantau Google Maps")
            .setContentText("Sinkronisasi realtime ke Huawei Band 11 Pro aktif")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val OLD_SERVICE_CHANNEL_ID = "rigtexnav_keepalive_channel"
        private const val SERVICE_CHANNEL_ID = "rigtexnav_keepalive_v2"
        private const val SERVICE_CHANNEL_NAME = "Layanan Latar RIGTEXNAV"
        private const val SERVICE_NOTIFICATION_ID = 2001
        private const val POLL_INTERVAL_MS = 1_500L
        private const val ACTION_STOP = "com.rigtex.nav.action.STOP_KEEPALIVE"

        fun ensureServiceChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(OLD_SERVICE_CHANNEL_ID) != null) {
                manager.deleteNotificationChannel(OLD_SERVICE_CHANNEL_ID)
            }
            if (manager.getNotificationChannel(SERVICE_CHANNEL_ID) != null) return

            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                SERVICE_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menjaga sinkronisasi Google Maps tetap aktif di latar belakang tanpa getar"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            manager.createNotificationChannel(channel)
        }

        fun start(context: Context) {
            if (!NavPreferences.isForwardingEnabled(context)) return
            val intent = Intent(context, NavKeepAliveService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Android 12+ dapat menolak startForegroundService saat dipanggil dari latar belakang.
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, NavKeepAliveService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
