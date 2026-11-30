package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The contract with the `spokane-news-alerts` Firebase project, as written by the PC pipeline.
 * Collection, field and topic names live here so a backend rename is a one-file change.
 */
object Backend {
    /**
     * One document per Spokane day, `days/YYYY-MM-DD`, holding that day's alerts in an array.
     * See [NewsAlert.fromFields] for the fields read from each entry.
     */
    const val daysCollection = "days"
    const val dayAlertsField = "alerts"

    /** `meta/conditions` (see [Conditions]); `meta/roads` holds `{ alerts, updatedAt }` (see [RoadsReport]). */
    const val metaCollection = "meta"
    const val conditionsDocument = "conditions"
    const val roadsDocument = "roads"

    /** `meta/college`: local teams' live scores; `meta/youth`: youth football. */
    const val collegeDocument = "college"
    const val youthDocument = "youth"

    /** `meta/reports`: unconfirmed reports heard on public safety radio (see [ScannerReports]). */
    const val reportsDocument = "reports"

    /** `meta/nws`: the National Weather Service alerts active now (see [WeatherServiceAlerts]). */
    const val nwsDocument = "nws"

    /** `meta/traffic`: freeway slowdowns from WSDOT's road sensors (see [TrafficFlow]). */
    const val trafficDocument = "traffic"

    /** `meta/lunch`: today's school lunch, posted at 6:30 AM on school days (see [SchoolLunch]). */
    const val lunchDocument = "lunch"

    /** `meta/events`: things to do in Spokane, written every 6 hours (see [LocalEvents]). */
    const val eventsDocument = "events"

    /** `meta/forecast`: the day's forecast, posted at 6:00 AM (see [Forecast]). */
    const val forecastDocument = "forecast"

    /** `meta/finals`: the local teams' final scores from the last 7 days (see [FinalScores]). */
    const val finalsDocument = "finals"

    /**
     * The website, for links to a story (`/?day=…&alert=…`). The old spokane-news-alerts.web.app
     * address still works, so links shared before keep opening.
     */
    const val siteURL = "https://todayinspokane.com/"

    /** The privacy policy. */
    const val privacyURL = "https://todayinspokane.com/privacy"

    /** Contact us: the email readers write to and the website's contact page (Google Play's news policy asks for both in the app). */
    const val contactEmail = "hello@towermountainstudios.com"
    const val contactURL = "https://todayinspokane.com/contact"

    /** `meta/schools`: the list of schools; `schools/{id}`: one school's calendar (see [SchoolEvent]). */
    const val schoolListDocument = "schools"
    const val schoolsCollection = "schools"

    /** One document per Spokane day, `scores/YYYY-MM-DD`. */
    const val scoresCollection = "scores"

    /** Key in a push payload's data that carries the alert's `id`. */
    const val pushAlertIDKey = "alertId"

    /** FCM topic a category's pushes are sent to. */
    fun topic(category: AlertCategory): String = category.rawValue

    /** The `days` document ID for the Spokane day containing `date`. */
    fun dayID(date: Instant): String = dayIDFormatter.format(date)

    private val dayIDFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US).withZone(SpokaneTime.zone)
}
