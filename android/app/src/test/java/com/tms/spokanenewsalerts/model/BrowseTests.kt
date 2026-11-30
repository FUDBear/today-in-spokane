package com.tms.spokanenewsalerts.model

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseTests {
    private fun alert(id: String, category: AlertCategory, title: String, location: String? = null) =
        NewsAlert(id = id, category = category, time = Instant.now(), label = category.label, title = title, location = location)

    @Test fun categoryAndSearchFilterAlerts() {
        var browse = BrowseState()
        val fire = alert("1", AlertCategory.FIRE, title = "Brush fire near Indian Canyon")
        val crash = alert("2", AlertCategory.TRAFFIC, title = "I-90 blocked", location = "Division Street, Spokane")

        assertTrue(browse.matches(fire) && browse.matches(crash))
        assertFalse(browse.isFilteringAlerts)

        browse = browse.copy(category = AlertCategory.TRAFFIC.rawValue)
        assertFalse(browse.matches(fire))
        assertTrue(browse.matches(crash))
        assertEquals(" · TRAFFIC", browse.categorySuffix)

        browse = browse.copy(category = BrowseState.all, query = "  DIVISION ", isSearching = true)
        assertFalse(browse.matches(fire))
        assertTrue("search covers the place", browse.matches(crash))
        assertTrue(browse.isFilteringAlerts)

        browse = browse.endSearch()
        assertEquals("", browse.query)
        assertFalse(browse.isSearching)
    }

    @Test fun categoryFilterCounts() {
        val items = FilterItem.categories(listOf(
            alert("1", AlertCategory.FIRE, title = "a"), alert("2", AlertCategory.FIRE, title = "b"),
            alert("3", AlertCategory.CRIME, title = "c"),
        ))
        assertEquals(AlertCategory.entries.map { it.rawValue }, items.map { it.key })
        assertEquals(2, items.first { it.key == "fire" }.count)
        assertEquals(1, items.first { it.key == "crime" }.count)
        assertEquals(0, items.first { it.key == "weather" }.count)
    }

    @Test fun roadSearchCoversRoadNames() {
        val road = RoadAlert(id = "1", source = RoadAlert.Source.WSDOT, text = "Lane closed near Fairchild.",
                             impact = RoadAlert.Impact.MEDIUM, roads = listOf("US 2"))
        assertTrue(road.matches("us 2"))
        assertTrue(road.matches("fairchild"))
        assertFalse(road.matches("i-90"))
        assertTrue(road.matches(""))
    }

    @Test fun conditionsGoStaleAfterThreeHours() {
        val now = Instant.now()
        assertTrue(Conditions(tempF = 54.0, aqi = 40, updatedAt = now.minusSeconds(2 * 3600)).isFresh(now))
        assertFalse(Conditions(tempF = 54.0, aqi = 40, updatedAt = now.minusSeconds(4 * 3600)).isFresh(now))
        assertFalse("no timestamp means not shown, as on the site", Conditions(tempF = 54.0, aqi = 40).isFresh(now))
    }

    @Test fun conditionsReadSkyAndLow() {
        val conditions = Conditions.fromFields(mapOf(
            "tempF" to 54L, "aqi" to 45L, "aqiLabel" to "Good", "sky" to "Mostly clear", "lowNote" to "Low 38° tonight",
            "updatedAt" to Instant.now(),
        ))!!
        assertEquals("54°", conditions.temperature)
        assertEquals("Mostly clear", conditions.sky)
        assertEquals("Low 38° tonight", conditions.lowNote)
        assertTrue(conditions.isFresh())
        assertEquals("53.5 rounds up", "54°", Conditions(tempF = 53.5, aqi = null).temperature)
    }

    @Test fun earlierDayHeadings() {
        val today = SpokaneTime.startOfDay(Instant.ofEpochSecond(1_791_991_505)) // Oct 14 2026
        val yesterday = SpokaneTime.addingDays(-1, today)
        val twoDaysAgo = SpokaneTime.addingDays(-2, today)
        assertEquals("YESTERDAY", TimelineFeed.heading(yesterday, today))
        assertEquals("MONDAY, OCTOBER 12", TimelineFeed.heading(twoDaysAgo, today))
        assertEquals(listOf(yesterday, twoDaysAgo), DayAlerts.earlierDays(today, extraDays = 1))
    }
}
