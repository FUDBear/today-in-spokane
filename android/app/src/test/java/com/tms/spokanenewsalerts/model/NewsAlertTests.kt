package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsAlertTests {
    private val eightTwentyFive = Instant.ofEpochSecond(1_791_991_505) // Oct 14 2026, 8:25:05 AM PDT

    /** Shaped like an entry in `days/2026-10-14`'s `alerts` array. */
    private fun fields(vararg overrides: Pair<String, Any?>): Map<String, Any?> {
        val fields = mutableMapOf<String, Any?>(
            "id" to "450",
            "storyId" to "5",
            "kind" to "update",
            "category" to "road_closure",
            "urgency" to 5L,
            "scope" to "local",
            "headline" to "Construction closes Pines Road between Mirabeau Parkway and East Trent Avenue",
            "alert" to "Pines Road is closed for construction between Mirabeau Parkway and East Trent Avenue.",
            "detail" to "Drivers can use the new Pines Road alignment to reach Trent.",
            "where" to "North Pines Road at Trent and Pines, Spokane Valley",
            "eventDate" to "2026-10-14",
            "reportedAt" to eightTwentyFive,
        )
        for ((key, value) in overrides) {
            if (value == null) fields.remove(key) else fields[key] = value
        }
        return fields
    }

    @Test fun decodesAPipelineEntry() {
        val alert = NewsAlert.fromFields(fields())!!
        assertEquals("450", alert.id)
        assertEquals("5", alert.storyID)
        assertEquals(AlertCategory.TRAFFIC, alert.category)
        assertEquals("Traffic", alert.label)
        assertEquals(eightTwentyFive, alert.time)
        assertEquals("Construction closes Pines Road between Mirabeau Parkway and East Trent Avenue", alert.title)
        assertEquals("Pines Road is closed for construction between Mirabeau Parkway and East Trent Avenue.", alert.pushText)
        assertEquals("Drivers can use the new Pines Road alignment to reach Trent.", alert.summary)
        assertEquals("North Pines Road at Trent and Pines, Spokane Valley", alert.sourceLine)
        assertTrue(alert.isBreaking)
        assertEquals("8:25 · TRAFFIC · UPDATE", alert.metaLine(now = eightTwentyFive))
    }

    /** Mirrors FROM_PIPELINE in the site's categories.js. */
    @Test fun mapsPipelineCategoriesLikeTheSite() {
        val expected = mapOf(
            "fire" to AlertCategory.FIRE, "crash" to AlertCategory.TRAFFIC, "road_closure" to AlertCategory.TRAFFIC,
            "weather_event" to AlertCategory.WEATHER, "crime" to AlertCategory.CRIME, "courts" to AlertCategory.CRIME,
            "missing_person" to AlertCategory.CRIME, "government" to AlertCategory.GOVERNMENT,
            "education" to AlertCategory.COMMUNITY, "health" to AlertCategory.COMMUNITY, "business" to AlertCategory.COMMUNITY,
            "community" to AlertCategory.COMMUNITY, "other" to AlertCategory.COMMUNITY, "something_new" to AlertCategory.COMMUNITY,
        )
        for ((raw, category) in expected) {
            assertEquals(raw, category, NewsAlert.fromFields(fields("category" to raw))?.category)
        }
    }

    @Test fun otherCategoryUsesTheSiteLabel() {
        val alert = NewsAlert.fromFields(fields("category" to "other"))!!
        assertEquals("Community", alert.label)
    }

    @Test fun breakingStartsAtUrgencyFour() {
        assertEquals(true, NewsAlert.fromFields(fields("urgency" to 4))?.isBreaking)
        assertEquals(false, NewsAlert.fromFields(fields("urgency" to 3))?.isBreaking)
        assertEquals("Firestore numbers may be doubles", true, NewsAlert.fromFields(fields("urgency" to 4.0))?.isBreaking)
    }

    @Test fun newEntryHasNoUpdateTag() {
        val alert = NewsAlert.fromFields(fields("kind" to "new"))!!
        assertEquals("8:25 · TRAFFIC", alert.metaLine(now = eightTwentyFive))
    }

    @Test fun emptyWhereLeavesNoSourceLine() {
        val alert = NewsAlert.fromFields(fields("where" to ""))!!
        assertNull(alert.location)
        assertEquals("", alert.sourceLine)
    }

    @Test fun acceptsEpochAndISOTimes() {
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to 1_791_991_505))?.time)
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to 1_791_991_505L))?.time)
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to 1_791_991_505.0))?.time)
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to 1_791_991_505_000))?.time)
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to "2026-10-14T15:25:05Z"))?.time)
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to "2026-10-14T08:25:05.000-07:00"))?.time)
        assertEquals(eightTwentyFive, NewsAlert.fromFields(fields("reportedAt" to Date.from(eightTwentyFive)))?.time)
    }

    @Test fun rejectsEntriesThatCannotBeShown() {
        assertNull(NewsAlert.fromFields(fields("headline" to "  ")))
        assertNull(NewsAlert.fromFields(fields("reportedAt" to "yesterday")))
        assertNull(NewsAlert.fromFields(fields("id" to null)))
        assertEquals("2026-10-14-0", NewsAlert.fromFields(fields("id" to null), fallbackID = "2026-10-14-0")?.id)
    }

    /** IDs arrive as strings ("450") but may be numbers. */
    @Test fun idsMayBeNumbers() {
        assertEquals("450", NewsAlert.fromFields(fields("id" to 450L))?.id)
        assertEquals("450", NewsAlert.fromFields(fields("id" to 450.0))?.id)
        assertEquals("5", NewsAlert.fromFields(fields("storyId" to 5))?.storyID)
    }

    @Test fun ignoresLinksThatAreNotWebURLs() {
        val alert = NewsAlert.fromFields(fields("sourceUrl" to "javascript:alert(1)", "imageUrl" to ""))!!
        assertNull(alert.sourceURL)
        assertNull(alert.imageURL)
    }

    @Test fun metaLineAddsTheDateForOlderAlerts() {
        val alert = NewsAlert.fromFields(fields("kind" to "new"))!!
        val nextDay = eightTwentyFive.plusSeconds(24 * 60 * 60)
        assertEquals("OCT 14 · 8:25 · TRAFFIC", alert.metaLine(now = nextDay))
    }

    @Test fun dayIDUsesSpokaneTime() {
        // 11:30 PM in Spokane is already the next day in UTC.
        val lateEvening = Instant.ofEpochSecond(1_792_045_800) // Oct 14 2026, 11:30 PM PDT
        assertEquals("2026-10-14", Backend.dayID(lateEvening))
    }

    /** A day document: fallback ids, the day stamped on each alert, repeats dropped, newest first. */
    @Test fun decodesADayDocument() {
        val alerts = DayAlerts.decode(mapOf("alerts" to listOf(
            fields("id" to "1"),
            fields("id" to null, "reportedAt" to eightTwentyFive.plusSeconds(60)),
            fields("id" to "1", "headline" to "A repeat"),
            fields("headline" to ""),
        )), "2026-10-14")
        assertEquals(listOf("2026-10-14-1", "1"), alerts.map { it.id })
        assertTrue(alerts.all { it.day == "2026-10-14" })
        assertFalse(alerts.any { it.title == "A repeat" })
        assertTrue(DayAlerts.decode(null, "2026-10-14").isEmpty())
        assertNotNull(DayAlerts.decode(emptyMap(), "2026-10-14"))
    }
}
