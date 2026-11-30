package com.tms.spokanenewsalerts.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.tms.spokanenewsalerts.BuildConfig
import com.tms.spokanenewsalerts.data.FirebaseSupport
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.LocalEvent
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.ReaderEvents
import com.tms.spokanenewsalerts.model.RoadAlert

/**
 * Google Analytics for Firebase, without the advertising ID (the manifest turns its collection
 * off). It reports to the website's property with the website's event names (website checklist 9q,
 * [ReaderEvents]), so web and app add up in one report: readers, the tabs and stories they open,
 * shares, saves, outside links, searches, filters and settings. Totals only; nothing here
 * identifies a person.
 *
 * Debug builds send nothing: every event is written to Logcat under the tag `analytics` instead
 * (the site prints to the browser console the same way), which is the easy way to check a change.
 */
object ReaderAnalytics {
    private const val TAG = "analytics"
    private var analytics: FirebaseAnalytics? = null

    fun configure(context: Context) {
        if (!FirebaseSupport.isConfigured(context)) return
        analytics = FirebaseAnalytics.getInstance(context).also { it.setAnalyticsCollectionEnabled(!BuildConfig.DEBUG) }
    }

    private fun log(event: String, parameters: Map<String, String?> = emptyMap()) {
        val cleaned = ReaderEvents.clean(parameters)
        if (BuildConfig.DEBUG) Log.d(TAG, "$event $cleaned")
        analytics?.logEvent(event, Bundle().apply { cleaned.forEach { (key, value) -> putString(key, value) } })
    }

    private fun story(alert: NewsAlert?): Map<String, String> = alert?.let(ReaderEvents::storyParams).orEmpty()

    // Screens

    /** A tab: screen names Now, Roads, Saved, Settings (the website's page titles). */
    fun viewedTab(key: String, label: String) = log(
        FirebaseAnalytics.Event.SCREEN_VIEW,
        mapOf(FirebaseAnalytics.Param.SCREEN_NAME to label, FirebaseAnalytics.Param.SCREEN_CLASS to "tab", "screen" to key),
    )

    /** A story is opened: counted as a screen named by its headline, and as `select_content`. [from]: now, saved, notification. */
    fun openedStory(alert: NewsAlert, from: String) {
        val parameters = story(alert) + ("opened_from" to from)
        log(FirebaseAnalytics.Event.SELECT_CONTENT, parameters)
        log(
            FirebaseAnalytics.Event.SCREEN_VIEW,
            parameters + mapOf(FirebaseAnalytics.Param.SCREEN_NAME to ReaderEvents.screenName(alert), FirebaseAnalytics.Param.SCREEN_CLASS to "story"),
        )
    }

    /** A road closure's detail is opened. */
    fun openedRoad(road: RoadAlert) = log(
        FirebaseAnalytics.Event.SCREEN_VIEW,
        mapOf(
            FirebaseAnalytics.Param.SCREEN_NAME to (road.title ?: road.text).ifEmpty { "Road closure" },
            FirebaseAnalytics.Param.SCREEN_CLASS to "road", "road_id" to road.id, "road_impact" to road.impact.rawValue,
        ),
    )

    /** App-only: a tapped notification, so we can count how many readers a notification brought in. */
    fun openedNotification(itemId: String, type: String?) = log("notification_open", mapOf("story_id" to itemId, "type" to (type ?: "alert")))

    // Stories

    /** The share sheet was opened (Android doesn't say whether the reader went through with it). */
    fun shared(alert: NewsAlert) = log(FirebaseAnalytics.Event.SHARE, story(alert) + ("method" to "share_sheet"))

    fun saved(alert: NewsAlert, afterSignIn: Boolean) =
        log("save_story", story(alert) + ("after_sign_in" to if (afterSignIn) "yes" else null))

    fun unsaved(alert: NewsAlert) = log("unsave_story", story(alert))

    /** Save while signed out, or the school picker's "Sign in": the sign-in sheet opens. [reason]: save, schools. */
    fun promptedSignIn(reason: String, alert: NewsAlert? = null) = log("sign_in_prompt", story(alert) + ("reason" to reason))

