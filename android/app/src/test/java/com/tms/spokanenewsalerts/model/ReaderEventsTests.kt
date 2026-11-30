package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The website's site/src/analytics.js: the same names and values, so web and app add up in one report. */
class ReaderEventsTests {
    private val time = SpokaneTime.parseISO("2026-11-11T16:51:00-08:00")!!

    private fun alert(tag: NewsAlert.Tag? = null, breaking: Boolean = false, update: Boolean? = null) = NewsAlert(
        id = "abc123", category = AlertCategory.TRAFFIC, time = time, label = "Traffic", title = "Crash closes Division Street",
        isBreaking = breaking, isUpdate = update, tag = tag,
    )

    @Test fun everyStoryEventCarriesTheStory() {
        assertEquals(
            mapOf(
                "story_id" to "abc123", "story_headline" to "Crash closes Division Street", "story_category" to "traffic",
                "story_type" to "story", "story_day" to "2026-11-11", "breaking" to "yes", "update" to "no",
            ),
            ReaderEvents.storyParams(alert(breaking = true)),
        )
        assertEquals("yes", ReaderEvents.storyParams(alert(update = true))["update"])
        assertEquals("the day it was read from wins", "2026-11-10", ReaderEvents.storyParams(alert().copy(day = "2026-11-10"))["story_day"])
    }

    @Test fun storyTypesMatchTheWebsites() {
        assertEquals("story", ReaderEvents.storyType(alert()))
        assertEquals("scanner", ReaderEvents.storyType(alert(NewsAlert.Tag.SCANNER)))
        assertEquals("weather_alert", ReaderEvents.storyType(alert(NewsAlert.Tag.NWS)))
        assertEquals("traffic_flow", ReaderEvents.storyType(alert(NewsAlert.Tag.FLOW)))
        assertEquals("school", ReaderEvents.storyType(alert(NewsAlert.Tag.SCHOOL)))
        assertEquals("school_lunch", ReaderEvents.storyType(alert(NewsAlert.Tag.LUNCH)))
        assertEquals("final_score", ReaderEvents.storyType(alert(NewsAlert.Tag.SCORE)))
    }

    @Test fun emptyValuesAreLeftOutAndLongOnesCut() {
        val cleaned = ReaderEvents.clean(mapOf("a" to "x".repeat(150), "b" to "", "c" to null, "d" to "kept"))
        assertEquals(setOf("a", "d"), cleaned.keys)
        assertEquals(100, cleaned["a"]!!.length)
    }

    @Test fun searchWordsAreTidiedBeforeTheyAreSent() {
        assertEquals("division street", ReaderEvents.cleanSearch("  Division   STREET "))
        assertEquals(60, ReaderEvents.cleanSearch("a".repeat(80))!!.length)
        assertNull("too short to mean anything", ReaderEvents.cleanSearch("i9"))
        assertEquals("a highway number is fine", "us 195", ReaderEvents.cleanSearch("US 195"))
    }

    @Test fun searchesThatCouldIdentifyAPersonAreNeverSent() {
        assertNull("an email address", ReaderEvents.cleanSearch("someone@example.com"))
        assertNull("a house number", ReaderEvents.cleanSearch("1500 North Ash"))
        assertNull("a phone number", ReaderEvents.cleanSearch("call 5551234"))
    }

    @Test fun aLinksDomainDropsWww() {
        assertEquals("airnow.gov", ReaderEvents.linkDomain("https://www.airnow.gov/?city=Spokane&state=WA"))
        assertEquals("forecast.weather.gov", ReaderEvents.linkDomain("https://forecast.weather.gov/MapClick.php?lat=47.6"))
        assertEquals("example.com", ReaderEvents.linkDomain("http://Example.com:8080"))
        assertNull(ReaderEvents.linkDomain("geo:47.6,-117.4"))
    }

    @Test fun theAppsOwnSiteIsNotAnOutsideLink() {
        assertTrue(ReaderEvents.isOwnSite(Backend.privacyURL))
        assertFalse(ReaderEvents.isOwnSite(Conditions.fallbackAQIURL))
    }

    @Test fun aLinksKindComesFromWhatItOpens() {
        val notices = listOf("https://wsdot.com/travel/real-time/alerts/123")
        assertEquals("weather", ReaderEvents.linkKind(Conditions.fallbackWeatherURL, null, notices))
        assertEquals("air_quality", ReaderEvents.linkKind(Conditions.fallbackAQIURL, null, notices))
        assertEquals("road_notice", ReaderEvents.linkKind(notices[0], null, notices))
        assertEquals("other", ReaderEvents.linkKind("https://example.com/", null, notices))
        assertEquals("school_menus", ReaderEvents.linkKind("https://www.spokaneschools.org/page/menus", null, notices, menus = "https://www.spokaneschools.org/page/menus"))
    }
}
