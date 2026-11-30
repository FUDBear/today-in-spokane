import FirebaseFirestore
import Observation
import XCTest
@testable import SpokaneNewsAlerts

@MainActor
final class SavedStoreTests: XCTestCase {
    /// Signing in must refresh the Saved tab and the Save button even when nothing is saved yet,
    /// so the signed-in state has to be observable on its own.
    func testSigningInIsObservedWithNothingSaved() {
        let store = SavedStore()
        XCTAssertFalse(store.isSignedIn)

        var changed = false
        withObservationTracking {
            _ = store.isSignedIn
        } onChange: {
            changed = true
        }
        store.bind(uid: "test-reader")

        XCTAssertTrue(changed, "screens reading isSignedIn are told to refresh")
        XCTAssertTrue(store.isSignedIn)
        XCTAssertTrue(store.alerts.isEmpty)

        store.bind(uid: nil)
        XCTAssertFalse(store.isSignedIn)
    }

    func testSavingWhileSignedOutWaitsForSignIn() {
        let store = SavedStore()
        let alert = NewsAlert(id: "450", category: .traffic, time: .now, label: "Traffic", title: "Pines Road closed",
                              pushText: nil, summary: "", source: "", sourceNote: nil, sourceURL: nil,
                              isBreaking: false, imageURL: nil)
        store.save(alert)
        XCTAssertEqual(store.pendingSave?.id, "450")
    }
}

/// The one-document list (users/{uid}/lists/saved), shaped as the website writes it.
final class SavedListTests: XCTestCase {
    func testReadsTheListNewestFirst() {
        let earlier = Date(timeIntervalSince1970: 1_792_000_000)
        let later = earlier.addingTimeInterval(3600)
        let (alerts, savedAt) = SavedStore.decode(["items": [
            "450": ["id": "450", "day": "2026-10-20", "category": "traffic", "headline": "Pines Road closed", "summary": "",
                    "where": "Spokane Valley", "isUpdate": false, "breaking": false,
                    "time": Timestamp(date: earlier), "savedAt": Timestamp(date: later)],
            "scanner-12": ["day": "2026-10-20", "category": "reports", "headline": "Crash reported", "summary": "",
                           "where": "", "isUpdate": false, "breaking": false, "time": Timestamp(date: later)],
            "broken": "not an entry",
        ], "updatedAt": Timestamp(date: later)])
        XCTAssertEqual(alerts.map(\.id), ["scanner-12", "450"], "the item's key fills in a missing id")
        XCTAssertEqual(alerts.first?.category, .community, "the retired reports category reads back as community")
        XCTAssertEqual(alerts.first?.tag, .scanner)
        XCTAssertEqual(savedAt["450"], later)
        XCTAssertTrue(SavedStore.decode(nil).0.isEmpty, "no list yet: nothing saved")
    }

    func testAFullListDropsTheEarliestSaved() {
        let base = Date(timeIntervalSince1970: 1_792_000_000)
        let ids = (0..<3).map { "a\($0)" }
        let savedAt = ["a0": base.addingTimeInterval(20), "a1": base, "a2": base.addingTimeInterval(10)]
        XCTAssertNil(SavedStore.oldestToDrop(saved: ids, savedAt: savedAt, times: [:], limit: 4), "room left")
        XCTAssertEqual(SavedStore.oldestToDrop(saved: ids, savedAt: savedAt, times: [:], limit: 3), "a1")
        // No save time: falls back to the story's time.
        XCTAssertEqual(SavedStore.oldestToDrop(saved: ["x", "y"], savedAt: [:], times: ["x": base, "y": base.addingTimeInterval(-60)], limit: 2), "y")
        XCTAssertEqual(SavedStore.limit, 200)
    }
}
