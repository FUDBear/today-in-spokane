package com.tms.spokanenewsalerts.model

/**
 * "Report error": a reader says what's wrong with a story or road closure. Each report is one
 * document in `errorReports`, which anyone may add to and nobody can read; the PC dashboard's User
 * reports page lists them. The security rules accept exactly these fields and reason keys
 * (`sendErrorReport` in the site's data.js), so they must match.
 */
data class ErrorReport(
    val kind: Kind,
    val itemID: String,
    /** YYYY-MM-DD, or "" for road closures. */
    val day: String,
    val headline: String,
) {
    enum class Kind(val rawValue: String) {
        ALERT("alert"), REPORT("report"), NWS("nws"), ROAD("road")
    }

    /** A choice in the sheet: the key stored and the label shown. */
    data class Reason(val key: String, val label: String) {
        val id: String get() = key
    }

    /** The choices offered for this kind of report. */
    val reasons: List<Reason> get() = if (kind == Kind.ROAD) roadReasons else storyReasons

    /**
     * The document the rules accept, without `createdAt` (the server's time, added when sending).
     * Reasons are limited to this kind's keys, in the sheet's order. `uid` is the signed-in
     * reader's, or null (written as null).
     */
    fun fields(reasons: Set<String>, message: String, uid: String?, appVersion: String): Map<String, Any?> = mapOf(
        "kind" to kind.rawValue,
        "itemId" to Fields.prefix(itemID, 100),
        "day" to Fields.prefix(day, 10),
        "headline" to Fields.prefix(headline, 300),
        "reasons" to this.reasons.map { it.key }.filter { it in reasons },
        "message" to Fields.prefix(message.trim(), messageLimit),
        "uid" to uid,
        "platform" to platform,
        "appVersion" to Fields.prefix(appVersion, 20),
        "status" to "new",
    )

    companion object {
        /** The collection the reports are added to. */
        const val collection = "errorReports"

        /** As the rules and the dashboard name this app. */
        const val platform = "android"

        /** The site's REPORT_REASONS, in its order. */
        val storyReasons: List<Reason> = listOf(
            Reason("wrong_location", "Wrong location"),
            Reason("missing_info", "Missing information"),
            Reason("wrong_details", "Wrong details"),
            Reason("outdated", "Outdated or already over"),
            Reason("not_local", "Not in the Spokane area"),
            Reason("duplicate", "Duplicate story"),
            Reason("names_person", "Names a private person"),
            Reason("other", "Something else"),
        )
        val roadReasons: List<Reason> = listOf(
            Reason("wrong_location", "Wrong location"),
            Reason("reopened", "Already reopened"),
            Reason("wrong_details", "Wrong details"),
            Reason("not_local", "Not in the Spokane area"),
            Reason("other", "Something else"),
        )
        const val messageLimit = 1000

        fun story(alert: NewsAlert): ErrorReport {
            val kind = when (alert.tag) {
                NewsAlert.Tag.SCANNER -> Kind.REPORT
                NewsAlert.Tag.NWS -> Kind.NWS
                // Freeway slowdowns are reported as stories, as on the site; school events and final scores have no Report error.
                null, NewsAlert.Tag.FLOW, NewsAlert.Tag.SCHOOL, NewsAlert.Tag.LUNCH, NewsAlert.Tag.FORECAST, NewsAlert.Tag.SCORE -> Kind.ALERT
            }
            return ErrorReport(kind, alert.id, alert.day ?: Backend.dayID(alert.time), alert.title)
        }

        fun road(alert: RoadAlert): ErrorReport = ErrorReport(Kind.ROAD, alert.id, "", alert.text)

        /** The rules need a reason or a note. */
        fun canSend(reasons: Set<String>, message: String): Boolean = reasons.isNotEmpty() || message.trim().isNotEmpty()
    }
}
