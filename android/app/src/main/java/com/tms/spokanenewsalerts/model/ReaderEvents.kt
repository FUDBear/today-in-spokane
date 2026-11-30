package com.tms.spokanenewsalerts.model

import java.util.Locale

/**
 * The names and parameters of the usage statistics, shared with the website so web and app add up
 * in one Google Analytics report (website checklist 9q; the list is the website's docs/analytics.md
 * and site/src/analytics.js: change them together). Totals only: nothing here identifies a reader.
 */
object ReaderEvents {
    /** Analytics keeps at most 100 characters of a value. */
    const val valueLimit = 100

    /** What kind of entry a timeline item is, for reports ("which kinds get read"). */
    fun storyType(alert: NewsAlert): String = when (alert.tag) {
        NewsAlert.Tag.NWS -> "weather_alert"
        NewsAlert.Tag.SCANNER -> "scanner"
        NewsAlert.Tag.FLOW -> "traffic_flow"
        NewsAlert.Tag.LUNCH -> "school_lunch"
        NewsAlert.Tag.FORECAST -> "forecast"
        NewsAlert.Tag.SCHOOL -> "school"
        NewsAlert.Tag.SCORE -> "final_score"
        null -> "story"
    }

    /** The parameters every story event carries. */
    fun storyParams(alert: NewsAlert): Map<String, String> = mapOf(
        "story_id" to alert.id,
        "story_headline" to alert.title,
        "story_category" to alert.category.rawValue,
        "story_type" to storyType(alert),
        "story_day" to (alert.day ?: Backend.dayID(alert.time)),
        "breaking" to yesNo(alert.isBreaking),
        "update" to yesNo(alert.isUpdate == true),
    )

    /** The screen a story is counted as: its headline; the forecast is one page every day, not a new headline each morning. */
    fun screenName(alert: NewsAlert): String = if (alert.tag == NewsAlert.Tag.FORECAST) Forecast.screenName else alert.title

    fun yesNo(value: Boolean): String = if (value) "yes" else "no"

    fun onOff(value: Boolean): String = if (value) "on" else "off"

    /** Empty values are left out and long ones cut, as the site's `clean` does. */
    fun clean(parameters: Map<String, String?>): Map<String, String> =
        parameters.mapNotNull { (key, value) -> value?.takeIf { it.isNotEmpty() }?.let { key to it.take(valueLimit) } }.toMap()

    private val spaces = Regex("\\s+")
    private val identifying = Regex("@|\\d{4,}")

    /**
     * Search words as they are sent, once the reader stops typing: lowercased, at most 60
     * characters. Null (nothing is sent) for fewer than 3 characters and for anything that looks
     * like an email address or a phone or house number, which can identify a person.
     */
    fun cleanSearch(query: String): String? {
        val term = query.trim().lowercase(Locale.US).replace(spaces, " ")
        if (term.length < 3 || identifying.containsMatchIn(term)) return null
        return term.take(60)
    }

    /** How long the reader must stop typing before a search is counted. */
    const val searchPauseMillis = 1500L

    /** "www.airnow.gov" in "https://www.airnow.gov/?city=Spokane" → "airnow.gov". Null when there is no host. */
    fun linkDomain(url: String): String? {
        val rest = url.substringAfter("://", "").ifEmpty { return null }
        val host = rest.takeWhile { it != '/' && it != '?' && it != '#' }.substringAfterLast('@').substringBefore(':')
        return host.lowercase(Locale.US).removePrefix("www.").ifEmpty { null }
    }

    /** Links to the app's own website are not counted as leaving (the site skips same-origin links). */
    fun isOwnSite(url: String): Boolean = linkDomain(url) == linkDomain(Backend.siteURL)

    /**
     * What an outside link is (`link_kind`): each part of the conditions line by the page it opens,
     * a road closure's notice, the school district's menus, else "other".
     */
    fun linkKind(url: String, conditions: Conditions?, roadNotices: Collection<String>, menus: String? = null): String = when {
        url == menus -> "school_menus"
        url == conditions?.gasURL -> "gas_prices"
        url == (conditions?.weatherLink ?: Conditions.fallbackWeatherURL) -> "weather"
        url == (conditions?.aqiLink ?: Conditions.fallbackAQIURL) -> "air_quality"
        url in roadNotices -> "road_notice"
        else -> "other"
    }
}
