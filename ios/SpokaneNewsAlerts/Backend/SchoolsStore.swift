import FirebaseFirestore
import Foundation
import Observation

/// School calendars: the list of schools (`meta/schools`) and the picked schools' events
/// (`schools/{id}`). Started when the Schools or Scores tab is first opened, as on the site.
@MainActor @Observable
final class SchoolsStore {
    enum Source {
        case firestore
        case fixed(schools: [School], events: [Int: [SchoolEvent]])
    }

    /// nil until the list has loaded.
    private(set) var schools: [School]?
    /// Events of each watched school, by school id; a school is missing until it has loaded.
    private(set) var events: [Int: [SchoolEvent]] = [:]

    @ObservationIgnored private let source: Source
    @ObservationIgnored private var listListener: ListenerRegistration?
    @ObservationIgnored private var eventListeners: [Int: ListenerRegistration] = [:]
    @ObservationIgnored private var watched: [Int] = []
    @ObservationIgnored private(set) var isStarted = false

    init(source: Source = .firestore) {
        self.source = source
    }

    /// Starts reading the list; `watch` follows the picked schools from then on.
    func start(watching picked: [Int]) {
        if !isStarted {
            isStarted = true
            switch source {
            case .fixed(let schools, _):
                self.schools = schools
            case .firestore:
                listListener = Firestore.firestore().collection(Backend.metaCollection).document(Backend.schoolListDocument)
                    .addSnapshotListener { [weak self] snapshot, _ in
                        // Missing or unreadable reads as an empty list, so the picker says so instead of loading forever.
                        let list = snapshot?.data().map(School.list(fields:)) ?? []
                        Task { @MainActor in self?.schools = list }
                    }
            }
        }
        watch(picked)
    }

    /// Follows exactly these schools' calendars (the reader's picks).
    func watch(_ picked: [Int]) {
        guard isStarted, picked != watched else { return }
        watched = picked
        switch source {
        case .fixed(_, let all):
            events = all.filter { picked.contains($0.key) }
        case .firestore:
            for (id, listener) in eventListeners where !picked.contains(id) {
                listener.remove()
                eventListeners[id] = nil
                events[id] = nil
            }
            for id in picked where eventListeners[id] == nil {
                eventListeners[id] = Firestore.firestore().collection(Backend.schoolsCollection).document(String(id))
                    .addSnapshotListener { [weak self] snapshot, _ in
                        let list = snapshot?.data().map(SchoolEvent.list(fields:)) ?? []   // unreadable: no events
                        Task { @MainActor in
                            guard let self, self.watched.contains(id) else { return }
                            self.events[id] = list
                        }
                    }
            }
        }
    }

    /// The picked schools' current events, each tagged with its school's name, earliest first.
    func upcoming(for picked: [Int], today: Date) -> [SchoolEvent] {
        let names = Dictionary((schools ?? []).map { ($0.id, $0.name) }, uniquingKeysWith: { first, _ in first })
        return picked.flatMap { id in
            (events[id] ?? []).map { event in
                var event = event
                event.school = names[id] ?? ""
                return event
            }
        }
        .filter { $0.isCurrent(today: today) }
        .sorted { $0.start < $1.start }
    }

    /// True while any picked school's calendar is still loading.
    func isLoading(_ picked: [Int]) -> Bool {
        picked.contains { events[$0] == nil }
    }
}
