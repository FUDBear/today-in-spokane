import SwiftUI

/// Timeline rows that open the alert's story when tapped.
struct TimelineList: View {
    let alerts: [NewsAlert]

    @Environment(SavedStore.self) private var saved

    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(alerts) { alert in
                NavigationLink(value: alert.id) {
                    TimelineRow(alert: alert, isSaved: saved.isSaved(alert.id))
                }
                .buttonStyle(.plain)
            }
        }
    }
}

/// A category's icon in white on a circle of its color.
struct CategoryBadge: View {
    let category: AlertCategory
    /// The entry's own icon when it has one (`NewsAlert.icon`): a sport, a kind of weather alert.
    var icon: String? = nil
    var diameter: CGFloat = 38
    var iconSize: CGFloat = 23

    var body: some View {
        Circle()
            .fill(category.color)
            .frame(width: diameter, height: diameter)
            .overlay {
                Image(icon ?? category.iconName)
                    .resizable()
                    .renderingMode(.template)
                    .frame(width: iconSize, height: iconSize)
                    .foregroundStyle(.white)
            }
            .accessibilityHidden(true)
    }
}

/// The left rail of a timeline row: a 38pt node with a line running down to the next row.
struct TimelineRail<Node: View>: View {
    @ViewBuilder var node: Node

    var body: some View {
        VStack(spacing: 0) {
            node
            Rectangle()
                .fill(Palette.timelineLine)
                .frame(width: 1.5)
                .padding(.vertical, 4)
        }
        .frame(width: TimelineMetrics.railWidth)
    }
}

enum TimelineMetrics {
    static let railWidth: CGFloat = 38
    static let railGap: CGFloat = 14
    static let photoSize: CGFloat = 76
}

struct TimelineRow: View {
    let alert: NewsAlert
    /// Marks stories the reader has saved, as the site does.
    var isSaved = false

    var body: some View {
        HStack(alignment: .top, spacing: TimelineMetrics.railGap) {
            Color.clear
                .frame(width: TimelineMetrics.railWidth, height: TimelineMetrics.railWidth)

            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 7) {
                    Text(alert.metaLine())
                        .monoLabel(color: alert.isBreaking ? Palette.accent : Palette.secondary)
                    if let tag = alert.tag, tag.showsPill {   // scanner reports carry no tag; their source line says it
                        TagPill(tag: tag)
                    }
                    if isSaved {
                        Image("tab-saved-fill")
                            .resizable()
                            .frame(width: 11, height: 11)
                            .foregroundStyle(Palette.ink)
                            .accessibilityLabel("Saved")
                    }
                }
                Text(alert.title)
                    .appFont(
                        .newsreader(alert.isBreaking ? 600 : 500), size: alert.isBreaking ? 23 : 19,
                        relativeTo: .title3, tracking: -0.01, lineHeight: 1.22)
                    .foregroundStyle(Palette.ink)
                    .lineLimit(2)
                // The start of the details, one line (the site's .source.preview). The place and
                // source show on the story screen.
                if !alert.preview.isEmpty {
                    Text(alert.preview)
                        .appFont(.publicSans(400), size: 13, relativeTo: .footnote)
                        .foregroundStyle(Palette.secondary)
                        .lineLimit(1)
                        .truncationMode(.tail)
                }
                // The morning forecast's quick facts: "47° / 33°", "RAIN 70%", "WIND S 5–10".
                if let forecast = alert.forecast {
                    ForecastChips(forecast: forecast)
                        .padding(.top, 2)
                }
            }
            .multilineTextAlignment(.leading)
            .padding(.top, 7)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity, alignment: .leading)

            if let imageURL = alert.imageURL {
                AlertPhoto(url: imageURL)
                    .frame(width: TimelineMetrics.photoSize, height: TimelineMetrics.photoSize)
                    .clipShape(.rect(cornerRadius: 10))
                    .padding(.top, 8)
            }
        }
        // As a background the rail is sized to the row, so its line reaches the next node.
        .background(alignment: .topLeading) {
            TimelineRail { CategoryBadge(category: alert.category, icon: alert.icon) }
        }
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(accessibilityLabel)
    }

    private var accessibilityLabel: String {
        var parts = [alert.isBreaking ? "Breaking" : nil, alert.label, alert.tag.flatMap(\.spokenLabel),
                     alert.title, alert.preview, alert.ownMeta ?? SpokaneTime.clock(alert.time)]
        parts.removeAll { $0 == nil || $0 == "" }
        return parts.compactMap { $0 }.joined(separator: ". ")
    }
}

/// The small outlined SCANNER or NWS tag beside a meta line (.scanner-tag on the site).
struct TagPill: View {
    let tag: NewsAlert.Tag

    var body: some View {
        Text(tag.label)
            .appFont(.plexMono, size: 9.5, relativeTo: .caption2, tracking: 0.1)
            .foregroundStyle(Palette.secondary)
            .padding(.horizontal, 5)
            .frame(minHeight: 15)
            .overlay { RoundedRectangle(cornerRadius: 3).strokeBorder(Palette.secondary, lineWidth: 1) }
            .fixedSize()
            .accessibilityHidden(true)   // spoken as part of the row's label
    }
}

/// Aspect-fill photo over the design's placeholder tone.
struct AlertPhoto: View {
    let url: URL

    var body: some View {
        Palette.photoPlaceholder
            .overlay {
                AsyncImage(url: url) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Color.clear
                }
            }
            .clipped()
            .accessibilityHidden(true)
    }
}

/// Loading placeholder with the same rail geometry as a real row.
struct SkeletonRow: View {
    var body: some View {
        HStack(alignment: .top, spacing: TimelineMetrics.railGap) {
            Color.clear
                .frame(width: TimelineMetrics.railWidth, height: TimelineMetrics.railWidth)
            VStack(alignment: .leading, spacing: 9) {
                bar(width: 110, height: 9)
                bar(width: nil, height: 16)
                bar(width: 190, height: 16)
                bar(width: 150, height: 10)
            }
            .padding(.top, 10)
            .padding(.bottom, 26)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(alignment: .topLeading) {
            TimelineRail {
                Circle()
                    .fill(Palette.photoPlaceholder)
                    .frame(width: TimelineMetrics.railWidth, height: TimelineMetrics.railWidth)
            }
        }
        .accessibilityHidden(true)
    }

    private func bar(width: CGFloat?, height: CGFloat) -> some View {
        RoundedRectangle(cornerRadius: 3)
            .fill(Palette.photoPlaceholder)
            .frame(maxWidth: width ?? .infinity)
            .frame(height: height)
    }
}

#if DEBUG
#Preview("Rows") {
    VStack(spacing: 0) {
        ForEach(SampleData.alerts().prefix(3)) { TimelineRow(alert: $0) }
        SkeletonRow()
    }
    .padding(20)
    .background(Palette.paper)
}
#endif
