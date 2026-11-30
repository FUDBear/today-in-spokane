import SwiftUI

extension EnvironmentValues {
    /// Whether the tab holding this view is the selected one (all tabs stay alive behind the bar).
    @Entry var isActiveTab = true
}

/// Live temperature, AQI, gas price and search on the left; settings on the right.
struct BrandBar: View {
    var conditions: Conditions?
    var searchable = true

    @Environment(BrowseState.self) private var browse
    @Environment(AppRouter.self) private var router
    /// The bar's width: the narrowest phones have no room for the weather.
    @State private var width: CGFloat = 0

    var body: some View {
        // No app name here: the masthead below names the screen. Conditions and search sit at
        // the top left, settings at the right.
        HStack(spacing: 6) {
            if let conditions {
                conditionsLine(conditions)
            }
            if searchable {
                Button {
                    if browse.isSearching { browse.endSearch() } else { browse.isSearching = true }
                } label: {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(browse.isSearching ? Palette.ink : Palette.secondary)
                        .frame(width: 30, height: 44)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(browse.isSearching ? "Close search" : "Search")
            }
            Spacer(minLength: 4)
            // Settings left the tab bar for this gear when Reports and Schools joined it (as on the site).
            Button {
                router.tab = .settings
            } label: {
                Image("tab-settings")
                    .resizable()
                    .frame(width: 19, height: 19)
                    .foregroundStyle(router.tab == .settings ? Palette.ink : Palette.secondary)
                    .frame(width: 30, height: 44)
                    .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Settings")
            .accessibilityAddTraits(router.tab == .settings ? .isSelected : [])
        }
        .lineLimit(1)
        .frame(minHeight: 44)
        .padding(.leading, 20)
        .padding(.trailing, 8)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
    }

    /// The site's phone header: sky icon and temperature, wind lines and the AQI (tinted by how bad
    /// the air is), pump and the gas price. Icons stand in for the words, which VoiceOver still reads;
    /// each part opens its source, which is its credit. Under 360pt wide the weather is left out.
    private func conditionsLine(_ conditions: Conditions) -> some View {
        HStack(spacing: 10) {
            if let temperature = conditions.temperature, width == 0 || width >= 360 {
                ConditionsLink(kind: "weather", icon: conditions.skySymbol(), text: temperature, color: Palette.secondary,
                               url: conditions.weatherLink,
                               label: "\(temperature.dropLast()) degrees" + (conditions.sky.map { ", \($0)" } ?? ""),
                               hint: "Opens the forecast")
            }
            if let aqi = conditions.aqi {
                ConditionsLink(kind: "air_quality", icon: "cond-air", text: "\(aqi)", color: Palette.aqi(aqi), url: conditions.aqiLink,
                               label: "Air quality index \(aqi)" + (conditions.aqiLabel.map { ", \($0)" } ?? ""),
                               hint: "Opens the air quality page")
            }
            if let gas = conditions.gas {
                // Phones have room for regular gas only; the linked page has diesel.
                ConditionsLink(kind: "gas_prices", icon: "cond-gas", text: gas.regular, color: Palette.secondary, url: gas.url,
                               label: "Gas \(gas.regular) a gallon", hint: "Opens the gas price page")
            }
        }
    }
}

/// One part of the header's conditions line: a 16pt line icon and its value with a dotted
/// underline, both in the value's colour, opening the page the value comes from.
private struct ConditionsLink: View {
    /// What the link is, for usage statistics.
    let kind: String
    let icon: String?
    let text: String
    let color: Color
    let url: URL
    let label: String
    let hint: String

    var body: some View {
        OutboundLink(kind: kind, url: url) {
            HStack(spacing: 4) {
                if let icon {
                    SkySymbol(name: icon, size: 16, color: color)
                }
                Text(text)
                    .underline(pattern: .dot)
                    .appFont(.plexMono, size: 12, relativeTo: .caption1)
                    .minimumScaleFactor(0.75)
            }
            .foregroundStyle(color)
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityHint(hint)
        .accessibilityAddTraits(.isLink)
    }
}

/// The search box shown under the brand bar while searching. One query filters every tab.
struct SearchBar: View {
    @Environment(BrowseState.self) private var browse
    @Environment(AppRouter.self) private var router
    @Environment(\.isActiveTab) private var isActiveTab
    @FocusState private var isFocused: Bool

    var body: some View {
        VStack(spacing: 8) {
            field
            // A sentence is a question to ask, not words to filter the list by.
            if AskView.isQuestion(browse.query) {
                askRow
            }
        }
        .onAppear {
            if isActiveTab && browse.query.isEmpty { isFocused = true }
        }
    }

    /// Opens the answer's screen and puts the search away, so the list under it is whole again.
    private func ask() {
        let question = browse.query
        browse.endSearch()
        router.ask(question)
    }

    /// "Ask: What could I take my kids to this weekend?", with where it will be read.
    private var askRow: some View {
        Button(action: ask) {
            HStack(alignment: .top, spacing: 10) {
                Image(systemName: "sparkle.magnifyingglass")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(Palette.ink)
                    .frame(width: 22, height: 22)
                VStack(alignment: .leading, spacing: 3) {
                    Text("Ask: \(browse.query.trimmingCharacters(in: .whitespacesAndNewlines))")
                        .appFont(.publicSans(600), size: 15, relativeTo: .subheadline, lineHeight: 1.3)
                        .foregroundStyle(Palette.ink)
                        .lineLimit(2)
                    Text(Self.readerNote)
                        .appFont(.publicSans(400), size: 12, relativeTo: .caption1)
                        .foregroundStyle(Palette.secondary)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
            .background(Palette.card, in: .rect(cornerRadius: 8))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityHint("Shows events, alerts and road closures that answer it")
    }

    /// Said before the question goes anywhere: on the phone, or to Google. Where the hybrid model
    /// may fall back to Gemini, the line doesn't promise the question stays on the phone.
    static var readerNote: String {
        switch (AskModel.readsOnDevice, AskModel.readsInCloud) {
        case (true, true): "Read on this iPhone. If it can’t be, Google’s Gemini reads it."
        case (true, false): "Read on this iPhone. Your question stays on it."
        case (false, true): "Read by Google’s Gemini. Only the question is sent."
        case (false, false): "Looks for these words in events, alerts and roads."
        }
    }

    private var field: some View {
        @Bindable var browse = browse
        return HStack(spacing: 12) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(Palette.tertiary)
                TextField("Search, or ask a question", text: $browse.query)
                    .appFont(.publicSans(400), size: 15, relativeTo: .body)
                    .foregroundStyle(Palette.ink)
                    .focused($isFocused)
                    .submitLabel(.search)
                    .onSubmit {
                        if AskView.isQuestion(browse.query) { ask() }
                    }
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                if !browse.query.isEmpty {
                    Button {
                        browse.query = ""
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(Palette.tertiary)
                            .frame(width: 28, height: 36)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Clear search")
                }
            }
            .padding(.leading, 12)
            .padding(.trailing, 6)
            .frame(minHeight: 40)
            .background(Palette.field, in: .rect(cornerRadius: 8))
            .overlay {
                RoundedRectangle(cornerRadius: 8).strokeBorder(Palette.timelineLine, lineWidth: 1)
            }

            Button("Cancel") { browse.endSearch() }
                .appFont(.publicSans(600), size: 15, relativeTo: .body)
                .foregroundStyle(Palette.ink)
                .frame(minHeight: 44)
        }
    }
}

/// Date line over a large serif title, closed by a heavy rule.
struct Masthead: View {
    let title: String
    var date: Date = .now

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(SpokaneTime.mastheadDate(date))
                .monoLabel()
            Text(title)
                .appFont(.newsreader(600), size: 36, relativeTo: .largeTitle, tracking: -0.02, lineHeight: 1.1)
                .foregroundStyle(Palette.ink)
                .padding(.top, 4)
                .padding(.bottom, 16)
                .accessibilityAddTraits(.isHeader)
            Rectangle()
                .fill(Palette.ink)
                .frame(height: 2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.top, 10)
        .padding(.horizontal, 20)
    }
}

/// The mono strip under the masthead: a section name and, optionally, a status on the right.
struct SubRule: View {
    let leading: String
    var trailing: String?

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(leading)
                Spacer(minLength: 12)
                if let trailing {
                    Text(trailing)
                }
            }
            .monoLabel()
            .lineLimit(1)
            .padding(.vertical, 9)
            Rectangle()
                .fill(Palette.ink)
                .frame(height: 1)
        }
        .padding(.horizontal, 20)
    }
}

/// The shared page layout: brand bar (and search), masthead and sub-rule above scrolling content.
struct ScreenScroll<Content: View>: View {
    @Environment(AlertsStore.self) private var store
    @Environment(BrowseState.self) private var browse

