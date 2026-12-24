package com.example.notivib.framework.utils

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.notivib.MainActivity
import com.example.notivib.framework.service.ActiveAlarmService
import com.example.notivib.presentation.alarm.AlarmActivity

/**
 * Alarm paths that must not depend on starting [ActiveAlarmService]: Android 12+ can refuse to start it
 * from the background. A plain high-priority notification with a full-screen intent still reaches the user.
 */
object AlarmFallbackNotifier {

    const val FALLBACK_NOTIFICATION_ID = 1003
    const val MISSED_NOTIFICATION_ID = 1002

    private const val SOUND_CHANNEL_ID = "alarm_fallback_sound_channel"
    private const val VIBRATE_CHANNEL_ID = "alarm_fallback_vibrate_channel"
    private const val MISSED_CHANNEL_ID = "missed_alarm_channel"

    private const val SCREEN_REQUEST_CODE = 1001
    private const val STOP_REQUEST_CODE = 1002
    private const val EXPIRE_REQUEST_CODE = 1004

    fun alarmScreenPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        return PendingIntent.getActivity(
            context, SCREEN_REQUEST_CODE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun stopIntent(context: Context, entry: AlarmEntry): Intent =
        Intent(context, ActiveAlarmService::class.java).apply {
            action = ActiveAlarmService.ACTION_STOP
            putExtra("APP_NAME", entry.appName)
            putExtra("RULE_ID", entry.ruleId)
            putExtra("RULE_NAME", entry.ruleName)
            putExtra(ActiveAlarmService.EXTRA_ALARM_MODE, entry.mode)
        }

    fun stopPendingIntent(context: Context, entry: AlarmEntry): PendingIntent =
        PendingIntent.getService(
            context, STOP_REQUEST_CODE, stopIntent(context, entry),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Rings via a notification instead of the service. Acknowledging goes through the service's stop action. */
    fun postAlarm(context: Context, entry: AlarmEntry, vibrationOnly: Boolean, autoStop: Boolean) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            AlarmState.begin(entry, vibrationOnly, System.currentTimeMillis(), autoStop)
            ensureChannels(manager)
            val screen = alarmScreenPendingIntent(context)
            val notification = NotificationCompat.Builder(context, if (vibrationOnly) VIBRATE_CHANNEL_ID else SOUND_CHANNEL_ID)
                .setSmallIcon(com.example.notivib.R.drawable.ic_stat_vib)
                .setLargeIcon(com.example.notivib.presentation.components.vib.VibNotificationBitmap.render(context, com.example.notivib.presentation.components.vib.VibMood.ALERT))
                .setContentTitle(shadeAlarmTitle(entry))
                .setContentText(shadeAlarmText(entry, 0))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(screen)
                .setFullScreenIntent(screen, true)
                .apply { if (autoStop) setTimeoutAfter(ALARM_AUTO_STOP_MILLIS) }
                .setDeleteIntent(expirePendingIntent(context))
                .apply {
                    // Follow-ups are acknowledged through the captcha on the alarm screen only.
                    if (isFollowUpMode(entry.mode)) {
                        addAction(android.R.drawable.ic_menu_view, "OPEN", screen)
                    } else {
                        addAction(android.R.drawable.ic_menu_close_clear_cancel, "ACKNOWLEDGE", stopPendingIntent(context, entry))
                    }
                }
                .build()
                .also { if (!vibrationOnly) it.flags = it.flags or Notification.FLAG_INSISTENT }
            manager.notify(FALLBACK_NOTIFICATION_ID, notification)
            // A timer left by an earlier alarm must not end one that has to be acknowledged.
            if (autoStop) scheduleExpiry(context)
            else context.getSystemService(AlarmManager::class.java)?.cancel(expirePendingIntent(context))
        } catch (e: Exception) {
            ReminderDiagnostics.log(context, "[Alarm] Fallback notification failed: ${e.message}")
        }
    }

    fun cancelAlarm(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(FALLBACK_NOTIFICATION_ID)
        context.getSystemService(AlarmManager::class.java)?.cancel(expirePendingIntent(context))
    }

    // A swipe fires the delete intent; the notification's own timeout removes it silently, so a timer covers that.
    private fun expirePendingIntent(context: Context): PendingIntent =
        PendingIntent.getService(
            context, EXPIRE_REQUEST_CODE,
            Intent(context, ActiveAlarmService::class.java).apply { action = ActiveAlarmService.ACTION_FALLBACK_EXPIRED },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun scheduleExpiry(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + ALARM_AUTO_STOP_MILLIS, expirePendingIntent(context)
        )
    }

    fun postMissed(context: Context, entry: AlarmEntry, moreCount: Int) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            ensureChannels(manager)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(context, MISSED_CHANNEL_ID)
                .setSmallIcon(com.example.notivib.R.drawable.ic_stat_vib)
                .setLargeIcon(com.example.notivib.presentation.components.vib.VibNotificationBitmap.render(context, com.example.notivib.presentation.components.vib.VibMood.ALERT))
                .setContentTitle("Missed alarm")
                .setContentText(missedAlarmText(entry, moreCount))
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(MISSED_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            ReminderDiagnostics.log(context, "[Alarm] Missed-alarm notification failed: ${e.message}")
        }
    }

    // A channel's sound is fixed once created, hence one channel per sound/vibration-only choice.
    private fun ensureChannels(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val pattern = longArrayOf(0, 500, 500)
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        manager.createNotificationChannel(
            NotificationChannel(SOUND_CHANNEL_ID, "Alarm (fallback)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Used when the alarm screen service cannot be started"
                setSound(
                    alarmSound,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                enableVibration(true)
                vibrationPattern = pattern
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(VIBRATE_CHANNEL_ID, "Vibration alarm (fallback)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Used when the alarm screen service cannot be started"
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = pattern
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(MISSED_CHANNEL_ID, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Shown when an alarm was not acknowledged"
            }
        )
    }
}
