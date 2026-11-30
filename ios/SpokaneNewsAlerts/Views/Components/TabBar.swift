import SwiftUI

struct TabBar: View {
    @Binding var selection: AppTab

    var body: some View {
        HStack(spacing: 0) {
            ForEach(AppTab.bar) { tab in
                Button {
                    selection = tab
                } label: {
                    VStack(spacing: 4) {
                        Image(selection == tab ? tab.selectedIconName : tab.iconName)
                            .resizable()
                            .frame(width: 22, height: 22)
                        Text(tab.label)
                            .appFont(.publicSans(600), size: 11, relativeTo: .caption2)
                    }
                    .foregroundStyle(selection == tab ? Palette.ink : Palette.tertiary)
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .frame(maxWidth: .infinity)
                .accessibilityAddTraits(selection == tab ? .isSelected : [])
            }
        }
        // A light tick on every tab change (the header's gear to Settings included).
        .sensoryFeedback(.selection, trigger: selection)
        // Tab labels stay near their designed size; the bar has no room to grow.
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        .padding(.top, 8)
        .padding(.horizontal, 6)
        .background {
            // Blur under the design's 97% paper so rows passing beneath don't ghost through.
            Rectangle()
                .fill(.regularMaterial)
                .overlay(Palette.paper.opacity(0.97))
                .ignoresSafeArea(edges: .bottom)
        }
        .overlay(alignment: .top) {
            Rectangle()
                .fill(Palette.rule)
                .frame(height: 1)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }
}
