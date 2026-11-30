package com.tms.spokanenewsalerts.model

import java.time.Duration
import java.time.Instant
import java.util.Locale

/** `meta/conditions`, published by the PC from the National Weather Service and Open-Meteo. */
data class Conditions(
    val tempF: Double?,
    val aqi: Int?,
    val aqiLabel: String? = null,
    /** "Mostly clear" (the airport observation's text; often empty) */
    val sky: String? = null,
    /** The current weather as a WMO code (Open-Meteo), for the weather icon. */
    val skyCode: Int? = null,
    /** Whether it is daytime in Spokane, from the same source. */
    val isDay: Boolean? = null,
    /** "Low 38° tonight" */
    val lowNote: String? = null,
    val updatedAt: Instant? = null,
    /**
     * Spokane average prices in dollars (4.85), and the page they come from. The PC drops all three
     * when it has nothing younger than two days.
     */
    val gasRegular: Double? = null,
    val gasDiesel: Double? = null,
    val gasURL: String? = null,
    /**
     * The pages the temperature and the AQI open (`weatherUrl`, `aqiUrl`): the National Weather
     * Service's forecast for downtown Spokane and AirNow's Spokane page. The PC sends each only
     * with its value; until it does, the same pages are used (as on the site).
     */
    val weatherURL: String? = null,
    val aqiURL: String? = null,
) {
    /** Gas prices as shown: "$4.85", diesel when there is one, and the page they link to. */
    data class Gas(val regular: String, val diesel: String?, val url: String)

    /** Where tapping the temperature goes; the link is the source's credit. */
    val weatherLink: String get() = weatherURL ?: fallbackWeatherURL

    /** Where tapping the AQI goes. */
    val aqiLink: String get() = aqiURL ?: fallbackAQIURL

    /** The site hides conditions that are missing a timestamp or more than 3 hours old. */
    fun isFresh(now: Instant = Instant.now()): Boolean {
        val updatedAt = updatedAt ?: return false
        return Duration.between(updatedAt, now) < Duration.ofHours(3)
    }

    /** The weather icon's name ("wx-clear"): from the weather code when there is one, otherwise from the sky text. */
    fun skySymbol(at: Instant = Instant.now()): String? {
        if (skyCode != null) {
            SkyIcon.symbolForCode(skyCode, isDay ?: SpokaneSun.isDaylight(at))?.let { return it }
        }
        return SkyIcon.symbol(sky, at)
    }

    /** "54°" */
    val temperature: String? get() = tempF?.let { "${Fields.rounded(it)}°" }

    /** Gas prices are shown only with the page they came from, which is their credit (never named in text). */
    val gas: Gas?
        get() {
            val regular = gasRegular ?: return null
            val url = gasURL ?: return null
            return Gas(dollars(regular), gasDiesel?.let(::dollars), url)
        }

    companion object {
        const val fallbackWeatherURL = "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260"
        const val fallbackAQIURL = "https://www.airnow.gov/?city=Spokane&state=WA&country=USA"

        /** The icons beside the AQI and the gas prices; the UI maps the names to drawables. */
        const val airIconName = "cond-air"
        const val gasIconName = "cond-gas"

        /** Firestore timestamps must already be converted. Null when there is neither a temperature nor an AQI. */
        fun fromFields(fields: Map<String, Any?>): Conditions? {
            val conditions = Conditions(
                tempF = Fields.double(fields["tempF"]),
                aqi = Fields.int(fields["aqi"]),
                aqiLabel = fields["aqiLabel"] as? String,
                sky = (fields["sky"] as? String)?.takeIf { it.isNotEmpty() },
                skyCode = Fields.int(fields["skyCode"]),
                isDay = fields["isDay"] as? Boolean,
                lowNote = (fields["lowNote"] as? String)?.takeIf { it.isNotEmpty() },
                updatedAt = Fields.date(fields["updatedAt"]),
                gasRegular = Fields.double(fields["gasRegular"]),
                gasDiesel = Fields.double(fields["gasDiesel"]),
                gasURL = Fields.webURL(fields["gasUrl"], anyCase = false),
                weatherURL = Fields.webURL(fields["weatherUrl"], anyCase = false),
                aqiURL = Fields.webURL(fields["aqiUrl"], anyCase = false),
            )
            return if (conditions.tempF == null && conditions.aqi == null) null else conditions
        }

        /** "$4.85" */
        fun dollars(value: Double): String = String.format(Locale.US, "$%.2f", value)
    }
}
