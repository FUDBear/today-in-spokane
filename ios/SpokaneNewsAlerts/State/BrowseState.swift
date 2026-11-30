import Foundation
import Observation

/// Search and filter choices, shared across tabs as on the website: one search box for every
/// view, a category filter for Now and Saved, a source filter for Roads, a kind and a day for Events
/// and a sport filter for Scores.
@MainActor @Observable
final class BrowseState {
    static let all = "all"

    var query = ""
    var isSearching = false
    var category = BrowseState.all
    var roadSource = BrowseState.all
    var sport = BrowseState.all
    /// Events: the kind picked, and the day picked in the strip of days (nil: every coming day).
    var eventKind = BrowseState.all
    var eventDay: Date?

    var needle: String {
        query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    var selectedCategory: AlertCategory? {
        AlertCategory(rawValue: category)
    }

    /// True when the category filter or search is narrowing alerts.
    var isFilteringAlerts: Bool {
        selectedCategory != nil || !needle.isEmpty
    }

    /// " · TRAFFIC" for sub-rules while a category is picked.
    var categorySuffix: String {
        selectedCategory.map { " · \($0.label.uppercased())" } ?? ""
    }

    func matches(_ alert: NewsAlert) -> Bool {
        (selectedCategory == nil || alert.category == selectedCategory) && alert.matches(needle)
    }

    var selectedEventKind: EventKind? {
        EventKind(rawValue: eventKind)
    }

    func matches(_ event: LocalEvent) -> Bool {
        (selectedEventKind == nil || event.kind == selectedEventKind) && event.matches(needle)
    }

    func endSearch() {
        query = ""
        isSearching = false
    }
}
