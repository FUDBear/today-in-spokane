import SwiftUI

/// Local teams' live scores, youth football, the picked schools' games, then today's and
/// yesterday's local scoreboard (as on the site).
struct ScoresView: View {
    @Environment(ScoresStore.self) private var scores
    @Environment(SchoolsStore.self) private var schools
    @Environment(PrefsStore.self) private var prefs
    @Environment(BrowseState.self) private var browse

    var body: some View {
        @Bindable var browse = browse
        let rawToday = scores.scores(on: scores.today)
        let rawYesterday = scores.scores(on: scores.yesterday)
        let sport = browse.sport == BrowseState.all ? nil : browse.sport
        let today = rawToday?.filtered(sport: sport, needle: browse.needle)
        let yesterday = rawYesterday?.filtered(sport: sport, needle: browse.needle)
        let isFiltering = sport != nil || !browse.needle.isEmpty
        let schoolGames = schools.isStarted
            ? schools.upcoming(for: prefs.prefs.schools, today: scores.today).filter { $0.kind == .game } : nil
        let filters = Self.sportFilters([rawToday, rawYesterday].compactMap { $0 }, college: scores.college,
                                        youth: scores.youth, schoolGames: schoolGames ?? [])

        ScreenScroll(title: "Scores", section: nil) {
            VStack(spacing: 0) {
                FilterChips(allLabel: "All sports", total: filters.reduce(0) { $0 + $1.count },
                            items: filters, selection: $browse.sport)
                    .padding(.bottom, 8)

                if let college = scores.college {
                    CollegeSection(games: college.filtered(sport: sport, needle: browse.needle))
                }
                if let youth = scores.youth, sport == nil || sport == YouthScores.sport {
                    YouthSection(youth: youth, needle: browse.needle)
                }
                if let schoolGames {
                    SchoolGamesSection(games: schoolGames.filter { (sport == nil || $0.sport == sport) && $0.matches(browse.needle) },
                                       hasPicks: !schoolGames.isEmpty)
                }

                SubRule(leading: "LOCAL SCOREBOARD · TODAY", trailing: today?.summary)
                    .padding(.top, 20)
                ScoreDayContent(day: today, emptyText: isFiltering ? "No games match." : "No scores posted yet today.")
                    .padding(.horizontal, 20)

                SubRule(leading: "YESTERDAY", trailing: yesterday?.summary)
                    .padding(.top, 28)
                ScoreDayContent(day: yesterday, emptyText: isFiltering ? "No games match." : "No scores posted.")
                    .padding(.horizontal, 20)

                if let sourceName = rawToday?.sourceName ?? rawYesterday?.sourceName {
                    Text("SCOREBOARD FROM \(sourceName.uppercased())")
                        .monoLabel(color: Palette.tertiary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 24)
                }
            }
        }
        .refreshable { await scores.refresh() }
    }

    /// The sports in the loaded scores, most games first (sportFilters in App.jsx).
    private static func sportFilters(_ days: [ScoreDay], college: CollegeScores?, youth: YouthScores?,
                                     schoolGames: [SchoolEvent]) -> [FilterItem] {
        var counts: [String: Int] = [:]
        for section in days.flatMap(\.sections) {
            counts[section.sport, default: 0] += section.games.count
        }
        for game in college?.games ?? [] {
            counts[game.sport, default: 0] += 1
        }
        if let youth, youth.gameCount > 0 {
            counts[YouthScores.sport] = youth.gameCount
        }
        for game in schoolGames where !game.sport.isEmpty {
            counts[game.sport, default: 0] += 1
        }
        return counts.sorted { $0.value != $1.value ? $0.value > $1.value : $0.key < $1.key }
            .map { FilterItem(key: $0.key, label: $0.key, color: Palette.sport($0.key), count: $0.value) }
    }
}

/// The picked schools' upcoming games and meets (no scores), or a way to pick schools.
private struct SchoolGamesSection: View {
    let games: [SchoolEvent]
    /// False when the reader has picked no schools (or they have no games coming up).
    let hasPicks: Bool

    @Environment(AppRouter.self) private var router

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SubRule(leading: "UPCOMING SCHOOL GAMES", trailing: games.isEmpty ? nil : "\(games.count)")
            VStack(alignment: .leading, spacing: 0) {
                if !hasPicks {
                    // One wrapping line starting with a link to the school picker, as on the site.
                    Text("[Pick your schools](schools:) to see their games here.")
                        .appFont(.publicSans(400), size: 15, relativeTo: .body)
                        .foregroundStyle(Palette.secondary)
                        .tint(Palette.ink)
                        .environment(\.openURL, OpenURLAction { _ in
                            router.isPickingSchools = true
                            return .handled
                        })
                        .padding(.vertical, 16)
                } else {
                    ForEach(games.prefix(40)) { game in
                        SchoolEventRow(event: game, meta: game.gameLine)
                    }
                }
            }
            .padding(.horizontal, 20)
        }
        .padding(.top, 8)
        .padding(.bottom, 12)
    }
}

