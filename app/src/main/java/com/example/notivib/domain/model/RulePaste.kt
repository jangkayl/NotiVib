package com.example.notivib.domain.model

import org.json.JSONObject
import java.util.UUID

/**
 * Parses a rule copied with "Copy Rule" back into a new, unsaved rule with a fresh id.
 * Older copies carried no id, so a missing id is tolerated. The result is checked with
 * [validationError]; any failure carries a reason suitable for showing to the user.
 */
fun parsePastedRule(text: String, newId: () -> String = { UUID.randomUUID().toString() }): Result<AlarmRule> {
    return try {
        val obj = JSONObject(text)
        if (!obj.has("id")) obj.put("id", newId())
        val rule = RuleSerialization.parseRule(obj).copy(id = newId())
        val error = rule.validationError()
        if (error != null) Result.failure(IllegalArgumentException(error)) else Result.success(rule)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
