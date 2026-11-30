import SwiftUI

/// A weather icon in the newspaper's ink: one of the app's black line drawings (Icons/wx-*),
/// tinted like the text beside it.
struct SkySymbol: View {
    let name: String
    var size: CGFloat = 15
    var color: Color = Palette.ink

    var body: some View {
        Image(name)
            .resizable()
            .renderingMode(.template)
            .frame(width: size, height: size)
            .foregroundStyle(color)
            .accessibilityHidden(true)
    }
}
