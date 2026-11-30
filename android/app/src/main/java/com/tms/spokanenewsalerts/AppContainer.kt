package com.tms.spokanenewsalerts

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.data.AccountRepository
import com.tms.spokanenewsalerts.data.AlertsRepository
import com.tms.spokanenewsalerts.data.AskModel
import com.tms.spokanenewsalerts.data.Connectivity
import com.tms.spokanenewsalerts.data.EventsRepository
import com.tms.spokanenewsalerts.data.LocalStore
import com.tms.spokanenewsalerts.data.PrefsRepository
import com.tms.spokanenewsalerts.data.RoadsRepository
import com.tms.spokanenewsalerts.data.SavedRepository
import com.tms.spokanenewsalerts.data.SchoolsRepository
import com.tms.spokanenewsalerts.data.toJson
import com.tms.spokanenewsalerts.data.toMap
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.AlertPreferences
import com.tms.spokanenewsalerts.model.GameDayTeam
import com.tms.spokanenewsalerts.model.BrowseState
import com.tms.spokanenewsalerts.model.NearMeSettings
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.PushTopics
import com.tms.spokanenewsalerts.push.LocationReader
import com.tms.spokanenewsalerts.push.PushManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import org.json.JSONObject

/**
 * The one search and the filters, shared by every tab. Compose state around the tested
 * [BrowseState] rules, so screens redraw as the reader types or picks a filter.
 */
class Browse {
    var state by mutableStateOf(BrowseState())
        private set

    var query: String
        get() = state.query
        set(value) { state = state.copy(query = value) }
    var isSearching: Boolean
        get() = state.isSearching
        set(value) { state = state.copy(isSearching = value) }
    var category: String
        get() = state.category
        set(value) { state = state.copy(category = value) }
    var roadSource: String
        get() = state.roadSource
        set(value) { state = state.copy(roadSource = value) }
    var eventKind: String
        get() = state.eventKind
        set(value) { state = state.copy(eventKind = value) }
    var eventDay: java.time.LocalDate?
        get() = state.eventDay
        set(value) { state = state.copy(eventDay = value) }

    val needle: String get() = state.needle
    val isFilteringAlerts: Boolean get() = state.isFilteringAlerts
    val categorySuffix: String get() = state.categorySuffix
    fun matches(alert: NewsAlert): Boolean = state.matches(alert)
    fun endSearch() { state = state.endSearch() }
}

/**
 * The reader's push choices, kept on this phone: breaking alerts per category, the daily summary,
 * the morning weather, game day per team, school lunch and "Only alerts near me" (the rules are in [AlertPreferences]).
 */
class PushPreferences(private val store: LocalStore) {
    var value by mutableStateOf(load())
        private set

    private fun load(): AlertPreferences {
        val overrides = store.json(LocalStore.Key.PUSH_CATEGORIES)?.toMap().orEmpty().mapNotNull { (key, on) -> (on as? Boolean)?.let { key to it } }.toMap()
        val nearMe = store.json(LocalStore.Key.PUSH_NEAR_ME)?.let { NearMeSettings.fromFields(it.toMap()).withSupportedRange } ?: NearMeSettings()
        val gameDay = store.json(LocalStore.Key.PUSH_GAME_DAY_TEAMS)?.toMap().orEmpty().mapNotNull { (key, on) -> (on as? Boolean)?.let { key to it } }.toMap()
        return AlertPreferences(
            overrides, store.bool(LocalStore.Key.PUSH_SUMMARIES) ?: true, gameDay,
            store.bool(LocalStore.Key.PUSH_LUNCH) ?: false, store.bool(LocalStore.Key.PUSH_FORECAST) ?: true, nearMe,
        )
    }

    fun set(category: AlertCategory, on: Boolean) {
        value = value.setting(category, on)
        store.set(LocalStore.Key.PUSH_CATEGORIES, JSONObject(value.overrides))
    }

    fun setSummaries(on: Boolean) {
        value = value.copy(summariesOn = on)
        store.set(LocalStore.Key.PUSH_SUMMARIES, on)
    }

    fun set(team: GameDayTeam, on: Boolean) {
        value = value.setting(team, on)
        store.set(LocalStore.Key.PUSH_GAME_DAY_TEAMS, JSONObject(value.gameDay))
    }

    fun setLunch(on: Boolean) {
        value = value.copy(lunchOn = on)
        store.set(LocalStore.Key.PUSH_LUNCH, on)
    }

    fun setForecast(on: Boolean) {
        value = value.copy(forecastOn = on)
        store.set(LocalStore.Key.PUSH_FORECAST, on)
    }

    fun updateNearMe(change: (NearMeSettings) -> NearMeSettings) {
        value = value.copy(nearMe = change(value.nearMe))
        store.set(LocalStore.Key.PUSH_NEAR_ME, value.nearMe.fields.toJson())
    }
}

/** Hand-written dependencies, created once by [SpokaneApplication] (docs/PLAN.md, Architecture). */
class AppContainer(context: Context) {
    val scope: CoroutineScope = MainScope()
    val store = LocalStore(context)
    val router = AppRouter()
    val browse = Browse()
    val accounts = AccountRepository(context, scope)
    val alerts = AlertsRepository(context, scope, store, Connectivity(context))
    val roads = RoadsRepository(context, scope)
    val events = EventsRepository(context, scope)
    val ask = AskModel(context, scope)
    val schools = SchoolsRepository(context, scope)
    val saved = SavedRepository(context, scope)
    val prefs = PrefsRepository(context, scope, store)
    val pushPreferences = PushPreferences(store)
    val push = PushManager(context, store, scope, PushTopics.fixed) { pushTopics }

    /**
     * The push topics the reader's choices add up to: the notification switches, the lunch level
     * (a display setting, which can also arrive from the website) and, in debug builds, the
     * dashboard's test topic.
     */
    val pushTopics: Set<String>
        get() = pushPreferences.value.topics(debugBuild = BuildConfig.DEBUG, lunchLevel = prefs.prefs.value.lunchLevel)

    /** The lunch level the topics were last brought in line with. */
    private var syncedLunchLevel = prefs.prefs.value.lunchLevel

    /** The lunch level changed, here or on the website: its timeline entry and notification topic follow. */
    fun lunchLevelChanged() {
        val level = prefs.prefs.value.lunchLevel
        alerts.setLunchLevel(level)
        if (level != syncedLunchLevel) {
            syncedLunchLevel = level
            push.syncTopics()
        }
    }
    val locations = LocationReader(context, store)

    init {
        ReaderAnalytics.configure(context)
        push.start()
    }

    /**
     * With "near me" measured from the phone's location: reads it (asking permission the first
     * time) and follows the new square if the reader has moved into another one. Runs when the app
     * comes to the foreground and when the setting is turned on.
     */
    suspend fun refreshNearMeLocation() {
        val nearMe = pushPreferences.value.nearMe
        if (!nearMe.isOn || nearMe.source != NearMeSettings.Source.CURRENT) return
        val location = locations.read() ?: return
        val before = pushTopics
        pushPreferences.updateNearMe { it.copy(lastLocation = NearMeSettings.Point(location.latitude, location.longitude)) }
        if (pushTopics != before) push.syncTopics()
    }
}
