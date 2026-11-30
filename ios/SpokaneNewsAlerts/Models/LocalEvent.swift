import SwiftUI

/// Things to do in Spokane (`meta/events`, written by the PC from venues' and organizers' own
/// public listings): concerts, games, shows, markets and festivals for the coming weeks. Each one
/// links to its page on the site it was listed on, which is its credit.
struct LocalEvents: Equatable {
    var events: [LocalEvent]
    var updatedAt: Date?

    static let empty = LocalEvents(events: [])
    /// Ids are "event-<hash>": how the app tells an event's screen from a story's.
    static let idPrefix = "event-"
    /// How many days ahead the list shows before "Show later events".
    static let nearDays = 14

    init(events: [LocalEvent], updatedAt: Date? = nil) {
        self.events = Self.keyed(events.sorted(by: LocalEvent.comesBefore))
        self.updatedAt = updatedAt
    }

    /// A listing that repeats (a weekly show) comes with one id for all its dates. Each date gets
    /// an `id` of its own, "<listing id>@2026-11-21" (`key` on the site); a listing with one date
    /// keeps its id.
    static func keyed(_ events: [LocalEvent]) -> [LocalEvent] {
        let uses = Dictionary(events.map { ($0.listingID, 1) }, uniquingKeysWith: +)
        var seen = Set<String>()
        return events.compactMap { event in
            var event = event
            let repeats = (uses[event.listingID] ?? 0) > 1
            event.id = repeats ? "\(event.listingID)@\(Backend.dayID(for: event.start))" : event.listingID
            return seen.insert(event.id).inserted ? event : nil
        }
    }

    /// The event an id names: a listing's id, with or without its day (findEvent on the site).
    func event(withID id: String) -> LocalEvent? {
        let parts = id.split(separator: "@", maxSplits: 1).map(String.init)
        guard let listing = parts.first else { return nil }
        let day = parts.count > 1 ? parts[1] : nil
        return events.first { $0.listingID == listing && (day == nil || Backend.dayID(for: $0.start) == day) }
    }

    /// Firestore timestamps must already be converted to `Date`.
    init(fields: [String: Any]) {
        self.init(events: (fields["events"] as? [[String: Any]] ?? []).compactMap(LocalEvent.init(fields:)),
                  updatedAt: fields["updatedAt"] as? Date)
    }

    /// The events still listed, each on the Spokane day it starts, or today when it is already
    /// running (a festival's second day). Earliest day first; days with nothing are left out.
    static func byDay(_ events: [LocalEvent], now: Date) -> [EventDay] {
        let today = SpokaneTime.startOfDay(for: now)
        let current = events.filter { $0.isCurrent(now: now) }
        return Dictionary(grouping: current) { max($0.startDay, today) }
            .map { EventDay(day: $0.key, events: sorted($0.value, on: $0.key)) }
            .sorted { $0.day < $1.day }
    }

    /// The events happening on one Spokane day, including ones that started before it and run through it.
    static func on(_ day: Date, in events: [LocalEvent], now: Date) -> [LocalEvent] {
        sorted(events.filter { $0.isCurrent(now: now) && $0.covers(day) }, on: day)
    }

    /// One day's order (onDay on the site): what starts then at a set time, by time; then what
    /// starts then without one; then the long ones already running.
    static func sorted(_ events: [LocalEvent], on day: Date) -> [LocalEvent] {
        func rank(_ event: LocalEvent) -> Int {
            !SpokaneTime.isSameDay(event.start, day) ? 2 : event.isAllDay ? 1 : 0
        }
        return events.sorted { a, b in
            rank(a) != rank(b) ? rank(a) < rank(b) : LocalEvent.comesBefore(a, b)
        }
    }

    /// The last day anything starts on: the calendar goes no further. Today when nothing is listed.
    static func lastListedDay(_ events: [LocalEvent], today: Date) -> Date {
        events.reduce(today) { max($0, $1.startDay) }
    }

    /// "TODAY", "TOMORROW", then "SATURDAY, NOVEMBER 21".
    static func heading(for day: Date, today: Date) -> String {
        if SpokaneTime.isSameDay(day, today) { return "TODAY" }
        if let tomorrow = SpokaneTime.calendar.date(byAdding: .day, value: 1, to: today), SpokaneTime.isSameDay(day, tomorrow) {
            return "TOMORROW"
        }
        return SpokaneTime.mastheadDate(day)
    }

    /// "1 EVENT", "12 EVENTS"
    static func plural(_ count: Int) -> String {
        "\(count) \(count == 1 ? "EVENT" : "EVENTS")"
    }
}

/// One day's events in the list.
struct EventDay: Identifiable, Equatable {
    /// Midnight in Spokane.
    let day: Date
    let events: [LocalEvent]

