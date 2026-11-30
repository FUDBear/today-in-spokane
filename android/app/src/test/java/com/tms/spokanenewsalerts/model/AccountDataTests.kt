package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The display-preference and saved-story parts of the iOS AccountDataTests, and SavedStoreTests' list tests. */
class AccountDataTests {
    private fun alert(category: AlertCategory, breaking: Boolean = false, update: Boolean = false) =
        NewsAlert(id = "450", category = category, time = Instant.ofEpochSecond(1_791_991_505), label = category.label,
                  title = "Construction closes Pines Road", pushText = "Pines Road is closed.", summary = "Use the new alignment.",
                  isBreaking = breaking, location = "North Pines Road, Spokane Valley", isUpdate = update, day = "2026-10-14")

    /** As read back from the site's shape, where every category is listed explicitly. */
    private val DisplayPrefs.normalized: DisplayPrefs
        get() = copy(categories = AlertCategory.entries.associate { it.rawValue to shows(it) })

    // Display preferences (usePrefs in site/src/data.js)

    @Test fun defaultsShowEverything() {
        val prefs = DisplayPrefs.default
        assertTrue(prefs.wants(alert(AlertCategory.FIRE)))
        assertTrue(prefs.wants(alert(AlertCategory.COMMUNITY, update = true)))
        assertEquals(AlertCategory.entries.size, prefs.shownCategoryCount)
    }

    @Test fun prefsFilterLikeTheSite() {
        val prefs = DisplayPrefs.default.copy(categories = mapOf("community" to false))
        assertFalse(prefs.wants(alert(AlertCategory.COMMUNITY)))
        assertTrue(prefs.wants(alert(AlertCategory.TRAFFIC)))
        // The feed filters by category only, as the site now does: updates and routine alerts all show.
        assertTrue(prefs.wants(alert(AlertCategory.TRAFFIC, update = true)))
        assertTrue(prefs.wants(alert(AlertCategory.TRAFFIC, breaking = false)))
    }

    @Test fun prefsRoundTripThroughTheSiteShape() {
        val prefs = DisplayPrefs.default.copy(categories = mapOf("crime" to false))
        val fields = prefs.fields
        assertEquals("every category is written, as on the site", 8, (fields["categories"] as Map<*, *>).size)
        assertEquals("retired settings are not written back", setOf("categories", "schools", "theme", "lunch", "forecast"), fields.keys)
        assertEquals(prefs.normalized, DisplayPrefs.fromFields(fields))
        // Missing values fall back to the defaults.
        assertEquals(DisplayPrefs.default, DisplayPrefs.fromFields(emptyMap()))
    }

    /** prefs.theme, shared with the site: "system" unless it's "light" or "dark". */
    @Test fun themeFollowsTheSite() {
        assertEquals(AppTheme.DARK, DisplayPrefs.fromFields(mapOf("theme" to "dark")).appTheme)
        assertEquals(AppTheme.LIGHT, DisplayPrefs.fromFields(mapOf("theme" to "light")).appTheme)
        assertEquals(AppTheme.SYSTEM, DisplayPrefs.fromFields(mapOf("theme" to "sepia")).appTheme)
        assertEquals("system", DisplayPrefs.default.fields["theme"])
        val prefs = DisplayPrefs.default.copy(theme = "dark")
        assertEquals(AppTheme.DARK, DisplayPrefs.fromFields(prefs.fields).appTheme)
        assertEquals(listOf("System", "Light", "Dark"), AppTheme.entries.map { it.label })
    }

    // Saved stories

    @Test fun savedFieldsAreExactlyWhatTheRulesAllow() {
        val allowedByRules = setOf("id", "day", "category", "headline", "summary", "where", "isUpdate", "breaking", "time", "savedAt")
        val written = SavedList.entry(alert(AlertCategory.TRAFFIC)).keys + "savedAt"   // the store adds savedAt
        assertEquals(allowedByRules, written)
    }

    @Test fun savedStoryRoundTrip() {
        val original = alert(AlertCategory.TRAFFIC, breaking = true, update = true)
        val restored = NewsAlert.fromSavedFields(original.savedFields)!!
        assertEquals("450", restored.id)
        assertEquals(AlertCategory.TRAFFIC, restored.category)
        assertEquals(original.title, restored.title)
        assertEquals(original.summary, restored.summary)
        assertEquals(original.location, restored.location)
        assertEquals(original.time, restored.time)
        assertEquals("2026-10-14", restored.day)
        assertTrue(restored.isBreaking)
        assertEquals(true, restored.isUpdate)
    }

