package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/**
 * The day's National Weather Service forecast for downtown Spokane, from `meta/forecast` (written
 * by the PC's forecast.py at 6:00 AM every day; website checklist 9p). The document holds the
 * latest day only. Shown in the Now timeline as a Weather entry with the sky's icon and a few
 * quick facts, and on a screen of its own (forecastByDay in data.js, ForecastDetail in App.jsx).
 */
data class Forecast(
    /** The day it is for, YYYY-MM-DD. */
    val day: String,
    /** "Rain likely; high 47°": the timeline headline. */
    val headline: String,
    val postedAt: Instant? = null,
    /** "Rain likely": the forecast screen's headline. */
    val short: String? = null,
    /** The Weather Service's text for the day, as written. */
    val summary: String = "",
    /** The Weather Service's text for tonight. */
    val tonight: String? = null,
    /** °F. */
    val high: Int? = null,
    val low: Int? = null,
    /** The sky ([NewsAlert.Icon.forSky]); null keeps the Weather icon. */
    val icon: NewsAlert.Icon? = null,
    /** "Rain" or "Snow". */
    val precipKind: String = "Rain",
    /** 0 to 100. */
    val precipChance: Int = 0,
    /** "S 5–10 mph". */
    val wind: String? = null,
    /** "6:53 AM". */
    val sunrise: String? = null,
    val sunset: String? = null,
    /** Up to four: morning, afternoon, evening, overnight. */
    val parts: List<Part> = emptyList(),
    /** The Weather Service's forecast page. */
    val url: String? = null,
    val sender: String = source,
) {
    data class Part(val label: String, val tempF: Int?, val precipChance: Int = 0, val icon: NewsAlert.Icon? = null) {
        /** "70%", or a dash under 10%. */
        val chance: String get() = if (precipChance >= 10) "$precipChance%" else "–"
    }

    /** When it was posted; 6:00 AM on its day when the document doesn't say. */
    val time: Instant?
        get() = postedAt ?: try {
            LocalDate.parse(day).atTime(6, 0).atZone(SpokaneTime.zone).toInstant()
        } catch (_: Exception) {
            null
        }

    /** "HIGH · LOW" under the big temperatures. */
    val temperatureLabel: String get() = if (low != null) "HIGH · LOW" else "HIGH"

    /**
     * The quick facts on the timeline row: "47° / 33°" (or "HIGH 47°"), "RAIN 70%" from 20% up,
     * "WIND S 5–10" (ForecastChips on the site).
     */
    val chips: List<String>
        get() = listOfNotNull(
            high?.let { if (low != null) "$it° / $low°" else "HIGH $it°" },
            if (precipChance >= 20) "${precipKind.uppercase(Locale.US)} $precipChance%" else null,
            wind?.let { "WIND " + it.removeSuffix(" mph").uppercase(Locale.US) },
        )

    /** The forecast screen's grid: rain or snow, wind, sunrise, sunset (those the document has). */
    val facts: List<Pair<String, String>>
        get() = listOfNotNull(
            precipKind.uppercase(Locale.US) to (if (precipChance >= 10) "$precipChance% chance" else "None expected"),
            wind?.let { "WIND" to it },
            sunrise?.let { "SUNRISE" to it },
            sunset?.let { "SUNSET" to it },
        )

    /** The forecast as a timeline entry on its day. Null when its day can't be read. */
    fun entry(): NewsAlert? {
        val time = time ?: return null
        return NewsAlert(
            id = idPrefix + day, category = AlertCategory.WEATHER, time = time, label = "Forecast", title = headline,
            summary = summary, source = sender, sourceURL = url, isBreaking = false, isUpdate = false, day = day,
            tag = NewsAlert.Tag.FORECAST, icon = icon, forecast = this,
        )
    }

    /** `{ day: [entry] }`, like the timeline's other extras. */
    fun entriesByDay(): Map<String, List<NewsAlert>> = entry()?.let { mapOf(day to listOf(it)) }.orEmpty()

    companion object {
        /** Saved forecasts, and the forecast notification's `alertId`, are recognized by their ID ("forecast-2026-11-09"). */
        const val idPrefix = "forecast-"

        /** Credited on the forecast screen when the document names no sender. */
        const val source = "National Weather Service"

        /** The one page the forecast is counted as in the statistics, every day (storyView in analytics.js). */
        const val screenName = "Morning forecast"

        /** Null without a day or a headline. `postedAt` must already be converted from a Firestore timestamp. */
        fun fromFields(fields: Map<String, Any?>): Forecast? {
            val day = Fields.text(fields["day"]) ?: return null
            val headline = Fields.text(fields["headline"]) ?: return null
            return Forecast(
                day = day, headline = headline,
                postedAt = Fields.anyDate(fields["postedAt"]),
                short = Fields.text(fields["short"]),
                summary = Fields.text(fields["summary"]) ?: "",
                tonight = Fields.text(fields["tonight"]),
                high = Fields.int(fields["high"]), low = Fields.int(fields["low"]),
                icon = NewsAlert.Icon.forSky(Fields.text(fields["icon"])),
                precipKind = Fields.text(fields["precipKind"]) ?: "Rain",
                precipChance = Fields.int(fields["precipChance"]) ?: 0,
                wind = Fields.text(fields["wind"]),
                sunrise = Fields.text(fields["sunrise"]), sunset = Fields.text(fields["sunset"]),
                parts = Fields.maps(fields["parts"]).mapNotNull { part ->
                    val label = Fields.text(part["label"]) ?: return@mapNotNull null
                    Part(label, Fields.int(part["tempF"]), Fields.int(part["precipChance"]) ?: 0, NewsAlert.Icon.forSky(Fields.text(part["icon"])))
                }.take(4),
                url = Fields.webURL(fields["url"]),
                sender = Fields.text(fields["sender"]) ?: source,
            )
        }
    }
}