    var id: Date { day }
}

struct LocalEvent: Identifiable, Equatable {
    /// The listing's id in `meta/events`: what statistics carry. A listing that repeats has one
    /// for all its dates.
    let listingID: String
    /// Tells this date from the listing's other dates (see `LocalEvents.keyed`); the listing's id
    /// when it has only one.
    fileprivate(set) var id: String
    var title: String
    var start: Date
    /// nil when the listing gives no end.
    var end: Date?
    /// The listing gives a day but no time ("date-only": its own page has the times). Its `end`,
    /// when it has one, is its last day.
    var isAllDay: Bool
    /// "Knitting Factory"
    var venue: String
    /// "919 W Sprague Ave, Spokane"
    var address: String?
    var kind: EventKind
    /// The site it was listed on, by name: "Visit Spokane".
    var source: String
    /// The event's own page on that site.
    var url: URL?
    var location: RoadAlert.Location?
    /// The start of the listing's own description, when it has one.
    var details: String
    /// "Free", "$25", "$15–$40"
    var price: String?

    init(id: String, title: String, start: Date, end: Date? = nil, isAllDay: Bool = false, venue: String = "",
         address: String? = nil, kind: EventKind = .community, source: String = "", url: URL? = nil,
         location: RoadAlert.Location? = nil, details: String = "", price: String? = nil) {
        self.listingID = id
        self.id = id
        self.title = title
        self.start = start
        self.end = end
        self.isAllDay = isAllDay
        self.venue = venue
        self.address = address
        self.kind = kind
        self.source = source
        self.url = url
        self.location = location
        self.details = details
        self.price = price
    }

