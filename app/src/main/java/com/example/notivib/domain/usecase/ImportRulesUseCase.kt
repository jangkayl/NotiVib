package com.example.notivib.domain.usecase

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import com.example.notivib.domain.model.validationError
import com.example.notivib.domain.repository.RuleRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Result of parsing and validating a backup file, before anything is written.
 * [rules] is already de-duplicated by id (last occurrence wins). [mutingRules] are the rules in
 * [rules] with "mute outside schedule" on, so a preview can warn that they dismiss notifications.
 */
data class ImportPreview(
    val rules: List<AlarmRule>,
    val newCount: Int,
    val replacedCount: Int,
    val mutingRules: List<AlarmRule>
)

/**
 * Imports a rules backup in two steps so the UI can show a confirmation in between:
 * [preview] parses and validates without writing, [commit] saves the previewed rules in a
 * single repository write. [invoke] does both for callers that need no confirmation.
 *
 * Merge semantics: rules are merged by [AlarmRule.id] — an imported rule whose id matches an
 * existing rule REPLACES it, a new id is ADDED, and existing rules absent from the file are left
 * untouched. If the same id appears more than once in the file, the last occurrence wins.
 *
 * All-or-nothing: malformed JSON or any rule failing [validationError] rejects the whole file
 * with a reason, and nothing is changed.
 */
class ImportRulesUseCase @Inject constructor(
    private val repository: RuleRepository
) {
    suspend fun preview(json: String): Result<ImportPreview> {
        return try {
            val parsed = RuleSerialization.parseRules(json)
            parsed.forEachIndexed { index, rule ->
                rule.validationError()?.let { reason ->
                    val label = rule.ruleName.ifBlank { "#${index + 1}" }
                    throw IllegalArgumentException("Rule $label is invalid: $reason")
                }
            }
            val rules = LinkedHashMap<String, AlarmRule>().apply { parsed.forEach { put(it.id, it) } }.values.toList()
            val existingIds = repository.getRules().first().map { it.id }.toSet()
            val replaced = rules.count { it.id in existingIds }
            Result.success(
                ImportPreview(
                    rules = rules,
                    newCount = rules.size - replaced,
                    replacedCount = replaced,
                    mutingRules = rules.filter { it.muteOutsideSchedule }
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun commit(preview: ImportPreview): Result<Int> {
        return try {
            repository.saveRules(preview.rules)
            Result.success(preview.rules.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend operator fun invoke(json: String): Result<Int> =
        preview(json).fold(onSuccess = { commit(it) }, onFailure = { Result.failure(it) })
}
