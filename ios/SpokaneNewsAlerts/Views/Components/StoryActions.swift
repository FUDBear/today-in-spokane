import SwiftUI
import UIKit

extension EnvironmentValues {
    /// Set where stories are opened from somewhere other than the tab on screen (a summary
    /// notification's sheet), for usage statistics.
    @Entry var storyOpenSource: ReaderAnalytics.OpenedFrom? = nil
}

/// Save / Saved on a story. Saving needs an account (as on the site): signed out, it opens
/// sign-in and saves once the reader has signed in.
struct SaveStoryButton: View {
    let alert: NewsAlert

    @Environment(SavedStore.self) private var saved
    @Environment(AppRouter.self) private var router

    var body: some View {
        let isSaved = saved.isSaved(alert.id)
        Button {
            if saved.isSignedIn {
                saved.toggle(alert)
            } else {
                saved.pendingSave = alert
                ReaderAnalytics.promptedSignIn(reason: "save", alert: alert)
                router.isSigningIn = true
            }
        } label: {
            HStack(spacing: 8) {
                Image(isSaved ? "tab-saved-fill" : "tab-saved")
                    .resizable()
                    .frame(width: 16, height: 16)
                Text(isSaved ? "Saved" : "Save")
            }
        }
        .buttonStyle(ActionButtonStyle(kind: .outlined))
        .sensoryFeedback(.impact(flexibility: .soft, intensity: 0.6), trigger: isSaved)
    }
}

/// Share: the story on the website, as the site's own Share does.
struct ShareStoryButton: View {
    let alert: NewsAlert
    @State private var isSharing = false

    var body: some View {
        Button("Share") { isSharing = true }
            .buttonStyle(ActionButtonStyle(kind: .quiet))
            .sheet(isPresented: $isSharing) {
                ActivitySheet(items: [alert.title, Self.url(for: alert)]) { ReaderAnalytics.shared(alert) }
                    .presentationDetents([.medium, .large])
                    .ignoresSafeArea()
            }
    }

    /// `https://todayinspokane.com/?day=…&alert=…`. The school lunch shares the district's menus
    /// page instead: on the website each reader sees their own level's lunch, not this one.
    static func url(for alert: NewsAlert) -> URL {
        if alert.tag == .lunch, let menus = alert.sourceURL { return menus }
        var components = URLComponents(url: Backend.siteURL, resolvingAgainstBaseURL: false)
        components?.queryItems = [URLQueryItem(name: "day", value: alert.day ?? Backend.dayID(for: alert.time)),
                                  URLQueryItem(name: "alert", value: alert.id)]
        return components?.url ?? Backend.siteURL
    }
}

/// The system share sheet, which (unlike `ShareLink`) says whether the reader went through with it.
struct ActivitySheet: UIViewControllerRepresentable {
    let items: [Any]
    let onShared: () -> Void

    func makeUIViewController(context: Context) -> UIActivityViewController {
        let controller = UIActivityViewController(activityItems: items, applicationActivities: nil)
        controller.completionWithItemsHandler = { _, completed, _, _ in
            if completed { onShared() }
        }
        return controller
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

/// "ISSUED BY / National Weather Service": who an entry's text comes from, between two rules.
struct SourceBlock: View {
    let heading: String
    let text: String

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(heading)
                .monoLabel()
            Text(text)
                .appFont(.publicSans(600), size: 15, relativeTo: .subheadline)
                .foregroundStyle(Palette.ink)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 12)
        .overlay(alignment: .top) { Rectangle().fill(Palette.rule).frame(height: 1) }
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.rule).frame(height: 1) }
        .accessibilityElement(children: .combine)
    }
}

/// A link that leaves the app, counted in usage statistics (the site's `outbound_click`).
struct OutboundLink<Label: View>: View {
    /// What the link is: weather, air_quality, gas_prices, full_forecast, school_menus…
    let kind: String
    let url: URL
    /// Statistics parameters for what the link belongs to (an event's, on its page link).
    var about: [String: Any] = [:]
    @ViewBuilder var label: Label

    @Environment(\.openURL) private var openURL

    var body: some View {
        Button {
            ReaderAnalytics.openedLink(kind: kind, url: url, about: about)
            openURL(url)
        } label: {
            label
        }
        .accessibilityRemoveTraits(.isButton)
        .accessibilityAddTraits(.isLink)
    }
}
