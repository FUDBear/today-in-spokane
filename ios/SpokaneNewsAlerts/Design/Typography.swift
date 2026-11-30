import CoreText
import SwiftUI
import UIKit

/// The design's three families. Each falls back to the closest system face when its font file
/// isn't in the bundle.
enum Typeface: Equatable {
    /// Serif for the masthead and headlines. Weight is the variable font's `wght` value (500, 600).
    case newsreader(CGFloat)
    /// Sans for brand, body and labels (400, 600, 700).
    case publicSans(CGFloat)
    /// Mono for meta lines and conditions.
    case plexMono

    @MainActor
    func uiFont(size: CGFloat) -> UIFont {
        switch self {
        case .newsreader(let weight):
            if let base = FontRegistry.newsreader {
                // Follow the optical-size axis the way the browser does for the web design.
                return FontRegistry.font(base, size: size, axes: [.weight: weight, .opticalSize: min(max(size, 6), 72)])
            }
            return Self.system(size: size, weight: weight, design: .serif)
        case .publicSans(let weight):
            if let base = FontRegistry.publicSans {
                return FontRegistry.font(base, size: size, axes: [.weight: weight])
            }
            return Self.system(size: size, weight: weight, design: .default)
        case .plexMono:
            if let base = FontRegistry.plexMono {
                return FontRegistry.font(base, size: size, axes: [:])
            }
            return .monospacedSystemFont(ofSize: size, weight: .regular)
        }
    }

    private static func system(size: CGFloat, weight: CGFloat, design: UIFontDescriptor.SystemDesign) -> UIFont {
        let uiWeight: UIFont.Weight = switch weight {
        case ..<450: .regular
        case ..<550: .medium
        case ..<650: .semibold
        default: .bold
        }
        let font = UIFont.systemFont(ofSize: size, weight: uiWeight)
        guard let descriptor = font.fontDescriptor.withDesign(design) else { return font }
        return UIFont(descriptor: descriptor, size: size)
    }
}

/// Registers the `.ttf` files in the bundle's `Fonts` folder and keeps a descriptor for each
/// family so sizes and variable-font axes can be derived from it.
@MainActor
enum FontRegistry {
    enum Axis: UInt32 {
        case weight = 0x7767_6874       // 'wght'
        case opticalSize = 0x6F70_737A  // 'opsz'
    }

    private(set) static var newsreader: CTFontDescriptor?
    private(set) static var publicSans: CTFontDescriptor?
    private(set) static var plexMono: CTFontDescriptor?

    static func registerBundledFonts() {
        let urls = Bundle.main.urls(forResourcesWithExtension: "ttf", subdirectory: "Fonts") ?? []
        for url in urls {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
            guard let descriptors = CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor],
                  let descriptor = descriptors.first else { continue }
            let name = url.deletingPathExtension().lastPathComponent.lowercased()
            if name.hasPrefix("newsreader") {
                newsreader = descriptor
            } else if name.hasPrefix("publicsans") {
                publicSans = descriptor
            } else if name.hasPrefix("ibmplexmono") {
                plexMono = descriptor
            }
        }
    }

    static func font(_ base: CTFontDescriptor, size: CGFloat, axes: [Axis: CGFloat]) -> UIFont {
        var descriptor = base
        if !axes.isEmpty {
            let variation = Dictionary(uniqueKeysWithValues: axes.map { (NSNumber(value: $0.key.rawValue), NSNumber(value: Double($0.value))) })
            descriptor = CTFontDescriptorCreateCopyWithAttributes(
                base, [kCTFontVariationAttribute: variation] as CFDictionary)
        }
        return CTFontCreateWithFontDescriptor(descriptor, size, nil) as UIFont
    }
}

private struct AppFontModifier: ViewModifier {
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    let face: Typeface
    let size: CGFloat
    let textStyle: UIFont.TextStyle
    /// Letter spacing in em, as in the design's CSS.
    let tracking: CGFloat
    /// Line height as a multiple of the font size, as in the design's CSS.
    let lineHeight: CGFloat?

    func body(content: Content) -> some View {
        let traits = UITraitCollection(preferredContentSizeCategory: UIContentSizeCategory(dynamicTypeSize))
        let scaledSize = UIFontMetrics(forTextStyle: textStyle).scaledValue(for: size, compatibleWith: traits)
        let font = face.uiFont(size: scaledSize)
        let extraLeading = lineHeight.map { max(0, $0 * scaledSize - font.lineHeight) } ?? 0
        content
            .font(Font(font))
            .tracking(tracking * scaledSize)
            .lineSpacing(extraLeading)
    }
}

extension View {
    /// Sets one of the design's fonts at a point size that scales with Dynamic Type.
    func appFont(
        _ face: Typeface,
        size: CGFloat,
        relativeTo textStyle: UIFont.TextStyle = .body,
        tracking: CGFloat = 0,
        lineHeight: CGFloat? = nil
    ) -> some View {
        modifier(AppFontModifier(face: face, size: size, textStyle: textStyle, tracking: tracking, lineHeight: lineHeight))
    }

    /// The uppercase mono label used for dates, meta lines and sub-rules.
    func monoLabel(color: Color = Palette.secondary) -> some View {
        appFont(.plexMono, size: 11, relativeTo: .caption2, tracking: 0.08)
            .foregroundStyle(color)
    }
}