    /** The site's SAVED_LIMITS, so 200 stories fit in one list document. */
    @Test fun savedFieldsRespectTheListSizeLimits() {
        val long = alert(AlertCategory.FIRE).copy(title = "a".repeat(900), summary = "b".repeat(9000), location = "c".repeat(900))
        assertEquals(300, (long.savedFields["headline"] as String).length)
        assertEquals(2500, (long.savedFields["summary"] as String).length)
        assertEquals(200, (long.savedFields["where"] as String).length)
    }

    @Test fun storiesSavedOnTheWebsiteAreRead() {
        // What the site's toSavedDoc writes, after Timestamps are converted.
        val restored = NewsAlert.fromSavedFields(mapOf(
            "id" to "447", "day" to "2026-10-14", "category" to "government", "headline" to "NAACP hosts candidate forum",
            "summary" to "Tonight at 6 p.m.", "where" to "", "isUpdate" to false, "breaking" to false,
            "time" to Date(1_791_986_892_000), "savedAt" to Date(),
        ))!!
        assertEquals(AlertCategory.GOVERNMENT, restored.category)
        assertNull(restored.location)
        assertEquals(Instant.ofEpochSecond(1_791_986_892), restored.time)
    }

    // The one-document list (users/{uid}/lists/saved), shaped as the website writes it.

    @Test fun readsTheListNewestFirst() {
        val earlier = Instant.ofEpochSecond(1_792_000_000)
        val later = earlier.plusSeconds(3600)
        val decoded = SavedList.decode(mapOf("items" to mapOf(
            "450" to mapOf("id" to "450", "day" to "2026-10-20", "category" to "traffic", "headline" to "Pines Road closed", "summary" to "",
                           "where" to "Spokane Valley", "isUpdate" to false, "breaking" to false,
                           "time" to earlier, "savedAt" to later),
            "scanner-12" to mapOf("day" to "2026-10-20", "category" to "reports", "headline" to "Crash reported", "summary" to "",
                                  "where" to "", "isUpdate" to false, "breaking" to false, "time" to Date.from(later)),
            "broken" to "not an entry",
        ), "updatedAt" to later))
        assertEquals("the item's key fills in a missing id", listOf("scanner-12", "450"), decoded.alerts.map { it.id })
        assertEquals("the retired reports category reads back as community", AlertCategory.COMMUNITY, decoded.alerts.first().category)
        assertEquals(NewsAlert.Tag.SCANNER, decoded.alerts.first().tag)
        assertEquals(later, decoded.savedAt["450"])
        assertTrue("no list yet: nothing saved", SavedList.decode(null).alerts.isEmpty())
    }

    @Test fun aFullListDropsTheEarliestSaved() {
        val base = Instant.ofEpochSecond(1_792_000_000)
        val ids = (0 until 3).map { "a$it" }
        val savedAt = mapOf("a0" to base.plusSeconds(20), "a1" to base, "a2" to base.plusSeconds(10))
        assertNull("room left", SavedList.oldestToDrop(ids, savedAt, times = emptyMap(), limit = 4))
        assertEquals("a1", SavedList.oldestToDrop(ids, savedAt, times = emptyMap(), limit = 3))
        // No save time: falls back to the story's time.
        assertEquals("y", SavedList.oldestToDrop(listOf("x", "y"), savedAt = emptyMap(),
                                                 times = mapOf("x" to base, "y" to base.minusSeconds(60)), limit = 2))
        assertEquals(200, SavedList.limit)
    }

    /** Saving the 201st drops the oldest in the same write; saving one already in the list drops nothing. */
    @Test fun savingIntoAFullList() {
        val base = Instant.ofEpochSecond(1_792_000_000)
        val saved = (0 until 200).map { NewsAlert(id = "s$it", category = AlertCategory.FIRE, time = base.plusSeconds(it.toLong()), label = "Fire", title = "t") }
        val savedAt = saved.associate { it.id to it.time.plusSeconds(500) } + ("s7" to base.minusSeconds(1))
        val new = NewsAlert(id = "new", category = AlertCategory.FIRE, time = base, label = "Fire", title = "t")
        assertEquals("s7", SavedList.dropWhenSaving(new, saved, savedAt))
        assertNull(SavedList.dropWhenSaving(saved[3], saved, savedAt))
        assertNull(SavedList.dropWhenSaving(new, saved.drop(1), savedAt))
    }
}
