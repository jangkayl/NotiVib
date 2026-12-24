package com.example.notivib.domain.manager

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.isActiveAt
import com.example.notivib.domain.model.occurrences
import com.example.notivib.framework.receiver.ScheduleReceiver
import com.example.notivib.framework.utils.ReminderDiagnostics
import java.time.LocalDateTime
import java.time.ZoneId

object ScheduleManager {
    fun evaluateAndSchedule(context: Context, rules: List<AlarmRule>): Boolean {
        val now = LocalDateTime.now()

        var isAnyRuleActive = false
        var nextEventTime: LocalDateTime? = null

        val activeRules = rules.filter { it.isActive && it.activeDays.isNotEmpty() }

        if (activeRules.isEmpty()) {
            cancelAlarm(context)
            return false
        }

        for (rule in activeRules) {
            if (rule.isActiveAt(now)) {
                isAnyRuleActive = true
            }

            for ((start, end) in rule.occurrences(now.toLocalDate())) {
                for (event in listOf(start, end)) {
                    if (event.isAfter(now) && (nextEventTime == null || event.isBefore(nextEventTime))) {
                        nextEventTime = event
                    }
                }
            }
        }

        val hasMuteRules = activeRules.any { it.muteOutsideSchedule }

        nextEventTime?.let {
            scheduleAlarm(context, it)
        } ?: cancelAlarm(context)

        return isAnyRuleActive || hasMuteRules
    }

    private fun scheduleAlarm(context: Context, time: LocalDateTime) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduleReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAtMillis = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (!canScheduleExact(alarmManager)) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                ReminderDiagnostics.log(
                    context,
                    "[Engine Diagnostic] Exact alarm not permitted — using inexact alarm for next schedule evaluation"
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            Log.d("ScheduleManager", "Scheduled next evaluation at $time")
        } catch (e: SecurityException) {
            // Missing SCHEDULE_EXACT_ALARM permission
            ReminderDiagnostics.log(context, "[Engine Diagnostic] Failed to schedule next evaluation: ${e.message}")
        }
    }

    private fun canScheduleExact(alarmManager: AlarmManager): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduleReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}
