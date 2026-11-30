import SwiftUI

struct SavedView: View {
    @Environment(SavedStore.self) private var saved
    @Environment(AccountStore.self) private var accounts
    @Environment(BrowseState.self) private var browse
    @Environment(AppRouter.self) private var router

    var body: some View {
        @Bindable var browse = browse
        let visible = saved.alerts.filter(browse.matches)
        ScreenScroll(title: "Saved", section: "SAVED\(browse.categorySuffix)", status: TimelineFeed.plural(visible.count)) {
            VStack(spacing: 0) {
                if !saved.isSignedIn {
                    // Saving needs an account, as on the site.
                    VStack(alignment: .leading, spacing: 18) {
                        EmptyNote(text: "Sign in to save stories and read them later on any device.")
                            .padding(.bottom, -24)
                        Button("Sign in or create an account") { router.isSigningIn = true }
                            .buttonStyle(ActionButtonStyle(kind: .filled))
                            .disabled(accounts.isChecking)
                    }
                    .padding(.horizontal, 20)
                } else {
                    FilterChips(allLabel: "All alerts", total: saved.alerts.count,
                                items: FilterItem.categories(counting: saved.alerts), selection: $browse.category)
                    Group {
                        if visible.isEmpty {
                            EmptyNote(text: browse.isFilteringAlerts ? "Nothing saved in this category yet." : "Nothing saved yet.")
                        } else {
                            TimelineList(alerts: visible)
                                .padding(.top, 18)
                        }
                    }
                    .padding(.horizontal, 20)
                }
            }
        }
    }
}
