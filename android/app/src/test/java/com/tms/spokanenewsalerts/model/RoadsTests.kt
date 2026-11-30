package com.tms.spokanenewsalerts.model

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The road parts of the iOS RoadsAndScoresTests (shaped like roads.py / localroads.py output), and RoadPushTests. */
class RoadsTests {
    @Test fun decodesAWSDOTAlert() {
        val alert = RoadAlert.fromFields(mapOf(
            "id" to "abc", "source" to "WSDOT", "title" to "", "context" to "", "until" to "",
            "text" to "All lanes of westbound I-90 are closed at Sunset Hill.",
            "impact" to "high", "roads" to listOf("I-90"), "url" to "https://wsdot.wa.gov/",
            "updatedAt" to "2026-10-14T08:25:05-07:00",
        ))!!
        assertEquals(RoadAlert.Source.WSDOT, alert.source)
        assertNull(alert.title)
        assertNull(alert.context)
        assertNull(alert.until)
        assertEquals("HIGH IMPACT · I-90", alert.metaLine)
        assertEquals("WSDOT · UPDATED OCT 14", alert.sourceLine)
        assertEquals(Instant.ofEpochSecond(1_791_991_505), alert.updatedAt)
        assertEquals("https://wsdot.wa.gov/", alert.url)
    }

    @Test fun readsTheMapLocationWhenThereIsOne() {
        val pinned = RoadAlert.fromFields(mapOf("text" to "SR 27 closed.", "lat" to 47.68619, "lng" to -117.23967))!!
        assertEquals(RoadAlert.Location(latitude = 47.68619, longitude = -117.23967), pinned.location)
        assertNull(RoadAlert.fromFields(mapOf("text" to "City notice."))!!.location)
        assertNull(RoadAlert.fromFields(mapOf("text" to "No spot.", "lat" to 0, "lng" to 0))!!.location)
        assertNull(RoadAlert.fromFields(mapOf("text" to "Bad spot.", "lat" to "47.6", "lng" to -117.2))!!.location)
    }

    @Test fun alertsAtTheSameSpotSharePinAndTheSeriousOnesAreOnTop() {
        val sr27 = RoadAlert.Location(latitude = 47.68619, longitude = -117.23967)
        val i90 = RoadAlert.Location(latitude = 47.5923, longitude = -117.56012)
        val pins = RoadPin.pins(listOf(
            RoadAlert(id = "closure", source = RoadAlert.Source.WSDOT, text = "a", impact = RoadAlert.Impact.HIGH, roads = listOf("SR 27"), location = sr27),
            RoadAlert(id = "city", source = RoadAlert.Source.SPOKANE, text = "b", impact = RoadAlert.Impact.HIGH),
            RoadAlert(id = "work", source = RoadAlert.Source.WSDOT, text = "c", impact = RoadAlert.Impact.MEDIUM, roads = listOf("SR 27"), location = sr27),
            RoadAlert(id = "i90", source = RoadAlert.Source.WSDOT, text = "d", impact = RoadAlert.Impact.LOW, roads = listOf("I-90"), location = i90),
        ))
        assertEquals(listOf("I-90", "SR 27 · 2"), pins.map { it.label })               // the high-impact pin is drawn last
        assertEquals(listOf("closure", "work"), pins[1].alerts.map { it.id })
        assertEquals(RoadAlert.Impact.HIGH, pins[1].impact)
        // iOS builds an Apple Maps link here; the Android UI builds its own from these.
        assertEquals("47.5923,-117.56012", pins[0].id)
        assertEquals("I-90", pins[0].mapsQuery)
    }

    @Test fun cityNoticeWordingAndDates() {
        val alert = RoadAlert.fromFields(mapOf(
            "id" to "spokane-1", "source" to "City of Spokane", "title" to "Washington Street",
            "text" to "Washington Street is closed.", "impact" to "medium", "roads" to emptyList<String>(),
            "until" to "2026-10-16", "updatedAt" to "2026-10-12T12:00:00",
        ))!!
        assertEquals("MEDIUM IMPACT", alert.metaLine)
        assertEquals("CITY OF SPOKANE · UNTIL OCT 16 · WEEKLY NOTICE OF OCT 12", alert.sourceLine)
    }

    @Test fun unknownSourceFallsBackToWSDOTAndBlankTextIsDropped() {
        assertEquals(RoadAlert.Source.WSDOT, RoadAlert.fromFields(mapOf("text" to "Lane closed.", "source" to "Somewhere"))?.source)
        assertNull(RoadAlert.fromFields(mapOf("text" to "  ")))
    }

