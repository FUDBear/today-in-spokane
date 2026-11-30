package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The website's `forecastByDay` (site/src/data.js) and ForecastChips / ForecastDetail (App.jsx): `meta/forecast` as a Weather entry. */
class ForecastTests {
    private val posted = SpokaneTime.parseISO("2026-11-09T06:00:00-08:00")!!

    private val fields = mapOf(
        "day" to "2026-11-09", "postedAt" to posted, "headline" to "Rain likely; high 47°", "short" to "Rain likely",
        "summary" to "Rain likely, mainly after 2pm. Cloudy, with a high near 47.",
        "tonight" to "Rain likely before 11pm. Mostly cloudy, with a low around 33.", "tonightShort" to "Rain likely, then mostly cloudy, low 33°",
        "high" to 47L, "low" to 33L, "icon" to "skyRain", "precipKind" to "Rain", "precipChance" to 70L, "wind" to "S 5–10 mph",
        "sunrise" to "6:53 AM", "sunset" to "4:16 PM",
        "parts" to listOf(
            mapOf("label" to "Morning", "tempF" to 36L, "precipChance" to 5L, "icon" to "skyCloudy"),
            mapOf("label" to "Afternoon", "tempF" to 46L, "precipChance" to 70L, "icon" to "skyRain"),
            mapOf("label" to "Evening", "tempF" to 41L, "precipChance" to 80L, "icon" to "skyRain"),
            mapOf("label" to "Overnight", "tempF" to 34L, "precipChance" to 40L, "icon" to "skyPartlyNight"),
        ),
        "url" to "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260", "sender" to "National Weather Service",
    )
    private val forecast = Forecast.fromFields(fields)!!

    @Test fun itIsAWeatherEntryOnItsDay() {
        val entry = forecast.entriesByDay().getValue("2026-11-09").single()
        assertEquals("forecast-2026-11-09", entry.id)
        assertEquals(AlertCategory.WEATHER, entry.category)
        assertEquals(NewsAlert.Tag.FORECAST, entry.tag)
        assertEquals(NewsAlert.Icon.RAIN, entry.icon)
        assertEquals("Rain likely; high 47°", entry.title)
        assertEquals(posted, entry.time)
        assertEquals("Rain likely, mainly after 2pm. Cloudy, with a high near 47.", entry.summary)
        assertEquals("https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260", entry.sourceURL)
        assertEquals(forecast, entry.forecast)
        assertFalse(entry.isBreaking)
        assertFalse("no NWS tag beside the meta line", entry.tag!!.showsPill)
    }

    @Test fun itsMetaLineSaysTodayOnlyOnItsDay() {
        val entry = forecast.entry()!!
        assertEquals("6:00 · TODAY'S FORECAST", entry.metaLine(posted.plusSeconds(3600)))
        assertTrue(entry.metaLine(posted.plusSeconds(26 * 3600)).endsWith(" · 6:00 · FORECAST"))
    }

    @Test fun theRowsQuickFacts() {
        assertEquals(listOf("47° / 33°", "RAIN 70%", "WIND S 5–10"), forecast.chips)
        assertEquals("no low yet", listOf("HIGH 47°", "RAIN 70%", "WIND S 5–10"), forecast.copy(low = null).chips)
        assertEquals("a small chance of rain is left off", listOf("47° / 33°"), forecast.copy(precipChance = 15, wind = null).chips)
        assertEquals(listOf("47° / 33°", "SNOW 20%"), forecast.copy(precipKind = "Snow", precipChance = 20, wind = null).chips)
    }

    @Test fun theScreensNumbers() {
        assertEquals(
            listOf("RAIN" to "70% chance", "WIND" to "S 5–10 mph", "SUNRISE" to "6:53 AM", "SUNSET" to "4:16 PM"),
            forecast.facts,
        )
        assertEquals(listOf("SNOW" to "None expected"), forecast.copy(precipKind = "Snow", precipChance = 5, wind = null, sunrise = null, sunset = null).facts)
        assertEquals("HIGH · LOW", forecast.temperatureLabel)
        assertEquals("HIGH", forecast.copy(low = null).temperatureLabel)
        assertEquals(listOf("Morning", "Afternoon", "Evening", "Overnight"), forecast.parts.map { it.label })
        assertEquals(listOf("–", "70%", "80%", "40%"), forecast.parts.map { it.chance })
        assertEquals(listOf(36, 46, 41, 34), forecast.parts.map { it.tempF })
        assertEquals(NewsAlert.Icon.CLOUDY, forecast.parts.first().icon)
        assertEquals(NewsAlert.Icon.PARTLY_NIGHT, forecast.parts.last().icon)
    }

