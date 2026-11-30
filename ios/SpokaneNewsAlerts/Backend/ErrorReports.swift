import FirebaseAuth
import FirebaseFirestore
import Foundation

/// "Report error": a reader says what's wrong with a story or road closure. Each report is one
/// document in `errorReports`, which anyone may add to and nobody can read; the PC dashboard's User
/// reports page lists them. The security rules accept exactly these fields and reason keys
/// (`sendErrorReport` in the site's data.js), so they must match.
struct ErrorReport: Equatable {
    enum Kind: String {
        case alert, report, nws, road
    }

    /// A choice in the sheet: the key stored and the label shown.
    struct Reason: Identifiable, Equatable {
        let key: String
        let label: String
        var id: String { key }
    }

    /// The site's REPORT_REASONS, in its order.
    static let storyReasons: [Reason] = [
        .init(key: "wrong_location", label: "Wrong location"),
        .init(key: "missing_info", label: "Missing information"),
        .init(key: "wrong_details", label: "Wrong details"),
        .init(key: "outdated", label: "Outdated or already over"),
        .init(key: "not_local", label: "Not in the Spokane area"),
        .init(key: "duplicate", label: "Duplicate story"),
        .init(key: "names_person", label: "Names a private person"),
        .init(key: "other", label: "Something else"),
    ]
    static let roadReasons: [Reason] = [
        .init(key: "wrong_location", label: "Wrong location"),
        .init(key: "reopened", label: "Already reopened"),
        .init(key: "wrong_details", label: "Wrong details"),
        .init(key: "not_local", label: "Not in the Spokane area"),
        .init(key: "other", label: "Something else"),
    ]
    static let messageLimit = 1000

    var kind: Kind
    var itemID: String
    /// YYYY-MM-DD, or "" for road closures.
    var day: String
    var headline: String

    static func story(_ alert: NewsAlert) -> ErrorReport {
        let kind: Kind = switch alert.tag {
        case .scanner: .report
        case .nws: .nws
        // School events, final scores, the forecast and the lunch have no Report error.
        case nil, .school, .score, .flow, .forecast, .lunch: .alert
        }
        return ErrorReport(kind: kind, itemID: alert.id, day: alert.day ?? Backend.dayID(for: alert.time), headline: alert.title)
    }

    static func road(_ alert: RoadAlert) -> ErrorReport {
        ErrorReport(kind: .road, itemID: alert.id, day: "", headline: alert.text)
    }

    var reasons: [Reason] { kind == .road ? Self.roadReasons : Self.storyReasons }

    /// The document the rules accept, without `createdAt` (the server's time, added when sending).
    /// Reasons are limited to this kind's keys, in the sheet's order.
    func fields(reasons picked: Set<String>, message: String, uid: String?, appVersion: String) -> [String: Any] {
        [
            "kind": kind.rawValue,
            "itemId": String(itemID.prefix(100)),
            "day": String(day.prefix(10)),
            "headline": String(headline.prefix(300)),
            "reasons": reasons.map(\.key).filter(picked.contains),
            "message": String(message.trimmingCharacters(in: .whitespacesAndNewlines).prefix(Self.messageLimit)),
            "uid": uid ?? NSNull(),
            "platform": "ios",
            "appVersion": String(appVersion.prefix(20)),
            "status": "new",
        ]
    }

    /// The rules need a reason or a note.
    static func canSend(reasons: Set<String>, message: String) -> Bool {
        !reasons.isEmpty || !message.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    func send(reasons: Set<String>, message: String) async throws {
        var data = fields(reasons: reasons, message: message, uid: Auth.auth().currentUser?.uid,
                          appVersion: Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")
        data["createdAt"] = FieldValue.serverTimestamp()
        try await Firestore.firestore().collection("errorReports").addDocument(data: data)
    }
}
