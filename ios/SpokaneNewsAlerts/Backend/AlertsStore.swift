import FirebaseFirestore
import Foundation
import Network
import Observation

/// Alerts for today and the days before it, plus current conditions, live from Firestore.
/// As on the website: today and yesterday by default, and one more day per "Show an earlier day".
/// Scanner reports (`meta/reports`) and National Weather Service alerts (`meta/nws`) are mixed into
/// each day's stories, as on the site's timeline, and so are the local teams' final scores
/// (`meta/finals`), freeway slowdowns (`meta/traffic`), the morning forecast (`meta/forecast`), the
/// school lunch (`meta/lunch`) and the picked schools' events (`schoolEntriesByDay`, set from `SchoolsStore`).
@MainActor @Observable
final class AlertsStore {
    enum Phase { case loading, loaded, failed }

    enum Source {
        case firestore
        /// Fixed in-memory data for today; nothing is read from the network.
        case fixed([NewsAlert], Conditions?, reports: ScannerReports = .empty, nws: WeatherServiceAlerts = .empty,
                   finals: FinalScores = .empty, traffic: TrafficSlowdowns = .empty, forecast: DayForecast? = nil,
                   lunch: SchoolLunch? = nil)
    }

    /// Stories per Spokane day ID, newest first. A day is missing until it has loaded.
    private var storiesByDay: [String: [NewsAlert]] = [:]
    /// Scanner reports per Spokane day ID.
    private var reportsByDay: [String: [NewsAlert]] = [:]
    /// National Weather Service alerts per Spokane day ID.
    private var nwsByDay: [String: [NewsAlert]] = [:]
    /// The local teams' final scores (Sports) per Spokane day ID.
    private var finalsByDay: [String: [NewsAlert]] = [:]
    /// Freeway slowdowns (Traffic) per Spokane day ID.
    private var flowByDay: [String: [NewsAlert]] = [:]
    /// The latest morning forecast and school lunch (each document holds one day only).
    private var forecast: DayForecast?
    private var lunch: SchoolLunch?
    /// Whose lunch shows in the timeline: the levels of the reader's picked schools (none picked, none shown).
    private(set) var lunchLevels: [SchoolLunch.Level] = []

    func setLunchLevels(_ levels: [SchoolLunch.Level]) {
        if levels != lunchLevels { lunchLevels = levels }
    }
    /// The picked schools' events per Spokane day ID (`SchoolTimeline`); empty with no schools picked.
    private(set) var schoolEntriesByDay: [String: [NewsAlert]] = [:]

    /// Called when the picks, the calendars or the minute change; only a real change redraws the timeline.
    func setSchoolEntries(_ entries: [String: [NewsAlert]]) {
        if entries != schoolEntriesByDay { schoolEntriesByDay = entries }
    }

    /// Each loaded day's stories with that day's scanner reports and NWS alerts, newest first. A day
    /// stays missing (loading) until its stories have arrived, as on the site.
    var alertsByDay: [String: [NewsAlert]] {
        let extras = [reportsByDay, nwsByDay, schoolEntriesByDay, finalsByDay, flowByDay]
        // One-a-day entries, each on its own day: the 6:00 forecast and the 6:30 school lunch
        // (one per level among the picked schools).
        let today = Backend.dayID(for: day)
        let forecastEntry: NewsAlert? = forecast?.timelineEntry(today: today)
        let lunchEntries: [NewsAlert] = lunchLevels.compactMap { lunch?.timelineEntry(for: $0) }
        let daily: [NewsAlert] = [forecastEntry].compactMap { $0 } + lunchEntries
        return storiesByDay.reduce(into: [:]) { merged, entry in
            var entries: [NewsAlert] = entry.value
            for extra in extras { entries += extra[entry.key] ?? [] }
            entries += daily.filter { $0.day == entry.key }
            merged[entry.key] = entries.sorted { $0.time > $1.time }
        }
    }
    private(set) var conditions: Conditions?
    /// Today's loading state.
    private(set) var phase: Phase = .loading
    private(set) var isOffline = false
    /// When today's timeline was last confirmed against the server.
    private(set) var lastUpdated: Date?
    /// Start of the Spokane day the timeline covers.
    private(set) var day = SpokaneTime.startOfDay(for: .now)
    /// Days opened beyond yesterday with "Show an earlier day".
    private(set) var extraDays = 0

