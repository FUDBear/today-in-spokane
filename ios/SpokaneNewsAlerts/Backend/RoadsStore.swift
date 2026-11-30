import FirebaseFirestore
import Foundation
import Observation

/// Road work and closures from `meta/roads`. Read only once the Roads tab is first opened.
@MainActor @Observable
final class RoadsStore {
    enum Source {
        case firestore
        case fixed(RoadsReport)
    }

    /// nil until the first load finishes.
    private(set) var report: RoadsReport?

    @ObservationIgnored private let source: Source
    @ObservationIgnored private var listener: ListenerRegistration?

    init(source: Source = .firestore) {
        self.source = source
    }

    func start() {
        guard listener == nil, report == nil else { return }
        switch source {
        case .fixed(let report):
            self.report = report
        case .firestore:
            listener = document.addSnapshotListener { [weak self] snapshot, error in
                let report = snapshot.map(Self.decode) ?? (error == nil ? nil : .empty)
                Task { @MainActor in
                    if let report { self?.report = report }
                }
            }
        }
    }

    func refresh() async {
        guard case .firestore = source,
              let snapshot = try? await document.getDocument(source: .server) else { return }
        report = Self.decode(snapshot)
    }

    private var document: DocumentReference {
        Firestore.firestore().collection(Backend.metaCollection).document(Backend.roadsDocument)
    }

    private nonisolated static func decode(_ snapshot: DocumentSnapshot) -> RoadsReport {
        guard let data = snapshot.data() else { return .empty }
        return RoadsReport(fields: data.mapValues { ($0 as? Timestamp)?.dateValue() ?? $0 })
    }
}
