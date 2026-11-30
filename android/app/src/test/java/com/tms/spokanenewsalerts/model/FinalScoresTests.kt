package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Section 9k: the Sports category and the local teams' final scores (meta/finals). */
class FinalScoresTests {
    @Test fun sportsIsACategoryButNotPushed() {
        assertEquals(AlertCategory.SPORTS, AlertCategory.entries.last())
        assertEquals(AlertCategory.SPORTS, AlertCategory.fromBackend("sports"))
        assertFalse(AlertCategory.pushable.contains(AlertCategory.SPORTS))
        assertTrue("a missing key means on", DisplayPrefs().shows(AlertCategory.SPORTS))
    }

    @Test fun readsTheFinalsDocument() {
        val finals = FinalScores.fromFields(mapOf("finals" to listOf(
            mapOf("id" to "401", "sport" to "Men's Basketball", "ended" to "2026-11-06T21:14:00-08:00",
                  "headline" to "No. 8 Gonzaga beats Portland 88-62", "summary" to "Final at McCarthey Athletic Center, Spokane."),
            mapOf("id" to "402", "sport" to "College Football", "ended" to "not a date", "headline" to "Skipped"),
            mapOf("id" to "", "ended" to "2026-11-06T20:00:00-08:00", "headline" to "No id"),
        ), "count" to 3))
        assertEquals(listOf("401"), finals.finals.map { it.id })
    }

    /** `ended` may arrive as a timestamp (already converted) and the id as a number. */
    @Test fun readsTimestampsAndNumericIDs() {
        val ended = SpokaneTime.parseISO("2026-11-06T21:14:00-08:00")!!
        val finals = FinalScores.fromFields(mapOf("finals" to listOf(
            mapOf("id" to 401L, "ended" to ended, "headline" to "Gonzaga wins"),
            mapOf("id" to 402.0, "ended" to Date.from(ended), "headline" to "EWU wins"),
        )))
        assertEquals(listOf("401", "402"), finals.finals.map { it.id })
        assertEquals(listOf(ended, ended), finals.finals.map { it.ended })
        assertEquals("9:14 PM · FINAL", finals.finals[0].metaLine)
    }

    @Test fun aFinalIsASportsEntryOnTheDayItEnded() {
        val ended = SpokaneTime.parseISO("2026-11-06T21:14:00-08:00")!!
        val entry = FinalScore(id = "401", sport = "Men's Basketball", ended = ended,
                               headline = "No. 8 Gonzaga beats Portland 88-62",
                               summary = "Final at McCarthey Athletic Center, Spokane.").timelineEntry
        assertEquals("score-401", entry.id)
        assertEquals(AlertCategory.SPORTS, entry.category)
        assertEquals(NewsAlert.Tag.SCORE, entry.tag)
        assertEquals("2026-11-06", entry.day)
        assertEquals(ended, entry.time)
        assertEquals("9:14 PM · MEN'S BASKETBALL", entry.metaLine(now = ended))
        assertEquals("No. 8 Gonzaga beats Portland 88-62", entry.title)
        assertEquals("Final at McCarthey Athletic Center, Spokane.", entry.preview)
    }

    @Test fun aSavedFinalComesBackAsSports() {
        val ended = SpokaneTime.parseISO("2026-11-06T21:14:00-08:00")!!
        val entry = FinalScore(id = "401", sport = "Men's Basketball", ended = ended, headline = "No. 8 Gonzaga beats Portland 88-62").timelineEntry
        val saved = NewsAlert.fromSavedFields(entry.savedFields + ("category" to "community"))!!
        assertEquals(AlertCategory.SPORTS, saved.category)
        assertEquals(NewsAlert.Tag.SCORE, saved.tag)
    }

    /** On iOS this runs through AlertsStore's fixed source; the merge itself is DayAlerts.merged. */
    @Test fun finalsJoinTheirDayInTheTimeline() {
        val now: Instant = SpokaneTime.parseISO("2026-11-06T12:00:00-08:00")!!
        val story = NewsAlert(id = "s1", category = AlertCategory.SPORTS, time = now.minusSeconds(3600), label = "Sports",
                              title = "EWU names a coach")
        val final = FinalScore(id = "9", sport = "Men's Basketball", ended = now.minusSeconds(60), headline = "Gonzaga wins")
        val byDay = DayAlerts.merged(mapOf("2026-11-06" to listOf(story)), FinalScores(listOf(final)).entriesByDay)
        assertEquals(listOf("score-9", "s1"), byDay["2026-11-06"]!!.map { it.id })
    }
}
