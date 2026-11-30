package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The website's `sportIcon` (site/src/categories.js): the icon is picked from the sport's name, first match wins. */
class SportIconTests {
    @Test fun theIconComesFromTheSportsName() {
        assertEquals(NewsAlert.Icon.BASKETBALL, NewsAlert.Icon.forSport("Men's Basketball"))
        assertEquals(NewsAlert.Icon.FOOTBALL, NewsAlert.Icon.forSport("College Football"))
        assertEquals(NewsAlert.Icon.FOOTBALL, NewsAlert.Icon.forSport("Flag Football"))
        assertEquals(NewsAlert.Icon.SOCCER, NewsAlert.Icon.forSport("Pro Soccer"))
        assertEquals(NewsAlert.Icon.SWIMMING, NewsAlert.Icon.forSport("Girls Swim & Dive"))
        assertEquals(NewsAlert.Icon.TRACK, NewsAlert.Icon.forSport("Track & Field"))
        assertEquals(NewsAlert.Icon.CHEER, NewsAlert.Icon.forSport("CHEERLEADING"))
    }

    @Test fun theFirstMatchWins() {
        assertEquals("softball is tried before baseball", NewsAlert.Icon.SOFTBALL, NewsAlert.Icon.forSport("Slowpitch Softball"))
        assertEquals("cross country is tried before track", NewsAlert.Icon.CROSS_COUNTRY, NewsAlert.Icon.forSport("Cross Country / Track"))
    }

    @Test fun noSportOrAnUnknownOneUsesTheCategorysIcon() {
        assertNull(NewsAlert.Icon.forSport(""))
        assertNull(NewsAlert.Icon.forSport("  "))
        assertNull(NewsAlert.Icon.forSport("Debate"))
        assertNull("lightning and congestion are not sports", NewsAlert.Icon.forSport("lightning congestion"))
    }

    @Test fun aFinalScoreShowsItsSportOnTheSportsColour() {
        val entry = FinalScore("401", "Men's Basketball", SpokaneTime.parseISO("2026-11-10T21:14:00-08:00")!!, "No. 8 Gonzaga beats Portland 88-62").timelineEntry
        assertEquals(AlertCategory.SPORTS, entry.category)
        assertEquals(NewsAlert.Icon.BASKETBALL, entry.icon)
        assertNull(FinalScore("402", "", entry.time, "A final with no sport").timelineEntry.icon)
    }
}
