import SwiftUI

/// The morning forecast's own screen (ForecastDetail on the site): big high and low, the parts of
/// the day, the Weather Service's text for today and tonight, and the rain, wind and sun facts.
struct ForecastDetailView: View {
    let alert: NewsAlert
    let forecast: DayForecast

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 10) {
                CategoryBadge(category: .weather, icon: alert.icon, diameter: 28, iconSize: 18)
                Text(alert.metaLine())
                    .monoLabel()
            }

            Text(forecast.short ?? forecast.headline)
                .appFont(.newsreader(600), size: 26, relativeTo: .title1, tracking: -0.015, lineHeight: 1.15)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)

            temperatures

            if !forecast.parts.isEmpty {
                parts
            }

            if !forecast.summary.isEmpty {
                paragraph(Text(forecast.summary))
            }
            if let tonight = forecast.tonight {
                paragraph(Text("Tonight: ").fontWeight(.semibold) + Text(tonight))
            }

            facts

            SourceBlock(heading: "FORECAST FROM", text: forecast.sender)

            VStack(spacing: 10) {
                if let url = forecast.url {
                    OutboundLink(kind: "full_forecast", url: url) { Text("Full forecast") }
                        .buttonStyle(ActionButtonStyle(kind: .filled))
                }
                SaveStoryButton(alert: alert)
                // No Report error: the text is the Weather Service's own.
                ShareStoryButton(alert: alert)
            }
            .padding(.top, 2)

            Text("Posted every morning at 6:00 AM. Its notification is “Morning weather” in Settings.")
                .appFont(.publicSans(400), size: 13, relativeTo: .footnote, lineHeight: 1.4)
                .foregroundStyle(Palette.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// "47°" large, "33°" beside it, and what they are.
    @ViewBuilder
    private var temperatures: some View {
        if let high = forecast.high {
            HStack(alignment: .lastTextBaseline, spacing: 10) {
                Text("\(high)°")
                    .appFont(.newsreader(500), size: 72, relativeTo: .largeTitle, tracking: -0.03)
                    .foregroundStyle(Palette.ink)
                if let low = forecast.low {
                    Text("\(low)°")
                        .appFont(.newsreader(500), size: 36, relativeTo: .title1)
                        .foregroundStyle(Palette.secondary)
                }
                Text(forecast.low != nil ? "HIGH · LOW" : "HIGH")
                    .monoLabel()
                    .padding(.leading, 6)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("High \(high) degrees" + (forecast.low.map { ", low \($0) degrees" } ?? ""))
        }
    }

    /// Morning, afternoon, evening and overnight side by side: icon, temperature, rain chance.
    private var parts: some View {
        HStack(alignment: .top, spacing: 0) {
            ForEach(forecast.parts, id: \.label) { part in
                VStack(spacing: 6) {
                    Text(part.label.uppercased())
                        .appFont(.plexMono, size: 10, relativeTo: .caption2, tracking: 0.04)
                        .foregroundStyle(Palette.secondary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                    if let icon = EntryIcon.sky(part.icon) {
                        SkySymbol(name: icon, size: 26)
                    } else {
                        Color.clear.frame(width: 26, height: 26)
                    }
                    Text(part.tempF.map { "\($0)°" } ?? "–")
                        .appFont(.newsreader(500), size: 22, relativeTo: .title3)
                        .foregroundStyle(Palette.ink)
                    Text(part.precipChance >= 10 ? "\(part.precipChance)%" : "–")
                        .appFont(.plexMono, size: 12, relativeTo: .caption1)
                        .foregroundStyle(AlertCategory.weather.color)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 14)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("\(part.label): " + (part.tempF.map { "\($0) degrees, " } ?? "")
                                    + (part.precipChance >= 10 ? "\(part.precipChance) percent chance of \(forecast.precipKind.lowercased())" : "dry"))
            }
        }
        .overlay(alignment: .top) { Rectangle().fill(Palette.rule).frame(height: 1) }
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.rule).frame(height: 1) }
    }

    /// Rain, wind, sunrise and sunset, two to a row.
    private var facts: some View {
        LazyVGrid(columns: [GridItem(.flexible(), alignment: .leading), GridItem(.flexible(), alignment: .leading)],
                  alignment: .leading, spacing: 14) {
            ForEach(forecast.facts, id: \.label) { fact in
                VStack(alignment: .leading, spacing: 2) {
                    Text(fact.label)
                        .monoLabel()
                    Text(fact.value)
                        .appFont(.publicSans(600), size: 15, relativeTo: .subheadline)
                        .foregroundStyle(Palette.ink)
                }
                .accessibilityElement(children: .combine)
            }
        }
    }

    private func paragraph(_ text: Text) -> some View {
        text
            .appFont(.publicSans(400), size: 16, relativeTo: .body, lineHeight: 1.55)
            .foregroundStyle(Palette.body)
    }
}

/// The forecast's quick facts under its timeline row: "47° / 33°", "RAIN 70%", "WIND S 5–10".
struct ForecastChips: View {
    let forecast: DayForecast

    var body: some View {
        HStack(spacing: 6) {
            ForEach(forecast.chips, id: \.self) { chip in
                Text(chip)
                    .appFont(.plexMono, size: 12, relativeTo: .caption1)
                    .foregroundStyle(Palette.ink)
                    .lineLimit(1)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 3)
                    .background(Palette.card, in: .capsule)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(forecast.chips.joined(separator: ", "))
    }
}

#if DEBUG
#Preview {
    if let forecast = SampleData.forecast {
        ScrollView {
            ForecastDetailView(alert: forecast.timelineEntry(today: forecast.day), forecast: forecast)
                .padding(20)
        }
        .background(Palette.paper)
        .environment(SavedStore(source: .local))
        .environment(AppRouter())
    }
}
#endif
