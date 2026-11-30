package com.tms.spokanenewsalerts.model

import java.util.Locale

/**
 * Search and filter choices, shared across tabs as on the website: one search box for every
 * view, a category filter for Now and Saved, a source filter for Roads and a sport filter for Scores.
 * Immutable: hold it in a state flow and change it with `copy`.
 */
data class BrowseState(
    val query: String = "",
    val isSearching: Boolean = false,
    /** An [AlertCategory.rawValue], or [all]. */
    val category: String = all,
    /** A [RoadAlert.Source.rawValue], or [all]. */
    val roadSource: String = all,
    val sport: String = all,
    /** An [EventKind.rawValue], or [all]: the Events view's own filter. */
    val eventKind: String = all,
    /** A day picked on the Events strip; null shows every day. */
    val eventDay: java.time.LocalDate? = null,
) {
    /** The search text as the `matches` functions take it: trimmed and lowercased. */
    val needle: String get() = query.trim().lowercase()

    val selectedCategory: AlertCategory? get() = AlertCategory.fromRaw(category)

    /** True when the category filter or search is narrowing alerts. */
    val isFilteringAlerts: Boolean get() = selectedCategory != null || needle.isNotEmpty()

    /** " · TRAFFIC" for sub-rules while a category is picked. */
    val categorySuffix: String get() = selectedCategory?.let { " · ${it.label.uppercase(Locale.US)}" } ?: ""

    fun matches(alert: NewsAlert): Boolean =
        (selectedCategory == null || alert.category == selectedCategory) && alert.matches(needle)

    val selectedEventKind: EventKind? get() = EventKind.fromRaw(eventKind)

    fun matches(event: LocalEvent): Boolean = (selectedEventKind == null || event.kind == selectedEventKind) && event.matches(needle)

    fun endSearch(): BrowseState = copy(query = "", isSearching = false)

    companion object {
        const val all = "all"
    }
}

/** One filter chip: its key, label and count (the UI adds the color). */
data class FilterItem(
    val key: String,
    val label: String,
    val count: Int,
    /**
     * Set when tapping the filter again, once selected, edits it (Schools: pick schools). It
     * then shows a small gear.
     */
    val editLabel: String? = null,
) {
    val id: String get() = key

    companion object {
        /** The site's categories with how many of `alerts` fall in each. */
        fun categories(alerts: List<NewsAlert>): List<FilterItem> =
            AlertCategory.entries.map { category ->
                FilterItem(category.rawValue, category.label, alerts.count { it.category == category })
            }
    }
}
