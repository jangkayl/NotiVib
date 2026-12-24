package com.example.notivib.presentation.rules_list

import com.example.notivib.domain.model.AlarmRule
import com.example.notivib.domain.model.RuleSerialization
import org.json.JSONObject

/**
 * What the editor was opened for, in a form that survives rotation and process death.
 * [isNew] with a non-null [rule] is a pasted rule: unsaved, no Delete, Back warns.
 */
data class EditorTarget(val rule: AlarmRule?, val isNew: Boolean) {

    fun toJson(): String = JSONObject().apply {
        put("isNew", isNew)
        rule?.let { put("rule", RuleSerialization.serializeRule(it)) }
    }.toString()

    companion object {
        fun fromJson(json: String): EditorTarget? = try {
            val obj = JSONObject(json)
            EditorTarget(
                rule = obj.optJSONObject("rule")?.let { RuleSerialization.parseRule(it) },
                isNew = obj.getBoolean("isNew")
            )
        } catch (e: Exception) {
            null
        }
    }
}