    @ObservationIgnored private let source: Source
    @ObservationIgnored private var dayListeners: [String: ListenerRegistration] = [:]
    @ObservationIgnored private var conditionsListener: ListenerRegistration?
    @ObservationIgnored private var reportsListener: ListenerRegistration?
    @ObservationIgnored private var nwsListener: ListenerRegistration?
    @ObservationIgnored private var finalsListener: ListenerRegistration?
    @ObservationIgnored private var metaListeners: [ListenerRegistration] = []
    @ObservationIgnored private let pathMonitor = NWPathMonitor()
    @ObservationIgnored private var isStarted = false

    private static let lastUpdatedKey = "timelineLastUpdated"

    init(source: Source = .firestore) {
        self.source = source
        lastUpdated = UserDefaults.standard.object(forKey: Self.lastUpdatedKey) as? Date
    }

    /// Today's alerts.
    var alerts: [NewsAlert] {
        alertsByDay[Backend.dayID(for: day)] ?? []
    }

    /// Yesterday, then any earlier days that have been opened.
    var earlierDays: [Date] {
        (1...(1 + extraDays)).map { SpokaneTime.calendar.date(byAdding: .day, value: -$0, to: day) ?? day }
    }

    /// nil while that day is still loading.
    func alerts(on date: Date) -> [NewsAlert]? {
        alertsByDay[Backend.dayID(for: date)]
    }

    /// Every alert loaded so far, across days.
    var loadedAlerts: [NewsAlert] {
        ([day] + earlierDays).flatMap { alerts(on: $0) ?? [] }
    }

    /// Conditions as the site shows them: hidden once they're more than 3 hours old.
    var freshConditions: Conditions? {
        guard let conditions, conditions.isFresh() else { return nil }
        return conditions
    }

    func start() {
        guard !isStarted else { return }
        isStarted = true

        switch source {
        case .fixed(let alerts, let conditions, let reports, let nws, let finals, let traffic, let forecast, let lunch):
            storiesByDay[Backend.dayID(for: day)] = alerts
            for date in earlierDays { storiesByDay[Backend.dayID(for: date)] = [] }
            reportsByDay = reports.entriesByDay
            nwsByDay = nws.entriesByDay()
            finalsByDay = finals.entriesByDay
            flowByDay = traffic.entriesByDay
            self.forecast = forecast
            self.lunch = lunch
            self.conditions = conditions
            phase = .loaded
        case .firestore:
            pathMonitor.pathUpdateHandler = { [weak self] path in
                let offline = path.status != .satisfied
                Task { @MainActor in self?.isOffline = offline }
            }
            pathMonitor.start(queue: .global(qos: .utility))
            listenForDays()
            listenForConditions()
            listenForReports()
            listenForNWS()
            listenForFinals()
            listenForDailyEntries()
        }
    }

    func showEarlierDay() {
        extraDays += 1
        switch source {
        case .fixed:
            if let added = earlierDays.last { storiesByDay[Backend.dayID(for: added)] = [] }
        case .firestore:
            if isStarted { listenForDays() }
        }
    }

    /// Moves the timeline to the new day once midnight has passed in Spokane.
    func rolloverIfNeeded(now: Date = .now) {
        let today = SpokaneTime.startOfDay(for: now)
        guard today != day else { return }
        day = today
        extraDays = 0
        guard isStarted, case .firestore = source else { return }
        phase = .loading
        storiesByDay = [:]
        listenForDays()
    }

    /// Pull to refresh: asks the server directly instead of waiting on the listeners.
    func refresh() async {
        rolloverIfNeeded()
        guard isStarted, case .firestore = source else { return }
        for date in [day] + earlierDays {
            let id = Backend.dayID(for: date)
            if let snapshot = try? await dayDocument(id).getDocument(source: .server) {
                apply(Self.decode(snapshot), to: id)
            }
        }
        if let snapshot = try? await reportsDocument.getDocument(source: .server) {
            reportsByDay = Self.decodeReports(snapshot)
        }
        // Failed listeners are detached for good; this starts fresh ones for them.
        listenForDays()
    }

