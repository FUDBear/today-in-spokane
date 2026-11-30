import Foundation

/// Spokane Public Schools calendars (schools.py on the PC): the list of schools in `meta/schools`
/// and each school's events in `schools/{id}`. Titles, times and places only.
struct School: Identifiable, Equatable {
    enum Level: String, CaseIterable {
        case high = "High", middle = "Middle", elementary = "Elementary", other = "Other"
    }

    let id: Int
    var name: String
    var level: Level

    init(id: Int, name: String, level: Level) {
        self.id = id
        self.name = name
        self.level = level
    }

    init?(fields: [String: Any]) {
        guard let id = (fields["id"] as? NSNumber)?.intValue,
              let name = (fields["name"] as? String)?.trimmingCharacters(in: .whitespaces), !name.isEmpty
        else { return nil }
        self.id = id
        self.name = name
        level = (fields["level"] as? String).flatMap(Level.init(rawValue:)) ?? .other
    }

    /// "Ferris" for "Ferris High School" (shortSchool in App.jsx).
    var shortName: String {
        name.replacingOccurrences(of: #" (Elementary|Middle|High) School$| Elementary$"#, with: "", options: .regularExpression)
    }

    static func list(fields: [String: Any]) -> [School] {
        (fields["schools"] as? [[String: Any]] ?? []).compactMap(School.init(fields:))
    }
}

struct SchoolEvent: Identifiable, Equatable {
    enum Kind: String {
        case game, practice, schedule, event
    }

    let id: String
    var title: String
    var start: Date
    var end: Date?
    var allDay: Bool
    var place: String
    var kind: Kind
    var sport: String
    /// Filled in when events from several schools are listed together.
    var school = ""

    init(id: String, title: String, start: Date, end: Date? = nil, allDay: Bool = false, place: String = "",
         kind: Kind, sport: String = "", school: String = "") {
        self.id = id
        self.title = title
        self.start = start
        self.end = end
        self.allDay = allDay
        self.place = place
        self.kind = kind
        self.sport = sport
        self.school = school
    }

    init?(fields: [String: Any]) {
        guard let title = (fields["title"] as? String)?.trimmingCharacters(in: .whitespaces), !title.isEmpty,
              let start = (fields["start"] as? String).flatMap(SpokaneTime.parseISO)
        else { return nil }
        self.title = title
        self.start = start
        id = fields["id"] as? String ?? "\(start.timeIntervalSince1970)-\(title)"
        end = (fields["end"] as? String).flatMap(SpokaneTime.parseISO)
        allDay = fields["allDay"] as? Bool ?? false
        place = (fields["place"] as? String) ?? ""
        kind = (fields["kind"] as? String).flatMap(Kind.init(rawValue:)) ?? .event
        sport = (fields["sport"] as? String) ?? ""
    }

    static func list(fields: [String: Any]) -> [SchoolEvent] {
        (fields["events"] as? [[String: Any]] ?? []).compactMap(SchoolEvent.init(fields:))
    }

    /// Not over yet as of the start of `today` (the site keeps events ending today or later).
    func isCurrent(today: Date) -> Bool {
        SpokaneTime.startOfDay(for: end ?? start) >= SpokaneTime.startOfDay(for: today)
    }

    func matches(_ needle: String) -> Bool {
        needle.isEmpty || "\(title) \(school) \(place)".lowercased().contains(needle)
    }

    /// "ALL DAY" or "4:15 PM"
    var timeText: String { allDay ? "ALL DAY" : SpokaneTime.clockWithPeriod(start) }

    /// "THURSDAY · 4:15 PM · FERRIS · SOFTBALL" on Scores.
    var gameLine: String {
        [SpokaneTime.weekday(start), timeText, school.isEmpty ? nil : shortSchoolName.uppercased(),
         sport.isEmpty ? nil : sport.uppercased()].compactMap { $0 }.joined(separator: " · ")
    }

    private var shortSchoolName: String {
        School(id: 0, name: school, level: .other).shortName
    }
}

/// The picked schools' events as Now timeline entries (schoolsByDay in the site's data.js). Each is
/// posted at 6 AM Spokane time on its day, or at its start if that is earlier, and appears only
/// once that time has come, so tonight's dance shows up this morning. Practices are left out.
enum SchoolTimeline {
    static let idPrefix = "school-"
    /// Posted at 6 AM, before school starts.
    static let postingHour = 6

    /// Entries by Spokane day ID, for the schools in `picked` whose calendars have loaded.
    /// `names` maps a school id to its name (`meta/schools`).
    static func entriesByDay(picked: [Int], events: [Int: [SchoolEvent]], names: [Int: String],
                             now: Date = .now) -> [String: [NewsAlert]] {
        var byDay: [String: [NewsAlert]] = [:]
        for id in picked {
            let school = names[id] ?? ""
            for event in events[id] ?? [] {
                guard let entry = entry(for: event, schoolID: id, school: school), entry.time <= now else { continue }
                byDay[entry.day ?? Backend.dayID(for: entry.time), default: []].append(entry)
            }
        }
        return byDay
    }

    static func entry(for event: SchoolEvent, schoolID: Int, school: String) -> NewsAlert? {
        let label: String
        switch event.kind {
        case .practice: return nil
        case .game: label = event.sport.isEmpty ? "GAME" : event.sport.uppercased()
        case .schedule: label = "SCHEDULE"
        case .event: label = "SCHOOL EVENT"
        }
        let start = event.start
        let posted = SpokaneTime.at(hour: postingHour, on: start)
        let time = !event.allDay && start < posted ? start : posted
        // All-day events end at the next midnight; several days long, say through which day.
        let lastDay = event.allDay ? event.end.map { $0.addingTimeInterval(-1) } : nil
        let runsLonger = lastDay.map { !SpokaneTime.isSameDay($0, start) } ?? false
        var when = "ALL DAY"
        if !event.allDay {
            when = SpokaneTime.clockWithPeriod(start)
            if let end = event.end, end > start, SpokaneTime.isSameDay(end, start) {
                when += " TO \(SpokaneTime.clockWithPeriod(end))"
            }
        }
        let summary = [school.isEmpty ? nil : school,
                       runsLonger ? lastDay.map { "Through \(SpokaneTime.weekdayDate($0))" } : nil]
            .compactMap { $0 }.joined(separator: " · ")
        return NewsAlert(id: "\(idPrefix)\(schoolID)-\(event.id)", category: .schools, time: time,
                         label: AlertCategory.schools.label, title: event.title, pushText: nil, summary: summary,
                         source: "", sourceNote: nil, sourceURL: nil, isBreaking: false, imageURL: nil,
                         location: event.place.isEmpty ? nil : event.place, isUpdate: false,
                         day: Backend.dayID(for: start), tag: .school, ownMeta: "\(when) · \(label)",
                         icon: event.kind == .game ? EntryIcon.sport(event.sport) : nil)
    }
}
