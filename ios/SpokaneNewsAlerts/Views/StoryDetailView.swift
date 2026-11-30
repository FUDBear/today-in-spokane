import MapKit
import SwiftUI

struct StoryDetailView: View {
    let alertID: NewsAlert.ID

    @Environment(AlertsStore.self) private var store
    @Environment(SavedStore.self) private var saved
    @Environment(AppRouter.self) private var router
    @Environment(\.storyOpenSource) private var openSource

    @State private var fetched: NewsAlert?
    @State private var isMissing = false
    /// The last copy shown, so the page stays put if the alert leaves the timeline while it's open
    /// (a school event whose school was just dropped).
    @State private var shown: NewsAlert?

    /// The live copy when the alert is on today's timeline, then the saved copy, then whatever a
    /// deep link had to fetch.
    private var alert: NewsAlert? {
        store.loadedAlerts.first { $0.id == alertID } ?? saved.alert(withID: alertID) ?? fetched ?? shown
    }

    var body: some View {
        ScrollView {
            Group {
                if let alert {
                    // The morning forecast has a screen of its own; a saved copy of one reads as a story.
                    if let forecast = alert.forecast {
                        ForecastDetailView(alert: alert, forecast: forecast)
                    } else {
                        StoryContent(alert: alert)
                    }
                } else if isMissing {
                    EmptyNote(text: "This alert is no longer available.")
                } else {
                    ProgressView()
                        .frame(maxWidth: .infinity)
                        .padding(.top, 80)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 32)
        }
        // The timeline's soft fade under the status bar and back button, not a hard edge.
        .hidingTopScrollEdgeEffect()
        .overlay { StatusBarFade() }
        .background(Palette.paper.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackgroundVisibility(.hidden, for: .navigationBar)
        .onChange(of: alert, initial: true) { _, latest in
            if let latest { shown = latest }
        }
        .task(id: alertID) {
            let source = openSource ?? router.takeOpenSource() ?? (router.tab == .saved ? .saved : .now)
            if let alert {
                ReaderAnalytics.openedStory(alert, from: source)
                return
            }
            fetched = await store.alert(withID: alertID)
            isMissing = fetched == nil
            if let fetched { ReaderAnalytics.openedStory(fetched, from: source) }
        }
    }
}

private struct StoryContent: View {
    let alert: NewsAlert

    @Environment(AppRouter.self) private var router

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                CategoryBadge(category: alert.category, icon: alert.icon, diameter: 28, iconSize: 18)
                Text(alert.metaLine())
                    .monoLabel(color: alert.isBreaking ? Palette.accent : Palette.secondary)
                if let tag = alert.tag, tag.showsPill {   // scanner reports carry no tag; their source line says it
                    TagPill(tag: tag)
                }
            }

            Text(alert.title)
                .appFont(.newsreader(600), size: 26, relativeTo: .title1, tracking: -0.015, lineHeight: 1.15)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)

            if let location = alert.location {
                Text(location)
                    .appFont(.publicSans(600), size: 14, relativeTo: .subheadline)
                    .foregroundStyle(Palette.secondary)
            }

            if let imageURL = alert.imageURL {
                AlertPhoto(url: imageURL)
                    .aspectRatio(16 / 10, contentMode: .fit)
                    .clipShape(.rect(cornerRadius: 12))
            }

            if !alert.summary.isEmpty {
                Text(alert.summary)
                    .appFont(.publicSans(400), size: 16, relativeTo: .body, lineHeight: 1.55)
                    .foregroundStyle(Palette.body)
            }

            if alert.showsMap, let coordinate = alert.coordinate {
                SpotMap(location: coordinate, color: alert.category.color, label: alert.location ?? alert.label)
                    .frame(height: 220)
                    .clipShape(.rect(cornerRadius: 12))
            }