    /// Looks an alert up by ID, for deep links to alerts that aren't loaded.
    /// Alerts are stored per day, so this checks today and the day before.
    func alert(withID id: NewsAlert.ID) async -> NewsAlert? {
        if let loaded = loadedAlerts.first(where: { $0.id == id }) { return loaded }
        guard case .firestore = source else { return nil }
        // The forecast and the lunch are not in the day documents: a tapped notification may get
        // here before their listeners have answered.
        if id.hasPrefix(DayForecast.idPrefix) {
            let fields = try? await metaDocument(Backend.forecastDocument).getDocument().data()
            return fields.flatMap { DayForecast(fields: Self.plainFields($0)) }?.timelineEntry(today: Backend.dayID(for: day))
        }
        if id.hasPrefix(SchoolLunch.idPrefix) {
            let fields = try? await metaDocument(Backend.lunchDocument).getDocument().data()
            let level = SchoolLunch.level(fromID: id) ?? lunchLevels.first ?? .elementary
            return fields.flatMap { SchoolLunch(fields: Self.plainFields($0)) }?.timelineEntry(for: level)
        }
        for date in [day] + earlierDays.prefix(1) {
            guard let snapshot = try? await dayDocument(Backend.dayID(for: date)).getDocument() else { continue }
            if let match = Self.decode(snapshot).alerts.first(where: { $0.id == id }) { return match }
        }
        return nil
    }

    // MARK: - Firestore

    private func dayDocument(_ id: String) -> DocumentReference {
        Firestore.firestore().collection(Backend.daysCollection).document(id)
    }

    /// Keeps one listener per shown day (every listener is a billed read, so days no longer
    /// shown are dropped).
    private func listenForDays() {
        let wanted = Set(([day] + earlierDays).map(Backend.dayID(for:)))
        for (id, listener) in dayListeners where !wanted.contains(id) {
            listener.remove()
            dayListeners[id] = nil
        }
        for id in wanted where dayListeners[id] == nil {
            dayListeners[id] = dayDocument(id).addSnapshotListener(includeMetadataChanges: true) { [weak self] snapshot, _ in
                let update = snapshot.map(Self.decode)
                Task { @MainActor in self?.apply(update, to: id) }
            }
        }
    }

    private func listenForConditions() {
        conditionsListener?.remove()
        conditionsListener = Firestore.firestore()
            .collection(Backend.metaCollection).document(Backend.conditionsDocument)
            .addSnapshotListener { [weak self] snapshot, _ in
                guard let data = snapshot?.data() else { return }
                let conditions = Conditions(fields: data.mapValues { ($0 as? Timestamp)?.dateValue() ?? $0 })
                Task { @MainActor in self?.conditions = conditions }
            }
    }

    private var reportsDocument: DocumentReference {
        Firestore.firestore().collection(Backend.metaCollection).document(Backend.reportsDocument)
    }

    private func listenForReports() {
        reportsListener?.remove()
        reportsListener = reportsDocument.addSnapshotListener { [weak self] snapshot, _ in
            guard let snapshot else { return }   // unreadable: the timeline simply has no reports
            let reports = Self.decodeReports(snapshot)
            Task { @MainActor in self?.reportsByDay = reports }
        }
    }

    private func listenForNWS() {
        nwsListener?.remove()
        nwsListener = Firestore.firestore().collection(Backend.metaCollection).document(Backend.nwsDocument)
            .addSnapshotListener { [weak self] snapshot, _ in
                guard let snapshot else { return }
                let alerts = WeatherServiceAlerts(fields: snapshot.data() ?? [:]).entriesByDay()
                Task { @MainActor in self?.nwsByDay = alerts }
            }
    }

