package com.tms.spokanenewsalerts.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The website's `lunchByDay` (site/src/data.js): `meta/lunch` as a Schools entry for the reader's level. */
class SchoolLunchTests {
    private val posted = SpokaneTime.parseISO("2026-11-13T06:30:00-08:00")!!

    private val fields = mapOf(
        "day" to "2026-11-13", "url" to "https://www.spokaneschools.org/page/menus", "postedAt" to posted,
        "levels" to mapOf(
            "elementary" to mapOf(
                "featured" to listOf("Chicken and Waffles"), "alternate" to listOf("Parfait Choice Lunch", "Cheddar Crackers"),
                "also" to listOf("Fresh Green Peppers", "Chilled Pears"), "everyday" to false,
            ),
            "middle" to mapOf(
                "featured" to listOf("Cheesy Beef Nachos", "Soft Taco"), "alternate" to listOf("Pizza Cheese", "Pizza Pepperoni"),
                "also" to listOf("Garden Salad"), "everyday" to true,
            ),
            "high" to mapOf("featured" to emptyList<String>()),
        ),
    )
    private val lunch = SchoolLunch.fromFields(fields)!!

    @Test fun theReadersLevelIsASchoolsEntryOnItsDay() {
        val entry = lunch.entriesByDay(LunchLevel.ELEMENTARY).getValue("2026-11-13").single()
        assertEquals("lunch-2026-11-13", entry.id)
        assertEquals(AlertCategory.SCHOOLS, entry.category)
        assertEquals(NewsAlert.Tag.LUNCH, entry.tag)
        assertEquals(NewsAlert.Icon.LUNCH, entry.icon)
        assertEquals("Chicken and Waffles", entry.title)
        assertEquals(posted, entry.time)
        assertEquals("6:30 · ELEMENTARY LUNCH", entry.metaLine(posted))
        assertEquals("Or Parfait Choice Lunch, Cheddar Crackers\n\nAlso: Fresh Green Peppers, Chilled Pears", entry.summary)
        assertEquals("the row shows the alternate, not the sides", "Or Parfait Choice Lunch, Cheddar Crackers", entry.preview)
        assertEquals("https://www.spokaneschools.org/page/menus", entry.sourceURL)
        assertFalse(entry.isBreaking)
    }

    @Test fun middleAndHighSchoolsDailyLineSaysSo() {
        val entry = lunch.entry(LunchLevel.MIDDLE)!!
        assertEquals("Cheesy Beef Nachos, Soft Taco", entry.title)
        assertEquals("6:30 · MIDDLE SCHOOL LUNCH", entry.metaLine(posted))
        assertTrue(entry.summary.startsWith("Every day: Pizza Cheese, Pizza Pepperoni"))
    }

    @Test fun noEntryWhenLunchIsOffOrTheLevelHasNoMenu() {
        assertTrue(lunch.entriesByDay(LunchLevel.OFF).isEmpty())
        assertNull("no featured lunch", lunch.entry(LunchLevel.HIGH))
        assertNull("no day", SchoolLunch.fromFields(fields - "day"))
        assertNull("nothing posted yet", SchoolLunch.fromFields(emptyMap()))
    }

    @Test fun withoutAPostingTimeItIsSixThirtyOnItsDay() {
        val entry = SchoolLunch.fromFields(fields - "postedAt")!!.entry(LunchLevel.ELEMENTARY)!!
        assertEquals(posted, entry.time)
        assertNull("an unreadable day has no entry", SchoolLunch.fromFields(fields - "postedAt" + ("day" to "someday"))!!.entry(LunchLevel.ELEMENTARY))
    }

    @Test fun aLunchWithOnlyAHeadline() {
        val bare = SchoolLunch("2026-11-13", levels = mapOf(LunchLevel.HIGH to SchoolLunch.Menu(listOf("Buffalo Chicken"))))
        val entry = bare.entry(LunchLevel.HIGH)!!
        assertEquals("", entry.summary)
        assertEquals("HIGH SCHOOL LUNCH", entry.metaLine(posted).substringAfter(" · "))
        assertNull(entry.sourceURL)
    }

    @Test fun theLevelIsElementaryUnlessPicked() {
        assertEquals(LunchLevel.ELEMENTARY, DisplayPrefs.default.lunchLevel)
        assertEquals(LunchLevel.ELEMENTARY, DisplayPrefs.fromFields(mapOf("lunch" to "brunch")).lunchLevel)
        assertEquals(LunchLevel.HIGH, DisplayPrefs.fromFields(mapOf("lunch" to "high")).lunchLevel)
        assertEquals(LunchLevel.OFF, DisplayPrefs.fromFields(DisplayPrefs(lunch = "off").fields).lunchLevel)
        assertEquals("lunch_middle", LunchLevel.MIDDLE.topic)
        assertNull(LunchLevel.OFF.topic)
    }

    @Test fun aSavedLunchKeepsItsLooks() {
        val saved = NewsAlert.fromSavedFields(lunch.entry(LunchLevel.ELEMENTARY)!!.savedFields)!!
        assertEquals(AlertCategory.SCHOOLS, saved.category)
        assertEquals(NewsAlert.Tag.LUNCH, saved.tag)
        assertEquals(NewsAlert.Icon.LUNCH, saved.icon)
    }
}