            // A whole-street scanner report: the street highlighted, with a caption saying why.
            if alert.showsStreet, let paths = alert.streetLine {
                let places = StreetLine.places(paths)
                VStack(alignment: .leading, spacing: 8) {
                    StreetMap(places: places, color: alert.category.color, label: alert.location ?? alert.label)
                        .frame(height: 220)
                        .clipShape(.rect(cornerRadius: 12))
                    Text(alert.tag == .flow ? "The slow stretch, from sensor to sensor." : StreetLine.note(placeCount: places.count))
                        .appFont(.publicSans(400), size: 13, relativeTo: .footnote, lineHeight: 1.4)
                        .foregroundStyle(Palette.secondary)
                }
            }

            // Entries that are someone else's own data name where it comes from.
            switch alert.tag {
            case .nws: SourceBlock(heading: "ISSUED BY", text: "National Weather Service")
            case .flow: SourceBlock(heading: "SOURCE", text: "WSDOT road sensors")
            case .lunch: SourceBlock(heading: "MENU FROM", text: "Spokane Public Schools")
            default: EmptyView()
            }

            actions
                .padding(.top, 2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var actions: some View {
        VStack(spacing: 10) {
            // The school lunch links to the district's menus page.
            if alert.tag == .lunch, let menus = alert.sourceURL {
                OutboundLink(kind: "school_menus", url: menus) { Text("All menus") }
                    .buttonStyle(ActionButtonStyle(kind: .filled))
            }

            SaveStoryButton(alert: alert)

            // School events: no Share (the link works only for readers who picked the school) and no
            // Report error (the calendar is the school's own); a small link to change schools instead.
            if alert.tag == .school {
                Button {
                    router.isPickingSchools = true
                } label: {
                    HStack(spacing: 6) {
                        Image(AlertCategory.schools.iconName)
                            .resizable()
                            .frame(width: 14, height: 14)
                        Text("Change schools")
                            .appFont(.publicSans(600), size: 14, relativeTo: .footnote)
                    }
                    .foregroundStyle(Palette.secondary)
                    .frame(minHeight: 44)
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .frame(maxWidth: .infinity, alignment: .leading)
            } else {
                HStack(spacing: 10) {
                    ShareStoryButton(alert: alert)

                    // No Report error where the text is someone else's own (scores, the lunch menu).
                    if alert.canReportError {
                        ReportErrorButton(report: .story(alert), alert: alert)
                    }
                }
            }
        }
    }
}

/// "Report error" (flag) next to Share on stories and road closures; opens `ReportErrorSheet`.
struct ReportErrorButton: View {
    let report: ErrorReport
    /// The story it is about, for usage statistics (nil for road closures).
    var alert: NewsAlert? = nil
    @State private var isReporting = false

    var body: some View {
        Button {
            isReporting = true
        } label: {
            HStack(spacing: 8) {
                Image(systemName: "flag")
                    .font(.system(size: 14, weight: .medium))
                Text("Report error")
            }
        }
        .buttonStyle(ActionButtonStyle(kind: .quiet))
        .sheet(isPresented: $isReporting) {
            ReportErrorSheet(report: report, alert: alert)
        }
    }
}

/// Full-width action button: filled ink, ink outline, or a quieter outline.
struct ActionButtonStyle: ButtonStyle {
    enum Kind { case filled, outlined, quiet }

    let kind: Kind

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .appFont(.publicSans(600), size: 15, relativeTo: .subheadline)
            .foregroundStyle(kind == .filled ? Palette.onInk : Palette.ink)
            .frame(maxWidth: .infinity, minHeight: 48)
            .background(kind == .filled ? Palette.ink : Color.clear, in: .rect(cornerRadius: 8))
            .overlay {
                if kind != .filled {
                    RoundedRectangle(cornerRadius: 8)
                        .strokeBorder(kind == .outlined ? Palette.ink : Palette.timelineLine, lineWidth: 1)
                }
            }
            .contentShape(.rect(cornerRadius: 8))
            .opacity(configuration.isPressed ? 0.6 : 1)
    }
}

#if DEBUG
#Preview {
    NavigationStack {
        StoryDetailView(alertID: "sample-fire")
    }
    .environment(AlertsStore.preview)
    .environment(SavedStore(source: .local))
    .environment(AppRouter())
}
#endif

