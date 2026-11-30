import SwiftUI

/// Road work and closures from WSDOT and the local governments, newest first.
struct RoadsView: View {
    @Environment(RoadsStore.self) private var roads
    @Environment(BrowseState.self) private var browse
    @Environment(AppRouter.self) private var router

    /// The closure whose detail is open (RoadDetail on the site).
    @State private var opened: RoadAlert?

    /// A tapped road notification is handled once the closures have loaded.
    private struct Pending: Equatable {
        let request: AppRouter.RoadsRequest.ID?
        let isLoaded: Bool
    }

    var body: some View {
        ScrollViewReader { proxy in
            screen
                .onChange(of: Pending(request: router.roads?.id, isLoaded: roads.report != nil), initial: true) {
                    showRequested(scrollingWith: proxy)
                }
        }
    }

    private var screen: some View {
        @Bindable var browse = browse
        let all = roads.report?.alerts ?? []
        let visible = all.filter { alert in
            (browse.roadSource == BrowseState.all || alert.source.rawValue == browse.roadSource) && alert.matches(browse.needle)
        }
        return ScreenScroll(title: "Roads", section: "ROAD WORK & CLOSURES", status: roads.report?.statusLine(showing: visible.count)) {
            VStack(spacing: 0) {
                FilterChips(allLabel: "All roads", total: all.count, items: Self.sourceFilters(all), selection: $browse.roadSource)
                Group {
                    if roads.report == nil {
                        VStack(spacing: 0) {
                            ForEach(0..<4, id: \.self) { _ in SkeletonRow() }
                        }
                        .padding(.top, 18)
                    } else if visible.isEmpty {
                        EmptyNote(text: browse.needle.isEmpty && browse.roadSource == BrowseState.all
                                  ? "No road work reported around Spokane." : "No road alerts match.")
                    } else {
                        let pins = RoadPin.pins(for: visible)
                        if !pins.isEmpty {
                            RoadsMapCard(pins: pins, unmapped: visible.count(where: { $0.location == nil }))
                                .padding(.top, 16)
                        }
                        LazyVStack(spacing: 0) {
                            ForEach(visible) { alert in
                                RoadRow(alert: alert) { opened = alert }
                                    .id(alert.id)
                            }
                        }
                    }
                }
                .padding(.horizontal, 20)
            }
        }
        .refreshable { await roads.refresh() }
        .sheet(item: $opened) { alert in
            RoadDetailView(alert: alert)
                .onAppear { ReaderAnalytics.openedRoad(alert) }
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
    }

    /// One closure from a tapped notification opens its detail; several scroll the list to the
    /// first. Closures that have since been cleared are skipped; if none are left, just the list.
    private func showRequested(scrollingWith proxy: ScrollViewProxy) {
        guard let request = router.roads, let report = roads.report else { return }
        router.roads = nil
        switch report.target(for: request.roadIDs) {
        case .none:
            break
        case .detail(let alert):
            opened = alert
        case .list(let first):
            // Make sure the source filter or a search isn't hiding it.
            browse.roadSource = BrowseState.all
            if let alert = report.alerts.first(where: { $0.id == first }), !alert.matches(browse.needle) {
                browse.endSearch()
            }
            Task {
                // After the tab has slid in and the rows are laid out.
                try? await Task.sleep(for: .milliseconds(400))
                withAnimation { proxy.scrollTo(first, anchor: .top) }
            }
        }
    }

    private static func sourceFilters(_ alerts: [RoadAlert]) -> [FilterItem] {
        RoadAlert.Source.allCases.map { source in
            FilterItem(key: source.rawValue, label: source.filterLabel, color: source.color,
                       count: alerts.filter { $0.source == source }.count)
        }
    }
}

struct RoadRow: View {
    let alert: RoadAlert
    let open: () -> Void

