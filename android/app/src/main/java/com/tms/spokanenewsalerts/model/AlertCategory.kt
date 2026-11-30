package com.tms.spokanenewsalerts.model

/**
 * The site's eight categories (see `site/src/categories.js` in the pipeline repo). The pipeline's
 * finer-grained values map onto these; anything unrecognized becomes [COMMUNITY], as on the site.
 * Scanner reports and NWS alerts are filed under these too (with a tag), not a category of their own.
 * Schools holds only the picked schools' calendar events (Settings), never news stories.
 * Sports holds sports news and the local teams' final scores (`meta/finals`).
 */
enum class AlertCategory(
    /** The key stored in settings and used as the push topic: "fire". */
    val rawValue: String,
    val label: String,
    /** What the category covers, shown under it in Alert settings. */
    val sources: String,
    val pushEnabledByDefault: Boolean,
) {
    FIRE("fire", "Fire", "Fires and evacuations", true),
    TRAFFIC("traffic", "Traffic", "Crashes and road closures", true),
    WEATHER("weather", "Weather", "Storms and weather events", true),
    CRIME("crime", "Crime & courts", "Police, courts and missing persons", false),
    GOVERNMENT("government", "Government", "City, county and state", false),
    COMMUNITY("community", "Community", "Schools, health, business and events", false),
    SCHOOLS("schools", "Schools", "Your schools' games, no-school days and events", false),
    SPORTS("sports", "Sports", "Local teams' news and final scores", false);

    val id: String get() = rawValue

    /** The icon's asset name ("icon-fire"); the UI maps it to a drawable. */
    val iconName: String get() = "icon-$rawValue"

    companion object {
        /**
         * Categories with push topics: all but Schools and Sports (school events, sports alerts,
         * scanner reports and NWS alerts are not pushed; the PC's push.skip_categories has sports).
         */
        val pushable: List<AlertCategory> get() = entries.filter { it != SCHOOLS && it != SPORTS }

        fun fromRaw(rawValue: String?): AlertCategory? = entries.firstOrNull { it.rawValue == rawValue }

        /** The pipeline's story category → the site's (mirrors `FROM_PIPELINE` in categories.js). */
        fun fromBackend(backendValue: String): AlertCategory = when (backendValue.lowercase()) {
            "fire" -> FIRE
            "crash", "road_closure", "traffic" -> TRAFFIC
            "weather_event", "weather" -> WEATHER
            "crime", "courts", "missing_person" -> CRIME
            "government" -> GOVERNMENT
            "sports" -> SPORTS
            else -> COMMUNITY
        }

        /** A scanner report's type → the category it is filed under (reportCategory in categories.js). */
        fun fromReportType(reportType: String): AlertCategory = when (reportType) {
            "structure_fire", "fire_response", "smoke_investigation", "brush_fire", "vehicle_fire", "hazmat",
            "water_rescue" -> FIRE
            "traffic_collision", "pedestrian_struck", "road_blocked" -> TRAFFIC
            "lines_down" -> WEATHER
            "police_activity" -> CRIME
            else -> COMMUNITY
        }
    }
}
