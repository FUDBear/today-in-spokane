package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The website's `nwsIcon` (site/src/categories.js): a weather alert's icon is picked from its event, first word found wins. */
class WeatherIconTests {
    private fun icon(event: String) = NewsAlert.Icon.forWeatherEvent(event)

    @Test fun theIconComesFromTheEvent() {
        assertEquals(NewsAlert.Icon.FOG, icon("Dense Fog Advisory"))
        assertEquals(NewsAlert.Icon.WIND, icon("Wind Advisory"))
        assertEquals(NewsAlert.Icon.WIND, icon("Blowing Dust Advisory"))
        assertEquals(NewsAlert.Icon.SNOW, icon("Winter Storm Watch"))
        assertEquals(NewsAlert.Icon.SNOW, icon("Blizzard Warning"))
        assertEquals(NewsAlert.Icon.SLEET, icon("Ice Storm Warning"))
        assertEquals(NewsAlert.Icon.THERMOMETER, icon("Extreme Cold Warning"))
        assertEquals(NewsAlert.Icon.THERMOMETER, icon("Frost Advisory"))
        assertEquals(NewsAlert.Icon.SUN, icon("Excessive Heat Warning"))
        assertEquals(NewsAlert.Icon.SMOKE, icon("Air Quality Alert"))
        assertEquals(NewsAlert.Icon.SMOKE, icon("Air Stagnation Advisory"))
        assertEquals(NewsAlert.Icon.FIRE, icon("Red Flag Warning"))
        assertEquals(NewsAlert.Icon.FIRE, icon("Fire Weather Watch"))
        assertEquals(NewsAlert.Icon.FLOOD, icon("Flash Flood Warning"))
        assertEquals(NewsAlert.Icon.FLOOD, icon("Hydrologic Outlook"))
        assertEquals(NewsAlert.Icon.STORM, icon("Severe Thunderstorm Warning"))
        assertEquals(NewsAlert.Icon.TORNADO, icon("Tornado Watch"))
    }

    @Test fun theFirstWordFoundWins() {
        assertEquals("freezing fog is fog", NewsAlert.Icon.FOG, icon("Freezing Fog Advisory"))
        assertEquals("wind chill is cold, not wind", NewsAlert.Icon.THERMOMETER, icon("Wind Chill Warning"))
        assertEquals("freezing rain is ice, not rain", NewsAlert.Icon.SLEET, icon("Freezing Rain Advisory"))
        assertEquals("a winter storm is snow, not a thunderstorm", NewsAlert.Icon.SNOW, icon("Winter Storm Warning"))
    }

    @Test fun anythingElseKeepsTheWeatherIcon() {
        assertNull(icon("Special Weather Statement"))
        assertNull(icon("Hazardous Weather Outlook"))
        assertNull(icon(""))
        assertNull("a sport is not weather", icon("Men's Basketball"))
    }

    @Test fun anAlertsEntryCarriesItsIconOnTheWeatherColour() {
        val sent = SpokaneTime.parseISO("2026-11-13T05:10:00-08:00")!!
        val entry = WeatherServiceAlert("nws-1", "Dense Fog Advisory", sent = sent).timelineEntry(sent)
        assertEquals(AlertCategory.WEATHER, entry.category)
        assertEquals(NewsAlert.Icon.FOG, entry.icon)
        assertNull(WeatherServiceAlert("nws-2", "Special Weather Statement", sent = sent).timelineEntry(sent).icon)
    }

    @Test fun aSavedAlertGetsItsIconBackFromItsHeadline() {
        val time = SpokaneTime.parseISO("2026-11-13T05:10:00-08:00")!!
        fun saved(headline: String) = NewsAlert.fromSavedFields(mapOf("id" to "nws-1", "headline" to headline, "time" to time, "category" to "weather"))!!
        assertEquals(NewsAlert.Icon.FOG, saved("Dense Fog Advisory until 10:00 AM").icon)
        assertEquals("the day it ends is not part of the event", NewsAlert.Icon.SNOW, saved("Winter Storm Watch until Wed 6:00 PM").icon)
        assertNull(saved("Special Weather Statement until Wed 6:00 PM").icon)
    }
}
