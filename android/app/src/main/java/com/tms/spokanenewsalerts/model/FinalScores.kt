package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Locale

/**
 * The local teams' games that ended in the last 7 days (`meta/finals`), newest first. The PC words
 * each one from ESPN's scores with no AI ("No. 8 Gonzaga beats Portland 88-62"); the app shows the
 * wording as given. Each final is a Sports entry in the Now timeline (finalsByDay on the site).
 */
data class FinalScores(val finals: List<FinalScore>) {
    /** The finals as timeline entries, by the Spokane day each game ended. */
    val entriesByDay: Map<String, List<NewsAlert>>
        get() = finals.map { it.timelineEntry }.groupBy { it.day ?: "" }

    companion object {
        val empty = FinalScores(emptyList())

        /** Timeline entries are `score-<id>`, which is also how a saved one is recognized. */
        const val idPrefix = "score-"

        /** Firestore timestamps must already be converted. */
        fun fromFields(fields: Map<String, Any?>): FinalScores =
            FinalScores(Fields.maps(fields["finals"]).mapNotNull(FinalScore::fromFields))
    }
}

data class FinalScore(
    val id: String,
    /** "Men's Basketball", "College Football", "Pro Soccer". */
    val sport: String,
    val ended: Instant,
    val headline: String,
    /** "Final at McCarthey Athletic Center, Spokane." */
    val summary: String = "",
) {
    /** "9:14 PM · MEN'S BASKETBALL": its own time and sport, not a category name. */
    val metaLine: String
        get() = "${SpokaneTime.clockWithPeriod(ended)} · ${sport.ifEmpty { "Final" }.uppercase(Locale.US)}"

    val timelineEntry: NewsAlert
        get() = NewsAlert(
            id = FinalScores.idPrefix + id, category = AlertCategory.SPORTS, time = ended,
            label = AlertCategory.SPORTS.label, title = headline, summary = summary, isBreaking = false,
            isUpdate = false, day = Backend.dayID(ended), tag = NewsAlert.Tag.SCORE, ownMeta = metaLine,
            icon = NewsAlert.Icon.forSport(sport),
        )

    companion object {
        /** Null without an id, a headline or a readable `ended` (a converted timestamp or an ISO string). */
        fun fromFields(fields: Map<String, Any?>): FinalScore? {
            fun text(key: String) = (fields[key] as? String ?: "").trim()
            val id = (fields["id"] as? Number)?.let(Fields::numberString) ?: text("id")
            if (id.isEmpty() || text("headline").isEmpty()) return null
            val ended = Fields.date(fields["ended"]) ?: SpokaneTime.parseISO(text("ended")) ?: return null
            return FinalScore(id, text("sport"), ended, text("headline"), text("summary"))
        }
    }
}