    @Test fun roadsSortNewestThenMostSerious() {
        val day = Instant.ofEpochSecond(1_791_991_505)
        val report = RoadsReport(listOf(
            RoadAlert(id = "old", source = RoadAlert.Source.WSDOT, text = "a", impact = RoadAlert.Impact.HIGH, updatedAt = day.minusSeconds(86_400)),
            RoadAlert(id = "low", source = RoadAlert.Source.WSDOT, text = "b", impact = RoadAlert.Impact.LOW, updatedAt = day),
            RoadAlert(id = "high", source = RoadAlert.Source.WSDOT, text = "c", impact = RoadAlert.Impact.HIGH, updatedAt = day),
        ), updatedAt = null)
        assertEquals(listOf("high", "low", "old"), report.alerts.map { it.id })
        assertEquals("3 ALERTS", report.statusLine(showing = report.alerts.size))
    }

    @Test fun roadsDocumentAndStatusLine() {
        val report = RoadsReport.fromFields(mapOf(
            "alerts" to listOf(mapOf("id" to "a", "text" to "Lane closed."), mapOf("text" to "")),
            "updatedAt" to Instant.ofEpochSecond(1_791_991_505),
        ))
        assertEquals(listOf("a"), report.alerts.map { it.id })
        assertEquals("1 ALERT · 8:25", report.statusLine(showing = 1))
        assertEquals(RoadsReport.empty, RoadsReport.fromFields(emptyMap()))
    }

    // Section 9b: a tapped road closure notification ("type": "road", "roadIds") opens the Roads tab.

    private val report = RoadsReport(listOf(
        RoadAlert.fromFields(mapOf("id" to "wsdot-1", "text" to "SR 290 closed at Argonne."))!!,
        RoadAlert.fromFields(mapOf("id" to "city-2", "text" to "Washington Street closed between 8th and 3rd."))!!,
        RoadAlert.fromFields(mapOf("id" to "city-3", "text" to "Lane closures on Division."))!!,
    ), updatedAt = null)

    @Test fun idList() {
        assertEquals(listOf("city-2", "wsdot-1"), NotificationTap.idList("city-2, wsdot-1,,"))
        assertEquals(emptyList<String>(), NotificationTap.idList(null))
        assertEquals(emptyList<String>(), NotificationTap.idList(42))
    }

    @Test fun oneClosureOpensItsDetail() {
        assertEquals(RoadsReport.Target.Detail(report.alerts.first { it.id == "city-2" }), report.target(listOf("city-2")))
    }

    /** Several scroll to the first in the notification's order that is still listed. */
    @Test fun severalScrollToTheFirst() {
        assertEquals(RoadsReport.Target.ListAt("city-3"), report.target(listOf("gone", "city-3", "wsdot-1")))
    }

    /** Only one of several still listed: open it. */
    @Test fun oneLeftOfSeveralOpensIt() {
        assertEquals(RoadsReport.Target.Detail(report.alerts.first { it.id == "wsdot-1" }), report.target(listOf("gone", "wsdot-1")))
    }

    @Test fun clearedClosuresJustShowTheList() {
        assertEquals(RoadsReport.Target.None, report.target(listOf("gone")))
        assertEquals(RoadsReport.Target.None, report.target(emptyList()))
    }

    /** What a tapped notification opens, by its data (PushManager's notification delegate on iOS). */
    @Test fun tappedNotifications() {
        assertEquals(
            NotificationTap.Summary("Spokane this morning", listOf("859", "856", "855")),
            NotificationTap.from(mapOf("type" to "digest", "slot" to "morning", "alertId" to "859", "day" to "2026-10-14",
                                       "alertIds" to "859,856,855", "urgency" to "3"), title = "Spokane this morning"),
        )
        assertEquals(NotificationTap.Roads(listOf("city-2", "wsdot-1")),
                     NotificationTap.from(mapOf("type" to "road", "roadIds" to "city-2,wsdot-1"), title = "Road closure"))
        assertEquals(NotificationTap.Alert("450"),
                     NotificationTap.from(mapOf("alertId" to "450", "day" to "2026-10-14", "urgency" to "5"), title = "Traffic"))
        assertEquals("a summary without its list opens the top story", NotificationTap.Alert("859"),
                     NotificationTap.from(mapOf("type" to "digest", "alertId" to "859"), title = "Spokane this morning"))
        assertNull(NotificationTap.from(mapOf("type" to "road", "roadIds" to ""), title = ""))
        assertNull(NotificationTap.from(mapOf("alertId" to ""), title = ""))
        assertEquals("game day has no story: it opens the timeline", NotificationTap.GameDay,
                     NotificationTap.from(mapOf("type" to "gameday", "day" to "2026-11-13", "tab" to "scores", "gameIds" to "401,402"), title = "Game day"))
        assertEquals(NotificationTap.Alert("lunch-2026-11-13"),
                     NotificationTap.from(mapOf("type" to "lunch", "day" to "2026-11-13", "level" to "elementary", "alertId" to "lunch-2026-11-13"), title = "Elementary lunch today"))
    }
}
