package com.example.notivib.framework.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.example.notivib.framework.service.ActiveAlarmService
import com.example.notivib.domain.manager.ScheduleReminderManager
import com.example.notivib.domain.manager.shouldRing
import com.example.notivib.domain.repository.RuleRepository
import com.example.notivib.framework.utils.AlarmEntry
import com.example.notivib.framework.utils.AlarmFallbackNotifier
import com.example.notivib.framework.utils.EngineState
import com.example.notivib.framework.utils.ReminderDiagnostics
import com.example.notivib.framework.utils.ReminderStateStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@AndroidEntryPoint
class ScheduleReminderReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: RuleRepository

    private companion object {
        const val RULE_LOOKUP_TIMEOUT_MILLIS = 5_000L
    }

    override fun onReceive(context: Context, intent: Intent) {
        val appName = displayAppName(context, intent.getStringExtra("APP_NAME"))
        val ruleId = intent.getStringExtra("RULE_ID")
        val ruleName = intent.getStringExtra("RULE_NAME") ?: ""
        val isStart = intent.getBooleanExtra("IS_START", true)
        val isFollowUp = intent.getBooleanExtra("IS_FOLLOWUP", false)
        val label = if (isStart) "START" else "END"

        val mode = if (isFollowUp) {
            if (isStart) ActiveAlarmService.MODE_SCHEDULE_START_FOLLOWUP else ActiveAlarmService.MODE_SCHEDULE_END_FOLLOWUP
        } else {
            if (isStart) ActiveAlarmService.MODE_SCHEDULE_START else ActiveAlarmService.MODE_SCHEDULE_END
        }

        // goAsync() + a finally-finish keeps the process alive long enough for the rule lookup and the
        // reschedule below to complete even if the system is about to kill it; any Throwable is caught
        // so it can never crash the process.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // null = the lookup failed or timed out, which is not the same as the rule being gone.
                val rules = try {
                    withTimeoutOrNull(RULE_LOOKUP_TIMEOUT_MILLIS) { repository.getRules().firstOrNull() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                val rule = rules?.find { it.id == ruleId }
                val engineOn = EngineState.shouldIntercept(context)

                if (shouldRing(rule, engineOn, lookupFailed = rules == null)) {
                    val vibrationOnly = rule?.vibrationOnly ?: intent.getBooleanExtra("VIBRATION_ONLY", false)
                    val autoStop = rule?.autoStop ?: false
                    val boundaryMinute = if (intent.hasExtra("BOUNDARY_MINUTE")) intent.getIntExtra("BOUNDARY_MINUTE", -1).takeIf { it >= 0 } else null
                    val endMinute = if (intent.hasExtra("END_MINUTE")) intent.getIntExtra("END_MINUTE", -1).takeIf { it >= 0 } else null
                    val ruleKeywords = intent.getStringExtra("RULE_KEYWORDS") ?: ""
                    ring(context, ruleId, vibrationOnly, autoStop, appName, ruleName, mode, isFollowUp, label, boundaryMinute, endMinute, ruleKeywords)
                } else {
                    ReminderDiagnostics.log(
                        context,
                        "[Reminder] Skipped $label \"$ruleName\": rule removed or off, reminders off, or engine suspended"
                    )
                }

                if (ruleId != null && !isFollowUp) {
                    // Clear the expected-fire marker for the key that just fired, before
                    // re-arming the next occurrence.
                    ReminderStateStore.clearExpected(context, ruleId, isStart)
                    if (rules == null) {
                        // Rules unreadable right now: a full sweep re-arms the chain once they are.
                        ReminderDiagnostics.log(context, "[Reminder] Could not read rules after $label \"$ruleName\" — re-arm requested")
                        context.sendBroadcast(Intent(context, ScheduleReceiver::class.java))
                    } else if (rule != null) {
                        try {
                            ScheduleReminderManager.scheduleForRule(context, rule, isRescheduling = true)
                        } catch (e: Exception) {
                            ReminderDiagnostics.log(context, "[Reminder] FAILED $label \"$ruleName\": ${e.message}")
                        }
                    }
                    // If the rule was deleted/inactive, simply don't re-arm.
                }
            } catch (t: Throwable) {
                ReminderDiagnostics.log(context, "[Reminder] FAILED $label \"$ruleName\": ${t.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** Reminders are armed with the rule's package name; notifications must show the app's name. */
    private fun displayAppName(context: Context, target: String?): String = when (target) {
        null, "" -> "your apps"
        "ANY", "Any App" -> "any app"
        else -> try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(target, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            target
        }
    }

    private fun ring(
        context: Context,
        ruleId: String?,
        vibrationOnly: Boolean,
        autoStop: Boolean,
        appName: String,
        ruleName: String,
        mode: Int,
        isFollowUp: Boolean,
        label: String,
        boundaryMinute: Int?,
        endMinute: Int?,
        ruleKeywords: String
    ) {
        val serviceIntent = Intent(context, ActiveAlarmService::class.java).apply {
            action = ActiveAlarmService.ACTION_START
            putExtra("APP_NAME", appName)
            putExtra("KEYWORD", "Schedule")
            putExtra("RULE_ID", ruleId)
            putExtra("RULE_NAME", ruleName)
            putExtra("VIBRATION_ONLY", vibrationOnly)
            putExtra("AUTO_STOP", autoStop)
            putExtra(ActiveAlarmService.EXTRA_ALARM_MODE, mode)
            if (boundaryMinute != null) putExtra("BOUNDARY_MINUTE", boundaryMinute)
            if (endMinute != null) putExtra("END_MINUTE", endMinute)
            if (ruleKeywords.isNotEmpty()) putExtra("RULE_KEYWORDS", ruleKeywords)
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            val verb = if (isFollowUp) "Follow-up fired" else "Fired"
            ReminderDiagnostics.log(context, "[Reminder] $verb $label \"$ruleName\" -> alarm started")
        } catch (e: Exception) {
            // Android 12+ can refuse the service start; the reminder must still reach the user.
            ReminderDiagnostics.log(context, "[Reminder] FAILED $label \"$ruleName\": ${e.message} — using fallback notification")
            AlarmFallbackNotifier.postAlarm(
                context,
                AlarmEntry(
                    appName = appName,
                    keyword = "Schedule",
                    ruleName = ruleName,
                    ruleId = ruleId,
                    mode = mode,
                    boundaryMinute = boundaryMinute,
                    endMinute = endMinute,
                    ruleKeywords = ruleKeywords
                ),
                vibrationOnly,
                autoStop
            )
        }
    }
}
