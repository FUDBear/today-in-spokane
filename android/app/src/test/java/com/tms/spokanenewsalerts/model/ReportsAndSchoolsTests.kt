package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shaped like what the PC publishes: scanner_alerts.py (meta/reports) and schools.py (meta/schools, schools/{id}). */
class ReportsAndSchoolsTests {
    private fun at(iso: String): Instant = SpokaneTime.parseISO(iso)!!

    // Reports

    @Test fun scannerReportsAreFiledUnderTheirCategoryWithATag() {
        val reports = ScannerReports.fromFields(mapOf("updatedAt" to Instant.ofEpochSecond(1_792_000_000), "count" to 3, "reports" to listOf(
            mapOf("id" to "scanner-1", "ts" to "2026-10-14T21:05:12-07:00", "type" to "structure_fire",
                  "text" to "Structure fire reported in the 1500 block of North Ash Street, Spokane", "area" to "Spokane",
                  "lat" to 47.6712, "lng" to -117.4405),
            mapOf("id" to "scanner-2", "ts" to "2026-10-15T08:40:00-07:00", "type" to "pedestrian_struck",
                  "text" to "Vehicle vs. pedestrian reported at South Lincoln Street and West 2nd Avenue, Spokane area"),
            mapOf("id" to "scanner-3", "ts" to "2026-10-15T09:10:00-07:00", "type" to "police_activity", "text" to "Police activity reported"),
            mapOf("id" to "bad", "ts" to "", "text" to "No time, so it is dropped"),
        )))
        val byDay = reports.entriesByDay
        assertEquals("filed under its Spokane day", setOf("2026-10-14", "2026-10-15"), byDay.keys)
        val fire = byDay["2026-10-14"]!!.first()
        assertEquals(AlertCategory.FIRE, fire.category)
        assertEquals(NewsAlert.Tag.SCANNER, fire.tag)
        assertEquals("9:05 · FIRE", fire.metaLine(now = fire.time))
        assertEquals("Heard on dispatch radio", fire.sourceLine)
        assertEquals(ScannerReports.note, fire.summary)
        assertEquals(RoadAlert.Location(latitude = 47.6712, longitude = -117.4405), fire.coordinate)
        assertTrue("a placed fire report shows its map", fire.showsMap)
        assertEquals(listOf(AlertCategory.CRIME, AlertCategory.TRAFFIC), byDay["2026-10-15"]!!.map { it.category }.sortedBy { it.rawValue })
        assertEquals(AlertCategory.WEATHER, AlertCategory.fromReportType("lines_down"))
        assertEquals(AlertCategory.COMMUNITY, AlertCategory.fromReportType("something_new"))
    }

    /**
     * Checklist 9g: the PC's summary line comes first in the details and is the row's preview;
     * a report on a whole street carries the street's shape instead of a pin.
     */
    @Test fun scannerReportSummaryLineAndStreet() {
        val reports = ScannerReports.fromFields(mapOf("reports" to listOf(
            mapOf("id" to "scanner-4", "ts" to "2026-10-27T10:48:00-07:00", "type" to "structure_fire",
                  "text" to "Structure fire reported on East Lacrosse Avenue, Spokane area", "area" to "Spokane area",
                  "details" to "Heard on fire dispatch · 3 radio calls · Avoid the area so crews can work",
                  "line" to listOf("_p~iF~ps|U_ulLnnqC", "")),
            mapOf("id" to "scanner-5", "ts" to "2026-10-27T11:00:00-07:00", "type" to "traffic_collision",
                  "text" to "Crash reported at North Division Street and East Francis Avenue, Spokane",
                  "lat" to 47.7148, "lng" to -117.4113, "details" to "Near Nevada Heights · Heard on police dispatch"),
        )))
        val entries = reports.entriesByDay["2026-10-27"]!!.sortedBy { it.time }
        val street = entries[0]
        assertEquals("Heard on fire dispatch · 3 radio calls · Avoid the area so crews can work\n\n" + ScannerReports.note, street.summary)
        assertEquals("Heard on fire dispatch · 3 radio calls · Avoid the area so crews can work", street.preview)
        assertEquals("empty pieces are dropped", listOf("_p~iF~ps|U_ulLnnqC"), street.streetLine)
        assertTrue(street.showsStreet)
        assertFalse(street.showsMap)

        val pinned = entries[1]
        assertNull("a report with an exact spot keeps its pin", pinned.streetLine)
        assertTrue(pinned.showsMap)
        assertFalse(pinned.showsStreet)
    }

