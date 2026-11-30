import SwiftUI

/// "Today in Spokane": today's alerts newest first, then yesterday and any earlier days opened.
struct NowView: View {
    @Environment(AlertsStore.self) private var store
    @Environment(BrowseState.self) private var browse
    @Environment(PrefsStore.self) private var prefs
    @Environment(AppRouter.self) private var router

    @State private var feed = TimelineFeed()
    @State private var isScrolledDown = false
    @State private var position = ScrollPosition(edge: .top)

    var body: some View {
        @Bindable var browse = browse
        ScreenScroll(title: "Today in Spokane", section: "TIMELINE\(browse.categorySuffix)", status: status) {
            VStack(spacing: 0) {
                FilterChips(allLabel: "All alerts", total: wanted.count, items: filters, selection: $browse.category,
                            onPick: { key in
                                // Schools has nothing to show until schools are picked.
                                if key == AlertCategory.schools.rawValue, prefs.prefs.schools.isEmpty {
                                    router.isPickingSchools = true
                                }
                            },
                            onEdit: { _ in router.isPickingSchools = true })

                NotificationPrompt()
                    .padding(.horizontal, 20)
                    .padding(.top, 16)

                today
                    .padding(.top, 18)
                    .padding(.horizontal, 20)

                ForEach(store.earlierDays, id: \.self) { date in
                    earlierDay(date)
                }

                Button("Show an earlier day") {
                    store.showEarlierDay()
                    ReaderAnalytics.showedEarlierDay(daysBack: store.earlierDays.count)
                }
                    .buttonStyle(ActionButtonStyle(kind: .quiet))
                    .padding(.horizontal, 20)
                    .padding(.top, 28)
            }
        }
        .scrollPosition($position)
        .onScrollGeometryChange(for: Bool.self) { geometry in
            geometry.contentOffset.y + geometry.contentInsets.top > 120
        } action: { _, scrolledDown in
            isScrolledDown = scrolledDown
            if !scrolledDown { feed.showPending() }
        }
        .refreshable {
            ReaderAnalytics.refreshed()
            await store.refresh()
            feed.receive(store.alerts, holdNewArrivals: false)
        }
        .overlay(alignment: .top) {
            if feed.pendingCount > 0 {
                NewAlertsPill(count: feed.pendingCount) {
                    withAnimation(.snappy) {
                        feed.showPending()
                        position.scrollTo(edge: .top)
                    }
                }
                .padding(.top, 6)
                .transition(.move(edge: .top).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: feed.pendingCount > 0)
        .onChange(of: store.alerts, initial: true) { _, latest in
            feed.receive(latest, holdNewArrivals: isScrolledDown)
        }
    }

    /// The categories Settings shows; tapping a selected Schools again opens the school picker.
    private var filters: [FilterItem] {
        FilterItem.categories(counting: wanted)
            .filter { item in AlertCategory(rawValue: item.key).map(prefs.prefs.shows) ?? true }
            .map { item in
                guard item.key == AlertCategory.schools.rawValue else { return item }
                var schools = item
                schools.editLabel = "Pick your schools"
                return schools
            }
    }

    private var isShowingSchools: Bool {
        browse.category == AlertCategory.schools.rawValue && browse.needle.isEmpty
    }

    /// Every loaded alert the reader's Settings let into the feed.
    private var wanted: [NewsAlert] {
        store.loadedAlerts.filter(prefs.prefs.wants)
    }

    /// Today's alerts as shown: the feed (which may be holding new arrivals) through Settings and the filters.
    private var todays: [NewsAlert] {
        feed.visible.filter(prefs.prefs.wants).filter(browse.matches)
    }

    /// Normally the day's count; offline, when the timeline on screen was last confirmed.
    private var status: String? {
        if store.isOffline, let lastUpdated = store.lastUpdated {
            return "LAST UPDATED \(SpokaneTime.clock(lastUpdated))"
        }
        guard store.phase == .loaded else { return nil }
        return TimelineFeed.countLabel(for: todays)
    }

    @ViewBuilder
    private var today: some View {
        if !todays.isEmpty {
            TimelineList(alerts: todays)
        } else {
            switch store.phase {
            case .loading:
                VStack(spacing: 0) {
                    ForEach(0..<3, id: \.self) { _ in SkeletonRow() }
                }
            case .loaded:
                if !isShowingSchools {
                    EmptyNote(text: browse.isFilteringAlerts ? "No alerts match." : "No alerts yet today.")
                }
            case .failed:
                EmptyNote(text: "Couldn’t load alerts. Pull down to try again.")
            }
        }
        if isShowingSchools, todays.isEmpty {
            schoolPrompt
        }
    }

    /// Under an empty Schools filter: why it's empty. Schools are changed from an event's detail,
    /// the filter's gear, or Settings.
    private var schoolPrompt: some View {
        Group {
            if prefs.prefs.schools.isEmpty {
                // One wrapping line starting with a link to the school picker, as in Scores.
                Text("[Pick your schools](schools:) to see their games, no-school days and events here.")
                    .tint(Palette.ink)
                    .environment(\.openURL, OpenURLAction { _ in
                        router.isPickingSchools = true
                        return .handled
                    })
            } else {
                Text("No school events today. Each one shows up at 6 AM on its day.")
            }
        }
        .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
        .foregroundStyle(Palette.secondary)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.top, 24)
    }

    private func earlierDay(_ date: Date) -> some View {
        let alerts = store.alerts(on: date)?.filter(prefs.prefs.wants).filter(browse.matches)
        return VStack(spacing: 0) {
            SubRule(leading: Self.heading(for: date, today: store.day), trailing: alerts.map { TimelineFeed.plural($0.count) })
            Group {
                if let alerts {
                    TimelineList(alerts: alerts)
                } else {
                    SkeletonRow()
                }
            }
            .padding(.top, 18)
            .padding(.horizontal, 20)
        }
        .padding(.top, 8)
    }

    /// "YESTERDAY", then "MONDAY, OCTOBER 12" for older days.
    static func heading(for date: Date, today: Date) -> String {
        let yesterday = SpokaneTime.calendar.date(byAdding: .day, value: -1, to: today) ?? today
        return SpokaneTime.isSameDay(date, yesterday) ? "YESTERDAY" : SpokaneTime.mastheadDate(date)
    }
}

private struct NewAlertsPill: View {
    let count: Int
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: "arrow.up")
                    .font(.system(size: 11, weight: .bold))
                Text(count == 1 ? "1 new alert" : "\(count) new alerts")
                    .appFont(.publicSans(600), size: 13, relativeTo: .footnote)
            }
            .foregroundStyle(Palette.onInk)
            .padding(.horizontal, 16)
            .frame(minHeight: 36)
            .background(Palette.ink, in: .capsule)
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

#if DEBUG
#Preview {
    NavigationStack {
        NowView()
    }
    .environment(AlertsStore.preview)
    .environment(BrowseState())
    .environment(PrefsStore(syncs: false))
    .environment(SavedStore(source: .local))
    .environment(AppRouter())
}

extension AlertsStore {
    static var preview: AlertsStore {
        let store = AlertsStore(source: .fixed(SampleData.alerts(), SampleData.conditions))
        store.start()
        return store
    }
}
#endif
