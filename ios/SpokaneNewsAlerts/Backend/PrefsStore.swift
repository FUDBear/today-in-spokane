import FirebaseFirestore
import Foundation
import Observation

/// What appears in the feed (`DisplayPrefs`), kept on the device and, when signed in, in
/// `users/{uid}` so it matches the website and follows the reader to any device.
@MainActor @Observable
final class PrefsStore {
    private(set) var prefs: DisplayPrefs

    @ObservationIgnored private let defaults: UserDefaults
    @ObservationIgnored private let syncs: Bool
    @ObservationIgnored private var uid: String?
    @ObservationIgnored private var listener: ListenerRegistration?

    private static let key = "displayPrefs"
    /// Set when schools are picked while signed out: at the next sign-in they are added to the
    /// account's picks instead of being replaced by them (SIGNED_OUT_SCHOOLS_KEY on the site).
    private static let signedOutSchoolsKey = "displayPrefs.signedOutSchools"

    /// `syncs` false (sample data) keeps preferences on the device only.
    init(defaults: UserDefaults = .standard, syncs: Bool = true) {
        self.defaults = defaults
        self.syncs = syncs
        prefs = defaults.data(forKey: Self.key).flatMap { try? JSONDecoder().decode(DisplayPrefs.self, from: $0) } ?? .default
    }

    /// Follows the signed-in account (nil when signed out).
    func bind(uid: String?) {
        guard syncs, uid != self.uid else { return }
        listener?.remove()
        listener = nil
        self.uid = uid
        guard let uid else { return }

        var isFirst = true
        listener = document(uid).addSnapshotListener { [weak self] snapshot, error in
            guard error == nil else { return }
            let stored = snapshot?.data()?["prefs"] as? [String: Any]
            let first = isFirst
            isFirst = false
            Task { @MainActor in
                guard let self else { return }
                let keepLocalSchools = first && self.defaults.bool(forKey: Self.signedOutSchoolsKey)
                if first { self.defaults.removeObject(forKey: Self.signedOutSchoolsKey) }
                if let stored {
                    let account = DisplayPrefs(fields: stored)
                    let merged = keepLocalSchools ? account.adding(schools: self.prefs.schools) : account
                    self.store(merged)
                    if merged != account { self.upload(merged, uid: uid) }
                } else if first {
                    // A new account starts with this device's choices.
                    self.upload(self.prefs, uid: uid)
                }
            }
        }
    }

    func update(_ change: (inout DisplayPrefs) -> Void) {
        var next = prefs
        change(&next)
        if uid == nil, syncs, next.schools != prefs.schools, !next.schools.isEmpty {
            defaults.set(true, forKey: Self.signedOutSchoolsKey)
        }
        store(next)
        if let uid { upload(next, uid: uid) }
    }

    private func store(_ prefs: DisplayPrefs) {
        self.prefs = prefs
        if let data = try? JSONEncoder().encode(prefs) {
            defaults.set(data, forKey: Self.key)
        }
    }

    private func upload(_ prefs: DisplayPrefs, uid: String) {
        // The fields the site writes and the security rules allow, merged into what is stored, so
        // a setting the website adds later is not wiped by this app.
        document(uid).setData(["prefs": prefs.fields, "updatedAt": FieldValue.serverTimestamp()], merge: true)
    }

    private func document(_ uid: String) -> DocumentReference {
        Firestore.firestore().collection("users").document(uid)
    }
}