    /** Without the summary line, the preview is the start of the radio note (as on the site). */
    @Test fun scannerReportWithoutSummaryLinePreviewsTheNote() {
        val report = ScannerReport(id = "r", time = Instant.now(), type = "police_activity", text = "Police activity reported")
        assertEquals(ScannerReports.note, report.timelineEntry.summary)
        assertEquals(ScannerReports.note, report.timelineEntry.preview)
    }

    /** A report without an id gets one from its time and text, written as the iOS app writes it. */
    @Test fun scannerReportWithoutAnIDGetsOne() {
        val report = ScannerReport.fromFields(mapOf("ts" to "2026-10-14T08:25:05-07:00", "text" to "Crash reported"))!!
        assertEquals("1791991505.0-Crash reported", report.id)
        assertEquals("", report.type)
        val converted = ScannerReport.fromFields(mapOf("ts" to Date.from(report.time), "text" to "Crash reported"))!!
        assertEquals(report.time, converted.time)
    }

    @Test fun weatherServiceAlertsReadAsWeatherWithAnNWSTag() {
        val now = at("2026-10-20T09:00:00-07:00")
        val nws = WeatherServiceAlerts.fromFields(mapOf("alerts" to listOf(
            mapOf("id" to "nws-1", "event" to "Wind Advisory", "severity" to "Moderate", "urgency" to "Expected",
                  "sent" to "2026-10-20T08:12:00-07:00", "ends" to "2026-10-20T18:00:00-07:00",
                  "area" to "Spokane Area; Washington Palouse", "description" to "West winds 20 to 30 mph.",
                  "instruction" to "Secure outdoor objects.", "sender" to "NWS Spokane WA"),
            mapOf("id" to "nws-2", "event" to "Winter Storm Warning", "severity" to "Severe",
                  "sent" to "2026-10-20T07:00:00-07:00", "ends" to "2026-10-21T10:00:00-07:00", "area" to "Spokane Area",
                  "description" to "Heavy snow.", "instruction" to ""),
        )))
        val entries = nws.entriesByDay(now)["2026-10-20"]!!.sortedByDescending { it.time }
        assertEquals(listOf("Wind Advisory until 6:00 PM", "Winter Storm Warning until Wed 10:00 AM"), entries.map { it.title })
        assertEquals(AlertCategory.WEATHER, entries[0].category)
        assertEquals(NewsAlert.Tag.NWS, entries[0].tag)
        assertEquals("National Weather Service", entries[0].sourceLine)
        assertEquals("West winds 20 to 30 mph.\n\nWhat to do: Secure outdoor objects.", entries[0].summary)
        assertEquals("line breaks read as spaces", "West winds 20 to 30 mph. What to do: Secure outdoor objects.", entries[0].preview)
        assertEquals("Spokane Area; Washington Palouse", entries[0].location)
        assertEquals("Severe and Extreme alerts are breaking", listOf(false, true), entries.map { it.isBreaking })
    }

