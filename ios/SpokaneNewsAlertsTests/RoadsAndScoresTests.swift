import XCTest
@testable import SpokaneNewsAlerts

final class RoadsAndScoresTests: XCTestCase {
    // MARK: Roads (shaped like roads.py / localroads.py output)

    func testDecodesAWSDOTAlert() throws {
        let alert = try XCTUnwrap(RoadAlert(fields: [
            "id": "abc", "source": "WSDOT", "title": "", "context": "", "until": "",
            "text": "All lanes of westbound I-90 are closed at Sunset Hill.",
            "impact": "high", "roads": ["I-90"], "url": "https://wsdot.wa.gov/",
            "updatedAt": "2026-10-14T08:25:05-07:00",
        ]))
        XCTAssertEqual(alert.source, .wsdot)
        XCTAssertNil(alert.title)
        XCTAssertNil(alert.context)
        XCTAssertNil(alert.until)
        XCTAssertEqual(alert.metaLine, "HIGH IMPACT · I-90")
        XCTAssertEqual(alert.sourceLine, "WSDOT · UPDATED OCT 14")
        XCTAssertEqual(alert.updatedAt, Date(timeIntervalSince1970: 1_791_991_505))
    }

    func testReadsTheMapLocationWhenThereIsOne() throws {
        let pinned = try XCTUnwrap(RoadAlert(fields: ["text": "SR 27 closed.", "lat": 47.68619, "lng": -117.23967]))
        XCTAssertEqual(pinned.location, RoadAlert.Location(latitude: 47.68619, longitude: -117.23967))
        XCTAssertNil(RoadAlert(fields: ["text": "City notice."])?.location)
        XCTAssertNil(RoadAlert(fields: ["text": "No spot.", "lat": 0, "lng": 0])?.location)
        XCTAssertNil(RoadAlert(fields: ["text": "Bad spot.", "lat": "47.6", "lng": -117.2])?.location)
    }

    func testAlertsAtTheSameSpotSharePinAndTheSeriousOnesAreOnTop() throws {
        let sr27 = RoadAlert.Location(latitude: 47.68619, longitude: -117.23967)
        let i90 = RoadAlert.Location(latitude: 47.5923, longitude: -117.56012)
        let pins = RoadPin.pins(for: [
            RoadAlert(id: "closure", source: .wsdot, text: "a", impact: .high, roads: ["SR 27"], location: sr27),
            RoadAlert(id: "city", source: .spokane, text: "b", impact: .high),
            RoadAlert(id: "work", source: .wsdot, text: "c", impact: .medium, roads: ["SR 27"], location: sr27),
            RoadAlert(id: "i90", source: .wsdot, text: "d", impact: .low, roads: ["I-90"], location: i90),
        ])
        XCTAssertEqual(pins.map(\.label), ["I-90", "SR 27 · 2"])               // the high-impact pin is drawn last
        XCTAssertEqual(pins[1].alerts.map(\.id), ["closure", "work"])
        XCTAssertEqual(pins[1].impact, .high)
        let maps = try XCTUnwrap(pins[0].mapsURL?.absoluteString)
        XCTAssertTrue(maps.hasPrefix("https://maps.apple.com/?ll=47.5923,-117.56012&q=I-90"), maps)
    }

    func testCityNoticeWordingAndDates() throws {
        let alert = try XCTUnwrap(RoadAlert(fields: [
            "id": "spokane-1", "source": "City of Spokane", "title": "Washington Street",
            "text": "Washington Street is closed.", "impact": "medium", "roads": [],
            "until": "2026-10-16", "updatedAt": "2026-10-12T12:00:00",
        ]))
        XCTAssertEqual(alert.metaLine, "MEDIUM IMPACT")
        XCTAssertEqual(alert.sourceLine, "CITY OF SPOKANE · UNTIL OCT 16 · WEEKLY NOTICE OF OCT 12")
    }

    func testUnknownSourceFallsBackToWSDOTAndBlankTextIsDropped() {
        XCTAssertEqual(RoadAlert(fields: ["text": "Lane closed.", "source": "Somewhere"])?.source, .wsdot)
        XCTAssertNil(RoadAlert(fields: ["text": "  "]))
    }

    func testRoadsSortNewestThenMostSerious() {
        let day = Date(timeIntervalSince1970: 1_791_991_505)
        let report = RoadsReport(alerts: [
            RoadAlert(id: "old", source: .wsdot, text: "a", impact: .high, updatedAt: day.addingTimeInterval(-86_400)),
            RoadAlert(id: "low", source: .wsdot, text: "b", impact: .low, updatedAt: day),
            RoadAlert(id: "high", source: .wsdot, text: "c", impact: .high, updatedAt: day),
        ], updatedAt: nil)
        XCTAssertEqual(report.alerts.map(\.id), ["high", "low", "old"])
        XCTAssertEqual(report.statusLine(showing: report.alerts.count), "3 ALERTS")
    }

    // MARK: Scores (shaped like scores.py output)

    func testDecodesAScoreboardDay() throws {
        let day = ScoreDay(fields: [
            "date": "2026-10-14", "count": 3,
            "source": ["name": "The Spokesman-Review", "url": "https://www.spokesman.com/scoreboard/"],
            "sections": [
                ["level": "High School", "sport": "Girls Soccer", "games": [
                    ["result": "West Valley 8, Clarkston 0", "time": "4 p.m.", "venue": "at Clarkston",
                     "url": "https://www.spokesman.com/x", "columns": ["1", "2", "F"],
                     "teams": [["name": "West Valley", "side": "away", "cells": ["5", "3", "8"]],
                               ["name": "Clarkston", "side": "home", "cells": ["0", "0", "0"]]]],
                    ["result": "Rogers at Clarkston", "time": "6 p.m.", "venue": "", "url": "", "columns": [], "teams": []],
                ]],
                ["level": "High School", "sport": "Volleyball", "games": [
                    ["result": "Cheney def. Mead", "time": "", "venue": "", "url": "", "columns": [], "teams": []],
                ]],
            ],
        ])
        XCTAssertEqual(day.sourceName, "The Spokesman-Review")
        XCTAssertEqual(day.sections.map(\.label), ["HIGH SCHOOL · GIRLS SOCCER", "HIGH SCHOOL · VOLLEYBALL"])
        let soccer = day.sections[0].games
        XCTAssertTrue(soccer[0].isFinal)
        XCTAssertTrue(soccer[0].hasLineScore)
        XCTAssertEqual(soccer[0].metaLine, "4 P.M. · AT CLARKSTON")
        XCTAssertFalse(soccer[1].isFinal)
        XCTAssertTrue(day.sections[1].games[0].isFinal)
        XCTAssertEqual(day.summary, "2 FINAL · 1 UPCOMING")
    }

    func testEmptyDaySummary() {
        XCTAssertEqual(ScoreDay.empty.summary, "0 GAMES")
    }
}
