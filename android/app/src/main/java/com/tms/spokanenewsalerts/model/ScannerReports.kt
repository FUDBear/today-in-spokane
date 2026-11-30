package com.tms.spokanenewsalerts.model

import java.time.Instant

/**
 * Reports heard on public safety radio, from `meta/reports` (written by the PC's scanner step,
 * scanner_alerts.py). Unconfirmed by nature: the wording is built by code from a fixed set of
 * incident types and checked streets, never the radio transcript. They are shown in the Now
 * timeline among the stories, filed under a real category with a SCANNER tag (reportsByDay in data.js).
 */
data class ScannerReports(val reports: List<ScannerReport>) {
    /** The reports as timeline entries, by Spokane day ID. */
    val entriesByDay: Map<String, List<NewsAlert>>
        get() = reports.map { it.timelineEntry }.groupBy { it.day ?: "" }

    companion object {
        val empty = ScannerReports(emptyList())

        /** Shown when a report is opened (REPORT_NOTE in data.js). */
        const val note = "Heard on police, fire and State Patrol dispatch radio and transcribed by software. " +
            "Unconfirmed: a call can be cancelled, misheard or turn out to be nothing."

        fun fromFields(fields: Map<String, Any?>): ScannerReports =
            ScannerReports(Fields.maps(fields["reports"]).mapNotNull(ScannerReport::fromFields))
    }
}

data class ScannerReport(
    val id: String,
    val time: Instant,
    val type: String,
    val text: String,
    /** "Spokane", "Spokane County", "Spokane area". */
    val area: String = "",
    /** Where it is, when the PC could place the corner or block it names. */
    val location: RoadAlert.Location? = null,
    /**
     * The PC's fixed-wording summary line, e.g. "Near The Y · Heard on fire dispatch · Avoid the
     * area so crews can work" (neighborhood, which dispatch, radio calls, advice). May be empty.
     */
    val details: String = "",
    /** The whole street as encoded polylines when no exact spot was given (see [StreetLine]). */
    val line: List<String> = emptyList(),
) {
    /** The story screen's text: the summary line, a blank line, then the radio note (reportsByDay). */
    val summary: String
        get() = if (details.isEmpty()) ScannerReports.note else "$details\n\n${ScannerReports.note}"

    /**
     * How the report appears in the timeline: under its real category (a crash under Traffic),
     * with its summary line as the preview under the headline.
     */
    val timelineEntry: NewsAlert
        get() {
            val category = AlertCategory.fromReportType(type)
            return NewsAlert(
                id = id, category = category, time = time, label = category.label, title = text,
                summary = summary, source = "Heard on dispatch radio", isBreaking = false,
                location = area.ifEmpty { null }, isUpdate = false, day = Backend.dayID(time),
                tag = NewsAlert.Tag.SCANNER, coordinate = location,
                streetLine = if (location == null && line.isNotEmpty()) line else null,
                // Downed power lines sit under Weather but show a lightning bolt (REPORT_ICONS on the site).
                icon = if (type == "lines_down") NewsAlert.Icon.LIGHTNING else null,
            )
        }

    companion object {
        /** `ts` is an ISO string (or an already converted timestamp). Null without text or a time. */
        fun fromFields(fields: Map<String, Any?>): ScannerReport? {
            val text = Fields.text(fields["text"]) ?: return null
            val time = (fields["ts"] as? String)?.let(SpokaneTime::parseISO) ?: Fields.date(fields["ts"]) ?: return null
            return ScannerReport(
                id = fields["id"] as? String ?: "${Fields.secondsText(time)}-$text",
                time = time,
                type = fields["type"] as? String ?: "",
                text = text,
                area = fields["area"] as? String ?: "",
                location = RoadAlert.Location.of(Fields.double(fields["lat"]), Fields.double(fields["lng"])),
                details = (fields["details"] as? String)?.trim() ?: "",
                line = (fields["line"] as? List<*> ?: emptyList<Any?>()).filterIsInstance<String>().filter { it.isNotEmpty() },
            )
        }
    }
}
