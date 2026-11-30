import Foundation

/// What a plain-sentence question is asking for ("What could I take my kids to this weekend?").
/// A language model reads the question and fills this in (`AskModel`); the app then does the
/// looking (`AskSearch`). So every answer is a real listing from the app's own data, never
/// something a model wrote.
struct AskPlan: Equatable {
    /// The parts of the app a question can be about.
    enum Topic: String, CaseIterable {
        case events, news, roads
    }

    /// The days a question is about. The model picks one; the app works out the dates.
    enum When: String, CaseIterable {
        case anytime, today, tonight, tomorrow, thisWeekend, thisWeek, nextWeek
    }

    var topics: [Topic] = Topic.allCases
    var when: When = .anytime
    var eventKinds: [EventKind] = []
    var categories: [AlertCategory] = []
    /// Places, roads, names and things to look for, lowercased.
    var keywords: [String] = []
    var freeOnly = false

    init(topics: [Topic] = Topic.allCases, when: When = .anytime, eventKinds: [EventKind] = [],
         categories: [AlertCategory] = [], keywords: [String] = [], freeOnly: Bool = false) {
        self.topics = topics.isEmpty ? Topic.allCases : topics
        self.when = when
        self.eventKinds = eventKinds
        self.categories = categories
        self.keywords = Self.cleaned(keywords)
        self.freeOnly = freeOnly
    }