    @Test fun everySkyNameHasAnIcon() {
        val names = listOf("skyClear", "skyClearNight", "skyPartly", "skyPartlyNight", "skyCloudy", "skyFog", "skyDrizzle", "skyRain", "skySleet", "skySnow", "skyStorm")
        assertEquals(names.size, names.mapNotNull { NewsAlert.Icon.forSky(it) }.toSet().size)
        assertNull("an unknown sky keeps the Weather icon", NewsAlert.Icon.forSky("skyAurora"))
        assertNull(NewsAlert.Icon.forSky(null))
    }

    @Test fun aThinDocumentStillShows() {
        val thin = Forecast.fromFields(mapOf("day" to "2026-11-09", "headline" to "Sunny; high 52°", "high" to 52L))!!
        val entry = thin.entry()!!
        assertEquals("6:00 AM on its day when the document doesn't say", posted, entry.time)
        assertNull(entry.icon)
        assertEquals(listOf("HIGH 52°"), thin.chips)
        assertEquals(listOf("RAIN" to "None expected"), thin.facts)
        assertEquals("National Weather Service", thin.sender)
        assertTrue(thin.parts.isEmpty())
        assertNull("no day", Forecast.fromFields(fields - "day"))
        assertNull("no headline", Forecast.fromFields(fields - "headline"))
        assertNull("nothing posted yet", Forecast.fromFields(emptyMap()))
        assertNull("an unreadable day has no entry", Forecast.fromFields(fields - "postedAt" + ("day" to "someday"))!!.entry())
    }

    @Test fun aSavedForecastKeepsItsNameButNotItsNumbers() {
        val saved = NewsAlert.fromSavedFields(forecast.entry()!!.savedFields)!!
        assertEquals(AlertCategory.WEATHER, saved.category)
        assertEquals(NewsAlert.Tag.FORECAST, saved.tag)
        assertNull(saved.forecast)
        assertEquals("NOV 9 · 6:00 · FORECAST", saved.metaLine(posted.plusSeconds(5 * 86400)))
        assertEquals("Rain likely; high 47°", saved.title)
    }

    @Test fun theMorningForecastSwitchHidesOnlyTheForecast() {
        val entry = forecast.entry()!!
        val alert = entry.copy(id = "nws-1", tag = NewsAlert.Tag.NWS, forecast = null)
        assertTrue(DisplayPrefs.default.wants(entry))
        assertTrue(DisplayPrefs.default.showsForecast)
        val off = DisplayPrefs.default.showingForecast(false)
        assertFalse(off.wants(entry))
        assertTrue("weather alerts stay", off.wants(alert))
        assertEquals(false, off.fields["forecast"])
        assertFalse(DisplayPrefs.fromFields(off.fields).forecast)
        assertTrue("on unless turned off", DisplayPrefs.fromFields(emptyMap()).forecast)
        // With Weather hidden the switch reads off; turning it on shows Weather again, as on the site.
        val noWeather = DisplayPrefs.default.copy(categories = mapOf("weather" to false))
        assertFalse(noWeather.showsForecast)
        assertFalse(noWeather.wants(entry))
        assertTrue(noWeather.showingForecast(true).wants(entry))
    }

    @Test fun itsNotificationAndStatistics() {
        assertEquals(
            NotificationTap.Alert("forecast-2026-11-09"),
            NotificationTap.from(mapOf("type" to "forecast", "day" to "2026-11-09", "alertId" to "forecast-2026-11-09"), title = "Rain likely · 47° / 33°"),
        )
        val entry = forecast.entry()!!
        assertEquals("forecast", ReaderEvents.storyType(entry))
        assertEquals("one page every day, not a new headline each morning", "Morning forecast", ReaderEvents.screenName(entry))
        assertEquals("Rain likely; high 47°", ReaderEvents.screenName(entry.copy(tag = null)))
        assertTrue(AlertPreferences().topics().contains("forecast"))
        assertFalse(AlertPreferences(forecastOn = false).topics().contains("forecast"))
        assertTrue("turning it off unfollows the topic", PushTopics.changes(AlertPreferences(forecastOn = false).topics(), emptySet()).unfollow.contains("forecast"))
    }
}
