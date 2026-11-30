import FirebaseFirestore
import Foundation
import Observation

/// Saved stories, kept in the reader's account so they match the website and follow them to any
/// device: ONE document, `users/{uid}/lists/saved` = `{ items: { <alertId>: entry }, updatedAt }`
/// (useSaved in site/src/data.js), so opening the app costs one read however many are saved.
/// At most `limit`; saving one more drops the oldest. As on the site, saving needs an account:
/// signed out, Save asks the reader to sign in and saves once they have.
@MainActor @Observable
final class SavedStore {
    enum Source {
        case firestore
        /// In-memory saves only (sample data).
        case local
    }

    /// The site's SAVED_MAX; the security rules refuse a list longer than this.
    nonisolated static let limit = 200

    /// Newest first. Empty while signed out.
    private(set) var alerts: [NewsAlert] = []
    /// A story the reader tried to save while signed out; saved once they sign in.
    var pendingSave: NewsAlert?

    /// The signed-in account. Observed, so screens update the moment the reader signs in or out
    /// (even with nothing saved yet).
    private(set) var uid: String?

    /// When each story was saved, to find the oldest when the list is full.
    @ObservationIgnored private var savedAt: [NewsAlert.ID: Date] = [:]
    @ObservationIgnored private let source: Source
    @ObservationIgnored private var listener: ListenerRegistration?

    init(source: Source = .firestore) {
        self.source = source
    }

    var isSignedIn: Bool { uid != nil || isLocal }

    private var isLocal: Bool {
        if case .local = source { return true }
        return false
    }

    func isSaved(_ id: NewsAlert.ID) -> Bool {
        alerts.contains { $0.id == id }
    }

    func alert(withID id: NewsAlert.ID) -> NewsAlert? {
        alerts.first { $0.id == id }
    }

    /// Follows the signed-in account (nil when signed out).
    func bind(uid: String?) {
        guard !isLocal, uid != self.uid else { return }
        listener?.remove()
        listener = nil
        self.uid = uid
        alerts = []
        savedAt = [:]
        guard let uid else { return }

        Task { await moveOldSaves(uid: uid) }
        listener = Self.listDocument(uid).addSnapshotListener { [weak self] snapshot, _ in
            let (alerts, savedAt) = Self.decode(snapshot?.data())
            Task { @MainActor in
                self?.alerts = alerts
                self?.savedAt = savedAt
            }
        }
        if let pending = pendingSave {
            pendingSave = nil
            save(pending)
            ReaderAnalytics.saved(pending, afterSignIn: true)
        }
    }

    func toggle(_ alert: NewsAlert) {
        if isSaved(alert.id) {
            remove(alert)
            ReaderAnalytics.unsaved(alert)
        } else {
            save(alert)
            ReaderAnalytics.saved(alert)
        }
    }

    func save(_ alert: NewsAlert) {
        if isLocal {
            alerts.append(alert)
            alerts.sort { $0.time > $1.time }
            return
        }
        guard let uid else {
            pendingSave = alert
            return
        }
        var items: [String: Any] = [alert.id: Self.entry(for: alert)]
        if let oldest = Self.oldestToDrop(saved: alerts.map(\.id).filter { $0 != alert.id }, savedAt: savedAt,
                                          times: Dictionary(alerts.map { ($0.id, $0.time) }, uniquingKeysWith: { a, _ in a })) {
            items[oldest] = FieldValue.delete()   // full: the oldest makes room, in the same write
        }
        Self.listDocument(uid).setData(["items": items, "updatedAt": FieldValue.serverTimestamp()], merge: true)
    }

    private func remove(_ alert: NewsAlert) {
        if isLocal {
            alerts.removeAll { $0.id == alert.id }
            return
        }
        guard let uid else { return }
        Self.listDocument(uid).setData(["items": [alert.id: FieldValue.delete()], "updatedAt": FieldValue.serverTimestamp()],
                                       merge: true)
    }

    // MARK: The list document

    private nonisolated static func listDocument(_ uid: String) -> DocumentReference {
        Firestore.firestore().collection("users").document(uid).collection("lists").document("saved")
    }

    private nonisolated static func oldCollection(_ uid: String) -> CollectionReference {
        Firestore.firestore().collection("users").document(uid).collection("saved")
    }