    /** A long list of zones is cut to 90 characters; an alert without an id or an end still reads. */
    @Test fun weatherServiceAlertEdges() {
        val alert = WeatherServiceAlert.fromFields(mapOf("event" to " Flood Watch ", "sent" to "2026-10-14T08:25:05-07:00",
                                                         "area" to "z".repeat(120)))!!
        assertEquals("nws-1791991505.0", alert.id)
        assertEquals("Flood Watch", alert.headline())
        val place = alert.timelineEntry().location!!
        assertEquals(88, place.length)
        assertTrue(place.endsWith("…"))
        assertNull(WeatherServiceAlert.fromFields(mapOf("event" to "", "sent" to "2026-10-14T08:25:05-07:00")))
        assertNull(WeatherServiceAlert.fromFields(mapOf("event" to "Flood Watch", "sent" to "soon")))
    }

    @Test fun reportsAndNWSAreMixedIntoTheDaysTimeline() {
        // The iOS test runs this through AlertsStore's fixed source; the merge itself is DayAlerts.merged.
        val now = at("2026-10-20T12:00:00-07:00")
        val today = Backend.dayID(now)
        val story = NewsAlert(id = "story", category = AlertCategory.FIRE, time = now.minusSeconds(3600), label = "Fire", title = "Fire")
        val reports = ScannerReports(listOf(
            ScannerReport(id = "scanner-9", time = now.minusSeconds(60), type = "traffic_collision", text = "Crash reported"),
        ))
        val nws = WeatherServiceAlerts(listOf(WeatherServiceAlert(id = "nws-9", event = "Wind Advisory", sent = now.minusSeconds(1800))))
        val byDay = DayAlerts.merged(mapOf(today to listOf(story)), reports.entriesByDay, nws.entriesByDay(now))
        assertEquals("newest first, among the stories", listOf("scanner-9", "nws-9", "story"), byDay[today]!!.map { it.id })
        assertNull("a day stays missing until its stories have arrived",
                   DayAlerts.merged(emptyMap(), reports.entriesByDay)[today])
    }

    @Test fun alertsShowWhenTheyWerePostedAndCarryTheirPlace() {
        val alert = NewsAlert.fromFields(mapOf(
            "id" to "77", "headline" to "Crash closes Division", "category" to "crash",
            "reportedAt" to "2026-10-20T06:10:00-07:00", "postedAt" to "2026-10-20T07:05:00-07:00",
            "lat" to 47.6713, "lng" to -117.4113,
        ))!!
        assertEquals("posted time, not air time", at("2026-10-20T07:05:00-07:00"), alert.time)
        assertTrue(alert.showsMap)
        val older = NewsAlert.fromFields(mapOf("id" to "78", "headline" to "Council vote", "category" to "government",
                                               "reportedAt" to "2026-10-20T06:10:00-07:00", "lat" to 47.6, "lng" to -117.4))!!
        assertEquals("older entries fall back to reportedAt", at("2026-10-20T06:10:00-07:00"), older.time)
        assertFalse("only fire and traffic alerts show a map", older.showsMap)
    }

    @Test fun scannerReportsAreNeverPushedAndOldSavedReportsReadAsCommunity() {
        assertEquals("school events aren't pushed either", 6, AlertCategory.pushable.size)
        assertFalse(AlertCategory.pushable.contains(AlertCategory.SCHOOLS))
        val saved = NewsAlert.fromSavedFields(mapOf("id" to "scanner-12", "headline" to "Crash reported", "time" to Date(), "category" to "reports"))
        assertEquals("the retired reports category falls back to community", AlertCategory.COMMUNITY, saved?.category)
        assertEquals(NewsAlert.Tag.SCANNER, saved?.tag)
    }

    // Schools

