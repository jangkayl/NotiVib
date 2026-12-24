package com.example.notivib.framework.utils

import com.example.notivib.framework.service.ActiveAlarmService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

const val ALARM_AUTO_STOP_MILLIS = 10 * 60 * 1000L

// android.media.AudioManager.MODE_IN_CALL / MODE_IN_COMMUNICATION, kept as ints so the check stays a plain function.
private const val AUDIO_MODE_IN_CALL = 2
private const val AUDIO_MODE_IN_COMMUNICATION = 3

data class AlarmEntry(
    val appName: String,
    val keyword: String,
    val ruleName: String,
    val ruleId: String?,
    val mode: Int
)

/** What is ringing right now: the first alarm, how many more matched while it rang, and when it gives up. */
data class AlarmSnapshot(
    val primary: AlarmEntry,
    val moreCount: Int,
    val startedAt: Long,
    val vibrationOnly: Boolean
) {
    val expiresAt: Long get() = startedAt + ALARM_AUTO_STOP_MILLIS
}

enum class StartAction { START_NEW, APPEND, RETRY_REMINDER }

/** Schedule reminders are retried in a minute rather than stacked; a further match is added to the running alarm. */
fun decideStart(running: Boolean, mode: Int): StartAction = when {
    !running -> StartAction.START_NEW
    isScheduleMode(mode) -> StartAction.RETRY_REMINDER
    else -> StartAction.APPEND
}

fun isFollowUpMode(mode: Int): Boolean =
    mode == ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP || mode == ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP

fun isScheduleMode(mode: Int): Boolean = mode != ActiveAlarmService.MODE_INTERCEPT

fun isScheduleStartMode(mode: Int): Boolean =
    mode == ActiveAlarmService.MODE_SCHEDULE_START || mode == ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP

/** Only the first reminder of a chain schedules a follow-up when it is acknowledged or missed. */
fun schedulesFollowUp(mode: Int): Boolean =
    mode == ActiveAlarmService.MODE_SCHEDULE_START || mode == ActiveAlarmService.MODE_SCHEDULE_END

/** A restored or late-launched alarm screen must not outlive the alarm it shows. */
fun shouldCloseAlarmScreen(snapshot: AlarmSnapshot?, now: Long): Boolean =
    snapshot == null || now >= snapshot.expiresAt

fun alarmScreenRemainingMillis(snapshot: AlarmSnapshot, now: Long): Long = (snapshot.expiresAt - now).coerceAtLeast(0L)

/** A silent running alarm that a louder match arrives on needs its tone started. */
fun shouldUpgradeToTone(currentVibrationOnly: Boolean, newVibrationOnly: Boolean): Boolean =
    currentVibrationOnly && !newVibrationOnly

fun isCallAudioMode(audioMode: Int): Boolean =
    audioMode == AUDIO_MODE_IN_CALL || audioMode == AUDIO_MODE_IN_COMMUNICATION

/** Android 9 added Ringtone.setLooping; earlier versions play the tone once. */
fun needsManualLoop(sdkInt: Int): Boolean = sdkInt < 28

data class AlarmOutput(val playTone: Boolean, val warning: String?)

/** Vibration always runs. The tone is skipped during a call (D8) or when it could not be heard anyway. */
fun planAlarmOutput(vibrationOnly: Boolean, inCall: Boolean, toneAvailable: Boolean, volumeAudible: Boolean): AlarmOutput {
    if (vibrationOnly) return AlarmOutput(playTone = false, warning = null)
    if (inCall) return AlarmOutput(playTone = false, warning = "in a call, vibrating without a tone")
    if (!toneAvailable) return AlarmOutput(playTone = false, warning = "no alarm tone is set, vibrating only")
    if (!volumeAudible) return AlarmOutput(playTone = false, warning = "alarm volume is zero, vibrating only")
    return AlarmOutput(playTone = true, warning = null)
}

fun alarmTitle(mode: Int): String = when (mode) {
    ActiveAlarmService.MODE_SCHEDULE_START -> "Schedule Started!"
    ActiveAlarmService.MODE_SCHEDULE_END -> "Schedule Ended!"
    ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP -> "Follow-up: Schedule Started"
    ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> "Follow-up: Schedule Ended"
    else -> "NotiVib Alarm Active!"
}

fun alarmText(entry: AlarmEntry, moreCount: Int): String {
    val base = when (entry.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START, ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP ->
            "${entry.appName} interception is now active."
        ActiveAlarmService.MODE_SCHEDULE_END, ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP ->
            "${entry.appName} interception has ended."
        else -> "Matched: ${entry.appName} - ${entry.keyword.replace("|||", ", ")}"
    }
    return if (moreCount > 0) "$base  +$moreCount more" else base
}

/** Process-wide view of the ringing alarm; null means nothing is ringing. Shared by the service and the alarm screen. */
object AlarmState {
    private val current = MutableStateFlow<AlarmSnapshot?>(null)

    val snapshot: StateFlow<AlarmSnapshot?> = current.asStateFlow()

    val isRunning: Boolean get() = current.value != null

    fun begin(entry: AlarmEntry, vibrationOnly: Boolean, now: Long) {
        current.value = AlarmSnapshot(entry, moreCount = 0, startedAt = now, vibrationOnly = vibrationOnly)
    }

    fun addMore(vibrationOnly: Boolean) {
        current.update { it?.copy(moreCount = it.moreCount + 1, vibrationOnly = it.vibrationOnly && vibrationOnly) }
    }

    fun clear(): AlarmSnapshot? = current.getAndUpdate { null }
}
