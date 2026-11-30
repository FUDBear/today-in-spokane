package com.tms.spokanenewsalerts.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Settings kept on this phone (the iOS app's UserDefaults). One SharedPreferences file; values are
 * small and read at launch, so they are read synchronously, as on iOS. Nothing here is synced or
 * backed up (the manifest turns backup off).
 */
class LocalStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("spokane", Context.MODE_PRIVATE)

    fun string(key: String): String? = prefs.getString(key, null)
    fun set(key: String, value: String?) = prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()

    fun bool(key: String): Boolean? = if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    fun set(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()

    fun long(key: String): Long? = if (prefs.contains(key)) prefs.getLong(key, 0) else null
    fun set(key: String, value: Long) = prefs.edit().putLong(key, value).apply()

    fun strings(key: String): Set<String> = prefs.getStringSet(key, null)?.toSet() ?: emptySet()
    fun set(key: String, value: Set<String>) = prefs.edit().putStringSet(key, value).apply()

    fun json(key: String): JSONObject? = string(key)?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun set(key: String, value: JSONObject) = set(key, value.toString())

    fun remove(key: String) = prefs.edit().remove(key).apply()

    /** The keys, in one place. Names follow the iOS app's UserDefaults keys. */
    object Key {
        const val DISPLAY_PREFS = "displayPrefs"
        /** Set when schools are picked while signed out: at the next sign-in they are added to the account's picks. */
        const val SIGNED_OUT_SCHOOLS = "displayPrefs.signedOutSchools"
        const val PUSH_CATEGORIES = "pushCategoryPreferences"
        const val PUSH_SUMMARIES = "pushSummaries"
        const val PUSH_GAME_DAY_TEAMS = "pushGameDayTeams"
        const val PUSH_LUNCH = "pushLunch"
        const val PUSH_FORECAST = "pushForecast"
        const val PUSH_NEAR_ME = "pushNearMe"
        /** The near-me square topic this phone follows, so a move or a new range unfollows the old one. */
        const val PUSH_FOLLOWED_CELLS = "pushFollowedCells"
        /** The last FCM token: a new one starts with no topics, so everything is followed again. */
        const val PUSH_LAST_TOKEN = "pushLastToken"
        /** Android 13+: the system's notification prompt has been shown once. */
        const val NOTIFICATIONS_ASKED = "notificationsAsked"
        const val NOTIFICATION_PROMPT_SNOOZED_UNTIL = "notificationPromptSnoozedUntil"
        const val TIMELINE_LAST_UPDATED = "timelineLastUpdated"
        /** The location prompt has been shown once. */
        const val LOCATION_ASKED = "locationAsked"
    }
}

/** A model's `fields` map as JSON, for [LocalStore]. Nested maps and lists are kept. */
fun Map<String, Any?>.toJson(): JSONObject = JSONObject().also { json ->
    forEach { (key, value) -> json.put(key, jsonValue(value)) }
}

private fun jsonValue(value: Any?): Any = when (value) {
    null -> JSONObject.NULL
    is Map<*, *> -> JSONObject().also { json -> value.forEach { (key, item) -> json.put(key.toString(), jsonValue(item)) } }
    is Iterable<*> -> org.json.JSONArray().also { array -> value.forEach { array.put(jsonValue(it)) } }
    else -> value
}

/** JSON back into the plain maps the models' `fromFields` read. */
fun JSONObject.toMap(): Map<String, Any?> = keys().asSequence().associateWith { plainValue(get(it)) }

private fun plainValue(value: Any?): Any? = when (value) {
    JSONObject.NULL, null -> null
    is JSONObject -> value.toMap()
    is org.json.JSONArray -> (0 until value.length()).map { plainValue(value.get(it)) }
    else -> value
}
