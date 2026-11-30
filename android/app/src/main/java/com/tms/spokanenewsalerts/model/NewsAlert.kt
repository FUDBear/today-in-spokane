package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Locale

data class NewsAlert(
    val id: String,
    val category: AlertCategory,
    val time: Instant,
    /** Category wording for the meta line, e.g. "Road closure" or "Fire · Level 2". */
    val label: String,
    val title: String,
    /** Short, push-length version of the alert. */
    val pushText: String? = null,
    val summary: String = "",
    val source: String = "",
    val sourceNote: String? = null,
    val sourceURL: String? = null,
    val isBreaking: Boolean = false,
    val imageURL: String? = null,
    /** Where it's happening, e.g. "North Pines Road at Trent and Pines, Spokane Valley". */
    val location: String? = null,
    /** The pipeline's 1–5 rating. */
    val urgency: Int? = null,
    /** True when this entry updates an earlier story rather than starting a new one. */
    val isUpdate: Boolean? = null,
    val storyID: String? = null,
    /** The `days` document it was read from (YYYY-MM-DD). */
    val day: String? = null,
    /**
     * Set on items that aren't news stories: scanner reports, National Weather Service alerts,
     * the picked schools' calendar events and the local teams' final scores.
     */
    val tag: Tag? = null,
    /** Where it is, when the PC could place it (a corner, a stretch or a block it names). */
    val coordinate: RoadAlert.Location? = null,
    /**
     * A whole street, when a scanner report names one without an exact spot: Google encoded
     * polylines, one per piece (`line` in `meta/reports`). Only set when `coordinate` is null.
     */
    val streetLine: List<String>? = null,
    /**
     * Entries with a meta line of their own (`metaLine` on the site): a school event says when it
     * happens and what it is, "7:00 PM TO 9:00 PM · SCHOOL EVENT" (`time` is when it was posted,
     * 6 AM); a final score its time and sport, "9:14 PM · MEN'S BASKETBALL".
     */
    val ownMeta: String? = null,
    /** An icon of its own instead of the category's (`entryIcon` on the site). */
    val icon: Icon? = null,
    /** The morning forecast's numbers, for its row's quick facts and its own screen. Not kept when saved. */
    val forecast: Forecast? = null,
) {
    /** Entries that don't use their category's icon. They keep its colour. */
    enum class Icon(
        /** For a sport: the word looked for in the sport's name. */
        val sportWord: String? = null,
    ) {
        /** A lightning bolt: scanner reports of downed power lines. */
        LIGHTNING,

        /** A speedometer with its needle down low: freeway slowdowns. */
        CONGESTION,

        /** A fork and knife: today's school lunch. */
        LUNCH,

        // National Weather Service alerts, by their event ([forWeatherEvent]). They keep the Weather colour.
        TORNADO, STORM, FLOOD, FOG, SMOKE,

        /** The Fire category's flame: red flag and fire-weather alerts. */
        FIRE,
        SLEET, SNOW,

        /** Cold: wind chill, freeze, frost. */
        THERMOMETER,

        /** Heat. */
        SUN,
        WIND, RAIN,

        // The morning forecast's sky, where the weather alerts above don't already have it ([forSky]).
        PARTLY, CLOUDY, DRIZZLE, CLEAR_NIGHT, PARTLY_NIGHT,

        // One per sport, in the order they are tried (softball before "ball" names that contain others).
        SOFTBALL("softball"),
        FOOTBALL("football"),
        BASKETBALL("basketball"),
        VOLLEYBALL("volleyball"),
        BASEBALL("baseball"),
        SOCCER("soccer"),
        HOCKEY("hockey"),
        WRESTLING("wrestling"),
        SWIMMING("swim"),
        CROSS_COUNTRY("cross country"),
        TRACK("track"),
        TENNIS("tennis"),
        GOLF("golf"),
        GYMNASTICS("gymnastics"),
        BOWLING("bowling"),
        CHEER("cheer"),
        ;

        companion object {
            /**
             * The icon for a sport as the data names it ("Men's Basketball", "Slowpitch Softball",
             * "Flag Football"): the first whose word the name contains (`sportIcon` on the site).
             * Null for no sport or one without an icon; the entry then uses its category's.
             */
            fun forSport(sport: String): Icon? {
                val name = sport.lowercase(Locale.US)
                return if (name.isBlank()) null else entries.firstOrNull { it.sportWord != null && name.contains(it.sportWord) }
            }

            /** The words looked for in a weather alert's event, in the order they are tried (NWS_ICONS on the site). */
            private val weatherWords = listOf(
                "tornado" to TORNADO, "thunderstorm" to STORM, "flood" to FLOOD, "hydrologic" to FLOOD,
                "fog" to FOG, "smoke" to SMOKE, "air quality" to SMOKE, "air stagnation" to SMOKE, "ashfall" to SMOKE,
                "red flag" to FIRE, "fire weather" to FIRE, "fire warning" to FIRE,
                "ice storm" to SLEET, "freezing" to SLEET, "sleet" to SLEET,
                "blizzard" to SNOW, "winter" to SNOW, "snow" to SNOW, "avalanche" to SNOW,
                "wind chill" to THERMOMETER, "cold" to THERMOMETER, "freeze" to THERMOMETER, "frost" to THERMOMETER,
                "heat" to SUN, "wind" to WIND, "dust" to WIND, "rain" to RAIN,
            )

            /**
             * The icon for a National Weather Service alert's event ("Dense Fog Advisory"): the
             * first word found wins, so "Freezing Fog Advisory" is fog and "Wind Chill Warning" is
             * cold (`nwsIcon` on the site). Null for anything else (Special Weather Statement),
             * which keeps the Weather icon.
             */
            fun forWeatherEvent(event: String): Icon? {
                val name = event.lowercase(Locale.US)
                return weatherWords.firstOrNull { name.contains(it.first) }?.second
            }

            /**
             * The icon for one of the website's sky names (`skyRain`, in `meta/forecast`'s `icon`
             * and its parts). Null for a name this version doesn't know, which keeps the Weather icon.
             */
            fun forSky(name: String?): Icon? = when (name) {
                "skyClear" -> SUN
                "skyClearNight" -> CLEAR_NIGHT
                "skyPartly" -> PARTLY
                "skyPartlyNight" -> PARTLY_NIGHT
                "skyCloudy" -> CLOUDY
                "skyFog" -> FOG
                "skyDrizzle" -> DRIZZLE
                "skyRain" -> RAIN
                "skySleet" -> SLEET
                "skySnow" -> SNOW
                "skyStorm" -> STORM
                else -> null
            }
        }
    }

    /** What kind of item this is; NWS alerts show it as a small outlined tag after the meta line. */
    enum class Tag(
        val rawValue: String,
        val label: String,
        /** Read out by the screen reader before the headline; school events say so in their meta line. */
        val spokenLabel: String?,
    ) {
        SCANNER("scanner", "SCANNER", "Scanner report"),
        NWS("nws", "NWS", "Weather Service alert"),
        FLOW("flow", "SENSORS", "Freeway slowdown"),
        SCHOOL("school", "SCHOOL", null),
        /** Its meta line already says "ELEMENTARY LUNCH". */
        LUNCH("lunch", "LUNCH", null),
        /** Its meta line already says "TODAY'S FORECAST". */
        FORECAST("forecast", "FORECAST", null),
        SCORE("score", "FINAL", "Final score");

        /** Scanner reports are marked only by "Heard on dispatch radio" under the headline. */
        val showsPill: Boolean get() = this == NWS
    }

    /** Fire and traffic alerts show a street-level map when placed (MAPPED in App.jsx). */
    val showsMap: Boolean
        get() = coordinate != null && (category == AlertCategory.FIRE || category == AlertCategory.TRAFFIC)

    /** Fire and traffic scanner reports on a whole street show it highlighted instead of a pin. */
    val showsStreet: Boolean
        get() = coordinate == null && !streetLine.isNullOrEmpty() &&
            (category == AlertCategory.FIRE || category == AlertCategory.TRAFFIC)

    /**
     * The grey line under the headline in the timeline: the start of the details, always one
     * line (the row cuts it with "…"). Scanner reports show only their summary line, not the radio
     * note after it, and a school lunch its alternate, not the sides; line breaks (weather alerts) read as spaces.
     */
    val preview: String
        get() {
            val text = if (tag == Tag.SCANNER || tag == Tag.FLOW || tag == Tag.LUNCH) summary.split("\n\n").first() else summary
            return text.split(whitespace).filter { it.isNotEmpty() }.joinToString(" ")
        }

    /**
     * The fields of a saved story, exactly the set the site writes and the security rules allow
     * (`time` is converted to a Timestamp and `savedAt` added when written).
     */
    val savedFields: Map<String, Any?>
        get() = mapOf(
            "id" to id,
            "day" to (day ?: Backend.dayID(time)),
            "category" to category.rawValue,
            // The site's SAVED_LIMITS, so 200 stories fit well inside one document.
            "headline" to Fields.prefix(title, 300),
            "summary" to Fields.prefix(summary, 2500),
            "where" to Fields.prefix(location ?: "", 200),
            "isUpdate" to (isUpdate == true),
            "breaking" to isBreaking,
            "time" to time,
        )

    /**
     * "8:25 · ROAD CLOSURE · UPDATE", with the date in front once the alert is no longer from today.
     * Scanner reports and NWS alerts read like any other ("8:25 · TRAFFIC"), with their tag beside it.
     * School events say when they happen and what they are ("4:30 PM TO 6:30 PM · VOLLEYBALL"),
     * final scores their time and sport ("9:14 PM · MEN'S BASKETBALL"). The morning forecast is
     * "6:00 · TODAY'S FORECAST" on its day and "FORECAST" after it.
     */
    fun metaLine(now: Instant = Instant.now()): String {
        ownMeta?.let { return it }
        val today = SpokaneTime.isSameDay(time, now)
        val stamp = if (today) SpokaneTime.clock(time) else "${SpokaneTime.shortDate(time)} · ${SpokaneTime.clock(time)}"
        val suffix = if (isUpdate == true) " · UPDATE" else ""
        val what = if (tag == Tag.FORECAST && today) "Today's forecast" else label
        return "$stamp · ${what.uppercase(Locale.US)}$suffix"
    }

    /** Search, as on the site: headline, summary, source line and place. `needle` is already lowercased. */
    fun matches(needle: String): Boolean =
        needle.isEmpty() || "$title $summary $sourceLine ${location ?: ""}".lowercase().contains(needle)

    /**
     * The line under the headline: the official source when there is one, otherwise where it is.
     * "WSDOT · Expect delays through 11 AM"
     */
    val sourceLine: String
        get() =
            if (source.isNotEmpty()) listOf(source, sourceNote ?: "").filter { it.isNotEmpty() }.joinToString(" · ")
            else location ?: ""

    companion object {
        /** Urgency at which an alert is styled as breaking (the site uses the same threshold). */
        const val breakingUrgency = 4

        private val whitespace = Regex("\\s+")

        /**
         * Builds an alert from one entry of a `days/{date}` document's `alerts` array. Firestore
         * timestamps must already be converted. Returns null when the entry can't be shown
         * (no headline or time).
         */
        fun fromFields(fields: Map<String, Any?>, fallbackID: String? = null): NewsAlert? {
            // Shown: when the alert was posted; older entries have only reportedAt.
            val title = Fields.text(fields["headline"]) ?: Fields.text(fields["title"]) ?: return null
            val time = Fields.anyDate(fields["postedAt"]) ?: Fields.anyDate(fields["reportedAt"])
                ?: Fields.anyDate(fields["time"]) ?: return null
            val id = Fields.identifier(fields["id"]) ?: fallbackID ?: return null

            val category = AlertCategory.fromBackend(Fields.text(fields["category"]) ?: "")
            val urgency = Fields.int(fields["urgency"])
            return NewsAlert(
                id = id,
                category = category,
                time = time,
                // The site labels every alert with its site category ("TRAFFIC", "CRIME & COURTS").
                label = Fields.text(fields["label"]) ?: category.label,
                title = title,
                pushText = Fields.text(fields["alert"]) ?: Fields.text(fields["pushText"]),
                summary = Fields.text(fields["detail"]) ?: Fields.text(fields["summary"]) ?: "",
                source = Fields.text(fields["source"]) ?: "",
                sourceNote = Fields.text(fields["sourceNote"]),
                sourceURL = Fields.webURL(fields["sourceUrl"]),
                isBreaking = fields["breaking"] as? Boolean ?: ((urgency ?: 0) >= breakingUrgency),
                imageURL = Fields.webURL(fields["imageUrl"]),
                location = Fields.text(fields["where"]),
                urgency = urgency,
                isUpdate = Fields.text(fields["kind"])?.lowercase() == "update",
                storyID = Fields.identifier(fields["storyId"]),
                coordinate = RoadAlert.Location.of(Fields.double(fields["lat"]), Fields.double(fields["lng"])),
            )
        }

        /** A saved story as the site stores it. Timestamps must already be converted. */
        fun fromSavedFields(fields: Map<String, Any?>): NewsAlert? {
            val id = (fields["id"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
            val title = fields["headline"] as? String ?: return null
            val time = Fields.date(fields["time"]) ?: return null
            // School events saved before they had their own category (Nov 4) say "community".
            val isSchool = id.startsWith(SchoolTimeline.idPrefix)
            val isScore = id.startsWith(FinalScores.idPrefix)
            val isFlow = id.startsWith(TrafficFlow.idPrefix)
            val isLunch = id.startsWith(SchoolLunch.idPrefix)
            val isWeatherAlert = id.startsWith("nws-")
            val isForecast = id.startsWith(Forecast.idPrefix)
            val category = when {
                isSchool || isLunch -> AlertCategory.SCHOOLS
                isScore -> AlertCategory.SPORTS
                else -> AlertCategory.fromRaw(fields["category"] as? String) ?: AlertCategory.COMMUNITY
            }
            return NewsAlert(
                id = id, category = category, time = time, label = if (isForecast) "Forecast" else category.label, title = title,
                summary = fields["summary"] as? String ?: "",
                isBreaking = fields["breaking"] as? Boolean ?: false,
                location = (fields["where"] as? String)?.takeIf { it.isNotEmpty() },
                isUpdate = fields["isUpdate"] as? Boolean ?: false,
                day = fields["day"] as? String,
                tag = when {
                    id.startsWith("scanner-") -> Tag.SCANNER
                    isWeatherAlert -> Tag.NWS
                    isFlow -> Tag.FLOW
                    isLunch -> Tag.LUNCH
                    isForecast -> Tag.FORECAST
                    isSchool -> Tag.SCHOOL
                    isScore -> Tag.SCORE
                    else -> null
                },
                // A saved weather alert's headline starts with its event ("Dense Fog Advisory until 6:00 PM").
                icon = when {
                    isFlow -> Icon.CONGESTION
                    isLunch -> Icon.LUNCH
                    isWeatherAlert -> Icon.forWeatherEvent(title.substringBefore(" until "))
                    else -> null
                },
            )
        }
    }
}