    /// From a model's words. Anything it made up (a topic or kind the app doesn't have) is dropped.
    init(topics: [String], when: String, eventKinds: [String], categories: [String], keywords: [String], freeOnly: Bool) {
        func key(_ text: String) -> String { text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
        func unique<T: Equatable>(_ values: [T]) -> [T] { values.reduce(into: []) { if !$0.contains($1) { $0.append($1) } } }
        let topics = unique(topics.compactMap { Topic(rawValue: key($0)) })
        // A small model fills in lists it should have left empty (kinds of event for a question
        // about police): each list counts only for its own topic.
        // And a list of five or more kinds is every kind, which is no kind in particular.
        func named<T: Equatable>(_ values: [T]) -> [T] { let values = unique(values); return values.count >= 5 ? [] : values }
        self.init(topics: topics,
                  when: When.allCases.first { $0.rawValue.lowercased() == key(when) } ?? .anytime,
                  eventKinds: topics.contains(.events) ? named(eventKinds.compactMap { EventKind(rawValue: key($0)) }) : [],
                  categories: topics.contains(.news) ? named(categories.compactMap { AlertCategory(rawValue: key($0)) }) : [],
                  keywords: keywords, freeOnly: topics.contains(.events) && freeOnly)
    }

    // MARK: Keywords

    /// Words that say nothing about what is wanted ("what", "could", "fun"), or only when.
    /// The plan's `when` has the days.
    static let fillerWords: Set<String> = [
        "a", "about", "alert", "alerts", "all", "am", "an", "and", "any", "anything", "are", "area", "around", "at",
        "be", "by", "can",
        "could", "do", "does", "doing", "event", "events", "for", "from", "fun", "get", "go", "going", "good",
        "happening", "happened", "has", "have", "here", "how", "i", "in", "is", "it", "know", "me", "my", "near",
        "nearby", "news", "of", "on", "or", "our", "saw", "see", "should", "so", "some", "something", "spokane",
        "take", "tell", "than", "that", "the", "their", "them", "there", "these", "they", "thing", "things",
        "this", "to", "up", "us", "want", "was", "we", "were", "what", "whats", "when", "where", "which", "who",
        "why", "will", "with", "would", "you", "your",
        "today", "tonight", "tomorrow", "weekend", "week", "now", "next", "morning", "afternoon", "evening", "night",
        "saturday", "sunday", "monday", "tuesday", "wednesday", "thursday", "friday",
    ]

    /// Words that say what kind of thing is wanted, or when, not what to look for. The kinds,
    /// categories and days carry those, and a listing for a family event rarely says "kids".
    static let genericWords: Set<String> = fillerWords.union([
        "kid", "kids", "child", "children", "family", "families", "music", "concert", "concerts", "show", "shows",
        "sports", "sport", "game", "games", "art", "arts", "theater", "food", "drink", "drinks", "free", "cheap",
        "police", "cops", "cop", "officers", "crime", "fire", "firefighters", "traffic", "weather", "road", "roads",
    ])

    /// Lowercased, generic words and repeats dropped, six at most. A keyword made only of
    /// generic words ("this weekend", "the kids") is dropped too.
    static func cleaned(_ keywords: [String]) -> [String] {
        var seen = Set<String>()
        return keywords
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
            .filter { keyword in
                keyword.count >= 2
                    && !keyword.split(separator: " ").allSatisfy { genericWords.contains(String($0)) }
                    && seen.insert(AskSearch.normalized(keyword)).inserted
            }
            .prefix(6).map { $0 }
    }

    // MARK: Held to the question

    /// A model's reading, held to what the question itself says. A small model sometimes adds
    /// what nobody asked for: "free" for a question about kids, or a keyword like "festival".
    /// Those can be checked against the question's own words, so they are: `freeOnly` stays only
    /// when the question asks for free things, a keyword stays only when one of its words is in
    /// the question, and the days and kinds the question names outright are read from its words.
    func grounded(in question: String) -> AskPlan {
        var plan = self
        let asked = AskSearch.normalized(question).split(separator: " ").map(String.init)
        plan.keywords = keywords.filter { keyword in
            AskSearch.normalized(keyword).split(separator: " ").map(String.init).contains { word in
                guard !Self.genericWords.contains(word) else { return false }
                // A road's number has to be the same road. Other words may be spelled a little
                // differently than the reader typed them ("gonzaga" for "gonzga").
                if word.last?.isNumber == true { return asked.contains(word) }
                return asked.contains { $0.hasPrefix(word.prefix(4)) }
            }
        }
        plan.freeOnly = freeOnly && Self.asksForFree(question)
        // "Something to do tonight downtown" has no word that could name a kind of event or of
        // news: only filler, the day and a place. So it names none, whatever the model picked.
        let places = Set(plan.keywords.flatMap { AskSearch.normalized($0).split(separator: " ").map(String.init) })
        if asked.allSatisfy({ Self.fillerWords.contains($0) || places.contains($0) }) {
            plan.eventKinds = []
            plan.categories = []
        }
        // Days said in so many words are not the model's to change ("this week" is not the weekend).
        if let named = Self.daysNamed(in: question) {
            plan.when = named
        } else if asked.first == "when" {
            // "When do the Chiefs play?" is asking for the day, so it is not about today.
            plan.when = .anytime
        }
        // The same for a kind the question names outright: "will it snow tomorrow" is weather and
        // "is there a fire near Mead" is fire, and nothing else, whatever the model made of them.
        // The model's kinds stand when no word names one ("someone got robbed on Monroe").
        let said = Self.fromWords(question)
        if !said.eventKinds.isEmpty {
            plan.eventKinds = said.eventKinds
            if !plan.topics.contains(.events) { plan.topics.insert(.events, at: 0) }
        }
        if !said.categories.isEmpty {
            plan.categories = said.categories
            if !plan.topics.contains(.news) { plan.topics.append(.news) }
        }
        return plan
    }

    /// The days the question names in so many words ("tonight", "this week"); nil when it
    /// names none.
    static func daysNamed(in question: String) -> When? {
        let text = " " + AskSearch.normalized(question) + " "
        func says(_ words: String...) -> Bool { words.contains { text.contains(" \($0) ") } }
        if says("tonight") { return .tonight }
        if says("tomorrow") { return .tomorrow }
        if says("next week", "next weekend") { return .nextWeek }
        if says("weekend", "saturday", "sunday") { return .thisWeekend }
        if says("this week") { return .thisWeek }
        if says("today", "now") { return .today }
        return nil
    }

    /// True when the question asks for things that cost nothing.
    static func asksForFree(_ question: String) -> Bool {
        let text = " " + AskSearch.normalized(question) + " "
        return [" free ", " no cost ", " no charge ", " dont cost ", " doesnt cost ", " without paying "]
            .contains { text.contains($0) }
    }

    // MARK: Without a model

    /// Reads a question by its words alone, for a phone with no model to ask: the days and kinds
    /// it names, and the rest as words to look for.
    static func fromWords(_ question: String) -> AskPlan {
        let text = " " + AskSearch.normalized(question) + " "
        func says(_ words: String...) -> Bool { words.contains { text.contains(" \($0) ") } }

        let when = daysNamed(in: question) ?? .anytime

        var kinds: [EventKind] = []
        if says("kid", "kids", "child", "children", "family", "families") { kinds.append(.family) }
        if says("music", "concert", "concerts", "band", "bands") { kinds.append(.music) }
        if says("sports", "game", "games") { kinds.append(.sports) }
        if says("art", "arts", "theater", "theatre", "musical", "museum", "gallery") { kinds.append(.arts) }
        if says("food", "drink", "drinks", "eat", "beer", "wine") { kinds.append(.food) }

        var categories: [AlertCategory] = []
        if says("police", "cops", "cop", "officers", "crime", "arrest", "shooting") { categories.append(.crime) }
        if says("fire", "firefighters", "smoke") { categories.append(.fire) }
        if says("traffic", "crash", "crashes", "accident", "accidents", "wreck", "collision", "closed", "closure",
                "closures", "backup", "roadwork") { categories.append(.traffic) }
        if says("weather", "forecast", "snow", "snowing", "rain", "raining", "wind", "windy", "storm", "storms",
                "icy", "freezing", "temperature") { categories.append(.weather) }

        var topics: [Topic] = []
        if !kinds.isEmpty || says("event", "events") || text.contains(" to do ") { topics.append(.events) }
        if !categories.isEmpty { topics += [.news, .roads] }

        // The words left over, with a road and its number kept together ("highway 2").
        var rest = question.lowercased()
        var words: [String] = []
        while let highway = rest.range(of: AskSearch.highwayPattern, options: .regularExpression) {
            words.append(String(rest[highway]).trimmingCharacters(in: .whitespacesAndNewlines))
            rest.replaceSubrange(highway, with: " ")
        }
        words += AskSearch.normalized(rest).split(separator: " ").map(String.init).filter { $0.count >= 3 }
        return AskPlan(topics: topics, when: when, eventKinds: kinds, categories: categories,
                       keywords: words, freeOnly: asksForFree(question))
    }

    // MARK: Days

    /// The Spokane days the question is about, first through last; nil for any time.
    func days(now: Date) -> ClosedRange<Date>? {
        let calendar = SpokaneTime.calendar
        let today = SpokaneTime.startOfDay(for: now)
        func day(_ offset: Int) -> Date { calendar.date(byAdding: .day, value: offset, to: today) ?? today }
        // Sunday is 1, Saturday 7.
        let weekday = calendar.component(.weekday, from: today)
        let toSunday = (8 - weekday) % 7
        switch when {
        case .anytime: return nil
        case .today, .tonight: return today...today
        case .tomorrow: return day(1)...day(1)
        case .thisWeekend:
            // Saturday and Sunday; on a Sunday, what is left of it.
            return weekday == 1 ? today...today : day(7 - weekday)...day(toSunday)
        case .thisWeek: return today...day(toSunday)
        case .nextWeek: return day(toSunday + 1)...day(toSunday + 7)
        }
    }

    // MARK: In plain words

    /// What the app looked for, said back to the reader: "Family events · This weekend (Sat, Nov 28
    /// to Sun, Nov 29)", "Crime & courts, Traffic · “highway 2” · Today".
    func summary(now: Date) -> String {
        var parts: [String] = []
        var what: [String] = []
        if topics.contains(.events) {
            let kinds = eventKinds.map(\.label).joined(separator: ", ")
            what.append(eventKinds.isEmpty ? "Events" : (eventKinds.count == 1 ? "\(kinds) events" : "Events: \(kinds)"))
        }
        if topics.contains(.news) {
            what.append(categories.isEmpty ? "Alerts" : categories.map(\.label).joined(separator: ", "))
        }
        if topics.contains(.roads) { what.append("Road closures") }
        parts.append(what.joined(separator: ", "))
        if freeOnly { parts.append("Free") }
        if !keywords.isEmpty { parts.append(keywords.map { "“\($0)”" }.joined(separator: ", ")) }
        if let days = days(now: now) { parts.append(Self.label(for: when, days: days)) }
        return parts.filter { !$0.isEmpty }.joined(separator: " · ")
    }

    private static func label(for when: When, days: ClosedRange<Date>) -> String {
        func short(_ day: Date) -> String {
            "\(SpokaneTime.weekdayShort(day).capitalized), \(SpokaneTime.shortDate(day).capitalized)"
        }
        let span = days.lowerBound == days.upperBound ? short(days.lowerBound) : "\(short(days.lowerBound)) to \(short(days.upperBound))"
        switch when {
        case .anytime: return ""
        case .today: return "Today"
        case .tonight: return "Tonight"
        case .tomorrow: return "Tomorrow (\(span))"
        case .thisWeekend: return "This weekend (\(span))"
        case .thisWeek: return "This week (\(span))"
        case .nextWeek: return "Next week (\(span))"
        }
    }
}

/// What the app found for a question, in the app's own listings.
struct AskResults: Equatable {
    var events: [LocalEvent] = []
    var stories: [NewsAlert] = []
    var roads: [RoadAlert] = []
    /// Nothing listed mentions the question's words, so these events match only the rest of it
    /// (the kind and the days).
    var eventsMissedWords = false
    /// The same for alerts: these are the category's latest, not ones that mention the words.
    var storiesMissedWords = false