/// Gonzaga, WSU, EWU, Idaho and the Velocity: live now, upcoming, recent results.
private struct CollegeSection: View {
    let games: [CollegeGame]

    var body: some View {
        if !games.isEmpty {
            let live = games.filter { $0.state == .live }
            let groups = [
                ("LIVE NOW", live),
                ("UPCOMING", games.filter { $0.state == .pre }),
                ("RECENT RESULTS", games.filter { $0.state == .post }.reversed()),
            ].filter { !$0.1.isEmpty }
            VStack(alignment: .leading, spacing: 0) {
                SubRule(leading: "LOCAL TEAMS · LIVE SCORES", trailing: live.isEmpty ? nil : "LIVE")
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(groups, id: \.0) { label, list in
                        Text(label)
                            .monoLabel(color: label == "LIVE NOW" ? Palette.accent : Palette.secondary)
                            .padding(.top, 20)
                            .padding(.bottom, 2)
                        ForEach(list) { game in
                            LiveGameRow(away: game.away, home: game.home, isFinal: game.state == .post,
                                        status: game.detail, isLive: game.state == .live, meta: game.metaLine)
                        }
                    }
                }
                .padding(.horizontal, 20)
            }
            .padding(.bottom, 12)
        }
    }
}

/// Youth football: a grade picker, upcoming games, results and standings.
private struct YouthSection: View {
    let youth: YouthScores
    let needle: String

    @AppStorage("youthGrade") private var grade = ""

    var body: some View {
        if let division = youth.divisions.first(where: { $0.name == grade }) ?? youth.divisions.first {
            let games = division.filteredGames(needle: needle)
            let groups = [
                ("UPCOMING", games.filter { !$0.isResult }),
                ("RESULTS", games.filter(\.isResult).reversed()),
            ].filter { !$0.1.isEmpty }
            VStack(alignment: .leading, spacing: 0) {
                SubRule(leading: "YOUTH FOOTBALL · \(youth.league.uppercased())", trailing: division.name.uppercased())
                gradePicker(selected: division.name)
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(groups, id: \.0) { label, list in
                        Text(label)
                            .monoLabel()
                            .padding(.top, 18)
                            .padding(.bottom, 2)
                        ForEach(list) { game in
                            LiveGameRow(away: game.away, home: game.home, isFinal: game.state == .post,
                                        status: game.detail, isLive: false, meta: game.location.uppercased())
                        }
                    }
                    if !division.standings.isEmpty {
                        Text("STANDINGS")
                            .monoLabel()
                            .padding(.top, 18)
                            .padding(.bottom, 8)
                        Standings(rows: division.standings)
                    }
                }
                .padding(.horizontal, 20)
            }
            .padding(.bottom, 12)
        }
    }

    private func gradePicker(selected: String) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(youth.divisions) { division in
                    let isSelected = division.name == selected
                    Button(division.shortName) { grade = division.name }
                        .appFont(.publicSans(isSelected ? 600 : 400), size: 14, relativeTo: .subheadline)
                        .foregroundStyle(isSelected ? Palette.onInk : Palette.ink)
                        .padding(.horizontal, 14)
                        .frame(minHeight: 34)
                        .background(isSelected ? Palette.ink : Color.clear, in: .capsule)
                        .overlay { Capsule().strokeBorder(isSelected ? Color.clear : Palette.rule) }
                        .frame(minHeight: 44)
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }
            .padding(.horizontal, 20)
        }
        .padding(.top, 6)
        .sensoryFeedback(.selection, trigger: grade)
    }
}

/// Two teams stacked with their scores; the loser greyed once final, local teams in bold.
private struct LiveGameRow: View {
    let away: GameSide
    let home: GameSide
    let isFinal: Bool
    let status: String
    let isLive: Bool
    let meta: String

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            side(away)
            side(home)
            HStack(spacing: 6) {
                if isLive {
                    Circle().fill(Palette.accent).frame(width: 7, height: 7)
                }
                Text(status.uppercased())
                    .monoLabel(color: isLive ? Palette.accent : Palette.secondary)
                if !meta.isEmpty {
                    Text("· \(meta)")
                        .monoLabel()
                }
            }
            .lineLimit(1)
            .padding(.top, 2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) {
            Rectangle().fill(Palette.rule).frame(height: 1)
        }
        .accessibilityElement(children: .combine)
    }

    private func side(_ side: GameSide) -> some View {
        let lost = isFinal && !side.isWinner
        return HStack(alignment: .firstTextBaseline, spacing: 6) {
            if let rank = side.rank {
                Text("\(rank)")
                    .appFont(.plexMono, size: 11, relativeTo: .caption2)
                    .foregroundStyle(Palette.tertiary)
            }
            Text(side.name)
                .appFont(.publicSans(side.isLocal ? 700 : 500), size: 16, relativeTo: .body)
            Spacer(minLength: 12)
            Text(side.score)
                .appFont(.plexMono, size: 16, relativeTo: .body)
                .fontWeight(side.isWinner ? .bold : .regular)
        }
        .foregroundStyle(lost ? Palette.tertiary : Palette.ink)
    }
}

