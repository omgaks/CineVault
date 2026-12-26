package com.sole.cinevault.casting

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/** Started from visible UI and bound by the Cast controller. Never restores old grants. */
class CastStreamingService : Service() {
    private lateinit var runtime: CastStreamingRuntime
    private val binder = LocalBinder()
    private var stopping = false

    inner class LocalBinder : Binder() {
        fun streamingRuntime(): CastStreamingRuntime {
            check(!stopping)
            if (runtime.closed) runtime = CastStreamingRuntime(applicationContext)
            return runtime
        }
    }

    override fun onCreate() {
        super.onCreate()
        runtime = CastStreamingRuntime(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Cast streaming", NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_START) {
            stopping = true
            runtime.close()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (stopping) {
            stopSelf()
            return START_NOT_STICKY
        }
        val stop = PendingIntent.getService(
            this, NOTIFICATION_ID,
            Intent(this, CastStreamingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("CineVault Cast")
            .setContentText("Local streaming session")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop sharing", stop)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        stopping = true
        try { runtime.close() } finally { super.onDestroy() }
    }

    companion object {
        const val ACTION_START = "com.sole.cinevault.cast.START"
        const val ACTION_STOP = "com.sole.cinevault.cast.STOP"
        private const val CHANNEL = "cinevault_cast_streaming"
        private const val NOTIFICATION_ID = 2516
    }
}
