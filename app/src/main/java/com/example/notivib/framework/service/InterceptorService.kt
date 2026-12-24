package com.example.notivib.framework.service

import android.content.ComponentName
import android.content.Intent
import android.os.Process
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.notivib.domain.manager.ProtectedNoticeManager
import com.example.notivib.domain.model.parseKeywords
import com.example.notivib.domain.repository.NotificationLogRepository
import com.example.notivib.domain.repository.ProtectedNoticeRepository
import com.example.notivib.domain.repository.buildNotices
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.domain.usecase.EvaluationResult
import com.example.notivib.framework.utils.AlarmEntry
import com.example.notivib.framework.utils.AlarmFallbackNotifier
import com.example.notivib.framework.utils.EngineState
import com.example.notivib.framework.utils.NotificationInput
import com.example.notivib.framework.utils.NotificationInputReader
import com.example.notivib.framework.utils.NotificationTracker
import com.example.notivib.framework.utils.ProcessedCursor
import com.example.notivib.framework.utils.ProcessingPlan
import com.example.notivib.framework.utils.ReminderDiagnostics
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class InterceptorService : NotificationListenerService() {

    companion object {
        private val connected = MutableStateFlow(false)

        val connectionState: StateFlow<Boolean> = connected.asStateFlow()

        val isConnected: Boolean get() = connected.value

        private fun markDisconnected() {
            if (connected.getAndUpdate { false }) downSinceElapsed = SystemClock.elapsedRealtime()
        }

        /** Elapsed-realtime since which the listener has been down; the process start until the first disconnect. */
        @Volatile
        var downSinceElapsed: Long = Process.getStartElapsedRealtime()
            private set
    }

    @Inject
    lateinit var evaluateNotificationUseCase: EvaluateNotificationUseCase

    @Inject
    lateinit var notificationLogRepository: NotificationLogRepository

    @Inject
    lateinit var protectedNoticeRepository: ProtectedNoticeRepository

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        notificationLogRepository.addSystemLog("[Engine Error] Unhandled: ${throwable.message}")
        EngineForegroundService.showInterruptedBanner(
            this,
            "Notification monitoring hit an unexpected error. Tap restart."
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    // One consumer, so messages are handled in the order they arrived and an older one can never overwrite a newer one.
    private class Queued(val input: NotificationInput, val engineSuspended: Boolean)

    private val queue = Channel<Queued>(Channel.UNLIMITED)
    private val tracker = NotificationTracker()
    private val cursor = ProcessedCursor()

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (queued in queue) {
                try {
                    handle(queued)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Errors too: one bad notification must not end the consumer. Retry it on its next post.
                    tracker.forget(queued.input.key)
                    cursor.fail(queued.input.key, queued.input.postTime)
                    notificationLogRepository.addSystemLog("[Engine Error] Unhandled: ${e.message}")
                    EngineForegroundService.showInterruptedBanner(
                        this@InterceptorService,
                        "Notification monitoring hit an unexpected error. Tap restart."
                    )
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected.value = true
        notificationLogRepository.addConnectionLog("[Engine Diagnostic] Listener connected")
        catchUp()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        markDisconnected()
        notificationLogRepository.addConnectionLog("[Engine Diagnostic] Listener disconnected — attempting automatic rebind")
        try {
            requestRebind(ComponentName(this, InterceptorService::class.java))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        markDisconnected()
        queue.close()
        scope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn?.let { accept(it) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn?.key?.let {
            tracker.forget(it)
            cursor.clear(it)
        }
    }

    /** Handles notifications posted while the listener was disconnected. The first ever connect only records "now". */
    private fun catchUp() {
        try {
            val lastProcessedAt = EngineState.getLastProcessedAt(this)
            if (lastProcessedAt == 0L) {
                EngineState.advanceLastProcessedAt(this, System.currentTimeMillis())
                return
            }
            val missed = activeNotifications?.filter { it.postTime > lastProcessedAt }?.sortedBy { it.postTime }.orEmpty()
            if (missed.isNotEmpty()) {
                notificationLogRepository.addConnectionLog("[Engine Diagnostic] Catching up on ${missed.size} notification(s) missed while disconnected")
            }
            missed.forEach { accept(it) }
        } catch (e: Exception) {
            notificationLogRepository.addConnectionLog("[Engine Error] Catch-up failed: ${e.message}")
        }
    }

    private fun accept(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return // Ignore self
        // While the engine is suspended the notification is still read and tracked (but never evaluated), so
        // its old messages do not alarm on the first update after resuming.
        val input = NotificationInputReader.read(sbn) { activeNotifications }
        queue.trySend(Queued(input, engineSuspended = !EngineState.shouldIntercept(this)))
    }

    private fun markProcessed(postTime: Long) {
        EngineState.advanceLastProcessedAt(this, cursor.limit(postTime))
    }

    private suspend fun handle(queued: Queued) {
        val input = queued.input
        val packageName = input.packageName
        val plan = tracker.plan(input, EngineState.getLastProcessedAt(this))
        if (plan == null || queued.engineSuspended) {
            markProcessed(input.postTime)
            return
        }

        var appName = packageName
        try {
            appName = packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (e: Exception) {
            // Fall back to the package name.
        }

        val result = evaluateNotificationUseCase.evaluate(
            packageName, appName, plan.title, plan.searchText, plan.isNoise, plan.segments
        )

        logHistory(result, plan, packageName, appName)

        var protectFailed = false
        when (result) {
            is EvaluationResult.TriggerAlarm -> {
                // Ring first: nothing about storing the message may delay or block the alarm.
                val ringMatch = result.ringMatch
                if (ringMatch != null) {
                    val matchedKwDisplay = if (ringMatch.matchedKeywords.isNotEmpty()) {
                        ringMatch.matchedKeywords.joinToString(", ")
                    } else {
                        val parsed = parseKeywords(ringMatch.rule.keyword)
                        if (parsed.isNotEmpty()) parsed.joinToString(", ") else "Any"
                    }
                    val matched = plan.units.getOrNull(ringMatch.segment) ?: plan.units.lastOrNull()
                    val body = (matched?.body ?: "").ifBlank { input.bigText.ifBlank { input.text } }.take(500)
                    val sender = listOf(input.conversationTitle, matched?.sender ?: "")
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" · ")
                        .ifEmpty { plan.title }
                    triggerAlarm(
                        appName = appName,
                        keyword = matchedKwDisplay,
                        vibrationOnly = ringMatch.rule.vibrationOnly,
                        autoStop = result.autoStop,
                        ruleName = ringMatch.rule.ruleName,
                        packageName = packageName,
                        body = body,
                        sender = sender
                    )
                }

                val protectRule = result.protectRule
                if (protectRule != null) {
                    protectFailed = !protect(input, plan, packageName, appName, protectRule.ruleName)
                }
            }
            is EvaluationResult.Mute -> {
                try {
                    cancelNotification(input.key)
                    notificationLogRepository.addSystemLog("Silently dismissed notification from $packageName (Focus Mode)")
                } catch (e: Throwable) {
                    e.printStackTrace()
                }
            }
            is EvaluationResult.Ignore -> {}
        }

        if (protectFailed) {
            // Retry on the next post of this key, and keep it catchable on reconnect: the cursor holds
            // the recorded time below this notification until it is handled successfully.
            tracker.forget(input.key)
            cursor.fail(input.key, input.postTime)
        } else {
            cursor.clear(input.key)
            markProcessed(input.postTime)
        }
    }


    private suspend fun protect(input: NotificationInput, plan: ProcessingPlan, packageName: String, appName: String, ruleName: String): Boolean {
        return try {
            val notices = buildNotices(
                systemKey = input.key,
                packageName = packageName,
                appName = appName,
                title = plan.title,
                ruleName = ruleName,
                units = plan.units,
                nowMillis = System.currentTimeMillis(),
                postTime = input.postTime
            )
            protectedNoticeRepository.upsertAll(notices)
            ProtectedNoticeManager.refresh(this)
            ReminderDiagnostics.log(this, "[Protect] Stored ${notices.size} message(s) ($ruleName)")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReminderDiagnostics.log(this, "[Protect] FAILED to store: ${e.message}")
            false
        }
    }

    private fun logHistory(result: EvaluationResult, plan: ProcessingPlan, packageName: String, appName: String) {
        try {
            val matchedRule = when (result) {
                is EvaluationResult.TriggerAlarm -> result.loggedRule
                is EvaluationResult.Mute -> result.rule
                is EvaluationResult.Ignore -> null
            }
            val trackedApps = EngineState.getTrackedApps(this)
            val tracked = trackedApps.contains("ALL_APPS") || trackedApps.contains(packageName)

            if (matchedRule != null || tracked) {
                notificationLogRepository.addLog(
                    appName = appName.ifEmpty { "Unknown" },
                    packageName = packageName,
                    title = plan.title.ifEmpty { "No Title" },
                    text = plan.searchText.ifEmpty { "No Content" },
                    matchedRule = matchedRule?.let { rule ->
                        val kwDisplay = parseKeywords(rule.keyword).joinToString(", ")
                        "Rule: ${rule.targetPackage.ifEmpty { "Any App" }} / ${kwDisplay.ifEmpty { "Any Keyword" }}"
                    }
                )
            }

            // Only for apps the user is actually tracking, and only when nothing fired, so this can't flood
            // the system log. Lengths only: the log must not hold message content.
            if (result is EvaluationResult.Ignore && tracked) {
                notificationLogRepository.addSystemLog(
                    "[Engine Diagnostic] No match for $packageName - title=${plan.title.length} " +
                        "text=${plan.searchText.length} messages=${plan.units.size} noise=${plan.isNoise}"
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerAlarm(
        appName: String,
        keyword: String,
        vibrationOnly: Boolean,
        autoStop: Boolean,
        ruleName: String,
        packageName: String,
        body: String,
        sender: String
    ) {
        val intent = Intent(this, ActiveAlarmService::class.java).apply {
            action = ActiveAlarmService.ACTION_START
            putExtra("APP_NAME", appName)
            putExtra("KEYWORD", keyword)
            putExtra("VIBRATION_ONLY", vibrationOnly)
            putExtra("AUTO_STOP", autoStop)
            putExtra("RULE_NAME", ruleName)
            putExtra("PACKAGE_NAME", packageName)
            putExtra("MESSAGE_TEXT", body)
            putExtra("MESSAGE_SENDER", sender)
        }
        try {
            startForegroundService(intent)
        } catch (e: Exception) {
            notificationLogRepository.addSystemLog("[Engine Error] Failed to start alarm, using fallback notification: ${e.message}")
            AlarmFallbackNotifier.postAlarm(
                this,
                AlarmEntry(
                    appName = appName,
                    keyword = keyword,
                    ruleName = ruleName,
                    ruleId = null,
                    mode = ActiveAlarmService.MODE_INTERCEPT,
                    packageName = packageName,
                    messageText = body,
                    messageSender = sender
                ),
                vibrationOnly,
                autoStop
            )
        }
    }
}
