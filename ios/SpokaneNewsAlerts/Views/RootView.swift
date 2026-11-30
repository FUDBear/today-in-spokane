import SwiftUI

struct RootView: View {
    @Environment(AppRouter.self) private var router
    @Environment(AlertsStore.self) private var store
    @Environment(RoadsStore.self) private var roads
    @Environment(EventsStore.self) private var events
    @Environment(ScoresStore.self) private var scores
    @Environment(SchoolsStore.self) private var schools
    @Environment(SavedStore.self) private var saved
    @Environment(PrefsStore.self) private var prefs
    @Environment(AccountStore.self) private var accounts
    @Environment(PushManager.self) private var push
    @Environment(AlertPreferences.self) private var pushPreferences
    @Environment(LocationReader.self) private var locations
    @Environment(BrowseState.self) private var browse
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// The tab on screen and the one sliding out, changed together in one animation when the
    /// router's tab changes (from the tab bar, the gear or a tapped notification).
    @State private var shown: AppTab = .now
    @State private var leaving: AppTab?
    @State private var width: CGFloat = 400
    /// Ticks each minute, so a school event joins the timeline once its 6 AM has come.
    @State private var minute = Date.now

    var body: some View {
        @Bindable var router = router

        NavigationStack(path: $router.path) {
            ZStack {
                // All tabs stay alive so each keeps its scroll position across tab switches. The
                // new tab slides in from the side it sits on in the tab bar; the old one slides out.
                tab(.now) { NowView() }
                tab(.roads) { RoadsView() }
                tab(.events) { EventsView() }
                if AppTab.showsScores {
                    tab(.scores) { ScoresView() }
                }
                tab(.saved) { SavedView() }
                tab(.settings) { SettingsView() }
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            // Hide tabs waiting off the sides, but let the timeline scroll up under the status
            // bar's fade.
            .clipShape(SidesOnly())
            .safeAreaInset(edge: .bottom, spacing: 0) {
                TabBar(selection: $router.tab)
            }
            .overlay { StatusBarFade() }
            .background(Palette.paper.ignoresSafeArea())
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: NewsAlert.ID.self) { id in
                // Answers, events and stories share the stack; the id's start says which it is.
                if id.hasPrefix(AskView.idPrefix) {
                    AskView(question: String(id.dropFirst(AskView.idPrefix.count)))
                } else if id.hasPrefix(LocalEvents.idPrefix) {
                    EventDetailView(eventID: id)
                } else {
                    StoryDetailView(alertID: id)
                }
            }
        }
        .tint(Palette.ink)
        .sheet(item: $router.summary) { summary in
            SummarySheet(summary: summary)
        }
        .sheet(isPresented: $router.isSigningIn, onDismiss: {
            // Closing the sheet without signing in drops a save that was waiting on it.
            if accounts.account == nil { saved.pendingSave = nil }
            router.isSigningInForSchools = false
        }) {
            SignInSheet(forSchools: router.isSigningInForSchools)
        }
        .sheet(isPresented: $router.isPickingSchools, onDismiss: {
            // "Sign in" in the picker: one sheet at a time, so sign-in opens once it has closed.
            if router.signInAfterPickingSchools {
                router.signInAfterPickingSchools = false
                router.isSigningInForSchools = true
                router.isSigningIn = true
            }
        }) {
            SchoolPickerSheet()
                .presentationDetents([.large])
                .presentationDragIndicator(.visible)
        }
        .onChange(of: router.isPickingSchools) { _, isPicking in
            if isPicking { schools.start(watching: prefs.prefs.schools) }
        }
        .task {
            accounts.start()
            store.start()
            // The timeline's card asks for notifications first, so iOS's prompt comes with a reason.
            await push.refreshAuthorization()
        }
        .task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(60))
                minute = .now
            }
        }
        .onChange(of: SchoolInputs(picked: prefs.prefs.schools, events: schools.events, list: schools.schools, minute: minute),
                  initial: true) { _, inputs in
            store.setSchoolEntries(SchoolTimeline.entriesByDay(picked: inputs.picked, events: inputs.events,
                                                               names: inputs.names, now: .now))
        }
        .onChange(of: router.tab, initial: true) { _, tab in
            if tab != shown {
                withAnimation(reduceMotion ? .easeInOut(duration: 0.2) : .smooth(duration: 0.34)) {
                    leaving = shown
                    shown = tab
                }
            }
            ReaderAnalytics.viewedTab(tab)
            // Each tab's data is read the first time it is opened, as on the website. The school
            // list is needed for Scores (the picked schools' games) and Settings (their names).
            switch tab {
            case .roads: roads.start()
            case .events: events.start()
            case .scores:
                scores.start()
                schools.start(watching: prefs.prefs.schools)
            case .settings: schools.start(watching: prefs.prefs.schools)
            case .now, .saved: break
            }
        }
        .onChange(of: scenePhase) { _, phase in
            guard phase == .active else { return }
            store.rolloverIfNeeded()
            scores.rolloverIfNeeded()
            push.clearBadge()
            Task { await push.refreshAuthorization() }
            // "Near me" from the phone's location: re-read it each time the app opens.
            Task { await pushPreferences.refreshNearMeLocation(using: locations, push: push) }
        }
        .onChange(of: prefs.prefs.schools, initial: true) { _, picked in
            // Picks change on this phone or arrive from the website. Picked schools' events go
            // into the timeline, so their calendars are read from launch.
            if picked.isEmpty {
                schools.watch(picked)
            } else {
                schools.start(watching: picked)
            }
        }
        .onChange(of: LunchInputs(picked: prefs.prefs.schools, list: schools.schools), initial: true) { _, inputs in
            // Whose school lunch: the levels of the picked schools (an elementary and a high school
            // picked means both menus). Until the school list has loaded, last time's levels stand.
            let levels = inputs.list.map { SchoolLunch.levels(picked: inputs.picked, schools: $0) }
                ?? (inputs.picked.isEmpty ? [] : pushPreferences.lunchLevels)
            store.setLunchLevels(levels)
            if pushPreferences.setLunchLevels(levels) { push.syncTopics() }
        }
        .task(id: SearchInputs(needle: browse.needle, tab: router.tab)) {
            // Search words count once the reader has stopped typing (1.5 s, as on the site).
            guard !browse.needle.isEmpty else { return }
            try? await Task.sleep(for: .seconds(1.5))
            guard !Task.isCancelled else { return }
            ReaderAnalytics.searched(browse.needle, view: router.tab, results: searchResults)
        }
        .onChange(of: reader, initial: true) { _, reader in
            ReaderAnalytics.setReader(reader)
        }
        .onChange(of: accounts.account?.uid, initial: true) { _, uid in
            // Saved stories and Settings follow the signed-in account, as on the website.
            saved.bind(uid: uid)
            prefs.bind(uid: uid)
        }
    }

    /// How many results the search has on the tab in view (nil where that isn't counted).
    private var searchResults: Int? {
        switch router.tab {
        case .now: store.loadedAlerts.filter(prefs.prefs.wants).filter(browse.matches).count
        case .saved: saved.alerts.filter(browse.matches).count
        case .events:
            (events.events?.events ?? []).filter { $0.isCurrent(now: .now) }.filter(browse.matches).count
        case .roads, .scores, .settings: nil
        }
    }

    /// The reader in broad strokes, for usage statistics (user properties).
    private var reader: ReaderAnalytics.Reader {
        ReaderAnalytics.Reader(
            signedIn: accounts.account != nil, theme: prefs.prefs.appTheme.rawValue,
            morningForecast: pushPreferences.forecastOn,
            hiddenCategories: AlertCategory.allCases.count - prefs.prefs.shownCategoryCount,
            schoolsPicked: prefs.prefs.schools.count,
            schoolLunch: store.lunchLevels.isEmpty ? "off" : store.lunchLevels.map(\.rawValue).joined(separator: ","),
            notifications: [.authorized, .provisional, .ephemeral].contains(push.authorization),
            nearMe: pushPreferences.nearMe.isOn)
    }

    private func tab(_ tab: AppTab, @ViewBuilder content: () -> some View) -> some View {
        let isShown = shown == tab
        let isMoving = isShown || leaving == tab
        // Tabs to the left of the one on screen wait off the left edge, the rest off the right.
        let side: CGFloat = Self.order(tab) < Self.order(shown) ? -1 : 1
        return content()
            .environment(\.isActiveTab, router.tab == tab)
            .offset(x: isShown || reduceMotion ? 0 : side * width)
            // The tab sliding out stays drawn until it is off screen; with Reduce Motion on, the
            // two crossfade in place instead.
            .opacity(isShown || (leaving == tab && !reduceMotion) ? 1 : 0)
            // Only the two tabs changing places animate; the rest move to their side unseen.
            .transaction { if !isMoving { $0.animation = nil } }
            .allowsHitTesting(router.tab == tab)
            .accessibilityHidden(router.tab != tab)
    }

    /// A tab's place, left to right: the tab bar's order, with Settings (from the gear) after Saved.
    private static func order(_ tab: AppTab) -> Int {
        AppTab.allCases.firstIndex(of: tab) ?? 0
    }
}

/// Clips the left and right edges only; content can still draw above and below the frame.
private struct SidesOnly: Shape {
    func path(in rect: CGRect) -> Path {
        Path(rect.insetBy(dx: 0, dy: -10_000))
    }
}

/// What decides whose school lunch shows: the picked schools and the list that says what level each is.
private struct LunchInputs: Equatable {
    let picked: [Int]
    let list: [School]?
}

/// What a search is counted by: the words, and the tab they were typed on.
private struct SearchInputs: Equatable {
    let needle: String
    let tab: AppTab
}

/// What the timeline's school entries are made from.
private struct SchoolInputs: Equatable {
    let picked: [Int]
    let events: [Int: [SchoolEvent]]
    let list: [School]?
    let minute: Date

    var names: [Int: String] {
        Dictionary((list ?? []).map { ($0.id, $0.name) }, uniquingKeysWith: { first, _ in first })
    }
}