/// A small map at street level, a few blocks around one pin (fire and traffic stories, road closures).
/// A street with no exact spot (scanner reports): a wide soft band under a solid line in the
/// category color, zoomed to fit. When the name is in several places, the map zooms out to show
/// them all, so each place is also circled (RoadMap.jsx).
struct StreetMap: View {
    let places: [[[CLLocationCoordinate2D]]]
    let color: Color
    let label: String

    var body: some View {
        let pieces = places.flatMap { $0 }
        Map(initialPosition: .rect(Self.fit(pieces.flatMap { $0 }, padding: places.count > 1 ? 0.25 : 0.15)),
            interactionModes: [.zoom, .pan]) {
            ForEach(pieces.indices, id: \.self) { index in
                MapPolyline(coordinates: pieces[index])
                    .stroke(color.opacity(0.25), style: StrokeStyle(lineWidth: 12, lineCap: .round, lineJoin: .round))
            }
            ForEach(pieces.indices, id: \.self) { index in
                MapPolyline(coordinates: pieces[index])
                    .stroke(color.opacity(0.95), style: StrokeStyle(lineWidth: 5, lineCap: .round, lineJoin: .round))
            }
            if places.count > 1 {
                ForEach(places.indices, id: \.self) { index in
                    Annotation("", coordinate: Self.center(places[index].flatMap { $0 })) {
                        Circle()
                            .fill(color.opacity(0.18))
                            .strokeBorder(color.opacity(0.95), lineWidth: 2.5)
                            .frame(width: 32, height: 32)
                    }
                    .annotationTitles(.hidden)
                }
            }
        }
        .mapStyle(.standard(emphasis: .muted, pointsOfInterest: .excludingAll))
        .accessibilityLabel("Map of \(label), with the street highlighted")
    }

    /// The points' bounding box, widened by `padding` (a share of its size) and never smaller than
    /// a few blocks (the site fits with maxZoom 16).
    static func fit(_ points: [CLLocationCoordinate2D], padding: Double) -> MKMapRect {
        let rects = points.map { MKMapRect(origin: MKMapPoint($0), size: MKMapSize(width: 0, height: 0)) }
        let box = rects.dropFirst().reduce(rects.first ?? .null) { $0.union($1) }
        let minimum = MKMapPointsPerMeterAtLatitude(points.first?.latitude ?? 47.66) * 500
        let width = max(box.size.width, minimum)
        let height = max(box.size.height, minimum)
        let padded = MKMapRect(x: box.midX - width / 2, y: box.midY - height / 2, width: width, height: height)
        return padded.insetBy(dx: -width * padding, dy: -height * padding)
    }

    /// The middle of a place's bounding box (L.latLngBounds(...).getCenter() on the site).
    static func center(_ points: [CLLocationCoordinate2D]) -> CLLocationCoordinate2D {
        let lats = points.map(\.latitude)
        let lngs = points.map(\.longitude)
        return CLLocationCoordinate2D(latitude: ((lats.min() ?? 0) + (lats.max() ?? 0)) / 2,
                                      longitude: ((lngs.min() ?? 0) + (lngs.max() ?? 0)) / 2)
    }
}

struct SpotMap: View {
    let location: RoadAlert.Location
    let color: Color
    let label: String

    var body: some View {
        let center = CLLocationCoordinate2D(latitude: location.latitude, longitude: location.longitude)
        Map(initialPosition: .region(MKCoordinateRegion(center: center, latitudinalMeters: 700, longitudinalMeters: 700)),
            interactionModes: [.zoom, .pan]) {
            Marker(label, systemImage: "mappin", coordinate: center)
                .tint(color)
        }
        .mapStyle(.standard(emphasis: .muted, pointsOfInterest: .excludingAll))
        .accessibilityLabel("Map of \(label)")
    }
}
