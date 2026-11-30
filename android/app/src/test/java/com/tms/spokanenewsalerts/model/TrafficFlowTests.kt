package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shaped like what the PC publishes: traffic_flow.py (meta/traffic), and the lines_down scanner report. */
class TrafficFlowTests {
    private val flow = TrafficFlow.fromFields(mapOf("events" to listOf(
        mapOf("id" to "flow-090-eb-1", "text" to "Stop-and-go traffic on I-90 eastbound from Monroe Street to Division Street",
              "road" to "I-90", "direction" to "eastbound", "from" to "Monroe Street", "to" to "Division Street",
              "level" to "heavy", "worst" to "stop_and_go", "stations" to 4, "lat" to null, "lng" to null,
              "line" to listOf("wbzaHzevkUW_n@K_\\C{a@"), "started" to "2026-11-11T16:51:00-08:00", "ended" to ""),
        mapOf("id" to "flow-090-wb-2", "text" to "Heavy traffic on I-90 westbound near Argonne Road",
              "road" to "I-90", "direction" to "westbound", "level" to "heavy", "worst" to "stop_and_go", "stations" to 1,
              "lat" to 47.67366, "lng" to -117.282, "line" to emptyList<String>(),
              "started" to "2026-11-10T17:05:00-08:00", "ended" to "2026-11-10T17:40:00-08:00"),
        mapOf("id" to "bad", "text" to "No start, so it is dropped", "started" to ""),
    )))

    @Test fun aSlowdownStillGoingIsATrafficEntryWithItsOwnIcon() {
        val entry = flow.entriesByDay["2026-11-11"]!!.single()
        assertEquals(AlertCategory.TRAFFIC, entry.category)
        assertEquals(NewsAlert.Tag.FLOW, entry.tag)
        assertEquals(NewsAlert.Icon.CONGESTION, entry.icon)
        assertEquals("4:51 · TRAFFIC", entry.metaLine(now = entry.time))
        assertEquals("I-90 eastbound", entry.location)
        assertEquals("WSDOT road sensors", entry.sourceLine)
        assertEquals("Still heavy as of the latest reading. Slow since 4:51 PM.", entry.preview)
        assertEquals("Still heavy as of the latest reading. Slow since 4:51 PM.\n\n${TrafficFlow.note}", entry.summary)
        assertNull("a stretch has no pin", entry.coordinate)
        assertTrue("the slow stretch is drawn as a line", entry.showsStreet)
        assertFalse(entry.isBreaking)
        assertEquals("reported like a story, as on the site", ErrorReport.Kind.ALERT, ErrorReport.story(entry).kind)
    }

    @Test fun aClearedSlowdownSaysWhenAndHowBadItWas() {
        val entry = flow.entriesByDay["2026-11-10"]!!.single()
        assertEquals("Cleared about 5:40 PM. Traffic was stop-and-go at its worst.", entry.preview)
        assertEquals(RoadAlert.Location(latitude = 47.67366, longitude = -117.282), entry.coordinate)
        assertTrue("one sensor shows its spot", entry.showsMap)
        assertFalse(entry.showsStreet)
    }

    @Test fun aSavedSlowdownKeepsItsIcon() {
        val saved = NewsAlert.fromSavedFields(flow.events.first().timelineEntry.savedFields)!!
        assertEquals(NewsAlert.Tag.FLOW, saved.tag)
        assertEquals(NewsAlert.Icon.CONGESTION, saved.icon)
        assertEquals(AlertCategory.TRAFFIC, saved.category)
    }

    @Test fun downedPowerLinesShowALightningBoltUnderWeather() {
        val reports = ScannerReports.fromFields(mapOf("reports" to listOf(
            mapOf("id" to "scanner-5", "ts" to "2026-11-10T14:00:00-08:00", "type" to "lines_down",
                  "text" to "Power lines down reported on West 20th Avenue, Spokane area",
                  "details" to "Heard on fire dispatch · Stay far away from any downed lines"),
            mapOf("id" to "scanner-6", "ts" to "2026-11-10T14:05:00-08:00", "type" to "structure_fire", "text" to "Structure fire reported"),
        ))).reports.map { it.timelineEntry }
        assertEquals(AlertCategory.WEATHER, reports[0].category)
        assertEquals(NewsAlert.Icon.LIGHTNING, reports[0].icon)
        assertNull("other reports use their category's icon", reports[1].icon)
    }
}