    @Test fun decodesTheSchoolListAndCalendar() {
        val schools = School.list(mapOf("schools" to listOf(
            mapOf("id" to 18772L, "name" to "Ferris High School", "level" to "High"),
            mapOf("id" to 18727.0, "name" to "Bemiss Elementary School", "level" to "Elementary"),
            mapOf("name" to "No id"),
        )))
        assertEquals(listOf("Ferris", "Bemiss"), schools.map { it.shortName })
        assertEquals(listOf(18772, 18727), schools.map { it.id })
        assertEquals(listOf(School.Level.HIGH, School.Level.ELEMENTARY), schools.map { it.level })

        val events = SchoolEvent.list(mapOf("events" to listOf(
            mapOf("id" to "62544406", "title" to "Softball Game v Chase @ Peperzak", "start" to "2026-10-12T16:15:00.000-07:00",
                  "end" to "2026-10-12T17:45:00.000-07:00", "allDay" to false, "place" to "2620 E 63rd Ave, Spokane, WA 99223",
                  "kind" to "game", "sport" to "Softball"),
            mapOf("id" to "2", "title" to "Teacher Work Day- NO SCHOOL", "start" to "2026-10-16T00:00:00.000-07:00",
                  "end" to "2026-10-16T23:59:00.000-07:00", "allDay" to true, "place" to "", "kind" to "schedule", "sport" to ""),
        )))
        assertEquals("times with milliseconds and an offset parse", 2, events.size)
        assertEquals(at("2026-10-12T16:15:00-07:00"), events[0].start)
        val game = events[0].copy(school = "Peperzak Middle School")
        assertEquals("MONDAY · 4:15 PM · PEPERZAK · SOFTBALL", game.gameLine)
        assertTrue(events[1].allDay)
        assertEquals("ALL DAY", events[1].timeText)
    }

    @Test fun upcomingKeepsTodayOnwardForThePickedSchools() {
        val day = at("2026-10-15T12:00:00-07:00")
        val names = listOf(School(1, "Ferris High School", School.Level.HIGH), School(2, "Lewis and Clark High School", School.Level.HIGH))
            .associate { it.id to it.name }
        val all = mapOf(
            1 to listOf(SchoolEvent(id = "a", title = "Yesterday's game", start = at("2026-10-14T16:00:00-07:00"), kind = SchoolEvent.Kind.GAME),
                        SchoolEvent(id = "b", title = "Late game", start = at("2026-10-16T19:00:00-07:00"), kind = SchoolEvent.Kind.GAME)),
            2 to listOf(SchoolEvent(id = "c", title = "Earlier game", start = at("2026-10-15T09:00:00-07:00"), kind = SchoolEvent.Kind.GAME)),
        )
        // Watching only school 1: only its calendar has loaded.
        val watchingOne = all.filterKeys { it == 1 }
        assertEquals(listOf("b"), SchoolEvent.upcoming(listOf(1), watchingOne, names, today = day).map { it.id })
        assertEquals("Ferris High School", SchoolEvent.upcoming(listOf(1), watchingOne, names, today = day).first().school)
        assertEquals(listOf("c", "b"), SchoolEvent.upcoming(listOf(1, 2), all, names, today = day).map { it.id })
    }

    // Settings shared with the website

    @Test fun schoolPicksRoundTripWithTheWebsitesPrefs() {
        val prefs = DisplayPrefs.fromFields(mapOf("categories" to mapOf("fire" to false), "updates" to true, "importantOnly" to false,
                                                  "scanner" to true, "schools" to listOf(18772L, 18766L)))
        assertEquals(listOf(18772, 18766), prefs.schools)
        assertEquals("uploading keeps the website's picks", listOf(18772, 18766), prefs.fields["schools"])
        assertEquals(emptyList<Int>(), DisplayPrefs.fromFields(emptyMap()).schools)
    }

    /** On iOS this decodes the device's saved JSON; here the same values arrive as a map. */
    @Test fun prefsSavedByAnOlderVersionStillLoad() {
        val prefs = DisplayPrefs.fromFields(mapOf("categories" to mapOf("fire" to false), "updates" to false, "importantOnly" to true))
        assertEquals(mapOf("fire" to false), prefs.categories)
        assertEquals(emptyList<Int>(), prefs.schools)
        assertEquals("system", prefs.theme)
    }
}
