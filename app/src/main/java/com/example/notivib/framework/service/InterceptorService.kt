package com.example.notivib.framework.service

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.example.notivib.domain.manager.ProtectedNoticeManager
import com.example.notivib.domain.repository.NotificationLogRepository
import com.example.notivib.domain.repository.ProtectedNotice
import com.example.notivib.domain.repository.ProtectedNoticeRepository
import com.example.notivib.domain.usecase.EvaluateNotificationUseCase
import com.example.notivib.framework.utils.NotificationTextExtractor
import com.example.notivib.framework.utils.ReminderDiagnostics
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class InterceptorService : NotificationListenerService() {

    companion object {
        var isConnected = false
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

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        notificationLogRepository.addConnectionLog("[Engine Diagnostic] Listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        notificationLogRepository.addConnectionLog("[Engine Diagnostic] Listener disconnected — attempting automatic rebind")
        try {
            requestRebind(ComponentName(this, InterceptorService::class.java))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isConnected = false
        scope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn?.let {
            val packageName = it.packageName ?: return
            if (packageName == this.packageName) return // Ignore self
            if (!com.example.notivib.framework.utils.EngineState.shouldIntercept(this)) return // Engine suspended

            val extras = it.notification.extras
            val rawTitle = extras.getString(Notification.EXTRA_TITLE) ?: ""
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
            val titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString() ?: ""

            // Chat apps (Slack, WhatsApp, Messenger, Telegram, ...) frequently post
            // MessagingStyle/InboxStyle notifications where the actual message body isn't in
            // EXTRA_TEXT at all. Pull those sources in too so keyword rules can actually see the
            // message. Wrapped in try/catch since malformed notifications must never crash the
            // listener - on failure we simply fall back to the plain-text fields above.
            var messagingText = ""
            var conversationTitle = ""
            var inboxLines: Array<CharSequence>? = null
            try {
                val messagingStyle = NotificationCompat.MessagingStyle
                    .extractMessagingStyleFromNotification(it.notification)
                if (messagingStyle != null) {
                    conversationTitle = messagingStyle.conversationTitle?.toString() ?: ""
                    messagingText = messagingStyle.messages.joinToString(" ") { message ->
                        val sender = message.person?.name?.toString() ?: ""
                        val body = message.text?.toString() ?: ""
                        "$sender $body".trim()
                    }
                }
                inboxLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            } catch (e: Exception) {
                // Malformed MessagingStyle/InboxStyle data - fall back to plain-text fields only.
                messagingText = ""
                conversationTitle = ""
                inboxLines = null
            }
            val inboxText = inboxLines?.joinToString(" ") { it.toString() } ?: ""

            val title = rawTitle.ifEmpty { conversationTitle.ifEmpty { titleBig } }
            val fullText = NotificationTextExtractor.combine(
                listOf(text, bigText, subText, titleBig, conversationTitle, messagingText, inboxText)
            )

            var appName = ""
            try {
                val pm = packageManager
                val ai = pm.getApplicationInfo(packageName, 0)
                appName = pm.getApplicationLabel(ai).toString()
            } catch (e: Exception) {
                appName = packageName
            }

            scope.launch {
                try {
                    val evaluationResult = evaluateNotificationUseCase.evaluate(packageName, appName, title, fullText)

                    val matchedRule = when (evaluationResult) {
                        is com.example.notivib.domain.usecase.EvaluationResult.TriggerAlarm -> evaluationResult.rule
                        is com.example.notivib.domain.usecase.EvaluationResult.Mute -> evaluationResult.rule
                        is com.example.notivib.domain.usecase.EvaluationResult.Ignore -> null
                    }

                    val trackedApps = com.example.notivib.framework.utils.EngineState.getTrackedApps(this@InterceptorService)

                    if (matchedRule != null || trackedApps.contains("ALL_APPS") || trackedApps.contains(packageName)) {
                        notificationLogRepository.addLog(
                            appName = appName.ifEmpty { "Unknown" },
                            packageName = packageName,
                            title = title.ifEmpty { "No Title" },
                            text = fullText.ifEmpty { "No Content" },
                            matchedRule = matchedRule?.let { rule ->
                                val kwDisplay = com.example.notivib.domain.model.parseKeywords(rule.keyword).joinToString(", ")
                                "Rule: ${rule.targetPackage.ifEmpty{"Any App"}} / ${kwDisplay.ifEmpty{"Any Keyword"}}"
                            }
                        )
                    }

                    // Targeted diagnostic: only for apps the user is actually tracking, and only
                    // when nothing fired, so this can't flood the 50-entry system log with noise
                    // from every unrelated notification.
                    if (evaluationResult is com.example.notivib.domain.usecase.EvaluationResult.Ignore &&
                        (trackedApps.contains("ALL_APPS") || trackedApps.contains(packageName))
                    ) {
                        notificationLogRepository.addSystemLog(
                            "[Engine Diagnostic] No match for $packageName - " +
                                "title=${title.isNotEmpty()} text=${text.length} bigText=${bigText.length} " +
                                "messaging=${messagingText.length} inbox=${inboxText.length} " +
                                "preview=\"${NotificationTextExtractor.preview(fullText)}\""
                        )
                    }

                    when (evaluationResult) {
                        is com.example.notivib.domain.usecase.EvaluationResult.TriggerAlarm -> {
                            val protectRule = evaluationResult.protectRule
                            if (protectRule != null) {
                                val key = "$packageName|${conversationTitle.ifEmpty { title }}"
                                val existing = protectedNoticeRepository.getAll().find { it.key == key }
                                val action = if (existing != null) "Updated" else "Posted"
                                val notice = ProtectedNotice(
                                    key = key,
                                    notifId = key.hashCode(),
                                    packageName = packageName,
                                    appName = appName.ifEmpty { packageName },
                                    title = title.ifEmpty { "No Title" },
                                    text = fullText.ifEmpty { "No Content" },
                                    timeMillis = System.currentTimeMillis(),
                                    ruleName = protectRule.ruleName
                                )
                                val updated = protectedNoticeRepository.upsert(notice)
                                ProtectedNoticeManager.refresh(this@InterceptorService, updated)
                                val displayApp = appName.ifEmpty { packageName }
                                val displayTitle = title.ifEmpty { "No Title" }
                                ReminderDiagnostics.log(
                                    this@InterceptorService,
                                    "[Protect] $action \"$displayApp: $displayTitle\" (${protectRule.ruleName})"
                                )
                            }

                            val ringMatch = evaluationResult.ringMatch
                            if (ringMatch != null && !ActiveAlarmService.isAlarmRunning) {
                                val matchedKwDisplay = if (ringMatch.matchedKeywords.isNotEmpty()) {
                                    ringMatch.matchedKeywords.joinToString(", ")
                                } else {
                                    val parsed = com.example.notivib.domain.model.parseKeywords(ringMatch.rule.keyword)
                                    if (parsed.isNotEmpty()) parsed.joinToString(", ") else "Any"
                                }
                                triggerAlarm(
                                    appName = appName.ifEmpty { packageName },
                                    keyword = matchedKwDisplay,
                                    vibrationOnly = ringMatch.rule.vibrationOnly,
                                    ruleName = ringMatch.rule.ruleName
                                )
                            }
                        }
                        is com.example.notivib.domain.usecase.EvaluationResult.Mute -> {
                            try {
                                cancelNotification(it.key)
                                notificationLogRepository.addSystemLog("Silently dismissed notification from $packageName (Focus Mode)")
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                        is com.example.notivib.domain.usecase.EvaluationResult.Ignore -> {}
                    }
                } catch (e: Exception) {
                    notificationLogRepository.addSystemLog("[Engine Error] Unhandled: ${e.message}")
                    EngineForegroundService.showInterruptedBanner(
                        this@InterceptorService,
                        "Notification monitoring hit an unexpected error. Tap restart."
                    )
                }
            }
        }
    }

    private fun triggerAlarm(appName: String, keyword: String, vibrationOnly: Boolean, ruleName: String) {
        val intent = Intent(this, ActiveAlarmService::class.java).apply {
            action = ActiveAlarmService.ACTION_START
            putExtra("APP_NAME", appName)
            putExtra("KEYWORD", keyword)
            putExtra("VIBRATION_ONLY", vibrationOnly)
            putExtra("RULE_NAME", ruleName)
        }
        try {
            startForegroundService(intent)
        } catch (e: Exception) {
            notificationLogRepository.addSystemLog("[Engine Error] Failed to start alarm: ${e.message}")
            EngineForegroundService.showInterruptedBanner(
                this,
                "Couldn't start the alarm for a matched rule. Tap restart."
            )
        }
    }
}
