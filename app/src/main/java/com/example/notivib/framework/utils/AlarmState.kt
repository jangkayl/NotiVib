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
    val mode: Int,
    val packageName: String = "",
    val messageText: String = "",
    val messageSender: String = "",
    val boundaryMinute: Int? = null,
    val endMinute: Int? = null,
    val ruleKeywords: String = ""
)

/** What is ringing right now: the first alarm, how many more matched while it rang, and when it gives up. */
data class AlarmSnapshot(
    val primary: AlarmEntry,
    val moreCount: Int,
    val startedAt: Long,
    val vibrationOnly: Boolean,
    val autoStop: Boolean = false
) {
    val expiresAt: Long get() = if (autoStop) startedAt + ALARM_AUTO_STOP_MILLIS else Long.MAX_VALUE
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
    ActiveAlarmService.MODE_SCHEDULE_START -> "Schedule started"
    ActiveAlarmService.MODE_SCHEDULE_END -> "Schedule ended"
    ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP -> "Confirm the schedule start"
    ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> "Confirm the schedule end"
    else -> "NotiVib alarm"
}

fun alarmText(entry: AlarmEntry, moreCount: Int): String {
    val app = entry.appName
    val rule = if (entry.ruleName.isNotBlank()) " for ${entry.ruleName}" else ""
    val base = when (entry.mode) {
        ActiveAlarmService.MODE_SCHEDULE_START -> "Now watching $app$rule."
        ActiveAlarmService.MODE_SCHEDULE_END -> "Stopped watching $app$rule."
        ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP,
        ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP -> "Open and solve the puzzle to stop the alarm."
        else -> entry.keyword.replace("|||", ", ").let {
            if (it.isBlank() || it == "Any") "A notification from $app matched your rule." else "Matched in $app: $it"
        }
    }
    return if (moreCount > 0) "$base · +$moreCount more" else base
}

fun shadeAlarmTitle(entry: AlarmEntry): String =
    if (entry.mode == ActiveAlarmService.MODE_INTERCEPT) {
        if (entry.ruleName.isNotBlank()) "${entry.appName} · ${entry.ruleName}" else entry.appName
    } else {
        alarmTitle(entry.mode)
    }

fun shadeAlarmText(entry: AlarmEntry, moreCount: Int): String =
    if (entry.mode == ActiveAlarmService.MODE_INTERCEPT && entry.messageText.isNotBlank()) {
        if (moreCount > 0) "${entry.messageText} · +$moreCount more" else entry.messageText
    } else {
        alarmText(entry, moreCount)
    }

/** What was missed: the message for an intercepted alarm, otherwise which schedule boundary. */
fun missedAlarmText(entry: AlarmEntry, moreCount: Int): String {
    val isIntercept = entry.mode == ActiveAlarmService.MODE_INTERCEPT
    val what = if (isIntercept) shadeAlarmTitle(entry) else alarmTitle(entry.mode)
    val detail = if (isIntercept) entry.messageText else entry.ruleName
    val base = if (detail.isBlank()) what else "$what: $detail"
    return if (moreCount > 0) "$base · +$moreCount more" else base
}

/** Process-wide view of the ringing alarm; null means nothing is ringing. Shared by the service and the alarm screen. */
object AlarmState {
    private val current = MutableStateFlow<AlarmSnapshot?>(null)

    val snapshot: StateFlow<AlarmSnapshot?> = current.asStateFlow()

    val isRunning: Boolean get() = current.value != null

    fun begin(entry: AlarmEntry, vibrationOnly: Boolean, now: Long, autoStop: Boolean = false) {
        current.value = AlarmSnapshot(entry, moreCount = 0, startedAt = now, vibrationOnly = vibrationOnly, autoStop = autoStop)
    }

    fun addMore(vibrationOnly: Boolean, autoStop: Boolean = false) {
        current.update {
            it?.copy(
                moreCount = it.moreCount + 1,
                vibrationOnly = it.vibrationOnly && vibrationOnly,
                autoStop = it.autoStop && autoStop
            )
        }
    }

    fun clear(): AlarmSnapshot? = current.getAndUpdate { null }
}
