package com.example.notivib.data.local

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val RULES_KEY = stringPreferencesKey("rules")
private val IS_ISO_MIGRATED_KEY = booleanPreferencesKey("is_iso_days_migrated_v1")
private val CORRUPT_RULES_BACKUP_KEY = stringPreferencesKey("rules_unreadable_backup")

// A replaced (corrupt) file must still carry the ISO-migrated flag. Without it migrateIfNeeded
// would treat rules created afterwards as legacy Calendar-convention days and shift them.
private val Context.dataStore by preferencesDataStore(
    name = "rules_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { preferencesOf(IS_ISO_MIGRATED_KEY to true) }
)

/** Parses stored rules JSON; unreadable text goes to [backUp] and reads as no rules. */
internal fun parseRulesOrBackup(raw: String?, backUp: (String) -> Unit): List<AlarmRule> {
    if (raw == null) return emptyList()
    return try {
        RuleSerialization.parseRules(raw)
    } catch (e: Exception) {
        backUp(raw)
        emptyList()
    }
}

class RulesDataStore(private val context: Context) {

    val rulesFlow: Flow<List<AlarmRule>> = context.dataStore.data.map { preferences ->
        val jsonString = preferences[RULES_KEY] ?: "[]"
        parseRules(jsonString)
    }

    /**
     * One-time migration: converts stored activeDays and customTimeWindows keys
     * from legacy Calendar convention (1=Sunday, 2=Monday, ..., 7=Saturday)
     * to ISO-8601 convention (1=Monday, 2=Tuesday, ..., 7=Sunday).
     * Call this once on app startup. Safe to call multiple times — it's a no-op
     * after the first successful migration.
     */
    suspend fun migrateIfNeeded() {
        context.dataStore.edit { preferences ->
            val isMigrated = preferences[IS_ISO_MIGRATED_KEY] ?: false
            if (isMigrated) return@edit
            val currentRules = readRulesForWrite(preferences)
            if (currentRules.isNotEmpty()) {
                val migratedRules = currentRules.map { rule ->
                    val newActiveDays = rule.activeDays.map { if (it == 1) 7 else it - 1 }.toSet()
                    val newCustomWindows = rule.customTimeWindows.mapKeys { (day, _) ->
                        if (day == 1) 7 else day - 1
                    }
                    rule.copy(activeDays = newActiveDays, customTimeWindows = newCustomWindows)
                }
                preferences[RULES_KEY] = serializeRules(migratedRules)
            }
            preferences[IS_ISO_MIGRATED_KEY] = true
        }
    }

    suspend fun saveRule(rule: AlarmRule) {
        context.dataStore.edit { preferences ->
            val currentRules = readRulesForWrite(preferences).toMutableList()
            val existingIndex = currentRules.indexOfFirst { it.id == rule.id }
            if (existingIndex >= 0) {
                currentRules[existingIndex] = rule
            } else {
                currentRules.add(rule)
            }
            preferences[RULES_KEY] = serializeRules(currentRules)
        }
    }

    suspend fun deleteRule(ruleId: String) {
        context.dataStore.edit { preferences ->
            val currentRules = readRulesForWrite(preferences).toMutableList()
            currentRules.removeAll { it.id == ruleId }
            preferences[RULES_KEY] = serializeRules(currentRules)
        }
    }

    /** Merges [rules] by id (last occurrence wins) in a single edit so an import is all-or-nothing. */
    suspend fun saveRules(rules: List<AlarmRule>) {
        context.dataStore.edit { preferences ->
            val merged = LinkedHashMap<String, AlarmRule>()
            readRulesForWrite(preferences).forEach { merged[it.id] = it }
            rules.forEach { merged[it.id] = it }
            preferences[RULES_KEY] = serializeRules(merged.values.toList())
        }
    }

    // Unreadable stored JSON must not be silently replaced by the next write: keep the raw text
    // under a separate key first so it can be recovered.
    private fun readRulesForWrite(preferences: MutablePreferences): List<AlarmRule> {
        return parseRulesOrBackup(preferences[RULES_KEY]) { preferences[CORRUPT_RULES_BACKUP_KEY] = it }
    }

    // Delegates to RuleSerialization (the single source of truth for the on-disk/export JSON
    // format). parseRules there throws on malformed JSON; here we fall back to an empty list
    // to preserve this class's prior best-effort behavior for on-device reads.
    private fun parseRules(jsonString: String): List<AlarmRule> {
        return try {
            RuleSerialization.parseRules(jsonString)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private fun serializeRules(rules: List<AlarmRule>): String = RuleSerialization.serializeRules(rules)
}