    let title: String
    /// The sub-rule under the masthead; nil when the screen draws its own (Scores).
    let section: String?
    var status: String?
    /// Off for screens that aren't lists of news (Settings).
    var isNewsScreen = true
    @ViewBuilder var content: Content

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                BrandBar(conditions: store.freshConditions, searchable: isNewsScreen)
                if isNewsScreen && (browse.isSearching || !browse.query.isEmpty) {
                    SearchBar()
                        .padding(.horizontal, 20)
                        .padding(.bottom, 4)
                }
                Masthead(title: title, date: store.day)
                if let section {
                    SubRule(leading: section, trailing: status)
                }
                content
                    // Room under the last row of a news list. Weather, air and gas are in the
                    // brand bar only; the site's conditions card is not repeated here.
                    .padding(.bottom, isNewsScreen ? 24 : 0)
            }
            // Exactly the screen's width. Rounding can leave a page a hair wider (Settings came
            // out 402.33333333333337 on a 402.3333333333333 screen), and then it bounces sideways.
            .containerRelativeFrame(.horizontal)
        }
        .scrollDismissesKeyboard(.interactively)
        .hidingTopScrollEdgeEffect()
    }
}

/// Serif line for empty and error states.
struct EmptyNote: View {
    let text: String

    var body: some View {
        Text(text)
            .appFont(.newsreader(500), size: 22, relativeTo: .title2, lineHeight: 1.25)
            .foregroundStyle(Palette.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 48)
    }
}

/// Paper fading to clear behind the status bar, so content scrolls under it cleanly.
struct StatusBarFade: View {
    var body: some View {
        GeometryReader { proxy in
            LinearGradient(
                stops: [
                    .init(color: Palette.paper, location: 0),
                    .init(color: Palette.paper, location: 0.62),
                    .init(color: Palette.paper.opacity(0.85), location: 0.8),
                    .init(color: Palette.paper.opacity(0), location: 1),
                ],
                startPoint: .top, endPoint: .bottom)
                // Solid past the clock (which sits lower beside a Dynamic Island than in the
                // design's 54pt status bar), then the design's fade to clear.
                .frame(height: proxy.safeAreaInsets.top)
                .frame(maxHeight: .infinity, alignment: .top)
                .ignoresSafeArea(edges: .top)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

extension View {
    /// The app draws its own fade behind the status bar, so the system's is turned off.
    @ViewBuilder
    func hidingTopScrollEdgeEffect() -> some View {
        if #available(iOS 26.0, *) {
            scrollEdgeEffectHidden(true, for: .top)
        } else {
            self
        }
    }
}
