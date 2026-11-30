package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Section 9i: the picked schools' events in the Now timeline (schoolsByDay in the site's data.js). */
class SchoolTimelineTests {
    private fun at(iso: String): Instant = SpokaneTime.parseISO(iso)!!

    private val names = mapOf(18772 to "Ferris High School", 18766 to "Peperzak Middle School")

    private val events: Map<Int, List<SchoolEvent>>
        get() = mapOf(
            18772 to listOf(
                SchoolEvent(id = "1", title = "Volleyball Game v Mead @ Ferris", start = at("2026-11-04T16:30:00-08:00"),
                            end = at("2026-11-04T18:30:00-08:00"), place = "Ferris High School Gym", kind = SchoolEvent.Kind.GAME, sport = "Volleyball"),
                SchoolEvent(id = "2", title = "Fall Break - NO SCHOOL", start = at("2026-11-03T00:00:00-08:00"),
                            end = at("2026-11-06T00:00:00-08:00"), allDay = true, kind = SchoolEvent.Kind.SCHEDULE),
                SchoolEvent(id = "3", title = "Cross Country Practice", start = at("2026-11-04T15:00:00-08:00"), kind = SchoolEvent.Kind.PRACTICE),
            ),
            18766 to listOf(
                SchoolEvent(id = "4", title = "Fall Fest Dance", start = at("2026-11-04T19:00:00-08:00"),
                            end = at("2026-11-04T21:00:00-08:00"), place = "Peperzak Gym", kind = SchoolEvent.Kind.EVENT),
                SchoolEvent(id = "5", title = "Zero Hour Band", start = at("2026-11-04T05:30:00-08:00"), kind = SchoolEvent.Kind.EVENT),
                SchoolEvent(id = "6", title = "Tomorrow's Game", start = at("2026-11-05T16:00:00-08:00"), kind = SchoolEvent.Kind.GAME),
            ),
        )

    private fun entries(now: String, picked: List<Int> = listOf(18772, 18766)): Map<String, List<NewsAlert>> =
        SchoolTimeline.entriesByDay(picked = picked, events = events, names = names, now = at(now))

    @Test fun postedAtSixOnTheirDaySoTonightsEventShowsThisMorning() {
        val today = entries(now = "2026-11-04T07:00:00-08:00")["2026-11-04"]!!
        val dance = today.first { it.title == "Fall Fest Dance" }
        assertEquals(at("2026-11-04T06:00:00-08:00"), dance.time)
        assertEquals("school-18766-4", dance.id)
        assertEquals(AlertCategory.SCHOOLS, dance.category)
        assertEquals(NewsAlert.Tag.SCHOOL, dance.tag)
        assertEquals("Peperzak Gym", dance.location)
        assertEquals("Peperzak Middle School", dance.summary)
        assertFalse("practices are left out", today.any { it.title == "Cross Country Practice" })
        assertNull("tomorrow's wait for tomorrow", entries(now = "2026-11-04T07:00:00-08:00")["2026-11-05"])
    }

    @Test fun earlierThanSixPostsAtItsStart() {
        val early = entries(now = "2026-11-04T05:45:00-08:00")["2026-11-04"]!!
        assertEquals("nothing else has reached 6 AM yet", listOf("Zero Hour Band"), early.map { it.title })
        assertEquals(at("2026-11-04T05:30:00-08:00"), early.first().time)
        assertNull(entries(now = "2026-11-04T05:00:00-08:00")["2026-11-04"])
    }

    @Test fun metaLineSaysWhenAndWhat() {
        val today = entries(now = "2026-11-04T07:00:00-08:00")["2026-11-04"]!!
        fun meta(title: String): String? = today.firstOrNull { it.title == title }?.metaLine()
        assertEquals("7:00 PM TO 9:00 PM · SCHOOL EVENT", meta("Fall Fest Dance"))
        assertEquals("4:30 PM TO 6:30 PM · VOLLEYBALL", meta("Volleyball Game v Mead @ Ferris"))
        assertEquals("no end, no TO", "5:30 AM · SCHOOL EVENT", meta("Zero Hour Band"))
    }

    @Test fun allDayEventsRunningSeveralDaysSayThroughWhichDay() {
        val start = entries(now = "2026-11-04T07:00:00-08:00")["2026-11-03"]!!
        val fallBreak = start.first()
        assertEquals("ALL DAY · SCHEDULE", fallBreak.metaLine())
        assertEquals("Ferris High School · Through Thursday, November 5", fallBreak.summary)
        assertEquals("all day: 6 AM, never midnight", at("2026-11-03T06:00:00-08:00"), fallBreak.time)
        assertNull("listed only on its first day",
                   entries(now = "2026-11-04T07:00:00-08:00")["2026-11-04"]?.firstOrNull { it.title.startsWith("Fall Break") })
    }

    @Test fun onlyThePickedSchools() {
        val ferrisOnly = entries(now = "2026-11-04T23:00:00-08:00", picked = listOf(18772))
        assertTrue(ferrisOnly.isNotEmpty())
        assertTrue(ferrisOnly.values.flatten().all { it.id.startsWith("school-18772-") })
        assertTrue(entries(now = "2026-11-04T23:00:00-08:00", picked = emptyList()).isEmpty())
    }

    /** Saved on Nov 4 before Schools existed, they said "community". */
    @Test fun savedSchoolEventsReadAsSchools() {
        val saved = NewsAlert.fromSavedFields(mapOf("id" to "school-18766-4", "headline" to "Fall Fest Dance",
                                                    "time" to Date(), "category" to "community"))!!
        assertEquals(AlertCategory.SCHOOLS, saved.category)
        assertEquals(NewsAlert.Tag.SCHOOL, saved.tag)
    }

    /** Picks made signed out are added to the account's at sign-in, after its own. */
    @Test fun signedOutPicksAreAddedNotReplaced() {
        val account = DisplayPrefs(schools = listOf(18772, 18727))
        assertEquals(listOf(18772, 18727, 18766), account.adding(schools = listOf(18766, 18772)).schools)
        assertEquals(account, account.adding(schools = emptyList()))
    }
}
