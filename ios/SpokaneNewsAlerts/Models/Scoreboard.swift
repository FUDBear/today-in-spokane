import Foundation

/// One day of local scores from `scores/YYYY-MM-DD`, written by the PC from The Spokesman-Review's
/// scoreboard (see scores.py in the pipeline repo).
struct ScoreDay: Equatable {
    var sections: [ScoreSection]
    var sourceName: String?

    static let empty = ScoreDay(sections: [], sourceName: nil)

    init(sections: [ScoreSection], sourceName: String?) {
        self.sections = sections
        self.sourceName = sourceName
    }

    init(fields: [String: Any]) {
        let rawSections = fields["sections"] as? [[String: Any]] ?? []
        sections = rawSections.compactMap(ScoreSection.init(fields:))
        sourceName = (fields["source"] as? [String: Any])?["name"] as? String
    }

    /// Only `sport` (or every sport for nil) and games matching the search, as on the site.
    func filtered(sport: String?, needle: String) -> ScoreDay {
        let sections = sections
            .filter { sport == nil || $0.sport == sport }
            .map { section in
                var section = section
                section.games = section.games.filter { game in
                    needle.isEmpty || "\(game.result) \(game.venue) \(section.sport) \(section.level)".lowercased().contains(needle)
                }
                return section
            }
            .filter { !$0.games.isEmpty }
        return ScoreDay(sections: sections, sourceName: sourceName)
    }

    /// "3 FINAL · 2 UPCOMING", or "0 GAMES".
    var summary: String {
        let games = sections.flatMap(\.games)
        let finals = games.filter(\.isFinal).count
        let parts = [finals > 0 ? "\(finals) FINAL" : nil, games.count > finals ? "\(games.count - finals) UPCOMING" : nil]
        return parts.compactMap { $0 }.joined(separator: " · ").nilIfEmpty ?? "0 GAMES"
    }
}

struct ScoreSection: Equatable, Identifiable {
    var level: String
    var sport: String
    var games: [ScoreGame]

    var id: String { level + sport }

    /// "HIGH SCHOOL · GIRLS SOCCER"
    var label: String {
        [level, sport].filter { !$0.isEmpty }.joined(separator: " · ").uppercased()
    }

    init(level: String, sport: String, games: [ScoreGame]) {
        self.level = level
        self.sport = sport
        self.games = games
    }

    init?(fields: [String: Any]) {
        let games = (fields["games"] as? [[String: Any]] ?? []).compactMap(ScoreGame.init(fields:))
        guard !games.isEmpty else { return nil }
        level = fields["level"] as? String ?? ""
        sport = fields["sport"] as? String ?? ""
        self.games = games
    }
}

struct ScoreGame: Equatable, Identifiable {
    struct Team: Equatable {
        var name: String
        var cells: [String]
    }

    /// As printed: "West Valley 8, Clarkston 0", "Cheney def. Mead", or before the game "Rogers at Clarkston".
    var result: String
    var time: String
    var venue: String
    var url: URL?
    var columns: [String]
    var teams: [Team]

    var id: String { (url?.absoluteString ?? "") + result }

    init(result: String, time: String = "", venue: String = "", url: URL? = nil, columns: [String] = [], teams: [Team] = []) {
        self.result = result
        self.time = time
        self.venue = venue
        self.url = url
        self.columns = columns
        self.teams = teams
    }

    init?(fields: [String: Any]) {
        guard let result = fields["result"] as? String, !result.isEmpty else { return nil }
        self.result = result
        time = fields["time"] as? String ?? ""
        venue = fields["venue"] as? String ?? ""
        url = (fields["url"] as? String).flatMap(URL.init(string:))
        columns = fields["columns"] as? [String] ?? []
        teams = (fields["teams"] as? [[String: Any]] ?? []).compactMap { team in
            guard let name = team["name"] as? String else { return nil }
            return Team(name: name, cells: team["cells"] as? [String] ?? [])
        }
    }

    /// The scoreboard lists games before they're played and fills in the result when final.
    var isFinal: Bool {
        result.range(of: #"\d+, .*\d+$"#, options: .regularExpression) != nil || result.contains(" def. ")
    }

    /// Period-by-period scores were printed.
    var hasLineScore: Bool { !teams.isEmpty && columns.count > 1 }

    /// "4 P.M. · AT RIVERTON"
    var metaLine: String {
        [time, venue].filter { !$0.isEmpty }.joined(separator: " · ").uppercased()
    }
}

private extension String {
    var nilIfEmpty: String? { isEmpty ? nil : self }
}
