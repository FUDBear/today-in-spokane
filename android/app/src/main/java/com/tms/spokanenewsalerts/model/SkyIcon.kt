package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * The app's own line weather icon (wx-*) for the sky the PC reports (`meta/conditions.sky`, the
 * National Weather Service's observation text such as "Partly Cloudy", "Light Rain" or "Fog/Mist"),
 * with night versions after sunset in Spokane. Names are returned; the UI maps them to drawables.
 */
object SkyIcon {
    /** The icon for a WMO 4677 weather code (Open-Meteo's `weather_code`), or null for an unknown code. */
    fun symbolForCode(code: Int, isDay: Boolean): String? = when (code) {
        0, 1 -> if (isDay) "wx-clear" else "wx-clear-night"   // clear, mainly clear (the site's skyIcon)
        2 -> if (isDay) "wx-partly" else "wx-partly-night"
        3 -> "wx-cloudy"
        45, 48 -> "wx-fog"
        51, 53, 55 -> "wx-drizzle"
        56, 57, 66, 67 -> "wx-sleet"
        61, 63, 80, 81 -> "wx-rain"
        65, 82 -> "wx-heavy-rain"
        71, 73, 75, 77, 85, 86 -> "wx-snow"
        95, 96, 99 -> "wx-storm"
        else -> null
    }

    /** The icon's name, or null when the text isn't recognized (no icon rather than a wrong one). */
    fun symbol(sky: String?, at: Instant = Instant.now()): String? {
        val text = sky?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val night = !SpokaneSun.isDaylight(at)
        fun has(vararg words: String) = words.any { text.contains(it) }

        if (has("thunder", "t-storm", "tstorm")) return "wx-storm"
        if (has("freezing", "sleet", "ice pellets", "hail")) return "wx-sleet"
        if (has("snow", "flurr", "blizzard")) return "wx-snow"
        if (has("drizzle")) return "wx-drizzle"
        if (has("heavy rain")) return "wx-heavy-rain"
        if (has("rain", "shower")) return "wx-rain"
        if (has("fog", "mist")) return "wx-fog"
        if (has("smoke")) return "wx-smoke"
        if (has("haze")) return "wx-haze"
        if (has("dust", "sand")) return "wx-haze"
        if (has("mostly cloudy", "overcast") || text == "cloudy") return "wx-cloudy"
        if (has("partly", "mostly clear", "mostly sunny", "few clouds")) return if (night) "wx-partly-night" else "wx-partly"
        if (has("clear", "sunny", "fair")) return if (night) "wx-clear-night" else "wx-clear"
        if (has("wind", "breez")) return "wx-wind"
        if (has("cloud")) return "wx-cloudy"
        return null
    }
}

/** Sunrise and sunset in Spokane (NOAA's general solar position formulas, good to a minute or two). */
object SpokaneSun {
    const val latitude = 47.6588
    const val longitude = -117.4260

    fun isDaylight(at: Instant): Boolean {
        val (rise, set) = sunriseAndSunset(at) ?: return true
        return at >= rise && at < set
    }

    /** Sunrise and sunset on the Spokane day containing `date`. */
    fun sunriseAndSunset(date: Instant): Pair<Instant, Instant>? {
        val local = SpokaneTime.localDate(date)
        val midnightUTC = local.atStartOfDay(ZoneOffset.UTC).toInstant()
        val dayOfYear = local.dayOfYear

        val gamma = 2 * PI / 365 * (dayOfYear - 1)
        val equationOfTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
            0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        val declination = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val lat = latitude * PI / 180
        val cosHourAngle = cos(90.833 * PI / 180) / (cos(lat) * cos(declination)) - tan(lat) * tan(declination)
        if (cosHourAngle < -1 || cosHourAngle > 1) return null
        val hourAngle = acos(cosHourAngle) * 180 / PI
        // Minutes after midnight UTC of Spokane's date (sunset can run past 24 hours, into the next UTC day).
        val sunrise = 720 - 4 * (longitude + hourAngle) - equationOfTime
        val sunset = 720 - 4 * (longitude - hourAngle) - equationOfTime
        return midnightUTC.plusMillis(Math.round(sunrise * 60_000)) to midnightUTC.plusMillis(Math.round(sunset * 60_000))
    }
}
