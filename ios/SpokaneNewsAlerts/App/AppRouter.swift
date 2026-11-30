import Foundation
import Observation

/// The website's tabs. Settings is reached from the gear in the header, not the tab bar (as on the site).
enum AppTab: String, CaseIterable, Identifiable {
    case now, roads, events, scores, saved, settings

    /// The tabs in the bottom bar. Scanner reports and school events are in Now's timeline (no tab
    /// of their own); schools are picked in a sheet.
    static let bar: [AppTab] = [.now, .roads, .events, .scores, .saved].filter { $0 != .scores || showsScores }

    /// Scores is hidden for now. Flip to bring it back.
    static let showsScores = false

    var id: String { rawValue }

    var label: String {
        switch self {
        case .now: "Now"
        case .roads: "Roads"
        case .events: "Events"
        case .scores: "Scores"
        case .saved: "Saved"
        case .settings: "Settings"
        }
    }

    var iconName: String { "tab-\(rawValue)" }

    /// The selected tab's icon: heavier strokes (Saved: filled), so the choice reads by shape, not just color.
    var selectedIconName: String {
        switch self {
        case .saved: "tab-saved-fill"
        case .settings: iconName
        default: "tab-\(rawValue)-bold"
        }
    }
}

@MainActor @Observable
final class AppRouter {
    var tab: AppTab = .now
    /// IDs of the alerts whose detail screens are pushed.
    var path: [NewsAlert.ID] = []
    /// The sign-in sheet is showing.
    var isSigningIn = false
    /// Why it opened: from the school picker it talks about keeping schools, not saving stories.
    var isSigningInForSchools = false
    /// The school picker sheet is showing (from Settings, the Schools category or Scores).
    var isPickingSchools = false
    /// The picker's "Sign in" was tapped: sign-in opens once the picker has closed.
    var signInAfterPickingSchools = false
    /// A tapped summary notification's stories, shown in a sheet over Now.
    var summary: Summary?
    /// A tapped road closure notification, waiting for the Roads tab to show it.
    var roads: RoadsRequest?
    /// Set when a notification opens a story, and taken by that story's screen (usage statistics).
    @ObservationIgnored private var openSource: ReaderAnalytics.OpenedFrom?

    func takeOpenSource() -> ReaderAnalytics.OpenedFrom? {
        defer { openSource = nil }
        return openSource
    }

    struct Summary: Identifiable, Equatable {
        let id = UUID()
        /// The notification's title, e.g. "Spokane this morning".
        let title: String
        /// Top story first.
        let alertIDs: [NewsAlert.ID]
    }

    struct RoadsRequest: Identifiable, Equatable {
        let id = UUID()
        /// Ids from `meta/roads` → `alerts[].id`, in the notification's order.
        let roadIDs: [RoadAlert.ID]
    }

    /// A plain-sentence question from the search box: its answer's screen, on the stack with the
    /// story and event screens (see `AskView.idPrefix`).
    func ask(_ question: String) {
        let question = question.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !question.isEmpty else { return }
        path.append(AskView.idPrefix + question)
    }

    /// Deep link from a tapped notification.
    func open(alertID: NewsAlert.ID) {
        summary = nil
        tab = .now
        openSource = .notification
        path = [alertID]
    }

    /// A tapped game day notification: Scores while that tab is shown, otherwise Now.
    func openGameDay() {
        summary = nil
        path = []
        tab = AppTab.showsScores ? .scores : .now
    }

    /// A tapped summary notification: its stories over the Now tab.
    func open(summaryTitle title: String, alertIDs: [NewsAlert.ID]) {
        tab = .now
        path = []
        summary = Summary(title: title, alertIDs: alertIDs)
    }

    /// A tapped road closure notification: the Roads tab, with that closure's detail open, or
    /// the list scrolled to the first one when there are several.
    func open(roadIDs: [RoadAlert.ID]) {
        summary = nil
        tab = .roads
        roads = RoadsRequest(roadIDs: roadIDs)
    }
}
