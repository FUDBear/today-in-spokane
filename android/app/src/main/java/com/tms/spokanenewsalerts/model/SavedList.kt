package com.tms.spokanenewsalerts.model

import java.time.Instant

/**
 * Saved stories, kept in the reader's account so they match the website and follow them to any
 * device: ONE document, `users/{uid}/lists/saved` = `{ items: { <alertId>: entry }, updatedAt }`
 * (useSaved in site/src/data.js), so opening the app costs one read however many are saved.
 * At most [limit]; saving one more drops the oldest. As on the site, saving needs an account.
 * This is the list's logic; the data layer reads and writes the document.
 */
object SavedList {
    /** The site's SAVED_MAX; the security rules refuse a list longer than this. */
    const val limit = 200

    /** `users/{uid}/lists/saved`, and the old one-document-per-story collection `users/{uid}/saved`. */
    const val usersCollection = "users"
    const val listsCollection = "lists"
    const val savedDocument = "saved"
    const val oldSavedCollection = "saved"
    const val itemsField = "items"
    const val updatedAtField = "updatedAt"
    const val savedAtField = "savedAt"

    /** The list's stories, newest first, and when each was saved. */
    data class Decoded(val alerts: List<NewsAlert>, val savedAt: Map<String, Instant>)

    /**
     * One list entry: the site's saved fields ([NewsAlert.savedFields]). When writing, the data
     * layer turns `time` into a Timestamp and adds `savedAt` (the server's time).
     */
    fun entry(alert: NewsAlert): Map<String, Any?> = alert.savedFields

    /**
     * Reads the list document (null: no list yet, nothing saved). Timestamps inside each entry
     * must already be converted. The item's key fills in a missing id; entries that can't be read
     * are skipped.
     */
    fun decode(data: Map<String, Any?>?): Decoded {
        val items = Fields.map(data?.get(itemsField)) ?: emptyMap()
        val alerts = mutableListOf<NewsAlert>()
        val savedAt = mutableMapOf<String, Instant>()
        for ((id, value) in items) {
            val fields = Fields.map(value)?.toMutableMap() ?: continue
            if ((fields["id"] as? String).isNullOrEmpty()) fields["id"] = id
            val alert = NewsAlert.fromSavedFields(fields) ?: continue
            alerts += alert
            Fields.date(fields[savedAtField])?.let { savedAt[alert.id] = it }
        }
        return Decoded(alerts.sortedByDescending { it.time }, savedAt)
    }

    /**
     * The story to drop so one more fits: the earliest saved (by story time when a save time is
     * missing), or null while there is room. `others` are the saved ids without the one being saved.
     */
    fun oldestToDrop(others: List<String>, savedAt: Map<String, Instant>, times: Map<String, Instant>, limit: Int = SavedList.limit): String? {
        if (others.size < limit) return null
        return others.minByOrNull { savedAt[it] ?: times[it] ?: Instant.MIN }
    }

    /**
     * When saving `alert` into a list holding `saved`: the id whose key is deleted in the same
     * write (the list is full), or null.
     */
    fun dropWhenSaving(alert: NewsAlert, saved: List<NewsAlert>, savedAt: Map<String, Instant>): String? =
        oldestToDrop(
            others = saved.map { it.id }.filter { it != alert.id },
            savedAt = savedAt,
            times = saved.reversed().associate { it.id to it.time },   // a repeated id keeps its first story's time
        )
}
