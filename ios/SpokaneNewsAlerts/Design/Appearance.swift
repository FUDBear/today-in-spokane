import SwiftUI
import UIKit

/// Light or dark mode, as the reader picks it in Settings > Appearance. Saved as `prefs.theme` with
/// the other settings (`"system"`, `"light"`, `"dark"`), so it matches the website (theme.js).
enum AppTheme: String, CaseIterable, Identifiable {
    case system, light, dark

    var id: String { rawValue }

    var label: String {
        switch self {
        case .system: "System"
        case .light: "Light"
        case .dark: "Dark"
        }
    }

    /// Anything other than "light" or "dark" follows the phone, as on the site.
    init(stored: String?) {
        self = stored.flatMap(AppTheme.init(rawValue:)) ?? .system
    }

    private var style: UIUserInterfaceStyle {
        switch self {
        case .system: .unspecified
        case .light: .light
        case .dark: .dark
        }
    }

    /// Sets every window (and so every sheet and alert) to this appearance.
    @MainActor
    func apply() {
        for scene in UIApplication.shared.connectedScenes {
            for window in (scene as? UIWindowScene)?.windows ?? [] {
                window.overrideUserInterfaceStyle = style
            }
        }
    }
}
