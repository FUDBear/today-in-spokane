import SwiftUI
import UIKit

/// The site's colors (site/src/styles.css), each with its dark-mode value (`:root[data-theme="dark"]`).
/// They follow the screen's light or dark appearance on their own.
enum Palette {
    static let paper = Color(light: 0xF6F4F0, dark: 0x151412)
    static let card = Color(light: 0xEFECE6, dark: 0x24221F)
    static let photoPlaceholder = Color(light: 0xE6E1D8, dark: 0x34312C)

    static let ink = Color(light: 0x1C1A17, dark: 0xF2EFE9)
    static let body = Color(light: 0x33302B, dark: 0xD9D5CD)
    static let secondary = Color(light: 0x5E5952, dark: 0xABA499)
    static let tertiary = Color(light: 0x8A847A, dark: 0x807A70)

    static let rule = Color(light: 0xE4E0D8, dark: 0x2A2724)
    static let timelineLine = Color(light: 0xCFC9BE, dark: 0x3B3732)

    /// Text and icons on an ink-filled button or chip (white on black; dark on light in dark mode).
    static let onInk = Color(light: 0xFFFFFF, dark: 0x151412)

    /// Government's color: the ink in light mode, a warm gray in dark mode (the site's --cat-ink),
    /// so its circles keep white icons.
    static let governmentInk = Color(light: 0x1C1A17, dark: 0x6F6A62)

    /// Fire red doubles as the brand mark and the breaking accent.
    static let accent = AlertCategory.fire.color

    /// Search field fill, as on the site.
    static let field = Color(light: 0xFBFAF7, dark: 0x1D1B19)

    static let olive = Color(.displayP3, red: 0.5169, green: 0.4411, blue: 0.0949)   // oklch(0.55 0.12 95)
    private static let blue = Color(.displayP3, red: 0.1830, green: 0.4326, blue: 0.6347)    // oklch(0.52 0.12 240)

    /// US AQI bands → color, as on the site (aqiColor in categories.js).
    static func aqi(_ value: Int) -> Color {
        switch value {
        case ...50: AlertCategory.community.color
        case ...100: olive
        case ...150: Color(.displayP3, red: 0.6056, green: 0.3828, blue: 0.0931)   // oklch(0.55 0.13 65)
        case ...200: accent
        case ...300: Color(.displayP3, red: 0.4306, green: 0.2230, blue: 0.5034)   // oklch(0.45 0.14 320)
        default: Color(.displayP3, red: 0.4220, green: 0.1458, blue: 0.1597)       // oklch(0.38 0.12 20)
        }
    }

    /// A steady color per sport, picked by name so it's the same every day (sportColor in App.jsx).
    static func sport(_ name: String) -> Color {
        let colors = [AlertCategory.community.color, AlertCategory.traffic.color, AlertCategory.weather.color,
                      AlertCategory.crime.color, AlertCategory.fire.color, olive, blue, ink]
        var hash: UInt64 = 7
        for unit in name.utf16 { hash = (hash * 31 + UInt64(unit)) & 0xFFFF_FFFF }
        return colors[Int(hash % UInt64(colors.count))]
    }
}

extension AlertCategory {
    /// The site's oklch colors (site/src/categories.js) converted to Display P3; weather falls
    /// outside sRGB.
    var color: Color {
        switch self {
        case .fire: Color(.displayP3, red: 0.6592, green: 0.2426, blue: 0.1805)       // oklch(0.52 0.17 30)
        case .traffic: Color(.displayP3, red: 0.6428, green: 0.4177, blue: 0.1390)    // oklch(0.58 0.13 65)
        case .weather: Color(.displayP3, red: 0.1490, green: 0.4299, blue: 0.5313)    // oklch(0.5 0.1 220)
        case .crime: Color(.displayP3, red: 0.3684, green: 0.2849, blue: 0.5314)      // oklch(0.46 0.11 300)
        case .government: Palette.governmentInk
        case .community: Color(.displayP3, red: 0.2467, green: 0.4475, blue: 0.3019)  // oklch(0.5 0.1 155)
        case .schools: Color(.displayP3, red: 0.5979, green: 0.2642, blue: 0.4508)    // oklch(0.52 0.15 350), raspberry
        case .sports: Color(.displayP3, red: 0.2067, green: 0.2847, blue: 0.5184)     // oklch(0.42 0.11 265), navy
        }
    }
}

extension Color {
    /// A color that switches with the screen's light or dark appearance.
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { traits in
            UIColor(Color(hex: traits.userInterfaceStyle == .dark ? dark : light))
        })
    }

    init(hex: UInt32) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255)
    }
}

/// The site's switch (.switch in styles.css): a chip-colored track when off, an ink track with a
/// paper knob when on. Unlike the system switch, its knob changes color, so "on" stays clear in
/// dark mode, where the ink is light.
struct InkSwitchStyle: ToggleStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack {
            configuration.label
            Spacer(minLength: 12)
            Capsule()
                .fill(configuration.isOn ? Palette.ink : Palette.photoPlaceholder)
                .frame(width: 51, height: 31)
                .overlay(alignment: configuration.isOn ? .trailing : .leading) {
                    Circle()
                        .fill(configuration.isOn ? Palette.paper : Color.white)
                        .shadow(color: .black.opacity(configuration.isOn ? 0 : 0.12), radius: 1, y: 1)
                        .padding(3)
                }
                .animation(.snappy(duration: 0.2), value: configuration.isOn)
        }
        .contentShape(.rect)
        .onTapGesture { configuration.isOn.toggle() }
        .sensoryFeedback(.selection, trigger: configuration.isOn)
        // VoiceOver and Switch Control still see an ordinary switch.
        .accessibilityRepresentation {
            Toggle(isOn: configuration.$isOn) { configuration.label }
        }
    }
}
