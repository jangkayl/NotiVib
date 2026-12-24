package com.example.notivib.framework.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.notivib.domain.manager.ScheduleReminderManager
import com.example.notivib.framework.utils.ALARM_AUTO_STOP_MILLIS
import com.example.notivib.framework.utils.AlarmEntry
import com.example.notivib.framework.utils.AlarmFallbackNotifier
import com.example.notivib.framework.utils.AlarmSnapshot
import com.example.notivib.framework.utils.AlarmState
import com.example.notivib.framework.utils.ReminderDiagnostics
import com.example.notivib.framework.utils.StartAction
import com.example.notivib.framework.utils.alarmText
import com.example.notivib.framework.utils.alarmTitle
import com.example.notivib.framework.utils.decideStart
import com.example.notivib.framework.utils.isCallAudioMode
import com.example.notivib.framework.utils.isFollowUpMode
import com.example.notivib.framework.utils.isScheduleStartMode
import com.example.notivib.framework.utils.needsManualLoop
import com.example.notivib.framework.utils.planAlarmOutput
import com.example.notivib.framework.utils.schedulesFollowUp
import com.example.notivib.framework.utils.shouldUpgradeToTone
import com.example.notivib.presentation.alarm.AlarmActivity

class ActiveAlarmService : Service() {

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val ACTION_FALLBACK_EXPIRED = "ACTION_FALLBACK_EXPIRED"
        private const val CHANNEL_ID = "alarm_channel"
        private const val NOTIFICATION_ID = 1001
        const val EXTRA_ALARM_MODE = "ALARM_MODE"
        const val MODE_INTERCEPT = 0
        const val MODE_SCHEDULE_START = 1
        const val MODE_SCHEDULE_END = 2
        const val MODE_SCHEDULE_START_FOLLOWUP = 3
        const val MODE_SCHEDULE_END_FOLLOWUP = 4
    }

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())

    // Whether this service instance is the one ringing. AlarmState alone can also describe a fallback-notification alarm.
    private var ringing = false

    private val autoStop = Runnable { onAutoStop() }

    // Android 8.x cannot loop a Ringtone, so replay it whenever it ends.
    private val replayTone = object : Runnable {
        override fun run() {
            val current = ringtone ?: return
            if (!current.isPlaying) current.play()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_START -> {
                handleStart(intent, startId)
                // Redelivered after process death so a ringing alarm does not silently end.
                START_REDELIVER_INTENT
            }
            ACTION_STOP -> {
                handleStop(intent, startId)
                START_NOT_STICKY
            }
            ACTION_FALLBACK_EXPIRED -> {
                handleFallbackExpired()
                if (!ringing) stopSelfResult(startId)
                START_NOT_STICKY
            }
            else -> {
                if (!ringing) stopSelfResult(startId)
                START_NOT_STICKY
            }
        }
    }

    private fun handleStart(intent: Intent, startId: Int) {
        val entry = AlarmEntry(
            appName = intent.getStringExtra("APP_NAME") ?: "An App",
            keyword = intent.getStringExtra("KEYWORD") ?: "a keyword",
            ruleName = intent.getStringExtra("RULE_NAME") ?: "",
            ruleId = intent.getStringExtra("RULE_ID"),
            mode = intent.getIntExtra(EXTRA_ALARM_MODE, MODE_INTERCEPT)
        )
        val vibrationOnly = intent.getBooleanExtra("VIBRATION_ONLY", false)

        when (decideStart(ringing, entry.mode)) {
            StartAction.START_NEW -> startNew(entry, vibrationOnly, startId)
            StartAction.APPEND -> {
                val before = AlarmState.snapshot.value
                AlarmState.addMore(vibrationOnly)
                AlarmState.snapshot.value?.let { notify(buildNotification(it)) }
                if (before != null && shouldUpgradeToTone(before.vibrationOnly, vibrationOnly)) startTone()
            }
            StartAction.RETRY_REMINDER -> retryReminder(entry)
        }
    }

    private fun startNew(entry: AlarmEntry, vibrationOnly: Boolean, startId: Int) {
        AlarmState.begin(entry, vibrationOnly, System.currentTimeMillis())
        val snapshot = AlarmState.snapshot.value ?: return
        try {
            startForeground(NOTIFICATION_ID, buildNotification(snapshot))
        } catch (e: Exception) {
            // Refused on a redelivered start (Android 12+ background limits): fall back to a plain notification.
            AlarmState.clear()
            ReminderDiagnostics.log(this, "[Alarm] Could not start foreground alarm, using fallback notification: ${e.message}")
            AlarmFallbackNotifier.postAlarm(this, entry, vibrationOnly)
            stopSelfResult(startId)
            return
        }
        ringing = true
        AlarmFallbackNotifier.cancelAlarm(this)
        startAlarm(vibrationOnly)
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, ALARM_AUTO_STOP_MILLIS)
        try {
            startActivity(
                Intent(this, AlarmActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            )
        } catch (e: Exception) {
            // The full-screen intent on the notification still shows the screen.
            e.printStackTrace()
        }
    }

    // Another alarm is already ringing. Silently dropping a schedule reminder would break the reminder chain, so
    // retry it in 1 minute instead of ringing a second, overlapping alarm. startForeground() is not called again:
    // the alarm that is ringing already holds it, and calling it again would risk clobbering that notification.
    private fun retryReminder(entry: AlarmEntry) {
        val isStart = isScheduleStartMode(entry.mode)
        val label = if (isStart) "START" else "END"
        ReminderDiagnostics.log(
            this,
            "[Reminder] DROPPED $label \"${entry.ruleName}\": another alarm was ringing — retrying in 1 min"
        )
        if (!entry.ruleId.isNullOrEmpty()) {
            ScheduleReminderManager.scheduleFollowUp(
                context = this,
                appName = entry.appName,
                ruleId = entry.ruleId,
                isStart = isStart,
                ruleName = entry.ruleName
            )
        }
    }

    private fun handleStop(intent: Intent, startId: Int) {
        val snapshot = AlarmState.clear()
        endRinging(startId)

        // Only the acknowledgement that actually ended a ringing alarm schedules the follow-up.
        val mode = intent.getIntExtra(EXTRA_ALARM_MODE, MODE_INTERCEPT)
        val ruleId = intent.getStringExtra("RULE_ID")
        if (snapshot != null && schedulesFollowUp(mode) && !ruleId.isNullOrEmpty()) {
            ScheduleReminderManager.scheduleFollowUp(
                context = this,
                appName = intent.getStringExtra("APP_NAME") ?: "An App",
                ruleId = ruleId,
                isStart = isScheduleStartMode(mode),
                ruleName = intent.getStringExtra("RULE_NAME") ?: ""
            )
        }
    }

    // The fallback notification was swiped away or timed out. A service-run alarm is never ended this way.
    private fun handleFallbackExpired() {
        if (ringing) return
        AlarmFallbackNotifier.cancelAlarm(this)
        AlarmState.clear()?.let { expire(it) }
    }

    private fun onAutoStop() {
        val snapshot = AlarmState.clear()
        endRinging(null)
        if (snapshot != null) expire(snapshot)
    }

    private fun expire(snapshot: AlarmSnapshot) {
        ReminderDiagnostics.log(this, "[Alarm] Not acknowledged: stopped without an answer (10-minute limit or notification dismissed)")
        AlarmFallbackNotifier.postMissed(this, snapshot.primary, snapshot.moreCount)
        val entry = snapshot.primary
        if (schedulesFollowUp(entry.mode) && !entry.ruleId.isNullOrEmpty()) {
            ScheduleReminderManager.scheduleFollowUp(
                context = this,
                appName = entry.appName,
                ruleId = entry.ruleId,
                isStart = isScheduleStartMode(entry.mode),
                ruleName = entry.ruleName
            )
        }
    }

    private fun endRinging(startId: Int?) {
        ringing = false
        handler.removeCallbacks(autoStop)
        stopAlarm()
        AlarmFallbackNotifier.cancelAlarm(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        // Stops only if no newer START arrived meanwhile, so an alarm landing during dismissal is not lost.
        if (startId != null) stopSelfResult(startId) else stopSelf()
    }

    private fun notify(notification: Notification) {
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildNotification(snapshot: AlarmSnapshot): Notification {
        val entry = snapshot.primary
        val screen = AlarmFallbackNotifier.alarmScreenPendingIntent(this)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(alarmTitle(entry.mode))
            .setContentText(alarmText(entry, snapshot.moreCount))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)

        if (isFollowUpMode(entry.mode)) {
            builder.addAction(android.R.drawable.ic_menu_view, "OPEN", screen)
        } else {
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "ACKNOWLEDGE",
                AlarmFallbackNotifier.stopPendingIntent(this, entry)
            )
        }

        return builder.build()
    }

    private fun startAlarm(vibrationOnly: Boolean) {
        if (!vibrationOnly) startTone()

        val pattern = longArrayOf(0, 500, 500)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator?.vibrate(
                VibrationEffect.createWaveform(pattern, 0),
                android.os.VibrationAttributes.Builder()
                    .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                    .build()
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(
                VibrationEffect.createWaveform(pattern, 0),
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .build()
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun startTone() {
        val toneUri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)
        val audio = getSystemService(AudioManager::class.java)
        val output = planAlarmOutput(
            vibrationOnly = false,
            inCall = audio != null && isCallAudioMode(audio.mode),
            toneAvailable = toneUri != null,
            volumeAudible = audio == null || audio.getStreamVolume(AudioManager.STREAM_ALARM) > 0
        )
        output.warning?.let { ReminderDiagnostics.log(this, "[Alarm] No tone: $it") }
        if (!output.playTone || toneUri == null) return

        ringtone = RingtoneManager.getRingtone(this, toneUri)?.also { tone ->
            tone.audioAttributes = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (!needsManualLoop(Build.VERSION.SDK_INT)) {
                tone.isLooping = true
            }
            tone.play()
        }
        if (needsManualLoop(Build.VERSION.SDK_INT)) {
            handler.removeCallbacks(replayTone)
            handler.postDelayed(replayTone, 1000L)
        }
    }

    private fun stopAlarm() {
        handler.removeCallbacks(replayTone)
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alarm Channel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Used for continuous alarm sounds"
                setSound(null, null)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(autoStop)
        stopAlarm()
        if (ringing) {
            ringing = false
            AlarmState.clear()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
