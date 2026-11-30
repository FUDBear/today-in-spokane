package com.tms.spokanenewsalerts.model

import java.net.URI
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyIconTests {
    private fun at(iso: String): Instant = SpokaneTime.parseISO(iso)!!

    @Test fun nwsSkyTextBecomesASymbol() {
        val noon = at("2026-10-20T12:00:00-07:00")
        val cases: List<Pair<String?, String?>> = listOf(
            "Clear" to "wx-clear", "Sunny" to "wx-clear", "Fair" to "wx-clear",
            "Partly Cloudy" to "wx-partly", "Mostly clear" to "wx-partly",
            "Mostly Cloudy" to "wx-cloudy", "Cloudy" to "wx-cloudy", "Overcast" to "wx-cloudy",
            "Light Rain" to "wx-rain", "Rain Showers" to "wx-rain", "Heavy Rain" to "wx-heavy-rain",
            "Light Drizzle" to "wx-drizzle", "Light Snow" to "wx-snow", "Freezing Rain" to "wx-sleet",
            "Thunderstorms and Rain" to "wx-storm", "Fog/Mist" to "wx-fog", "Smoke" to "wx-smoke",
            "Haze" to "wx-haze", "Windy" to "wx-wind",
            "Something new" to null, "" to null, null to null,
        )
        for ((sky, symbol) in cases) {
            assertEquals(sky ?: "null", symbol, SkyIcon.symbol(sky, at = noon))
        }
    }

    @Test fun nightUsesTheMoon() {
        val night = at("2026-10-20T22:30:00-07:00")
        assertEquals("wx-clear-night", SkyIcon.symbol("Clear", at = night))
        assertEquals("wx-partly-night", SkyIcon.symbol("Partly Cloudy", at = night))
        assertEquals("wx-rain", SkyIcon.symbol("Light Rain", at = night))
        assertEquals("no sun or moon to show", "wx-cloudy", SkyIcon.symbol("Cloudy", at = night))
    }

    @Test fun spokaneSunriseAndSunset() {
        // Oct 20, 2026 in Spokane: sunrise about 7:15 AM, sunset about 5:55 PM (PDT). The icon only
        // needs day or night, so a quarter hour either way is fine.
        val quarterHour = 15 * 60.0
        val (rise, set) = SpokaneSun.sunriseAndSunset(at("2026-10-20T12:00:00-07:00"))!!
        assertEquals(at("2026-10-20T07:15:00-07:00").epochSecond.toDouble(), rise.epochSecond.toDouble(), quarterHour)
        assertEquals(at("2026-10-20T17:55:00-07:00").epochSecond.toDouble(), set.epochSecond.toDouble(), quarterHour)
        assertFalse(SpokaneSun.isDaylight(at("2026-10-20T06:30:00-07:00")))
        assertTrue(SpokaneSun.isDaylight(at("2026-10-20T08:00:00-07:00")))
        assertFalse("after sunset, past midnight UTC", SpokaneSun.isDaylight(at("2026-10-20T19:00:00-07:00")))
        // Midsummer: sunrise about 4:55 AM, sunset about 8:55 PM.
        val (juneRise, juneSet) = SpokaneSun.sunriseAndSunset(at("2026-06-21T12:00:00-07:00"))!!
        assertEquals(at("2026-06-21T04:55:00-07:00").epochSecond.toDouble(), juneRise.epochSecond.toDouble(), quarterHour)
        assertEquals(at("2026-06-21T20:55:00-07:00").epochSecond.toDouble(), juneSet.epochSecond.toDouble(), quarterHour)
    }

    // SkyCodeTests

    @Test fun weatherCodesBecomeSymbols() {
        assertEquals("wx-clear", SkyIcon.symbolForCode(0, isDay = true))
        assertEquals("wx-clear-night", SkyIcon.symbolForCode(0, isDay = false))
        assertEquals("wx-partly", SkyIcon.symbolForCode(2, isDay = true))
        assertEquals("wx-cloudy", SkyIcon.symbolForCode(3, isDay = true))
        assertEquals("wx-fog", SkyIcon.symbolForCode(45, isDay = true))
        assertEquals("wx-rain", SkyIcon.symbolForCode(61, isDay = false))
        assertEquals("wx-heavy-rain", SkyIcon.symbolForCode(65, isDay = true))
        assertEquals("wx-sleet", SkyIcon.symbolForCode(66, isDay = true))
        assertEquals("wx-snow", SkyIcon.symbolForCode(73, isDay = true))
        assertEquals("wx-storm", SkyIcon.symbolForCode(95, isDay = true))
        assertNull(SkyIcon.symbolForCode(42, isDay = true))
    }

    @Test fun theCodeWinsAndTheTextIsTheFallback() {
        val fromCode = Conditions.fromFields(mapOf("tempF" to 57, "sky" to "", "skyCode" to 0L, "isDay" to true))
        assertEquals("the observation text is often empty", "wx-clear", fromCode?.skySymbol())
        val fromText = Conditions.fromFields(mapOf("tempF" to 57, "sky" to "Light Snow"))
        assertEquals("older documents without a code still get an icon", "wx-snow", fromText?.skySymbol())
        assertNull("nothing to go on: no icon", Conditions.fromFields(mapOf("tempF" to 57))?.skySymbol())
    }

    // ConditionsLinksTests. Sections 9l and 9m: the weather and the AQI open their sources; the sky icon follows the site.

    @Test fun linksFromTheDocument() {
        val conditions = Conditions.fromFields(mapOf(
            "tempF" to 54, "aqi" to 22,
            "weatherUrl" to "https://forecast.weather.gov/MapClick.php?lat=1&lon=2",
            "aqiUrl" to "https://www.airnow.gov/?city=X",
        ))!!
        assertEquals("https://forecast.weather.gov/MapClick.php?lat=1&lon=2", conditions.weatherLink)
        assertEquals("https://www.airnow.gov/?city=X", conditions.aqiLink)
    }

    /** Until the PC restarts the links are missing; the site falls back to the same two pages. */
    @Test fun fallbackPages() {
        val conditions = Conditions.fromFields(mapOf("tempF" to 54, "aqi" to 22))!!
        assertEquals(Conditions.fallbackWeatherURL, conditions.weatherLink)
        assertEquals(Conditions.fallbackAQIURL, conditions.aqiLink)
        assertEquals("forecast.weather.gov", URI(Conditions.fallbackWeatherURL).host)
        assertEquals("www.airnow.gov", URI(Conditions.fallbackAQIURL).host)
    }

    @Test fun onlyWebLinks() {
        val conditions = Conditions.fromFields(mapOf("tempF" to 54, "weatherUrl" to "javascript:alert(1)", "aqiUrl" to 7))!!
        assertEquals(Conditions.fallbackWeatherURL, conditions.weatherLink)
        assertEquals(Conditions.fallbackAQIURL, conditions.aqiLink)
    }

    /** The site's skyIcon: "mainly clear" (code 1) is clear, not partly cloudy. */
    @Test fun mainlyClearIsClear() {
        assertEquals("wx-clear", SkyIcon.symbolForCode(1, isDay = true))
        assertEquals("wx-clear-night", SkyIcon.symbolForCode(1, isDay = false))
    }

    /** iOS checks the two images exist; here the model names them and the UI maps the names to drawables. */
    @Test fun newIconsAreNamed() {
        assertEquals("cond-air", Conditions.airIconName)
        assertEquals("cond-gas", Conditions.gasIconName)
    }

    // GasPriceTests. Section 9h: gas prices next to AQI, from meta/conditions.

    @Test fun pricesAndTheirPage() {
        val conditions = Conditions.fromFields(mapOf(
            "tempF" to 43, "aqi" to 64, "gasRegular" to 4.85, "gasDiesel" to 7.18, "gasUrl" to "https://example.com/wa",
        ))!!
        val gas = conditions.gas!!
        assertEquals("$4.85", gas.regular)
        assertEquals("$7.18", gas.diesel)
        assertEquals("https://example.com/wa", gas.url)
    }

    /** Two decimals always: 4.8 is "$4.80". */
    @Test fun twoDecimals() {
        assertEquals("$4.80", Conditions.dollars(4.8))
        assertEquals("$5.00", Conditions.dollars(5.0))
    }

    /** The PC drops the fields when its prices are older than two days: show nothing. */
    @Test fun nothingWithoutPrices() {
        assertNull(Conditions.fromFields(mapOf("tempF" to 43))!!.gas)
        assertNull("neither a temperature nor an AQI: nothing to show", Conditions.fromFields(mapOf("sky" to "Clear")))
    }

    /** The link is the credit, so no link means no price; diesel is optional. */
    @Test fun needsTheSourcePage() {
        assertNull(Conditions.fromFields(mapOf("tempF" to 43, "gasRegular" to 4.85))!!.gas)
        assertNull(Conditions.fromFields(mapOf("tempF" to 43, "gasRegular" to 4.85, "gasUrl" to "javascript:alert(1)"))!!.gas)
        val regularOnly = Conditions.fromFields(mapOf("tempF" to 43, "gasRegular" to 4.85, "gasUrl" to "https://example.com"))!!.gas!!
        assertNull(regularOnly.diesel)
    }
}
