import Foundation

/// One side of a live or scheduled game.
struct GameSide: Equatable {
    var name: String
    var score: String
    var rank: Int?
    /// One of the local teams the PC follows (shown in bold).
    var isLocal: Bool
    var isWinner: Bool

    init(name: String, score: String = "", rank: Int? = nil, isLocal: Bool = false, isWinner: Bool = false) {
        self.name = name
        self.score = score
        self.rank = rank
        self.isLocal = isLocal
        self.isWinner = isWinner
    }

    init(fields: [String: Any]) {
        name = fields["name"] as? String ?? ""
        score = (fields["score"] as? String) ?? (fields["score"] as? NSNumber)?.stringValue ?? ""
        rank = (fields["rank"] as? NSNumber)?.intValue
        isLocal = fields["local"] as? Bool ?? false
        isWinner = fields["winner"] as? Bool ?? false
    }
}

enum GameState: String {
    case pre, live = "in", post
}

/// Local college and pro teams' games from `meta/college` (college.py: Gonzaga, WSU, EWU, Idaho,
/// Spokane Velocity), as live as ESPN reports them.
struct CollegeScores: Equatable {
    var games: [CollegeGame]

    static let empty = CollegeScores(games: [])

    init(games: [CollegeGame]) {
        self.games = games
    }

    init(fields: [String: Any]) {
        games = (fields["games"] as? [[String: Any]] ?? []).compactMap(CollegeGame.init(fields:))
            .sorted { ($0.start ?? .distantPast) < ($1.start ?? .distantPast) }
    }

    func filtered(sport: String?, needle: String) -> [CollegeGame] {
        games.filter { game in
            (sport == nil || game.sport == sport)
                && (needle.isEmpty || "\(game.home.name) \(game.away.name) \(game.sport) \(game.venue)".lowercased().contains(needle))
        }
    }
}

struct CollegeGame: Equatable, Identifiable {
    let id: String
    var sport: String
    var start: Date?
    var state: GameState
    /// "Final", "2nd 5:32", "Sat Oct 17, 3:00 PM"
    var detail: String
    var home: GameSide
    var away: GameSide
    var tv: String
    var venue: String

    init(id: String, sport: String, start: Date? = nil, state: GameState, detail: String,
         home: GameSide, away: GameSide, tv: String = "", venue: String = "") {
        self.id = id
        self.sport = sport
        self.start = start
        self.state = state
        self.detail = detail
        self.home = home
        self.away = away
        self.tv = tv
        self.venue = venue
    }

    init?(fields: [String: Any]) {
        guard let id = fields["id"] as? String else { return nil }
        self.id = id
        sport = fields["sport"] as? String ?? ""
        start = (fields["start"] as? String).flatMap(SpokaneTime.parseISO)
        state = (fields["state"] as? String).flatMap(GameState.init(rawValue:)) ?? .pre
        detail = fields["detail"] as? String ?? ""
        home = GameSide(fields: fields["home"] as? [String: Any] ?? [:])
        away = GameSide(fields: fields["away"] as? [String: Any] ?? [:])
        tv = fields["tv"] as? String ?? ""
        venue = fields["venue"] as? String ?? ""
    }

    /// "WOMEN'S BASKETBALL · ESPN+ · ROOS FIELD, CHENEY", as on the site.
    var metaLine: String {
        [sport, state != .post ? tv : "", state == .pre ? venue : ""]
            .filter { !$0.isEmpty }.joined(separator: " · ").uppercased()
    }
}

/// Youth football from `meta/youth` (youth.py): one league, a division per grade.
struct YouthScores: Equatable {
    static let sport = "Youth Football"

    var league: String
    var divisions: [YouthDivision]

    static let empty = YouthScores(league: "", divisions: [])

    init(league: String, divisions: [YouthDivision]) {
        self.league = league
        self.divisions = divisions
    }

    init(fields: [String: Any]) {
        league = fields["league"] as? String ?? ""
        divisions = (fields["divisions"] as? [[String: Any]] ?? []).compactMap(YouthDivision.init(fields:))
    }

    var gameCount: Int { divisions.reduce(0) { $0 + $1.games.count } }
}

struct YouthDivision: Equatable, Identifiable {
    struct Standing: Equatable {
        var team: String
        var wins, losses, ties, pointsFor, pointsAgainst: Int
    }

    var name: String
    var games: [YouthGame]
    var standings: [Standing]

    var id: String { name }

    /// "4th" for the grade picker.
    var shortName: String { name.replacingOccurrences(of: " Grade", with: "") }

    init(name: String, games: [YouthGame], standings: [Standing]) {
        self.name = name
        self.games = games
        self.standings = standings
    }

    init?(fields: [String: Any]) {
        guard let name = fields["name"] as? String else { return nil }
        self.name = name
        games = (fields["games"] as? [[String: Any]] ?? []).compactMap(YouthGame.init(fields:))
        standings = (fields["standings"] as? [[String: Any]] ?? []).map { row in
            func number(_ key: String) -> Int { (row[key] as? NSNumber)?.intValue ?? 0 }
            return Standing(team: row["team"] as? String ?? "", wins: number("w"), losses: number("l"),
                            ties: number("t"), pointsFor: number("pf"), pointsAgainst: number("pa"))
        }
    }

    func filteredGames(needle: String) -> [YouthGame] {
        games.filter { needle.isEmpty || "\($0.home.name) \($0.away.name) \($0.location)".lowercased().contains(needle) }
    }
}

struct YouthGame: Equatable, Identifiable {
    let id: String
    var state: GameState
    var detail: String
    var home: GameSide
    var away: GameSide
    var location: String

    init(id: String, state: GameState, detail: String, home: GameSide, away: GameSide, location: String = "") {
        self.id = id
        self.state = state
        self.detail = detail
        self.home = home
        self.away = away
        self.location = location
    }

    init?(fields: [String: Any]) {
        guard let id = fields["id"] as? String else { return nil }
        self.id = id
        state = (fields["state"] as? String).flatMap(GameState.init(rawValue:)) ?? .pre
        detail = fields["detail"] as? String ?? ""
        home = GameSide(fields: fields["home"] as? [String: Any] ?? [:])
        away = GameSide(fields: fields["away"] as? [String: Any] ?? [:])
        location = fields["location"] as? String ?? ""
    }

    /// Past games whose score hasn't been posted are listed with the results, as on the site.
    var isResult: Bool { state == .post || detail == "Score not posted" }
}
