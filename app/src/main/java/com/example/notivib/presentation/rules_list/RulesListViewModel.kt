package com.example.notivib.presentation.rules_list

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.TimeWindow
import com.example.notivib.domain.repository.NotificationLog
import com.example.notivib.domain.repository.NotificationLogRepository
import com.example.notivib.domain.usecase.DeleteRuleUseCase
import com.example.notivib.domain.usecase.ExportRulesUseCase
import com.example.notivib.domain.usecase.GetRulesUseCase
import com.example.notivib.domain.usecase.ImportPreview
import com.example.notivib.domain.usecase.ImportRulesUseCase
import com.example.notivib.domain.usecase.SaveRuleUseCase
import com.example.notivib.domain.manager.ScheduleReminderManager
import com.example.notivib.framework.receiver.ScheduleReceiver
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.example.notivib.domain.manager.ProtectedNoticeManager
import com.example.notivib.domain.repository.ProtectedNotice
import com.example.notivib.domain.repository.ProtectedNoticeRepository
import javax.inject.Inject

@HiltViewModel
class RulesListViewModel @Inject constructor(
    private val getRulesUseCase: GetRulesUseCase,
    private val saveRuleUseCase: SaveRuleUseCase,
    private val deleteRuleUseCase: DeleteRuleUseCase,
    private val exportRulesUseCase: ExportRulesUseCase,
    private val importRulesUseCase: ImportRulesUseCase,
    private val notificationLogRepository: NotificationLogRepository,
    private val protectedNoticeRepository: ProtectedNoticeRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    
    init {
        triggerEvaluation()
    }

    private fun triggerEvaluation() {
        val intent = Intent(context, ScheduleReceiver::class.java)
        context.sendBroadcast(intent)
    }

    val rules: StateFlow<List<AlarmRule>> = getRulesUseCase().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val logs: StateFlow<List<NotificationLog>> = notificationLogRepository.logs
    val systemLogs: StateFlow<List<String>> = notificationLogRepository.systemLogs
    val connectionLogs: StateFlow<List<String>> = notificationLogRepository.connectionLogs

    val protectedNotices: StateFlow<List<ProtectedNotice>> = protectedNoticeRepository.notices.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val protectedDropped: StateFlow<Int> = protectedNoticeRepository.dropped.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    fun dismissProtectedNotice(key: String) {
        viewModelScope.launch {
            ProtectedNoticeManager.acknowledgeSingle(context, key)
        }
    }

    fun acknowledgeAllProtectedNotices() {
        viewModelScope.launch {
            ProtectedNoticeManager.acknowledgeAll(context)
        }
    }

    fun saveRule(
        id: String?, 
        ruleName: String = "",
        targetPackage: String, 
        keyword: String, 
        startTimeMinute: Int, 
        endTimeMinute: Int, 
        vibrationOnly: Boolean,
        isActive: Boolean = true,
        activeDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
        hasCustomTimeWindows: Boolean = false,
        customTimeWindows: Map<Int, TimeWindow> = emptyMap(),
        muteOutsideSchedule: Boolean = false,
        remindSchedule: Boolean = false,
        ignoredKeywords: String = "",
        ringAlarm: Boolean = true,
        protectNotification: Boolean = false,
        matchWholeWord: Boolean = false,
        autoStop: Boolean = false
    ) {
        val ruleId = id ?: java.util.UUID.randomUUID().toString()
        val triggerList = com.example.notivib.domain.model.parseKeywords(keyword)
            .distinctBy { it.lowercase() }
        val triggerLower = triggerList.map { it.lowercase() }.toSet()

        val deduplicatedKeyword = com.example.notivib.domain.model.joinKeywords(triggerList)

        val deduplicatedIgnored = com.example.notivib.domain.model.joinKeywords(
            com.example.notivib.domain.model.parseKeywords(ignoredKeywords)
                .distinctBy { it.lowercase() }
                .filter { !triggerLower.contains(it.lowercase()) }
        )

        viewModelScope.launch {
            saveRuleUseCase(
                AlarmRule(
                    id = ruleId,
                    ruleName = ruleName,
                    targetPackage = targetPackage,
                    keyword = deduplicatedKeyword,
                    startTimeMinute = startTimeMinute,
                    endTimeMinute = endTimeMinute,
                    vibrationOnly = vibrationOnly,
                    isActive = isActive,
                    activeDays = activeDays,
                    hasCustomTimeWindows = hasCustomTimeWindows,
                    customTimeWindows = customTimeWindows,
                    muteOutsideSchedule = muteOutsideSchedule,
                    remindSchedule = remindSchedule,
                    ignoredKeywords = deduplicatedIgnored,
                    ringAlarm = ringAlarm,
                    protectNotification = protectNotification,
                    matchWholeWord = matchWholeWord,
                    autoStop = autoStop
                )
            )
            triggerEvaluation()
            // Wait for save to complete, but rule ID is deterministic or provided
            val updatedRules = getRulesUseCase().firstOrNull() ?: emptyList()
            val savedRule = updatedRules.find { it.id == ruleId }
            if (savedRule != null) {
                ScheduleReminderManager.scheduleForRule(context, savedRule)
            }
        }
    }

    fun saveRule(rule: AlarmRule) {
        viewModelScope.launch {
            saveRuleUseCase(rule)
            triggerEvaluation()
            ScheduleReminderManager.scheduleForRule(context, rule)
        }
    }

    fun toggleRuleActive(rule: AlarmRule, isActive: Boolean) {
        viewModelScope.launch {
            saveRuleUseCase(rule.copy(isActive = isActive))
            triggerEvaluation()
            ScheduleReminderManager.scheduleForRule(context, rule.copy(isActive = isActive))
        }
    }

    fun deleteRule(ruleId: String) {
        viewModelScope.launch {
            deleteRuleUseCase(ruleId)
            triggerEvaluation()
            ScheduleReminderManager.cancelAlarm(context, ruleId)
        }
    }

    /** Serializes all current rules to a JSON string for the user to save via SAF. */
    fun exportRules(onResult: (String) -> Unit) {
        viewModelScope.launch {
            onResult(exportRulesUseCase())
        }
    }

    /**
     * Imports rules from a JSON backup string, merging by rule id (existing ids are replaced,
     * new ids are added; existing rules absent from the file are left alone). On success,
     * reschedules reminders for every current rule and returns the number of rules imported.
     * On failure (malformed JSON or an invalid rule), nothing is changed.
     */
    fun importRules(json: String, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            onResult(afterImport(importRulesUseCase(json)))
        }
    }

    /** Parses and validates a backup without saving anything, for a confirmation step. */
    fun previewImport(json: String, onResult: (Result<ImportPreview>) -> Unit) {
        viewModelScope.launch { onResult(importRulesUseCase.preview(json)) }
    }

    /** Saves a rule set returned by [previewImport]. */
    fun commitImport(preview: ImportPreview, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            onResult(afterImport(importRulesUseCase.commit(preview)))
        }
    }

    private suspend fun afterImport(result: Result<Int>): Result<Int> {
        if (result.isSuccess) {
            triggerEvaluation()
            val updatedRules = getRulesUseCase().firstOrNull() ?: emptyList()
            updatedRules.forEach { ScheduleReminderManager.scheduleForRule(context, it) }
        }
        return result
    }

    fun clearConnectionLogs() = notificationLogRepository.clearConnectionLogs()
    fun deleteConnectionLog(log: String) = notificationLogRepository.deleteConnectionLog(log)
    fun clearSystemLogs() = notificationLogRepository.clearSystemLogs()
    fun deleteSystemLog(log: String) = notificationLogRepository.deleteSystemLog(log)
    fun clearInterceptLogs() = notificationLogRepository.clearInterceptLogs()
    fun deleteInterceptLog(log: NotificationLog) = notificationLogRepository.deleteInterceptLog(log)
}