    /// One list entry: the site's saved fields, with Firestore types.
    private static func entry(for alert: NewsAlert) -> [String: Any] {
        var fields = alert.savedFields
        fields["time"] = Timestamp(date: alert.time)
        fields["savedAt"] = FieldValue.serverTimestamp()
        return fields
    }

    /// The list's stories, newest first, and when each was saved.
    nonisolated static func decode(_ data: [String: Any]?) -> ([NewsAlert], [NewsAlert.ID: Date]) {
        let items = data?["items"] as? [String: Any] ?? [:]
        var alerts: [NewsAlert] = []
        var savedAt: [NewsAlert.ID: Date] = [:]
        for (id, value) in items {
            guard var fields = value as? [String: Any] else { continue }
            fields = fields.mapValues { ($0 as? Timestamp)?.dateValue() ?? $0 }
            if (fields["id"] as? String)?.isEmpty ?? true { fields["id"] = id }
            guard let alert = NewsAlert(savedFields: fields) else { continue }
            alerts.append(alert)
            savedAt[alert.id] = fields["savedAt"] as? Date
        }
        return (alerts.sorted { $0.time > $1.time }, savedAt)
    }

    /// The story to drop so one more fits: the earliest saved (by story time when a save time is
    /// missing), or nil while there is room.
    nonisolated static func oldestToDrop(saved others: [NewsAlert.ID], savedAt: [NewsAlert.ID: Date],
                                         times: [NewsAlert.ID: Date], limit: Int = limit) -> NewsAlert.ID? {
        guard others.count >= limit else { return nil }
        return others.min { (savedAt[$0] ?? times[$0] ?? .distantPast) < (savedAt[$1] ?? times[$1] ?? .distantPast) }
    }

    // MARK: Saves from before the one-document list

    /// Stories saved the old ways (one document each in `users/{uid}/saved`, or on this device from
    /// before accounts) move into the list once, keeping the newest `limit`, and the old ones are
    /// deleted (migrateSaved on the site).
    private func moveOldSaves(uid: String) async {
        let file = Self.deviceSavesURL
        let deviceSaves = (try? Data(contentsOf: file)).flatMap { try? JSONDecoder().decode([NewsAlert].self, from: $0) } ?? []
        guard let old = try? await Self.oldCollection(uid).getDocuments(),
              !old.documents.isEmpty || !deviceSaves.isEmpty,
              let current = try? await Self.listDocument(uid).getDocument()
        else { return }

        // Everything that would be in the list: what is there now, then the old saves.
        var entries: [String: (fields: Any, savedAt: Date)] = [:]
        for (id, value) in current.data()?["items"] as? [String: Any] ?? [:] {
            let fields = value as? [String: Any] ?? [:]
            entries[id] = (value, Self.savedTime(fields))
        }
        for alert in deviceSaves where entries[alert.id] == nil {
            var fields = alert.savedFields
            fields["time"] = Timestamp(date: alert.time)
            fields["savedAt"] = Timestamp(date: .now)
            entries[alert.id] = (fields, .now)
        }
        for document in old.documents {
            entries[document.documentID] = (document.data(), Self.savedTime(document.data()))
        }
        let ordered = entries.sorted { $0.value.savedAt > $1.value.savedAt }
        var items: [String: Any] = [:]
        for (index, entry) in ordered.enumerated() {
            items[entry.key] = index < Self.limit ? entry.value.fields : FieldValue.delete()
        }

        let batch = Firestore.firestore().batch()
        batch.setData(["items": items, "updatedAt": FieldValue.serverTimestamp()], forDocument: Self.listDocument(uid), merge: true)
        old.documents.forEach { batch.deleteDocument($0.reference) }
        do {
            try await batch.commit()
            try? FileManager.default.removeItem(at: file)
        } catch {
            print("Couldn't move old saved stories into the list: \(error)")
        }
    }

    private nonisolated static func savedTime(_ fields: [String: Any]) -> Date {
        (fields["savedAt"] as? Timestamp)?.dateValue() ?? (fields["time"] as? Timestamp)?.dateValue() ?? .distantPast
    }

    private nonisolated static var deviceSavesURL: URL {
        URL.applicationSupportDirectory.appending(path: "saved-alerts.json")
    }
}