    var isEmpty: Bool { events.isEmpty && stories.isEmpty && roads.isEmpty }
    var count: Int { events.count + stories.count + roads.count }
}

/// Looks through the app's listings for what a question asked for.
enum AskSearch {
    static let mostEvents = 20
    static let mostStories = 8
    static let mostRoads = 8

    static func results(for plan: AskPlan, events: [LocalEvent], alerts: [NewsAlert], roads: [RoadAlert],
                        now: Date) -> AskResults {
        var results = AskResults()
        let days = plan.days(now: now)
        let today = SpokaneTime.startOfDay(for: now)
        let words = plan.keywords.map(normalized).filter { !$0.isEmpty }

        if plan.topics.contains(.events) {
            var found = events.filter { $0.isCurrent(now: now) }
            if let days { found = found.filter { $0.startDay <= days.upperBound && $0.lastDay >= days.lowerBound } }
            if plan.when == .tonight {
                // Tonight: what starts from late afternoon on, and listings that give no time.
                found = found.filter { $0.isAllDay || $0.start >= SpokaneTime.at(hour: 16, on: now) }
            }
            if !plan.eventKinds.isEmpty { found = found.filter { plan.eventKinds.contains($0.kind) } }
            if plan.freeOnly { found = found.filter { ($0.price ?? "").lowercased().contains("free") } }
            if !words.isEmpty {
                let mentioning = found.filter { mentions(words, in: "\($0.title) \($0.venue) \($0.address ?? "") \($0.details)") > 0 }
                // A question with a kind or days still has an answer when no listing says its words.
                let hasOtherLimits = !plan.eventKinds.isEmpty || days != nil || plan.freeOnly
                if !mentioning.isEmpty {
                    found = mentioning
                } else if hasOtherLimits {
                    results.eventsMissedWords = !found.isEmpty
                } else {
                    found = []
                }
            }
            results.events = Array(found.sorted(by: LocalEvent.comesBefore).prefix(mostEvents))
        }

        // Alerts are what has happened: a question about days still to come has none.
        if plan.topics.contains(.news), days.map({ $0.lowerBound <= today }) ?? true {
            var found = alerts
            if let days {
                found = found.filter { days.contains(SpokaneTime.startOfDay(for: $0.time)) }
            }
            let inCategory = plan.categories.isEmpty ? found : found.filter { plan.categories.contains($0.category) }
            if words.isEmpty {
                found = inCategory
            } else {
                let scored = found.map { ($0, mentions(words, in: "\($0.title) \($0.summary) \($0.location ?? "") \($0.sourceLine)")) }
                    .filter { $0.1 > 0 }
                if scored.isEmpty {
                    // Nothing says the words: the category's latest, when the question named one.
                    found = plan.categories.isEmpty ? [] : inCategory
                    results.storiesMissedWords = !found.isEmpty
                } else {
                    // Most words first, then the ones in the question's categories, then newest.
                    found = scored.sorted { a, b in
                        if a.1 != b.1 { return a.1 > b.1 }
                        let (inA, inB) = (plan.categories.contains(a.0.category), plan.categories.contains(b.0.category))
                        return inA != inB ? inA : a.0.time > b.0.time
                    }.map(\.0)
                    results.stories = Array(found.prefix(mostStories))
                }
            }
            if results.stories.isEmpty {
                results.stories = Array(found.sorted { $0.time > $1.time }.prefix(mostStories))
            }
        }

        // Weather on a coming day ("will it snow tomorrow?") is not something that has happened,
        // but the latest forecast is about exactly that.
        if plan.topics.contains(.news), plan.categories.contains(.weather), let days, days.lowerBound > today,
           let forecast = alerts.filter({ $0.tag == .forecast }).max(by: { $0.time < $1.time }) {
            results.stories = [forecast]
        }

        // Closures are listed while they last. With words, only the ones that mention them, and
        // those are worth showing for a question about alerts too ("police on highway 2").
        // Every closure only for a question about roads or traffic: one about the weather or a
        // fire, with no road named, is not asking for the list. A report that only says it has
        // nothing to report ("No current information available") answers nothing.
        let wantsRoads = plan.topics.contains(.roads) && (!words.isEmpty || plan.categories.isEmpty || plan.categories.contains(.traffic))
        if wantsRoads || (plan.topics.contains(.news) && !words.isEmpty) {
            let roads = roads.filter { !$0.text.localizedCaseInsensitiveContains("no current information") }
            let found = words.isEmpty ? roads : roads.filter {
                mentions(words, in: "\($0.title ?? "") \($0.text) \($0.context ?? "") \($0.roads.joined(separator: " "))") > 0
            }
            results.roads = Array(found.prefix(mostRoads))
        }
        // "Is Division closed?": closures on Division answer it. Crashes somewhere else, listed
        // only because no alert mentions Division, do not.
        if results.storiesMissedWords, !results.roads.isEmpty, plan.categories == [.traffic] {
            results.stories = []
            results.storiesMissedWords = false
        }
        return results
    }

