package com.tms.spokanenewsalerts.model

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fields must match the site's firestore.rules for errorReports exactly, or the write is refused. */
class ErrorReportTests {
    private fun alert(tag: NewsAlert.Tag? = null) =
        NewsAlert(id = "450", category = AlertCategory.TRAFFIC, time = Instant.ofEpochSecond(1_791_991_505), label = "Traffic",
                  title = "Construction closes Pines Road", summary = "Use the new alignment.", tag = tag)

    private val road = RoadAlert(id = "3", source = RoadAlert.Source.WSDOT, text = "All lanes of westbound I-90 are closed at Sunset Hill.",
                                 impact = RoadAlert.Impact.HIGH, roads = listOf("I-90"))

    @Test fun onlyTheFieldsTheRulesAllow() {
        val fields = ErrorReport.story(alert()).fields(reasons = setOf("duplicate"), message = " Same as the 9:12 story ", uid = null, appVersion = "1.0")
        assertEquals(setOf("kind", "itemId", "day", "headline", "reasons", "message", "uid", "platform", "appVersion", "status"), fields.keys)
        assertEquals("android", fields["platform"])
        assertEquals("new", fields["status"])
        assertEquals("Same as the 9:12 story", fields["message"])
        assertTrue(fields.containsKey("uid"))
        assertNull(fields["uid"])
        assertEquals(10, (fields["day"] as String).length)
        assertEquals("2026-10-14", fields["day"])
        assertEquals("alert", fields["kind"])
        assertEquals("450", fields["itemId"])
    }

    @Test fun kindFollowsTheTag() {
        assertEquals(ErrorReport.Kind.ALERT, ErrorReport.story(alert()).kind)
        assertEquals(ErrorReport.Kind.REPORT, ErrorReport.story(alert(tag = NewsAlert.Tag.SCANNER)).kind)
        assertEquals(ErrorReport.Kind.NWS, ErrorReport.story(alert(tag = NewsAlert.Tag.NWS)).kind)
        assertEquals(ErrorReport.Kind.ROAD, ErrorReport.road(road).kind)
        assertEquals("", ErrorReport.road(road).day)
        assertEquals(road.text, ErrorReport.road(road).headline)
        assertEquals(listOf("alert", "report", "nws", "road"), ErrorReport.Kind.entries.map { it.rawValue })
    }

    /** A road reason ("reopened") is not sent for a story, and the order is the sheet's. */
    @Test fun reasonsAreLimitedToTheKindsKeys() {
        val story = ErrorReport.story(alert()).fields(reasons = setOf("other", "reopened", "wrong_location"), message = "", uid = "u", appVersion = "1.0")
        assertEquals(listOf("wrong_location", "other"), story["reasons"])
        assertEquals("u", story["uid"])
        val allowed = setOf("wrong_location", "missing_info", "wrong_details", "outdated", "not_local", "duplicate", "names_person", "reopened", "other")
        assertTrue(allowed.containsAll((ErrorReport.storyReasons + ErrorReport.roadReasons).map { it.key }))
        assertTrue(ErrorReport.storyReasons.size <= 8)
        assertEquals(ErrorReport.roadReasons, ErrorReport.road(road).reasons)
    }

    @Test fun limits() {
        val report = ErrorReport.story(alert()).copy(headline = "h".repeat(400), itemID = "i".repeat(150))
        val fields = report.fields(reasons = emptySet(), message = "m".repeat(1500), uid = null, appVersion = "9".repeat(30))
        assertEquals(300, (fields["headline"] as String).length)
        assertEquals(100, (fields["itemId"] as String).length)
        assertEquals(1000, (fields["message"] as String).length)
        assertEquals(20, (fields["appVersion"] as String).length)
    }

    @Test fun needsAReasonOrANote() {
        assertFalse(ErrorReport.canSend(reasons = emptySet(), message = "   "))
        assertTrue(ErrorReport.canSend(reasons = setOf("other"), message = ""))
        assertTrue(ErrorReport.canSend(reasons = emptySet(), message = "Wrong street"))
    }
}