/// Team, W, L, (T), PF, PA.
private struct Standings: View {
    let rows: [YouthDivision.Standing]

    var body: some View {
        let showsTies = rows.contains { $0.ties > 0 }
        Grid(alignment: .leading, horizontalSpacing: 14, verticalSpacing: 6) {
            GridRow {
                Text("TEAM").monoLabel()
                ForEach(showsTies ? ["W", "L", "T", "PF", "PA"] : ["W", "L", "PF", "PA"], id: \.self) { heading in
                    Text(heading).monoLabel().gridColumnAlignment(.trailing)
                }
            }
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                GridRow {
                    Text(row.team)
                        .appFont(.publicSans(500), size: 14, relativeTo: .subheadline)
                        .foregroundStyle(Palette.ink)
                        .lineLimit(1)
                    ForEach(Array((showsTies ? [row.wins, row.losses, row.ties, row.pointsFor, row.pointsAgainst]
                                             : [row.wins, row.losses, row.pointsFor, row.pointsAgainst]).enumerated()), id: \.offset) { _, value in
                        Text("\(value)")
                            .appFont(.plexMono, size: 13, relativeTo: .footnote)
                            .foregroundStyle(Palette.body)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct ScoreDayContent: View {
    let day: ScoreDay?
    let emptyText: String

    var body: some View {
        if let day {
            if day.sections.isEmpty {
                EmptyNote(text: emptyText)
            } else {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(day.sections) { section in
                        Text(section.label)
                            .monoLabel()
                            .padding(.top, 22)
                            .padding(.bottom, 2)
                        ForEach(section.games) { GameRow(game: $0) }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            VStack(spacing: 0) {
                ForEach(0..<2, id: \.self) { _ in SkeletonRow() }
            }
            .padding(.top, 18)
        }
    }
}

private struct GameRow: View {
    let game: ScoreGame

    @Environment(\.openURL) private var openURL

    var body: some View {
        Button {
            if let url = game.url { openURL(url) }
        } label: {
            VStack(alignment: .leading, spacing: 5) {
                Text(game.result)
                    .appFont(.publicSans(600), size: 16, relativeTo: .body)
                    .foregroundStyle(game.isFinal ? Palette.ink : Palette.secondary)
                if !game.metaLine.isEmpty {
                    Text(game.metaLine)
                        .monoLabel()
                }
                if game.hasLineScore {
                    LineScore(game: game)
                        .padding(.top, 6)
                }
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 12)
            .overlay(alignment: .bottom) {
                Rectangle().fill(Palette.rule).frame(height: 1)
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .disabled(game.url == nil)
        .accessibilityElement(children: .combine)
    }
}

/// Period-by-period scores, with the final column in bold.
private struct LineScore: View {
    let game: ScoreGame

    var body: some View {
        Grid(alignment: .leading, horizontalSpacing: 12, verticalSpacing: 4) {
            GridRow {
                Color.clear.gridCellUnsizedAxes([.horizontal, .vertical])
                ForEach(Array(game.columns.enumerated()), id: \.offset) { _, column in
                    Text(column)
                        .monoLabel(color: Palette.tertiary)
                        .gridColumnAlignment(.trailing)
                }
            }
            ForEach(Array(game.teams.enumerated()), id: \.offset) { _, team in
                GridRow {
                    Text(team.name)
                        .appFont(.publicSans(400), size: 13, relativeTo: .footnote)
                        .foregroundStyle(Palette.body)
                        .lineLimit(1)
                    ForEach(Array(team.cells.enumerated()), id: \.offset) { index, cell in
                        Text(cell)
                            .appFont(.plexMono, size: 12, relativeTo: .caption1)
                            .fontWeight(index == team.cells.count - 1 ? .bold : .regular)
                            .foregroundStyle(index == team.cells.count - 1 ? Palette.ink : Palette.secondary)
                    }
                }
            }
        }
    }
}

/// One school game: when, which school and sport, what, where.
private struct SchoolEventRow: View {
    let event: SchoolEvent
    let meta: String

    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(meta).monoLabel()
            Text(event.title)
                .appFont(.newsreader(500), size: 18, relativeTo: .title3, tracking: -0.01, lineHeight: 1.3)
                .foregroundStyle(Palette.ink)
                .fixedSize(horizontal: false, vertical: true)
            if !event.place.isEmpty {
                Text(event.place)
                    .appFont(.publicSans(400), size: 13, relativeTo: .footnote)
                    .foregroundStyle(Palette.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) {
            Rectangle().fill(Palette.rule).frame(height: 1)
        }
        .accessibilityElement(children: .combine)
    }
}
