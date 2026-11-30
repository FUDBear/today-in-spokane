import FirebaseFirestore
import Foundation
import Observation

/// Today's and yesterday's local scores from `scores/YYYY-MM-DD`. Read only once the Scores tab
/// is first opened.
@MainActor @Observable
final class ScoresStore {
    enum Source {
        case firestore
        case fixed(today: ScoreDay, yesterday: ScoreDay, college: CollegeScores, youth: YouthScores)
    }

    /// Start of the Spokane day shown first.
    private(set) var today = SpokaneTime.startOfDay(for: .now)
    /// Keyed by day ID; a day is missing until it has loaded.
    private(set) var days: [String: ScoreDay] = [:]
    /// Local teams' live scores (`meta/college`); nil until loaded.
    private(set) var college: CollegeScores?
    /// Youth football (`meta/youth`); nil until loaded.
    private(set) var youth: YouthScores?

    @ObservationIgnored private let source: Source
    @ObservationIgnored private var listeners: [ListenerRegistration] = []
    @ObservationIgnored private var liveListeners: [ListenerRegistration] = []
    @ObservationIgnored private var isStarted = false

    init(source: Source = .firestore) {
        self.source = source
    }

    var yesterday: Date {
        SpokaneTime.calendar.date(byAdding: .day, value: -1, to: today) ?? today
    }

    func scores(on day: Date) -> ScoreDay? {
        days[Backend.dayID(for: day)]
    }

    func start() {
        guard !isStarted else { return }
        isStarted = true
        switch source {
        case .fixed(let todayScores, let yesterdayScores, let college, let youth):
            days = [Backend.dayID(for: today): todayScores, Backend.dayID(for: yesterday): yesterdayScores]
            self.college = college
            self.youth = youth
        case .firestore:
            listen()
            listenForLiveScores()
        }
    }

    private func listenForLiveScores() {
        let meta = Firestore.firestore().collection(Backend.metaCollection)
        liveListeners = [
            meta.document(Backend.collegeDocument).addSnapshotListener { [weak self] snapshot, _ in
                let scores = snapshot?.data().map(CollegeScores.init(fields:)) ?? .empty
                Task { @MainActor in self?.college = scores }
            },
            meta.document(Backend.youthDocument).addSnapshotListener { [weak self] snapshot, _ in
                let scores = snapshot?.data().map(YouthScores.init(fields:)) ?? .empty
                Task { @MainActor in self?.youth = scores }
            },
        ]
    }

    func rolloverIfNeeded(now: Date = .now) {
        let start = SpokaneTime.startOfDay(for: now)
        guard start != today else { return }
        today = start
        guard isStarted, case .firestore = source else { return }
        days = [:]
        listen()
    }

    func refresh() async {
        rolloverIfNeeded()
        guard isStarted, case .firestore = source else { return }
        for day in [today, yesterday] {
            if let snapshot = try? await document(for: day).getDocument(source: .server) {
                days[snapshot.documentID] = Self.decode(snapshot)
            }
        }
    }

    private func listen() {
        listeners.forEach { $0.remove() }
        listeners = [today, yesterday].map { day in
            let id = Backend.dayID(for: day)
            return document(for: day).addSnapshotListener { [weak self] snapshot, _ in
                let scores = snapshot.map(Self.decode) ?? .empty
                Task { @MainActor in self?.days[id] = scores }
            }
        }
    }

    private func document(for day: Date) -> DocumentReference {
        Firestore.firestore().collection(Backend.scoresCollection).document(Backend.dayID(for: day))
    }

    private nonisolated static func decode(_ snapshot: DocumentSnapshot) -> ScoreDay {
        snapshot.data().map(ScoreDay.init(fields:)) ?? .empty
    }
}
