import Foundation

/// The local teams' games that ended in the last 7 days (`meta/finals`), newest first. The PC words
/// each one from ESPN's scores with no AI ("No. 8 Gonzaga beats Portland 88-62"); the app shows the
/// wording as given. Each final is a Sports entry in the Now timeline (finalsByDay on the site).
struct FinalScores: Equatable {
    var finals: [FinalScore]

    static let empty = FinalScores(finals: [])
    /// Timeline entries are `score-<id>`, which is also how a saved one is recognized.
    static let idPrefix = "score-"

    init(finals: [FinalScore]) {
        self.finals = finals
    }

    /// Firestore timestamps must already be converted to `Date`.
    init(fields: [String: Any]) {
        finals = (fields["finals"] as? [[String: Any]] ?? []).compactMap(FinalScore.init(fields:))
    }

    /// The finals as timeline entries, by the Spokane day each game ended.
    var entriesByDay: [String: [NewsAlert]] {
        Dictionary(grouping: finals.map(\.timelineEntry)) { $0.day ?? "" }
    }
}

struct FinalScore: Identifiable, Equatable {
    let id: String
    /// "Men's Basketball", "College Football", "Pro Soccer".
    var sport: String
    var ended: Date
    var headline: String
    /// "Final at McCarthey Athletic Center, Spokane."
    var summary: String

    init(id: String, sport: String, ended: Date, headline: String, summary: String = "") {
        self.id = id
        self.sport = sport
        self.ended = ended
        self.headline = headline
        self.summary = summary
    }

    init?(fields: [String: Any]) {
        let text = { (key: String) in ((fields[key] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        let id = (fields["id"] as? NSNumber)?.stringValue ?? text("id")
        guard !id.isEmpty, !text("headline").isEmpty,
              let ended = (fields["ended"] as? Date) ?? SpokaneTime.parseISO(text("ended"))
        else { return nil }
        self.id = id
        sport = text("sport")
        self.ended = ended
        headline = text("headline")
        summary = text("summary")
    }

    /// "9:14 PM · MEN'S BASKETBALL": its own time and sport, not a category name.
    var metaLine: String {
        "\(SpokaneTime.clockWithPeriod(ended)) · \((sport.isEmpty ? "Final" : sport).uppercased())"
    }

    var timelineEntry: NewsAlert {
        NewsAlert(id: FinalScores.idPrefix + id, category: .sports, time: ended, label: AlertCategory.sports.label,
                  title: headline, pushText: nil, summary: summary, source: "", sourceNote: nil, sourceURL: nil,
                  isBreaking: false, imageURL: nil, location: nil, isUpdate: false,
                  day: Backend.dayID(for: ended), tag: .score, ownMeta: metaLine, icon: EntryIcon.sport(sport))
    }
}
