import Testing
import Foundation
@testable import SpokaneNewsAlerts

/// Section 9k: the Sports category and the local teams' final scores (meta/finals).
struct FinalScoresTests {
    @Test func sportsIsACategoryButNotPushed() {
        #expect(AlertCategory.allCases.last == .sports)
        #expect(AlertCategory(backendValue: "sports") == .sports)
        #expect(!AlertCategory.pushable.contains(.sports))
        #expect(DisplayPrefs().shows(.sports), "a missing key means on")
    }

    @Test func readsTheFinalsDocument() {
        let finals = FinalScores(fields: ["finals": [
            ["id": "401", "sport": "Men's Basketball", "ended": "2026-11-06T21:14:00-08:00",
             "headline": "No. 8 Gonzaga beats Portland 88-62", "summary": "Final at McCarthey Athletic Center, Spokane."],
            ["id": "402", "sport": "College Football", "ended": "not a date", "headline": "Skipped"],
            ["id": "", "ended": "2026-11-06T20:00:00-08:00", "headline": "No id"],
        ], "count": 3])
        #expect(finals.finals.map(\.id) == ["401"])
    }

    @Test func aFinalIsASportsEntryOnTheDayItEnded() throws {
        let ended = try #require(SpokaneTime.parseISO("2026-11-06T21:14:00-08:00"))
        let entry = FinalScore(id: "401", sport: "Men's Basketball", ended: ended,
                               headline: "No. 8 Gonzaga beats Portland 88-62",
                               summary: "Final at McCarthey Athletic Center, Spokane.").timelineEntry
        #expect(entry.id == "score-401")
        #expect(entry.category == .sports)
        #expect(entry.tag == .score)
        #expect(entry.day == "2026-11-06")
        #expect(entry.time == ended)
        #expect(entry.metaLine(now: ended) == "9:14 PM · MEN'S BASKETBALL")
        #expect(entry.title == "No. 8 Gonzaga beats Portland 88-62")
        #expect(entry.preview == "Final at McCarthey Athletic Center, Spokane.")
    }

    @Test func aSavedFinalComesBackAsSports() throws {
        let ended = try #require(SpokaneTime.parseISO("2026-11-06T21:14:00-08:00"))
        let entry = FinalScore(id: "401", sport: "Men's Basketball", ended: ended, headline: "No. 8 Gonzaga beats Portland 88-62").timelineEntry
        let saved = try #require(NewsAlert(savedFields: entry.savedFields.merging(["category": "community"]) { $1 }))
        #expect(saved.category == .sports)
        #expect(saved.tag == .score)
    }

    @Test @MainActor func finalsJoinTheirDayInTheTimeline() {
        let now = Date.now
        let story = NewsAlert(id: "s1", category: .sports, time: now.addingTimeInterval(-3600), label: "Sports",
                              title: "EWU names a coach", pushText: nil, summary: "", source: "", sourceNote: nil,
                              sourceURL: nil, isBreaking: false, imageURL: nil)
        let final = FinalScore(id: "9", sport: "Men's Basketball", ended: now.addingTimeInterval(-60), headline: "Gonzaga wins")
        let store = AlertsStore(source: .fixed([story], nil, finals: FinalScores(finals: [final])))
        store.start()
        #expect(store.alerts.map(\.id) == ["score-9", "s1"])
    }
}