    init?(fields: [String: Any]) {
        let text = { (key: String) in ((fields[key] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        let date = { (key: String) in (fields[key] as? Date) ?? SpokaneTime.parseISO(text(key)) }
        guard !text("title").isEmpty, !text("id").isEmpty, let start = date("start") else { return nil }
        listingID = text("id").hasPrefix(LocalEvents.idPrefix) ? text("id") : LocalEvents.idPrefix + text("id")
        id = listingID
        title = text("title")
        self.start = start
        // An end before the start is a bad listing: read it as having none.
        end = date("end").flatMap { $0 > start ? $0 : nil }
        isAllDay = (fields["allDay"] as? Bool) ?? false
        venue = text("venue")
        address = text("address").isEmpty ? nil : text("address")
        kind = EventKind(rawValue: text("kind").lowercased()) ?? .community
        source = text("source")
        // Only web addresses open: the link goes straight to the browser.
        url = URL(string: text("url")).flatMap { ["http", "https"].contains($0.scheme?.lowercased() ?? "") ? $0 : nil }
        location = RoadAlert.Location(latitude: (fields["lat"] as? NSNumber)?.doubleValue,
                                      longitude: (fields["lng"] as? NSNumber)?.doubleValue)
        details = text("description")
        price = text("price").isEmpty ? nil : text("price")
    }

    /// Earliest first; on the same day, all-day events after the timed ones.
    static func comesBefore(_ a: LocalEvent, _ b: LocalEvent) -> Bool {
        if a.startDay != b.startDay { return a.startDay < b.startDay }
        if a.isAllDay != b.isAllDay { return !a.isAllDay }
        if a.start != b.start { return a.start < b.start }
        return a.title.localizedCaseInsensitiveCompare(b.title) == .orderedAscending
    }

    /// The Spokane day it starts on.
    var startDay: Date {
        SpokaneTime.startOfDay(for: start)
    }

    /// The last Spokane day it is listed on (`endDay` on the site). Only a date-only listing runs
    /// past its first day; a late show that ends after midnight still belongs to the day it starts.
    var lastDay: Date {
        guard isAllDay, let end else { return startDay }
        return max(SpokaneTime.startOfDay(for: end), startDay)
    }

    /// Runs on more than one Spokane day.
    var isMultiDay: Bool {
        lastDay > startDay
    }

    func covers(_ day: Date) -> Bool {
        let day = SpokaneTime.startOfDay(for: day)
        return startDay <= day && day <= lastDay
    }

    /// Still listed: through its last day, as on the site (tonight's concert stays on today's list
    /// all day, and so does this morning's talk).
    func isCurrent(now: Date) -> Bool {
        lastDay >= SpokaneTime.startOfDay(for: now)
    }

    /// The mono line over the title (eventWhen on the site): "7:00 PM–9:00 PM · MUSIC",
    /// "THROUGH NOV 22 · ARTS & THEATER", and just "COMMUNITY" for a date-only listing of one day.
    var metaLine: String {
        [timeLabel, kind.label.uppercased()].filter { !$0.isEmpty }.joined(separator: " · ")
    }

    /// Empty for a date-only listing of one day: it gives no time, so none is shown.
    var timeLabel: String {
        if isAllDay { return isMultiDay ? "THROUGH \(SpokaneTime.shortDate(lastDay))" : "" }
        guard let end else { return SpokaneTime.clockWithPeriod(start) }
        return "\(SpokaneTime.clockWithPeriod(start))–\(SpokaneTime.clockWithPeriod(end))"
    }

    /// The line under the title: "Knitting Factory · $25".
    var placeLine: String {
        [venue, price ?? ""].filter { !$0.isEmpty }.joined(separator: " · ")
    }

    /// The event's screen: "Saturday, November 21 · 7:00 PM to 10:00 PM",
    /// "Friday, November 20 to Sunday, November 22".
    var whenLine: String {
        let day = SpokaneTime.weekdayDate(start)
        if isAllDay { return isMultiDay ? "\(day) to \(SpokaneTime.weekdayDate(lastDay))" : day }
        guard let end else { return "\(day) · \(SpokaneTime.clockWithPeriod(start))" }
        return "\(day) · \(SpokaneTime.clockWithPeriod(start)) to \(SpokaneTime.clockWithPeriod(end))"
    }

    /// A date-only listing with a page of its own: the times are there.
    var timesAreOnItsPage: Bool {
        isAllDay && url != nil
    }

    /// A street address, not a listing's stray line: one with a number in it (plainAddress on the site).
    var streetAddress: String? {
        address.flatMap { $0.contains(where: \.isNumber) ? $0 : nil }
    }

    /// The venue, then its street address: two lines on the event's screen, one in a calendar entry.
    var whereLines: [String] {
        [venue, streetAddress ?? ""].filter { !$0.isEmpty }
    }

    /// Search: the title, place, kind and description.
    func matches(_ needle: String) -> Bool {
        needle.isEmpty || "\(title) \(venue) \(address ?? "") \(kind.label) \(details)".lowercased().contains(needle)
    }

    /// When the phone's calendar entry ends: the listing's end (its last day when it is date-only),
    /// or two hours in when it gives none.
    var calendarEnd: Date {
        isAllDay ? lastDay : end ?? start.addingTimeInterval(2 * 3600)
    }

    /// What to look up in Maps: the spot when the listing has one, else the venue and its street
    /// address. Nil when it has neither (mapsQuery on the site).
    var mapsURL: URL? {
        var components = URLComponents(string: "https://maps.apple.com/")
        if let location {
            components?.queryItems = [
                URLQueryItem(name: "ll", value: "\(location.latitude),\(location.longitude)"),
                URLQueryItem(name: "q", value: venue.isEmpty ? title : venue),
                URLQueryItem(name: "z", value: "15"),
            ]
        } else if let streetAddress {
            components?.queryItems = [URLQueryItem(name: "q", value: [venue, streetAddress].filter { !$0.isEmpty }.joined(separator: " "))]
        } else {
            return nil
        }
        return components?.url
    }

    /// The event on the website, which is what Share sends (as a story's Share does).
    var siteURL: URL {
        var components = URLComponents(url: Backend.siteURL, resolvingAgainstBaseURL: false)
        components?.queryItems = [URLQueryItem(name: "event", value: id)]
        return components?.url ?? Backend.siteURL
    }
}

/// The Events tab as a list of days or a month calendar (remembered on the phone).
enum EventsLayout: String, CaseIterable, Identifiable {
    case list, calendar

    var id: String { rawValue }

    var label: String {
        switch self {
        case .list: "List"
        case .calendar: "Calendar"
        }
    }
}

/// What kind of event it is (`kind` in `meta/events`). Anything unrecognized is Community.
enum EventKind: String, CaseIterable, Identifiable {
    case music, sports, arts, family, food, community

    var id: String { rawValue }

    var label: String {
        switch self {
        case .music: "Music"
        case .sports: "Sports"
        case .arts: "Arts & theater"
        case .family: "Family"
        case .food: "Food & drink"
        case .community: "Community"
        }
    }

    var iconName: String {
        switch self {
        case .music: "icon-event-music"
        case .sports: AlertCategory.sports.iconName
        case .arts: "icon-event-arts"
        case .family: "icon-event-family"
        case .food: EntryIcon.lunch
        case .community: AlertCategory.community.iconName
        }
    }

    /// The site's category colors, reused so Events looks like the rest of the app.
    var color: Color {
        switch self {
        case .music: AlertCategory.crime.color        // purple
        case .sports: AlertCategory.sports.color      // navy
        case .arts: AlertCategory.schools.color       // raspberry
        case .family: AlertCategory.traffic.color     // amber
        case .food: Palette.olive
        case .community: AlertCategory.community.color // green
        }
    }
}