    var body: some View {
        Button(action: open) {
            VStack(alignment: .leading, spacing: 6) {
                if !alert.metaLine.isEmpty {
                    Text(alert.metaLine)
                        .monoLabel(color: alert.impact.color)
                }
                if let title = alert.title {
                    Text(title)
                        .appFont(.newsreader(600), size: 19, relativeTo: .title3, tracking: -0.01, lineHeight: 1.22)
                        .foregroundStyle(Palette.ink)
                }
                // Notices run long (WSDOT's especially), so they're set as body text, not headlines.
                Text(alert.text)
                    .appFont(.publicSans(alert.title == nil ? 500 : 400), size: 15, relativeTo: .subheadline, lineHeight: 1.45)
                    .foregroundStyle(alert.title == nil ? Palette.ink : Palette.body)
                if let context = alert.context {
                    Text(context)
                        .appFont(.publicSans(400), size: 14, relativeTo: .footnote, lineHeight: 1.4)
                        .foregroundStyle(Palette.secondary)
                }
                HStack(spacing: 7) {
                    Circle()
                        .fill(alert.source.color)
                        .frame(width: 7, height: 7)
                    Text(alert.sourceLine)
                        .monoLabel()
                }
                .padding(.top, 2)
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 18)
            .overlay(alignment: .bottom) {
                Rectangle().fill(Palette.rule).frame(height: 1)
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityHint("Opens the closure's details")
    }
}

/// One closure: impact line, the agency's heading, the notice, a street-level map when it is
/// placed, Open in Maps / View notice, and Report error (RoadDetail on the site).
struct RoadDetailView: View {
    let alert: RoadAlert

    @Environment(\.openURL) private var openURL
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    if !alert.metaLine.isEmpty {
                        Text(alert.metaLine).monoLabel(color: alert.impact.color)
                    }
                    Spacer()
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 16, weight: .medium))
                            .foregroundStyle(Palette.secondary)
                            .frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("Close")
                }
                if let title = alert.title {
                    Text(title)
                        .appFont(.publicSans(600), size: 14, relativeTo: .subheadline)
                        .foregroundStyle(Palette.secondary)
                }
                Text(alert.text)
                    .appFont(.newsreader(600), size: 24, relativeTo: .title2, tracking: -0.015, lineHeight: 1.2)
                    .foregroundStyle(Palette.ink)
                    .accessibilityAddTraits(.isHeader)
                if let context = alert.context {
                    Text(context)
                        .appFont(.publicSans(400), size: 16, relativeTo: .body, lineHeight: 1.5)
                        .foregroundStyle(Palette.body)
                }
                HStack(spacing: 7) {
                    Circle().fill(alert.source.color).frame(width: 7, height: 7)
                    Text(alert.sourceLine).monoLabel()
                }
                if let location = alert.location {
                    SpotMap(location: location, color: alert.impact.color, label: alert.roads.first ?? alert.source.shortLabel.capitalized)
                        .frame(height: 220)
                        .clipShape(.rect(cornerRadius: 12))
                }
                HStack(spacing: 10) {
                    if let location = alert.location, let maps = RoadPin(location: location, alerts: [alert]).mapsURL {
                        Button("Open in Maps") {
                            ReaderAnalytics.openedLink(kind: "map", url: maps)
                            openURL(maps)
                        }
                            .buttonStyle(ActionButtonStyle(kind: .outlined))
                    }
                    if let url = alert.url {
                        Button("View notice") {
                            ReaderAnalytics.openedLink(kind: "road_notice", url: url)
                            openURL(url)
                        }
                            .buttonStyle(ActionButtonStyle(kind: .quiet))
                    }
                }
                ReportErrorButton(report: .road(alert))
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
        }
        .background(Palette.paper.ignoresSafeArea())
    }
}

extension RoadAlert.Impact {
    var color: Color {
        switch self {
        case .high: Palette.accent
        case .medium: AlertCategory.traffic.color
        case .low, .unknown: Palette.secondary
        }
    }
}

extension RoadAlert.Source {
    /// The site's source colors (ROAD_SOURCES in App.jsx).
    var color: Color {
        switch self {
        case .wsdot: Color(hex: 0x3E7A5A)
        case .spokane: Color(hex: 0x2F5E8C)
        case .valley: Color(hex: 0x8C5A2F)
        case .county: Color(hex: 0x6B4F8C)
        }
    }
}
