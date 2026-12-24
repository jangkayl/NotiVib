package com.example.notivib.framework.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.notivib.MainActivity
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class EngineForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RESTART -> {
                handleRestart()
            }
            else -> {
                showNotification(buildHealthyNotification())
            }
        }

        return START_STICKY
    }

    private fun handleRestart() {
        com.example.notivib.framework.utils.EngineRestarter.restart(this)
        getSystemService(NotificationManager::class.java)?.cancel(INTERRUPTED_NOTIFICATION_ID)
        showNotification(buildHealthyNotification())
    }

    private fun showNotification(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildHealthyNotification(): android.app.Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NotiVib active")
            .setContentText("Monitoring notifications based on your rules.")
            .setSmallIcon(com.example.notivib.R.drawable.ic_stat_vib)
            .setLargeIcon(com.example.notivib.presentation.components.vib.VibNotificationBitmap.render(this, com.example.notivib.presentation.components.vib.VibMood.HAPPY))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    companion object {
        const val CHANNEL_ID = "EngineStatusChannel"
        const val NOTIFICATION_ID = 2 // 1 is probably used for ActiveAlarmService

        const val ACTION_RESTART = "com.example.notivib.action.RESTART_ENGINE"

        // 1001-1003 belong to the alarm and 3 to protected messages.
        const val INTERRUPTED_NOTIFICATION_ID = 4

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val serviceChannel = NotificationChannel(
                    CHANNEL_ID,
                    "Engine Status Channel",
                    NotificationManager.IMPORTANCE_LOW
                )
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(serviceChannel)
            }
        }

        /**
         * Posts the "Engine interrupted" banner with a Restart action, but only if the user has foreground
         * notifications enabled. A plain notification: starting a service for it can be refused in the
         * background, which would hide the very warning it carries. Safe to call from any context.
         */
        fun showInterruptedBanner(context: Context, reason: String? = null) {
            if (!com.example.notivib.framework.utils.EngineState.isShowForegroundNotification(context)) return
            try {
                ensureChannel(context)
                val open = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
                val restart = PendingIntent.getService(
                    context, 1, Intent(context, EngineForegroundService::class.java).apply { action = ACTION_RESTART },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setContentTitle("Engine interrupted")
                    .setContentText(reason ?: "The notification listener was disconnected.")
                    .setSmallIcon(com.example.notivib.R.drawable.ic_stat_vib)
                    .setLargeIcon(com.example.notivib.presentation.components.vib.VibNotificationBitmap.render(context, com.example.notivib.presentation.components.vib.VibMood.DOUBT))
                    .setContentIntent(open)
                    .addAction(android.R.drawable.ic_menu_rotate, "Restart engine", restart)
                    .setAutoCancel(true)
                    .build()
                context.getSystemService(NotificationManager::class.java)
                    .notify(INTERRUPTED_NOTIFICATION_ID, notification)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
