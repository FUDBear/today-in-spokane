package com.tms.spokanenewsalerts.data

import android.content.Context
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Source
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.Conditions
import com.tms.spokanenewsalerts.model.FinalScores
import com.tms.spokanenewsalerts.model.Forecast
import com.tms.spokanenewsalerts.model.LunchLevel
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.ScannerReports
import com.tms.spokanenewsalerts.model.SchoolLunch
import com.tms.spokanenewsalerts.model.SpokaneTime
import com.tms.spokanenewsalerts.model.TrafficFlow
import com.tms.spokanenewsalerts.model.WeatherServiceAlerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.Instant

/**
 * What the Now tab shows: today and the days before it, each day's stories merged with that day's
 * scanner reports, National Weather Service alerts, freeway slowdowns, final scores, the picked
 * schools' events, the school lunch and the morning forecast.
 */
data class Timeline(
    /** Start of the Spokane day the timeline covers. */
    val day: Instant,
    /** Days opened beyond yesterday with "Show an earlier day". */
    val extraDays: Int = 0,
    /** Stories per Spokane day ID, newest first. A day is missing until it has loaded. */
    val storiesByDay: Map<String, List<NewsAlert>> = emptyMap(),
    val reportsByDay: Map<String, List<NewsAlert>> = emptyMap(),
    val nwsByDay: Map<String, List<NewsAlert>> = emptyMap(),
    /** Freeway slowdowns from WSDOT's road sensors, by the day each started. */
    val trafficByDay: Map<String, List<NewsAlert>> = emptyMap(),
    val finalsByDay: Map<String, List<NewsAlert>> = emptyMap(),
    /** The picked schools' events per Spokane day ID (`SchoolTimeline`); empty with no schools picked. */
    val schoolEntriesByDay: Map<String, List<NewsAlert>> = emptyMap(),
    /** The school lunch of the reader's level, on its day; empty when lunch is off or there is none. */
    val lunchByDay: Map<String, List<NewsAlert>> = emptyMap(),
    /** The morning forecast, on its day (Settings' "Morning forecast" hides it in the lists, not here). */
    val forecastByDay: Map<String, List<NewsAlert>> = emptyMap(),
    /** Today's loading state. */
    val phase: Phase = Phase.Loading,
    /** When today's timeline was last confirmed against the server. */
    val lastUpdated: Instant? = null,
) {
    enum class Phase { Loading, Loaded, Failed }

    /** Yesterday, then any earlier days that have been opened. */
    val earlierDays: List<Instant> get() = (1..(1 + extraDays)).map { SpokaneTime.addingDays(-it, day) }

    /** null while that day is still loading. A day stays missing until its stories have arrived, as on the site. */
    fun alertsOn(date: Instant): List<NewsAlert>? {
        val id = Backend.dayID(date)
        val stories = storiesByDay[id] ?: return null
        val extras = listOf(reportsByDay, nwsByDay, trafficByDay, forecastByDay, schoolEntriesByDay, lunchByDay, finalsByDay).flatMap { it[id].orEmpty() }
        return (stories + extras).sortedByDescending { it.time }
    }

    /** Today's alerts. */
    val alerts: List<NewsAlert> by lazy { alertsOn(day).orEmpty() }

    /** Every alert loaded so far, across days. */
    val loadedAlerts: List<NewsAlert> by lazy { alerts + earlierDays.flatMap { alertsOn(it).orEmpty() } }
}

/**
 * Alerts for today and the days before it, plus current conditions, live from Firestore.
 * As on the website: today and yesterday by default, and one more day per "Show an earlier day".
 * Every listener is a billed read, so days no longer shown are dropped (iOS `AlertsStore`).
 */