    /** An error report was sent: which kind of item and why. */
    fun reportedError(kind: String, reasons: List<String>, itemId: String, alert: NewsAlert?) =
        log("report_error", story(alert) + mapOf("kind" to kind, "reasons" to reasons.joinToString(","), "item_id" to itemId))

    // Accounts. [method]: google, password. [reason]: save, schools.

    fun signedIn(method: String, reason: String) = log(FirebaseAnalytics.Event.LOGIN, mapOf("method" to method, "reason" to reason))

    fun signedUp(method: String, reason: String) = log(FirebaseAnalytics.Event.SIGN_UP, mapOf("method" to method, "reason" to reason))

    fun signedOut() = log("logout")

    fun deletedAccount() = log("delete_account")

    // Browsing

    /** A link to another site. [kind]: weather, air_quality, gas_prices, road_notice, school_menus, full_forecast, map, other. The address is sent without its query. */
    fun followedLink(kind: String, url: String) = log(
        "outbound_click",
        mapOf("link_kind" to kind, "link_domain" to (ReaderEvents.linkDomain(url) ?: "maps"), "link_url" to url.substringBefore('?')),
    )

    /** [term] is already cleaned by [ReaderEvents.cleanSearch]. */
    fun searched(term: String, view: String) = log(FirebaseAnalytics.Event.SEARCH, mapOf(FirebaseAnalytics.Param.SEARCH_TERM to term, "view" to view))

    /**
     * A question typed into search has been read and answered (Ask). [engine]: on_device, cloud or
     * words (what read it); [term] is already cleaned by [ReaderEvents.cleanSearch], or null.
     */
    fun asked(term: String?, engine: String, topics: String, days: String, results: Int) = log(
        "ask",
        mapOf("engine" to engine, "topics" to topics, "when" to days, "results" to results.toString(), FirebaseAnalytics.Param.SEARCH_TERM to term),
    )

    // Events

    /** What every event's statistics carry. `event_source` is the site it was listed on. */
    fun eventParams(event: LocalEvent): Map<String, String> = mapOf(
        "event_id" to event.listingID, "event_title" to event.title, "event_kind" to event.kind.rawValue,
        "event_day" to Backend.dayID(event.start), "event_source" to event.source,
    )

    /** An event's screen: a screen view named by the event, plus `select_content`. */
    fun openedEvent(event: LocalEvent) {
        val parameters = eventParams(event) + (FirebaseAnalytics.Param.CONTENT_TYPE to "event")
        log(FirebaseAnalytics.Event.SELECT_CONTENT, parameters)
        log(FirebaseAnalytics.Event.SCREEN_VIEW, parameters + mapOf(FirebaseAnalytics.Param.SCREEN_NAME to event.title, FirebaseAnalytics.Param.SCREEN_CLASS to "event"))
    }

    /** "Add to calendar" opened the phone's calendar (Android doesn't say whether the entry was saved). */
    fun addedToCalendar(event: LocalEvent) = log("add_to_calendar", eventParams(event))

    fun sharedEvent(event: LocalEvent) =
        log(FirebaseAnalytics.Event.SHARE, eventParams(event) + mapOf(FirebaseAnalytics.Param.CONTENT_TYPE to "event", "method" to "share_sheet"))

    /** "Show later events": [days] is how many more days it opened. */
    fun showedLaterEvents(days: Int) = log("show_later_events", mapOf("days" to days.toString()))

    /** A category, road source, kind of event or day ("2026-11-21", or "all_days") is picked. */
    fun filtered(view: String, value: String) = log("filter", mapOf("view" to view, "filter_value" to value))

    /** [setting]: theme, category_traffic…, schools. */
    fun changedSetting(setting: String, value: String) = log("change_setting", mapOf("setting" to setting, "value" to value))

    fun showedEarlierDay(daysBack: Int) = log("show_earlier_day", mapOf("days_back" to daysBack.toString()))

    fun refreshed() = log("refresh")

    /** Who the reader is, in broad strokes: lets reports compare signed-in readers, themes, and so on. */
    fun setReader(properties: Map<String, String>) {
        if (BuildConfig.DEBUG) Log.d(TAG, "user_properties $properties")
        properties.forEach { (key, value) -> analytics?.setUserProperty(key, value) }
    }
}
