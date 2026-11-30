import SwiftUI

struct FilterItem: Identifiable {
    let key: String
    let label: String
    let color: Color
    let count: Int
    /// Set when tapping the filter again, once selected, edits it (Schools: pick schools). It
    /// then shows a small gear.
    var editLabel: String? = nil

    var id: String { key }

    /// The site's categories with how many of `alerts` fall in each.
    static func categories(counting alerts: [NewsAlert]) -> [FilterItem] {
        AlertCategory.allCases.map { category in
            FilterItem(key: category.rawValue, label: category.label, color: category.color,
                       count: alerts.filter { $0.category == category }.count)
        }
    }
}

/// A scrolling row of filters: "All …" first, then each item with its color dot and count.
/// The phone version of the website's sidebar filter list.
struct FilterChips: View {
    let allLabel: String
    let total: Int
    let items: [FilterItem]
    @Binding var selection: String
    /// After a filter is picked (not when an already-selected one is tapped again).
    var onPick: ((String) -> Void)? = nil
    /// A selected filter with an `editLabel` was tapped again.
    var onEdit: ((String) -> Void)? = nil

    @Environment(AppRouter.self) private var router

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                chip(FilterItem(key: BrowseState.all, label: allLabel, color: Palette.tertiary, count: total))
                ForEach(items) { chip($0) }
            }
            .padding(.horizontal, 20)
        }
        .padding(.top, 10)
        .sensoryFeedback(.selection, trigger: selection)
    }

    private func chip(_ item: FilterItem) -> some View {
        let isSelected = selection == item.key
        let isEditable = isSelected && item.editLabel != nil && onEdit != nil
        return Button {
            if isEditable {
                onEdit?(item.key)
            } else {
                if selection != item.key { ReaderAnalytics.filtered(view: router.tab, value: item.key) }
                selection = item.key
                onPick?(item.key)
            }
        } label: {
            HStack(spacing: 7) {
                Circle()
                    .fill(item.color)
                    .frame(width: 8, height: 8)
                Text(item.label)
                    .appFont(.publicSans(isSelected ? 600 : 400), size: 14, relativeTo: .subheadline)
                    .foregroundStyle(Palette.ink)
                Text("\(item.count)")
                    .appFont(.plexMono, size: 12, relativeTo: .caption1)
                    .foregroundStyle(Palette.tertiary)
                if isEditable {
                    Image("tab-settings")
                        .resizable()
                        .frame(width: 13, height: 13)
                        .foregroundStyle(Palette.secondary)
                }
            }
            .lineLimit(1)
            .padding(.horizontal, 12)
            .frame(minHeight: 34)
            .background(isSelected ? Palette.photoPlaceholder : Color.clear, in: .capsule)
            .overlay {
                Capsule().strokeBorder(isSelected ? Color.clear : Palette.rule, lineWidth: 1)
            }
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(item.label), \(item.count)")
        .accessibilityHint(isEditable ? item.editLabel ?? "" : "")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}