class AlertsRepository(
    context: Context,
    private val scope: CoroutineScope,
    private val store: LocalStore,
    private val connectivity: Connectivity,
) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val state = MutableStateFlow(
        Timeline(
            day = SpokaneTime.startOfDay(Instant.now()),
            lastUpdated = store.long(LocalStore.Key.TIMELINE_LAST_UPDATED)?.let(Instant::ofEpochMilli),
        ),
    )
    val timeline: StateFlow<Timeline> = state

    private val conditionsState = MutableStateFlow<Conditions?>(null)
    /** Hide once more than 3 hours old (`Conditions.isFresh`), as the site does. */
    val conditions: StateFlow<Conditions?> = conditionsState

    val isOffline: StateFlow<Boolean> get() = connectivity.isOffline

    private val dayListeners = mutableMapOf<String, Job>()

    /** `meta/lunch` as last read, and whose lunch the reader wants (null until Settings have been read). */
    private var lunch: SchoolLunch? = null
    private var lunchLevel: LunchLevel? = null

    /** The district's menus page, so a tap on "All menus" is counted as such. */
    val lunchURL: String? get() = lunch?.url
    private var isStarted = false

    fun start() {
        if (isStarted) return
        isStarted = true
        if (!isEnabled) {
            // No google-services.json in this build: nothing can be read.
            state.update { it.copy(phase = Timeline.Phase.Failed, storiesByDay = it.earlierDays.associate { day -> Backend.dayID(day) to emptyList() }) }
            return
        }
        connectivity.start()
        listenForDays()
        scope.launch {
            meta(Backend.conditionsDocument).snapshots().collect { snapshot ->
                val data = snapshot?.data ?: return@collect
                conditionsState.value = Conditions.fromFields(FirebaseSupport.plainFields(data))
            }
        }
        scope.launch {
            // Unreadable: the timeline simply has no reports.
            meta(Backend.reportsDocument).snapshots().collect { snapshot ->
                if (snapshot != null) state.update { it.copy(reportsByDay = decodeReports(snapshot)) }
            }
        }
        scope.launch {
            meta(Backend.nwsDocument).snapshots().collect { snapshot ->
                if (snapshot != null) {
                    val alerts = WeatherServiceAlerts.fromFields(FirebaseSupport.plainFields(snapshot.data)).entriesByDay()
                    state.update { it.copy(nwsByDay = alerts) }
                }
            }
        }
        scope.launch {
            // Rewritten while a slowdown lasts: its text and stretch follow it.
            meta(Backend.trafficDocument).snapshots().collect { snapshot ->
                if (snapshot != null) {
                    val slowdowns = TrafficFlow.fromFields(FirebaseSupport.plainFields(snapshot.data)).entriesByDay
                    state.update { it.copy(trafficByDay = slowdowns) }
                }
            }
        }
        scope.launch {
            // Rewritten once a day, at 6:00 AM.
            meta(Backend.forecastDocument).snapshots().collect { snapshot ->
                if (snapshot != null) {
                    val forecast = Forecast.fromFields(FirebaseSupport.plainFields(snapshot.data))?.entriesByDay().orEmpty()
                    state.update { it.copy(forecastByDay = forecast) }
                }
            }
        }
        scope.launch {
            // Written once, at 6:30 AM on school days.
            meta(Backend.lunchDocument).snapshots().collect { snapshot ->
                if (snapshot != null) {
                    lunch = SchoolLunch.fromFields(FirebaseSupport.plainFields(snapshot.data))
                    showLunch()
                }
            }
        }
        scope.launch {
            // Small, and changed only when a game ends.
            meta(Backend.finalsDocument).snapshots().collect { snapshot ->
                if (snapshot != null) {
                    val finals = FinalScores.fromFields(FirebaseSupport.plainFields(snapshot.data)).entriesByDay
                    state.update { it.copy(finalsByDay = finals) }
                }
            }
        }
    }

    /** Called when the picks, the calendars or the minute change; only a real change redraws the timeline. */
    fun setSchoolEntries(entries: Map<String, List<NewsAlert>>) {
        if (entries != state.value.schoolEntriesByDay) state.update { it.copy(schoolEntriesByDay = entries) }
    }

    /** Whose lunch goes into the timeline: called when Settings load or change (here or on the website). */
    fun setLunchLevel(level: LunchLevel) {
        if (level == lunchLevel) return
        lunchLevel = level
        showLunch()
    }

    private fun showLunch() {
        val entries = lunchLevel?.let { lunch?.entriesByDay(it) }.orEmpty()
        if (entries != state.value.lunchByDay) state.update { it.copy(lunchByDay = entries) }
    }

    fun showEarlierDay() {
        state.update { it.copy(extraDays = it.extraDays + 1) }
        if (isStarted && isEnabled) listenForDays()
    }

    /** Moves the timeline to the new day once midnight has passed in Spokane. */
    fun rolloverIfNeeded(now: Instant = Instant.now()) {
        val today = SpokaneTime.startOfDay(now)
        if (today == state.value.day) return
        state.update { it.copy(day = today, extraDays = 0, storiesByDay = emptyMap(), phase = if (isEnabled) Timeline.Phase.Loading else it.phase) }
        if (isStarted && isEnabled) listenForDays()
    }

    /** Pull to refresh: asks the server directly instead of waiting on the listeners. */
    suspend fun refresh() {
        rolloverIfNeeded()
        if (!isStarted || !isEnabled) return
        val current = state.value
        for (date in listOf(current.day) + current.earlierDays) {
            val id = Backend.dayID(date)
            runCatching { dayDocument(id).get(Source.SERVER).await() }.getOrNull()?.let { apply(decode(it), id) }
        }
        runCatching { meta(Backend.reportsDocument).get(Source.SERVER).await() }.getOrNull()?.let { snapshot ->
            state.update { it.copy(reportsByDay = decodeReports(snapshot)) }
        }
        // Failed listeners are detached for good; this starts fresh ones for them.
        listenForDays()
    }

    /**
     * Looks an alert up by ID, for deep links to alerts that aren't loaded. Alerts are stored per
     * day, so this checks today and the day before.
     */
    suspend fun alert(id: String): NewsAlert? {
        val current = state.value
        current.loadedAlerts.firstOrNull { it.id == id }?.let { return it }
        if (!isEnabled) return null
        for (date in listOf(current.day) + current.earlierDays.take(1)) {
            val snapshot = runCatching { dayDocument(Backend.dayID(date)).get().await() }.getOrNull() ?: continue
            decode(snapshot).alerts.firstOrNull { it.id == id }?.let { return it }
        }
        return null
    }

    // Firestore

    private fun meta(document: String): DocumentReference = FirebaseSupport.db.collection(Backend.metaCollection).document(document)

    private fun dayDocument(id: String): DocumentReference = FirebaseSupport.db.collection(Backend.daysCollection).document(id)

    /** Keeps one listener per shown day. */
    private fun listenForDays() {
        val current = state.value
        val wanted = (listOf(current.day) + current.earlierDays).map(Backend::dayID).toSet()
        dayListeners.keys.filter { it !in wanted }.forEach { dayListeners.remove(it)?.cancel() }
        for (id in wanted) {
            if (dayListeners[id]?.isActive == true) continue
            dayListeners[id] = scope.launch {
                dayDocument(id).snapshots(includeMetadataChanges = true).collect { snapshot -> apply(snapshot?.let(::decode), id) }
            }
        }
    }

    private class DayUpdate(val alerts: List<NewsAlert>, val isFromCache: Boolean)

    /** [update] is null when the listener failed (it is then detached for good). */
    private fun apply(update: DayUpdate?, id: String) {
        val current = state.value
        val isToday = id == Backend.dayID(current.day)
        if (update == null) {
            dayListeners.remove(id)?.cancel()
            if (isToday) {
                if (current.alerts.isEmpty()) state.update { it.copy(phase = Timeline.Phase.Failed) }
            } else if (current.storiesByDay[id] == null) {
                state.update { it.copy(storiesByDay = it.storiesByDay + (id to emptyList())) }
            }
            return
        }
        if (update.isFromCache && update.alerts.isEmpty() && current.storiesByDay[id] == null && !connectivity.isOffline.value) {
            // An empty cache says nothing about the day; wait for the server's answer.
            return
        }
        val confirmed = if (isToday && !update.isFromCache) Instant.now() else null
        confirmed?.let { store.set(LocalStore.Key.TIMELINE_LAST_UPDATED, it.toEpochMilli()) }
        state.update {
            it.copy(
                storiesByDay = it.storiesByDay + (id to update.alerts),
                phase = if (isToday) Timeline.Phase.Loaded else it.phase,
                lastUpdated = confirmed ?: it.lastUpdated,
            )
        }
    }

    /** A day document that doesn't exist yet (nothing posted that day) decodes as empty. */
    private fun decode(snapshot: DocumentSnapshot): DayUpdate {
        val entries = (snapshot.data?.get(Backend.dayAlertsField) as? List<*>).orEmpty()
        val seen = mutableSetOf<String>()
        val alerts = entries.mapIndexedNotNull { index, entry ->
            @Suppress("UNCHECKED_CAST")
            val fields = FirebaseSupport.plain(entry) as? Map<String, Any?> ?: return@mapIndexedNotNull null
            NewsAlert.fromFields(fields, fallbackID = "${snapshot.id}-$index")?.copy(day = snapshot.id)
        }.filter { seen.add(it.id) }.sortedByDescending { it.time }
        return DayUpdate(alerts, snapshot.metadata.isFromCache)
    }

    private fun decodeReports(snapshot: DocumentSnapshot): Map<String, List<NewsAlert>> =
        ScannerReports.fromFields(FirebaseSupport.plainFields(snapshot.data)).entriesByDay
}