    /// Small, and changed only when a game ends.
    private func listenForFinals() {
        finalsListener?.remove()
        finalsListener = Firestore.firestore().collection(Backend.metaCollection).document(Backend.finalsDocument)
            .addSnapshotListener { [weak self] snapshot, _ in
                guard let snapshot else { return }   // unreadable: the timeline simply has no finals
                let finals = FinalScores(fields: Self.plainFields(snapshot.data() ?? [:])).entriesByDay
                Task { @MainActor in self?.finalsByDay = finals }
            }
    }

    private func metaDocument(_ name: String) -> DocumentReference {
        Firestore.firestore().collection(Backend.metaCollection).document(name)
    }

    /// Slowdowns change every few minutes while traffic is slow; the forecast and the lunch once a day.
    private func listenForDailyEntries() {
        metaListeners.forEach { $0.remove() }
        metaListeners = [
            metaDocument(Backend.trafficDocument).addSnapshotListener { [weak self] snapshot, _ in
                guard let snapshot else { return }   // unreadable: the timeline simply has no slowdowns
                let flow = TrafficSlowdowns(fields: Self.plainFields(snapshot.data() ?? [:])).entriesByDay
                Task { @MainActor in self?.flowByDay = flow }
            },
            metaDocument(Backend.forecastDocument).addSnapshotListener { [weak self] snapshot, _ in
                guard let snapshot else { return }
                let forecast = DayForecast(fields: Self.plainFields(snapshot.data() ?? [:]))
                Task { @MainActor in self?.forecast = forecast }
            },
            metaDocument(Backend.lunchDocument).addSnapshotListener { [weak self] snapshot, _ in
                guard let snapshot else { return }
                let lunch = SchoolLunch(fields: Self.plainFields(snapshot.data() ?? [:]))
                Task { @MainActor in self?.lunch = lunch }
            },
        ]
    }

    private nonisolated static func decodeReports(_ snapshot: DocumentSnapshot) -> [String: [NewsAlert]] {
        ScannerReports(fields: plainFields(snapshot.data() ?? [:])).entriesByDay
    }

    private struct DayUpdate: Sendable {
        var alerts: [NewsAlert]
        var isFromCache: Bool
    }

    /// `update` is nil when the listener failed (it is then detached for good).
    private func apply(_ update: DayUpdate?, to id: String) {
        let isToday = id == Backend.dayID(for: day)
        guard let update else {
            dayListeners[id] = nil
            if isToday {
                if alerts.isEmpty { phase = .failed }
            } else if storiesByDay[id] == nil {
                storiesByDay[id] = []
            }
            return
        }
        if update.isFromCache, update.alerts.isEmpty, storiesByDay[id] == nil, !isOffline {
            // An empty cache says nothing about the day; wait for the server's answer.
            return
        }
        storiesByDay[id] = update.alerts
        if isToday {
            phase = .loaded
            if !update.isFromCache {
                lastUpdated = .now
                UserDefaults.standard.set(lastUpdated, forKey: Self.lastUpdatedKey)
            }
        }
    }

    /// A day document that doesn't exist yet (nothing posted that day) decodes as empty.
    private nonisolated static func decode(_ snapshot: DocumentSnapshot) -> DayUpdate {
        let entries = snapshot.data()?[Backend.dayAlertsField] as? [[String: Any]] ?? []
        var seen = Set<NewsAlert.ID>()
        let alerts = entries.enumerated()
            .compactMap { index, entry -> NewsAlert? in
                var alert = NewsAlert(fields: plainFields(entry), fallbackID: "\(snapshot.documentID)-\(index)")
                alert?.day = snapshot.documentID
                return alert
            }
            .filter { seen.insert($0.id).inserted }
            .sorted { $0.time > $1.time }
        return DayUpdate(alerts: alerts, isFromCache: snapshot.metadata.isFromCache)
    }

    /// Swaps Firestore timestamps for `Date`s so the model doesn't depend on Firebase types.
    private nonisolated static func plainFields(_ data: [String: Any]) -> [String: Any] {
        data.mapValues { ($0 as? Timestamp)?.dateValue() ?? $0 }
    }
}
