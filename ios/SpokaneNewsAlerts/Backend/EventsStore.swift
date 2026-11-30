import FirebaseFirestore
import Foundation
import Observation

/// Local events from `meta/events`. Read only once the Events tab is first opened (or an event's
/// screen is, from a link).
@MainActor @Observable
final class EventsStore {
    enum Source {
        case firestore
        case fixed(LocalEvents)
    }

    /// nil until the first load finishes.
    private(set) var events: LocalEvents?

    @ObservationIgnored private let source: Source
    @ObservationIgnored private var listener: ListenerRegistration?

    init(source: Source = .firestore) {
        self.source = source
    }

    func start() {
        guard listener == nil, events == nil else { return }
        switch source {
        case .fixed(let events):
            self.events = events
        case .firestore:
            listener = document.addSnapshotListener { [weak self] snapshot, error in
                // Missing or unreadable reads as no events, so the tab says so instead of loading forever.
                let events = snapshot.map(Self.decode) ?? (error == nil ? nil : .empty)
                Task { @MainActor in
                    if let events { self?.events = events }
                }
            }
        }
    }

    func refresh() async {
        guard case .firestore = source,
              let snapshot = try? await document.getDocument(source: .server) else { return }
        events = Self.decode(snapshot)
    }

    func event(withID id: LocalEvent.ID) -> LocalEvent? {
        events?.event(withID: id)
    }

    private var document: DocumentReference {
        Firestore.firestore().collection(Backend.metaCollection).document(Backend.eventsDocument)
    }

    private nonisolated static func decode(_ snapshot: DocumentSnapshot) -> LocalEvents {
        guard let data = snapshot.data() else { return .empty }
        return LocalEvents(fields: convertingTimestamps(data) as? [String: Any] ?? [:])
    }

    /// Firestore's timestamps as `Date`, including the ones inside each event.
    private nonisolated static func convertingTimestamps(_ value: Any) -> Any {
        switch value {
        case let timestamp as Timestamp: timestamp.dateValue()
        case let map as [String: Any]: map.mapValues(convertingTimestamps)
        case let list as [Any]: list.map(convertingTimestamps)
        default: value
        }
    }
}