    /// How many of the words (already normalized) the text has. A word matches the start of a
    /// word ("market" finds "markets"); one that ends in a number matches whole, so highway 2
    /// ("road2") is not highway 27 or 290.
    static func mentions(_ words: [String], in text: String) -> Int {
        let haystack = " " + normalized(text) + " "
        return words.filter { word in
            haystack.contains(" " + word + (word.last?.isNumber == true ? " " : ""))
        }.count
    }

    /// A numbered highway, however it is written; the number is the first group.
    static let highwayPattern =
        #"(?<![a-z0-9])(?:u\.?\s?s\.?|us|hwy|highway|sr|state route|state highway|route|interstate|i)(?:\s(?:highway|hwy|route))?[\s.-]{0,2}(\d{1,3})(?![0-9])"#

    /// Lowercased, punctuation dropped, and a highway written any of its ways turned into one
    /// word, so "Highway 2", "Hwy 2", "US 2", "U.S. 2" and "US-2" all read "road2", and "I-90"
    /// and "Interstate 90" read "road90".
    static func normalized(_ text: String) -> String {
        var text = " " + text.lowercased().folding(options: .diacriticInsensitive, locale: nil) + " "
        text = text.replacingOccurrences(of: "’", with: "").replacingOccurrences(of: "'", with: "")
        text = text.replacingOccurrences(of: highwayPattern, with: " road$1 ", options: .regularExpression)
        text = text.replacingOccurrences(of: #"[^a-z0-9]+"#, with: " ", options: .regularExpression)
        return text.trimmingCharacters(in: .whitespaces)
    }
}
