package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDate

/**
 * Whose lunch the reader sees, picked in Settings > Schools and saved as `prefs.lunch` with the
 * other settings, so it matches the website (LUNCH_LEVELS in data.js). Elementary unless changed.
 */
enum class LunchLevel(val rawValue: String, val label: String, /** "MIDDLE SCHOOL" in "6:30 · MIDDLE SCHOOL LUNCH". */ val word: String) {
    ELEMENTARY("elementary", "Elementary", "Elementary"),
    MIDDLE("middle", "Middle", "Middle school"),
    HIGH("high", "High", "High school"),
    OFF("off", "Off", "");

    /** The FCM topic of this level's 6:30 notification (schoollunch.py); none when lunch is off. */
    val topic: String? get() = if (this == OFF) null else "lunch_$rawValue"

    companion object {
        /** Anything unknown (and settings saved before lunch existed) is elementary, as on the site. */
        fun fromStored(stored: String?): LunchLevel = entries.firstOrNull { it.rawValue == stored } ?: ELEMENTARY

        /** The three notification topics, so a change of level unfollows the old one. */
        val topics: Set<String> get() = entries.mapNotNull { it.topic }.toSet()
    }
}

/**
 * Today's school lunch from Spokane Public Schools' menus, from `meta/lunch` (written by the PC's
 * schoollunch.py at 6:30 AM on school days; website checklist 9w). The document holds the latest
 * school day only, so an old `day` means there is no lunch today. Shown in the Now timeline as a
 * Schools entry with a fork and knife, for the level the reader picked (lunchByDay in data.js).
 */
data class SchoolLunch(
    /** The school day, YYYY-MM-DD. */
    val day: String,
    /** The district's menus page. */
    val url: String? = null,
    val postedAt: Instant? = null,
    val levels: Map<LunchLevel, Menu> = emptyMap(),
) {
    data class Menu(
        /** The day's lunch: the entry's headline. */
        val featured: List<String>,
        val alternate: List<String> = emptyList(),
        /** Sides. */
        val also: List<String> = emptyList(),
        /** True when the alternate is the same line every day (pizza or burgers at middle and high school). */
        val everyday: Boolean = false,
    ) {
        /** "Or Parfait Choice Lunch, Cheddar Crackers", then "Also: …" (the story text; the row shows the first line). */
        val detail: String
            get() = listOfNotNull(
                alternate.takeIf { it.isNotEmpty() }?.let { (if (everyday) "Every day: " else "Or ") + it.joinToString(", ") },
                also.takeIf { it.isNotEmpty() }?.let { "Also: " + it.joinToString(", ") },
            ).joinToString("\n\n")
    }

    /** When it was posted; 6:30 AM on its day when the document doesn't say. */
    val time: Instant?
        get() = postedAt ?: try {
            LocalDate.parse(day).atTime(6, 30).atZone(SpokaneTime.zone).toInstant()
        } catch (_: Exception) {
            null
        }

    /** The level's lunch as a timeline entry. Null when lunch is off or that level has no menu. */
    fun entry(level: LunchLevel): NewsAlert? {
        val menu = levels[level]?.takeIf { it.featured.isNotEmpty() } ?: return null
        val time = time ?: return null
        return NewsAlert(
            id = idPrefix + day, category = AlertCategory.SCHOOLS, time = time, label = "${level.word} lunch",
            title = menu.featured.joinToString(", "), summary = menu.detail, source = source, sourceURL = url,
            isBreaking = false, isUpdate = false, day = day, tag = NewsAlert.Tag.LUNCH, icon = NewsAlert.Icon.LUNCH,
        )
    }

    /** `{ day: [entry] }`, like the timeline's other extras. */
    fun entriesByDay(level: LunchLevel): Map<String, List<NewsAlert>> = entry(level)?.let { mapOf(day to listOf(it)) }.orEmpty()

    companion object {
        /** Saved lunches, and a lunch notification's `alertId`, are recognized by their ID ("lunch-2026-11-13"). */
        const val idPrefix = "lunch-"

        /** Credited on the story screen. */
        const val source = "Spokane Public Schools"

        /** Null without a day. `postedAt` must already be converted from a Firestore timestamp. */
        fun fromFields(fields: Map<String, Any?>): SchoolLunch? {
            val day = Fields.text(fields["day"]) ?: return null
            val levels = Fields.map(fields["levels"]).orEmpty()
            fun items(value: Any?) = (value as? List<*> ?: emptyList<Any?>()).mapNotNull(Fields::text)
            return SchoolLunch(
                day = day,
                url = Fields.webURL(fields["url"]),
                postedAt = Fields.anyDate(fields["postedAt"]),
                levels = LunchLevel.entries.mapNotNull { level ->
                    val menu = Fields.map(levels[level.rawValue]) ?: return@mapNotNull null
                    level to Menu(items(menu["featured"]), items(menu["alternate"]), items(menu["also"]), menu["everyday"] == true)
                }.toMap(),
            )
        }
    }
}
