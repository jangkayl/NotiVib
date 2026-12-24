package com.example.notivib.domain.repository

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.notivib.framework.utils.MessageSnapshot
import com.example.notivib.framework.utils.ReminderDiagnostics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.protectedNoticesDataStore by preferencesDataStore(
    name = "protected_notices_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class ProtectedNotice(
    val key: String,          // one per message, see protectedNoticeKey; older entries use "<packageName>|<title>"
    val notifId: Int = key.hashCode(),         // key.hashCode(); only used to clear legacy per-notice notifications
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timeMillis: Long,
    val ruleName: String
)

@Singleton
class ProtectedNoticeRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val NOTICES_KEY = stringPreferencesKey("protected_notices_json")
    private val DROPPED_KEY = intPreferencesKey("protected_notices_dropped")

    val notices: Flow<List<ProtectedNotice>> = context.protectedNoticesDataStore.data.map { prefs ->
        parseNotices(prefs[NOTICES_KEY] ?: "[]")
    }

    /** Live form of [droppedCount], for showing the notice on the Protected screen. */
    val dropped: Flow<Int> = context.protectedNoticesDataStore.data.map { it[DROPPED_KEY] ?: 0 }

    suspend fun getAll(): List<ProtectedNotice> {
        val prefs = context.protectedNoticesDataStore.data.first()
        return parseNotices(prefs[NOTICES_KEY] ?: "[]")
    }

    /** How many unacknowledged notices were dropped at the cap since the list was last cleared. */
    suspend fun droppedCount(): Int {
        val prefs = context.protectedNoticesDataStore.data.first()
        return prefs[DROPPED_KEY] ?: 0
    }

    /** Adds [added] oldest first, in one write, so the newest ends on top. */
    suspend fun upsertAll(added: List<ProtectedNotice>): List<ProtectedNotice> {
        var result: List<ProtectedNotice> = emptyList()
        context.protectedNoticesDataStore.edit { prefs ->
            var list = parseNotices(prefs[NOTICES_KEY] ?: "[]")
            var dropped = 0
            for (notice in added) {
                val (updated, evicted) = upsertNoticeInList(list, notice)
                if (evicted) dropped++
                list = updated
            }
            if (dropped > 0) {
                prefs[DROPPED_KEY] = (prefs[DROPPED_KEY] ?: 0) + dropped
                ReminderDiagnostics.log(context, "[Protect] Dropped $dropped oldest (limit $MAX_PROTECTED_NOTICES)")
            }
            prefs[NOTICES_KEY] = serializeNotices(list)
            result = list
        }
        return result
    }

    suspend fun remove(key: String): List<ProtectedNotice> {
        var result: List<ProtectedNotice> = emptyList()
        context.protectedNoticesDataStore.edit { prefs ->
            val current = parseNotices(prefs[NOTICES_KEY] ?: "[]")
            val updated = removeNoticeFromList(current, key)
            prefs[NOTICES_KEY] = serializeNotices(updated)
            if (updated.isEmpty()) prefs.remove(DROPPED_KEY)
            result = updated
        }
        return result
    }

    suspend fun clear() {
        context.protectedNoticesDataStore.edit { prefs ->
            prefs[NOTICES_KEY] = "[]"
            prefs.remove(DROPPED_KEY)
        }
    }
}

const val MAX_PROTECTED_NOTICES = 200

/** Unique per message: the system key keeps work-profile and cloned copies apart, time and content keep messages apart. */
internal fun protectedNoticeKey(systemKey: String, time: Long, sender: String, body: String): String =
    "$systemKey|$time|${"$sender\u0000$body".hashCode().toUInt().toString(16)}"

internal fun buildNotices(
    systemKey: String,
    packageName: String,
    appName: String,
    title: String,
    ruleName: String,
    units: List<MessageSnapshot>,
    nowMillis: Long,
    postTime: Long = nowMillis
): List<ProtectedNotice> {
    val used = HashSet<String>()
    return units.map { unit ->
        // Apps that stamp every message 0 would otherwise make identical messages share a key.
        var key = protectedNoticeKey(systemKey, if (unit.time > 0) unit.time else postTime, unit.sender, unit.body)
        while (!used.add(key)) key += "#"
        val body = if (unit.sender.isNotEmpty() && unit.sender != title) "${unit.sender}: ${unit.body}" else unit.body
        ProtectedNotice(
            key = key,
            packageName = packageName,
            appName = appName.ifEmpty { packageName },
            title = title.ifEmpty { "No Title" },
            text = body.ifEmpty { "No Content" },
            timeMillis = if (unit.time > 0) unit.time else nowMillis,
            ruleName = ruleName
        )
    }.sortedBy { it.timeMillis }
}

internal fun upsertNoticeInList(current: List<ProtectedNotice>, notice: ProtectedNotice): Pair<List<ProtectedNotice>, Boolean> {
    val list = current.filter { it.key != notice.key }.toMutableList()
    list.add(0, notice)
    val evicted = list.size > MAX_PROTECTED_NOTICES
    while (list.size > MAX_PROTECTED_NOTICES) {
        list.removeAt(list.lastIndex)
    }
    return Pair(list, evicted)
}

internal fun removeNoticeFromList(current: List<ProtectedNotice>, key: String): List<ProtectedNotice> {
    return current.filter { it.key != key }
}

internal fun parseNotices(json: String): List<ProtectedNotice> {
    val list = mutableListOf<ProtectedNotice>()
    try {
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val key = obj.getString("key")
            list.add(
                ProtectedNotice(
                    key = key,
                    notifId = obj.optInt("notifId", key.hashCode()),
                    packageName = obj.optString("packageName", ""),
                    appName = obj.optString("appName", ""),
                    title = obj.optString("title", ""),
                    text = obj.optString("text", ""),
                    timeMillis = obj.optLong("timeMillis", 0L),
                    ruleName = obj.optString("ruleName", "")
                )
            )
        }
    } catch (e: Exception) {
        // Malformed storage: return what parsed so far, and say so instead of failing silently.
        android.util.Log.w("ProtectedNotice", "Failed to parse stored notices: ${e.message}")
    }
    return list
}

internal fun serializeNotices(notices: List<ProtectedNotice>): String {
    val array = JSONArray()
    notices.forEach { notice ->
        val obj = JSONObject()
        obj.put("key", notice.key)
        obj.put("notifId", notice.notifId)
        obj.put("packageName", notice.packageName)
        obj.put("appName", notice.appName)
        obj.put("title", notice.title)
        obj.put("text", notice.text)
        obj.put("timeMillis", notice.timeMillis)
        obj.put("ruleName", notice.ruleName)
        array.put(obj)
    }
    return array.toString()
}
