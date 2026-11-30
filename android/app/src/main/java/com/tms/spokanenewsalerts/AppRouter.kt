package com.tms.spokanenewsalerts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tms.spokanenewsalerts.model.AskPlan

/** The website's tabs. Settings is reached from the gear in the header, not the tab bar (as on the site). */
enum class AppTab(val key: String, val label: String, val icon: Int, val selectedIcon: Int) {
    Now("now", "Now", R.drawable.ic_tab_now, R.drawable.ic_tab_now_bold),
    Roads("roads", "Roads", R.drawable.ic_tab_roads, R.drawable.ic_tab_roads_bold),
    Events("events", "Events", R.drawable.ic_tab_events, R.drawable.ic_tab_events_bold),
    Saved("saved", "Saved", R.drawable.ic_tab_saved, R.drawable.ic_tab_saved_fill),
    Settings("settings", "Settings", R.drawable.ic_tab_settings, R.drawable.ic_tab_settings);

    companion object {
        /**
         * The tabs in the bottom bar. Scanner reports, school events and final scores are in Now's
         * timeline (no tab of their own); the Scores tab is hidden on every platform for now.
         */
        val bar = listOf(Now, Roads, Events, Saved)
    }
}

/** What is on screen above the tabs: the story stack, sheets, and what a tapped notification asked for (iOS `AppRouter`). */
class AppRouter {
    var tab by mutableStateOf(AppTab.Now)
    /** IDs of the alerts whose story screens are open, the last on top. */
    val path = mutableStateListOf<String>()
    /** The sign-in sheet is showing. */
    var isSigningIn by mutableStateOf(false)
    /** Why it opened: from the school picker it talks about keeping schools, not saving stories. */
    var isSigningInForSchools by mutableStateOf(false)
    /** The school picker sheet is showing (from Settings or the Schools category). */
    var isPickingSchools by mutableStateOf(false)
    /** A tapped summary notification's stories, shown over Now. */
    var summary by mutableStateOf<Summary?>(null)
    /** A tapped road closure notification, waiting for the Roads tab to show it. */
    var roads by mutableStateOf<RoadsRequest?>(null)

    /** [title] is the notification's title, e.g. "Spokane this morning"; [alertIds] top story first. */
    data class Summary(val title: String, val alertIds: List<String>)

    /** Ids from `meta/roads` → `alerts[].id`, in the notification's order. */
    class RoadsRequest(val roadIds: List<String>)

    /** Where each open story was opened from, for the statistics: now, saved, notification. */
    private val openedFrom = mutableMapOf<String, String>()

    fun openedFrom(alertId: String): String = openedFrom[alertId] ?: "now"

    /** A story tapped in a list. [from]: now, saved, notification (a tapped summary's list). */
    fun open(alertId: String, from: String) {
        openedFrom[alertId] = from
        path.add(alertId)
    }

    /** A question from the search box: its answer over the tabs, with any story opened from it on top (iOS pushes "ask:…" the same way). */
    fun ask(question: String) {
        path.removeAll { it.startsWith(AskPlan.idPrefix) }
        path.add(AskPlan.idPrefix + question)
    }

    /** Deep link from a tapped notification. */
    fun openAlert(alertId: String) {
        summary = null
        tab = AppTab.Now
        path.clear()
        open(alertId, "notification")
    }

    /** A tapped notification with nothing of its own to open (game day): the timeline. */
    fun openNow() {
        summary = null
        tab = AppTab.Now
        path.clear()
    }

    /** A tapped summary notification: its stories over the Now tab. */
    fun openSummary(title: String, alertIds: List<String>) {
        tab = AppTab.Now
        path.clear()
        summary = Summary(title, alertIds)
    }

    /** A tapped road closure notification: the Roads tab, with that closure's detail open, or the list scrolled to the first one. */
    fun openRoads(roadIds: List<String>) {
        summary = null
        path.clear()
        tab = AppTab.Roads
        roads = RoadsRequest(roadIds)
    }

    /** The school picker's "Sign in": one sheet at a time, so sign-in opens once the picker has closed. */
    fun signInFromSchoolPicker() {
        isPickingSchools = false
        isSigningInForSchools = true
        isSigningIn = true
    }

    /** System back: closes whatever is on top. False when there is nothing left to close. */
    fun back(): Boolean = when {
        path.isNotEmpty() -> { path.removeAt(path.lastIndex); true }
        summary != null -> { summary = null; true }
        tab != AppTab.Now -> { tab = AppTab.Now; true }
        else -> false
    }
}
