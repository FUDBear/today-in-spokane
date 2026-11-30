#if DEBUG
import Foundation

/// The alerts from the design mock, stamped with today's date. Used by previews and by the
/// `-sampleData` launch argument, which runs the app without reading Firestore.
enum SampleData {
    static var conditions: Conditions { Conditions(tempF: 54, aqi: 112, aqiLabel: "Unhealthy for sensitive groups", sky: "Partly cloudy", skyCode: 2, isDay: true, lowNote: "Low 31° Saturday night", updatedAt: .now,
                                               gasRegular: 4.85, gasDiesel: 7.18, gasURL: URL(string: "https://gasprices.aaa.com/?state=WA")) }

    /// The website's demo roads (site/src/demo.js).
    static var roads: RoadsReport {
        let now = Date.now
        func daysAgo(_ n: Double) -> Date { now.addingTimeInterval(-n * 86_400) }
        let wsdot = URL(string: "https://wsdot.wa.gov/")
        return RoadsReport(alerts: [
            RoadAlert(id: "3", source: .wsdot, text: "All lanes of westbound I-90 are closed at Sunset Hill after a crash. Use the Geiger Boulevard exit.",
                      impact: .high, roads: ["I-90"], url: wsdot, updatedAt: now,
                      location: .init(latitude: 47.5923, longitude: -117.56012)),
            RoadAlert(id: "c1", source: .spokane, title: "Washington Street From 8th To 3rd Avenues",
                      text: "Washington Street is closed between 8th and 3rd Avenues.",
                      context: "Drivers traveling north on Grand Boulevard will be detoured at 7th Avenue to Division Street.",
                      impact: .high, url: URL(string: "https://my.spokanecity.org/streets/notices/"), updatedAt: daysAgo(1),
                      location: .init(latitude: 47.65095, longitude: -117.41787)),
            RoadAlert(id: "c2", source: .spokane, text: "Northbound lane closure on Howard Street between Mallon and Boone Avenues.",
                      impact: .medium, url: URL(string: "https://my.spokanecity.org/streets/notices/"),
                      until: now.addingTimeInterval(2 * 86_400), updatedAt: daysAgo(1)),
            RoadAlert(id: "1", source: .wsdot, text: "Roadwork on SR 27 at milepost 87.46 between Mirabeau Pkwy and Pinecroft, near Trent Elementary, from October 12 until further notice.",
                      impact: .medium, roads: ["SR 27"], url: wsdot, updatedAt: daysAgo(2),
                      location: .init(latitude: 47.68619, longitude: -117.23967)),
            RoadAlert(id: "2", source: .wsdot, text: "SR 290 eastbound at milepost 8.43 at Pines Rd, Spokane Valley, watch for lane closures.",
                      impact: .low, roads: ["SR 290"], url: wsdot, updatedAt: daysAgo(2),
                      location: .init(latitude: 47.68975, longitude: -117.2397)),
            RoadAlert(id: "v1", source: .valley, title: "Portion of Pines Road Fully Closed October 14-19",
                      text: "North Pines Road will be fully closed between Mirabeau Parkway and East Trent Avenue.",
                      impact: .high, url: URL(string: "https://www.spokanevalleywa.gov/"), updatedAt: daysAgo(3)),
        ], updatedAt: now)
    }

    /// Made-up events at real Spokane venues, spread over the coming days.
    static var events: LocalEvents {
        let today = SpokaneTime.startOfDay(for: .now)
        func at(_ day: Int, _ hour: Int, _ minute: Int = 0) -> Date {
            let date = SpokaneTime.calendar.date(byAdding: .day, value: day, to: today) ?? today
            return SpokaneTime.calendar.date(bySettingHour: hour, minute: minute, second: 0, of: date) ?? date
        }
        func page(_ path: String) -> URL? { URL(string: "https://example.com/events/\(path)") }
        return LocalEvents(events: [
            LocalEvent(id: "event-1", title: "The Lone Pine Revival with Marmot Hill", start: at(0, 20), end: at(0, 23),
                       venue: "Knitting Factory", address: "919 W Sprague Ave, Spokane", kind: .music, source: "Knitting Factory",
                       url: page("lone-pine"), location: .init(latitude: 47.6571, longitude: -117.4262),
                       details: "Doors at 7. All ages. An evening of Inland Northwest folk rock, with Marmot Hill opening.", price: "$25"),
            LocalEvent(id: "event-2", title: "Spokane Chiefs vs. Tri-City Americans", start: at(0, 19, 5), venue: "Spokane Arena",
                       address: "720 W Mallon Ave, Spokane", kind: .sports, source: "Spokane Arena", url: page("chiefs"),
                       location: .init(latitude: 47.6661, longitude: -117.4202), price: "$15–$40"),
            // Date-only listings, as most sites give them: midnight, and an `end` that is the last day.
            LocalEvent(id: "event-3", title: "Numerica Skate Ribbon opening weekend", start: at(0, 0), end: at(2, 0), isAllDay: true,
                       venue: "Riverfront Park", address: "720 W Spokane Falls Blvd, Spokane", kind: .family, source: "Riverfront Park",
                       url: page("skate-ribbon"), details: "The ice ribbon opens for the season. Skate rentals at the Sky Ribbon Café."),
            LocalEvent(id: "event-4", title: "Story time with local authors", start: at(1, 11), end: at(1, 12), venue: "Auntie’s Bookstore",
                       address: "402 W Main Ave, Spokane", kind: .family, source: "Auntie’s Bookstore", url: page("story-time"), price: "Free"),
            LocalEvent(id: "event-5", title: "Spokane Symphony: Beethoven’s Fifth", start: at(1, 19, 30), end: at(1, 21, 30),
                       venue: "Martin Woldson Theater at The Fox", address: "1001 W Sprague Ave, Spokane", kind: .arts,
                       source: "Visit Spokane", url: page("symphony"), price: "$27–$82"),
            LocalEvent(id: "event-14", title: "Family build day at Mobius Discovery Center", start: at(3, 10), end: at(3, 16),
                       venue: "Mobius Discovery Center", address: "331 N Post St, Spokane", kind: .family,
                       source: "Downtown Spokane Partnership", url: page("mobius"), price: "$12"),
            LocalEvent(id: "event-6", title: "Winter Market at the Pavilion", start: at(2, 10), end: at(2, 15), venue: "Pavilion at Riverfront",
                       kind: .food, source: "Downtown Spokane Partnership", url: page("winter-market"),
                       details: "Forty local farms, bakers and makers under the Pavilion.", price: "Free"),
            LocalEvent(id: "event-7", title: "Gonzaga vs. Saint Mary’s", start: at(2, 18), venue: "McCarthey Athletic Center", kind: .sports,
                       source: "Gonzaga Athletics", url: page("gonzaga")),
            LocalEvent(id: "event-8", title: "Neighborhood council open house", start: at(3, 17, 30), end: at(3, 19), venue: "Spokane City Hall",
                       address: "808 W Spokane Falls Blvd, Spokane", kind: .community, source: "Spokane County", url: page("open-house")),
            LocalEvent(id: "event-9", title: "Friendsgiving trivia night", start: at(5, 19), venue: "Brick West Brewing", kind: .food,
                       source: "Downtown Spokane Partnership", url: page("trivia")),
            LocalEvent(id: "event-10", title: "Holiday lights walk", start: at(8, 0), isAllDay: true, venue: "Manito Park",
                       address: "1702 S Grand Blvd, Spokane", kind: .community, source: "Visit Spokane", url: page("lights")),
            // A listing that repeats comes with one id for all its dates.
            LocalEvent(id: "event-12", title: "Jazz night at Zola", start: at(4, 19), end: at(4, 21), venue: "Zola",
                       address: "22 W Main Ave, Spokane", kind: .music, source: "Downtown Spokane Partnership", url: page("jazz"), price: "Free"),
            LocalEvent(id: "event-12", title: "Jazz night at Zola", start: at(11, 19), end: at(11, 21), venue: "Zola",
                       address: "22 W Main Ave, Spokane", kind: .music, source: "Downtown Spokane Partnership", url: page("jazz"), price: "Free"),
            LocalEvent(id: "event-11", title: "Broadway: The Lion King", start: at(16, 19, 30), venue: "First Interstate Center for the Arts",
                       kind: .arts, source: "Spokane Entertainment District", url: page("lion-king"), price: "$45–$160"),
            LocalEvent(id: "event-13", title: "New Year’s Eve fireworks", start: at(36, 21), venue: "Riverfront Park", kind: .family,
                       source: "Riverfront Spokane", url: page("fireworks"), price: "Free"),
        ], updatedAt: .now)
    }

    /// The website's demo scanner reports (site/src/demo.js).
    static var reports: ScannerReports {
        func hoursAgo(_ n: Double) -> Date { Date.now.addingTimeInterval(-n * 3600) }
        return ScannerReports(reports: [
            ScannerReport(id: "scanner-4", time: hoursAgo(0.2), type: "police_activity",
                          text: "Police activity reported on US 2 at North Farwell Road, north of Spokane"),
            ScannerReport(id: "scanner-1", time: hoursAgo(0.4), type: "traffic_collision",
                          text: "Crash reported at South Lincoln Street and West 2nd Avenue, Spokane area"),
            ScannerReport(id: "scanner-2", time: hoursAgo(2), type: "hazmat",
                          text: "Gas leak or hazmat call reported at East Hangman Valley Road and East Casper Drive, Spokane area"),
            ScannerReport(id: "scanner-3", time: hoursAgo(5), type: "fire_response",
                          text: "Fire crews responding to a fire call on South Hunter Road, Spokane area"),
        ])
    }

    /// The website's demo forecast (site/src/demo.js), posted at 6 AM today.
    static var forecast: DayForecast? {
        DayForecast(fields: [
            "day": Backend.dayID(for: .now), "postedAt": SpokaneTime.at(hour: 6, on: .now),
            "headline": "Rain likely; high 47°", "short": "Rain likely",
            "summary": "Rain likely, mainly after 2pm. Cloudy, with a high near 47. South wind 5 to 10 mph. Chance of precipitation is 70%. New precipitation amounts between a tenth and quarter of an inch possible.",
            "tonight": "Rain likely before 11pm. Mostly cloudy, with a low around 33. South wind around 6 mph. Chance of precipitation is 80%.",
            "high": 47, "low": 33, "icon": "skyRain", "precipKind": "Rain", "precipChance": 70, "wind": "S 5–10 mph",
            "sunrise": "6:53 AM", "sunset": "4:16 PM",
            "parts": [
                ["label": "Morning", "tempF": 36, "precipChance": 10, "icon": "skyCloudy"],
                ["label": "Afternoon", "tempF": 46, "precipChance": 70, "icon": "skyRain"],
                ["label": "Evening", "tempF": 41, "precipChance": 80, "icon": "skyRain"],
                ["label": "Overnight", "tempF": 34, "precipChance": 40, "icon": "skyCloudy"],
            ],
            "url": "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260", "sender": "National Weather Service",
        ])
    }

    /// The website's demo slowdowns (site/src/demo.js): one still going, one cleared.
    static var traffic: TrafficSlowdowns {
        func hoursAgo(_ n: Double) -> Date { Date.now.addingTimeInterval(-n * 3600) }
        return TrafficSlowdowns(events: [
            TrafficSlowdown(id: "flow-090-eb-demo", text: "Stop-and-go traffic on I-90 eastbound from Monroe Street to Division Street",
                            road: "I-90", direction: "eastbound", level: "stop_and_go", worst: "stop_and_go",
                            started: hoursAgo(0.6), line: ["wbzaHzevkUW_n@K_\\C{a@"]),
            TrafficSlowdown(id: "flow-090-wb-demo", text: "Heavy traffic on I-90 westbound near Argonne Road",
                            road: "I-90", direction: "westbound", level: "heavy", worst: "heavy",
                            started: hoursAgo(5.5), ended: hoursAgo(5.1), location: .init(latitude: 47.67366, longitude: -117.282)),
        ])
    }

    /// The website's demo school lunch (site/src/demo.js), posted at 6:30 AM today.
    static var lunch: SchoolLunch {
        SchoolLunch(day: Backend.dayID(for: .now), url: URL(string: "https://www.spokaneschools.org/page/menus"),
                    postedAt: SpokaneTime.at(hour: 6, on: .now).addingTimeInterval(30 * 60), levels: [
            .elementary: .init(featured: ["Chicken and Waffles"], alternate: ["Parfait Choice Lunch", "Cheddar Crackers"],
                               also: ["Fresh Green Peppers", "Fresh Cauliflower", "Assorted Fresh Fruit", "Chilled Pears"], everyday: false),
            .middle: .init(featured: ["Cheesy Beef Nachos", "Soft Taco", "Bean and Cheese Burrito"],
                           alternate: ["Pizza Cheese", "Pizza Pepperoni", "Pizza Veggie"], also: ["Garden Salad", "Assorted Fresh Fruit"],
                           everyday: true),
            .high: .init(featured: ["Buffalo Chicken", "Mac and Cheese with Garlic Bread"],
                         alternate: ["Large Hamburger on a Bun", "Cheeseburger", "Veggie Burger", "Potato Wedges"],
                         also: ["Chicken Caesar Wrap"], everyday: true),
        ])
    }

    /// The website's demo NWS alert (site/src/demo.js).
    static var nws: WeatherServiceAlerts {
        WeatherServiceAlerts(alerts: [
            WeatherServiceAlert(id: "nws-sample-1", event: "Wind Advisory", severity: "Moderate",
                                sent: Date.now.addingTimeInterval(-2 * 3600), ends: Date.now.addingTimeInterval(5 * 3600),
                                area: "Spokane Area; Washington Palouse",
                                description: "West winds 20 to 30 mph with gusts up to 50 mph expected.",
                                instruction: "Use extra caution when driving, especially if operating a high profile vehicle."),
        ])
    }

    /// The website's demo final scores (site/src/demo.js).
    static var finals: FinalScores {
        FinalScores(finals: [
            FinalScore(id: "f1", sport: "Men's Basketball", ended: Date.now.addingTimeInterval(-0.4 * 3600),
                       headline: "No. 8 Gonzaga beats Portland 88-62", summary: "Final at McCarthey Athletic Center, Spokane."),
            FinalScore(id: "f2", sport: "Pro Soccer", ended: Date.now.addingTimeInterval(-13 * 3600),
                       headline: "Spokane Velocity FC and Union Omaha tie 1-1", summary: "Final at ONE Spokane Stadium, Spokane."),
            FinalScore(id: "f3", sport: "College Football", ended: Date.now.addingTimeInterval(-16 * 3600),
                       headline: "Idaho loses to Montana 31-24 in overtime",
                       summary: "Final in overtime at Washington-Grizzly Stadium, Missoula."),
        ])
    }

    /// The website's demo school list and calendar (site/src/demo.js).
    static let schools = [
        School(id: 18766, name: "Peperzak Middle School", level: .middle),
        School(id: 18772, name: "Ferris High School", level: .high),
        School(id: 18727, name: "Bemiss Elementary School", level: .elementary),
    ]

    static var schoolEvents: [Int: [SchoolEvent]] {
        func inHours(_ n: Double) -> Date { Date.now.addingTimeInterval(n * 3600) }
        /// `hour`:`minute` Spokane time, `days` from today.
        func on(_ days: Int, _ hour: Int, _ minute: Int = 0) -> Date {
            let day = SpokaneTime.calendar.date(byAdding: .day, value: days, to: SpokaneTime.startOfDay(for: .now)) ?? .now
            return SpokaneTime.at(hour: hour, on: day).addingTimeInterval(Double(minute) * 60)
        }
        return [
            18766: [
                SchoolEvent(id: "1", title: "Softball Game v Chase @ Peperzak", start: inHours(26), end: inHours(28),
                            place: "2620 E 63rd Ave, Spokane", kind: .game, sport: "Softball"),
                SchoolEvent(id: "2", title: "Teacher Work Day- NO SCHOOL", start: inHours(50), end: inHours(58), allDay: true, kind: .schedule),
                SchoolEvent(id: "3", title: "Cross Country Practice", start: inHours(27), end: inHours(28), kind: .practice, sport: "Cross Country"),
                // Today's and yesterday's go into the Now timeline at 6 AM.
                SchoolEvent(id: "4", title: "Fall Fest Dance", start: on(0, 19), end: on(0, 21), place: "Peperzak Gym", kind: .event),
                SchoolEvent(id: "5", title: "Picture Retake Day", start: on(-1, 8, 30), end: on(-1, 11), kind: .event),
            ],
            18772: [
                SchoolEvent(id: "1", title: "Volleyball Game v Mead @ Ferris", start: on(0, 16, 30), end: on(0, 18, 30),
                            place: "Ferris High School Gym", kind: .game, sport: "Volleyball"),
                SchoolEvent(id: "2", title: "Fall Break - NO SCHOOL", start: on(-1, 0), end: on(2, 0), allDay: true, kind: .schedule),
            ],
        ]
    }

    /// The website's demo live scores (site/src/demo.js).
    static var college: CollegeScores {
        func inHours(_ hours: Double) -> Date { Date.now.addingTimeInterval(hours * 3600) }
        return CollegeScores(games: [
            CollegeGame(id: "c2", sport: "College Football", start: inHours(-70), state: .post, detail: "Final",
                        home: GameSide(name: "Washington St", score: "27", isLocal: true, isWinner: true),
                        away: GameSide(name: "Oregon St", score: "24")),
            CollegeGame(id: "c1", sport: "Women's Basketball", start: inHours(-1), state: .live, detail: "3rd 4:12",
                        home: GameSide(name: "Gonzaga", score: "51", rank: 18, isLocal: true),
                        away: GameSide(name: "Portland", score: "44"), tv: "ESPN+"),
            CollegeGame(id: "c3", sport: "College Football", start: inHours(50), state: .pre, detail: "Sat Oct 17, 4:00 PM",
                        home: GameSide(name: "E Washington", isLocal: true), away: GameSide(name: "Montana St", rank: 6),
                        tv: "ESPN+", venue: "Roos Field, Cheney"),
        ])
    }

    /// The website's demo youth football (site/src/demo.js).
    static var youth: YouthScores {
        typealias Standing = YouthDivision.Standing
        return YouthScores(league: "INYFC", divisions: [
            YouthDivision(name: "4th Grade", games: [
                YouthGame(id: "y1", state: .post, detail: "Final", home: GameSide(name: "Falcons", score: "18", isWinner: true),
                          away: GameSide(name: "Wildcats", score: "6"), location: "Valley Christian School"),
                YouthGame(id: "y2", state: .pre, detail: "Sat Oct 17, 9:00 AM", home: GameSide(name: "Wildcats"),
                          away: GameSide(name: "G-Men"), location: "Union Stadium"),
            ], standings: [
                Standing(team: "Wildcats", wins: 4, losses: 2, ties: 0, pointsFor: 137, pointsAgainst: 66),
                Standing(team: "Falcons", wins: 4, losses: 2, ties: 0, pointsFor: 136, pointsAgainst: 54),
            ]),
            YouthDivision(name: "5th Grade", games: [], standings: [
                Standing(team: "Panthers", wins: 5, losses: 1, ties: 0, pointsFor: 150, pointsAgainst: 40),
            ]),
        ])
    }

    /// The website's demo scoreboard (site/src/demo.js).
    static var scores: ScoreDay {
        let url = URL(string: "https://www.spokesman.com/scoreboard/")
        typealias Team = ScoreGame.Team
        return ScoreDay(sections: [
            ScoreSection(level: "High School", sport: "Girls Soccer", games: [
                ScoreGame(result: "Northside 3, Riverton 1", time: "4 p.m.", venue: "at Riverton", url: url, columns: ["1", "2", "F"],
                          teams: [Team(name: "Northside", cells: ["1", "2", "3"]), Team(name: "Riverton", cells: ["0", "1", "1"])]),
                ScoreGame(result: "Lakeview at Pine Ridge", time: "6:30 p.m.", venue: "at Pine Ridge", url: url),
            ]),
            ScoreSection(level: "High School", sport: "Volleyball", games: [
                ScoreGame(result: "Eastside def. St. Mark's", time: "7 p.m.", venue: "at Eastside", url: url),
            ]),
            ScoreSection(level: "College", sport: "Volleyball", games: [
                ScoreGame(result: "State 3, Tech 1", time: "6 p.m.", venue: "at State", url: url, columns: ["1", "2", "3", "4", "F"],
                          teams: [Team(name: "Tech", cells: ["20", "25", "18", "22", "1"]), Team(name: "State", cells: ["25", "23", "25", "25", "3"])]),
            ]),
        ], sourceName: "The Spokesman-Review")
    }

    static func alerts(on day: Date = .now) -> [NewsAlert] {
        func at(_ hour: Int, _ minute: Int) -> Date {
            SpokaneTime.calendar.date(bySettingHour: hour, minute: minute, second: 0, of: day) ?? day
        }
        // Placeholder hosts never resolve, so thumbnails stay as the design's empty photo slots.
        func photo(_ name: String) -> URL? { URL(string: "https://photos.invalid/\(name).jpg") }

        return [
            NewsAlert(
                id: "sample-fire", category: .fire, time: at(9, 35), label: "Fire · Level 2",
                title: "Brush fire near Indian Canyon prompts Level 2 evacuation notice for homes along W Dorian Rd and S Rimrock Dr as crews and two helicopters work the 40-acre blaze",
                pushText: "Level 2 evacuation notice near Indian Canyon: W Dorian Rd, S Rimrock Dr.",
                summary: "Residents along W Dorian Rd and S Rimrock Dr should be ready to leave. A Level 2 notice means get set: pack essentials and arrange for pets. Crews and two helicopters are working the 40-acre fire. A shelter is open at Sunset Elementary.",
                source: "Spokane County Emergency Management", sourceNote: nil,
                sourceURL: URL(string: "https://www.spokanecounty.gov"),
                isBreaking: true, imageURL: photo("fire"),
                coordinate: .init(latitude: 47.6362, longitude: -117.4727)),
            NewsAlert(
                id: "sample-traffic", category: .traffic, time: at(9, 23), label: "Traffic",
                title: "I-90 eastbound blocked at Division after a multi-car crash; WSDOT says drivers should use Trent Ave or 2nd Ave until at least 11 AM",
                pushText: "I-90 eastbound blocked at Division. Use Trent Ave or 2nd Ave until 11 AM.",
                summary: "All eastbound lanes are closed at the Division Street interchange. WSDOT recommends Trent Ave or 2nd Ave as alternate routes until at least 11 AM.",
                source: "WSDOT", sourceNote: "Expect delays through 11 AM",
                sourceURL: URL(string: "https://wsdot.com/travel/real-time/"),
                isBreaking: false, imageURL: photo("crash")),
            NewsAlert(
                id: "sample-air", category: .weather, time: at(8, 59), label: "Air quality",
                title: "Smoke pushes Valley AQI to 112 as wildfire haze settles over Spokane Valley; sensitive groups advised to stay indoors this afternoon",
                pushText: nil,
                summary: "Air quality in Spokane Valley reached 112, unhealthy for sensitive groups. People with heart or lung conditions, older adults and children should limit time outdoors this afternoon.",
                source: "Spokane Regional Clean Air Agency", sourceNote: nil,
                sourceURL: URL(string: "https://spokanecleanair.org"),
                isBreaking: false, imageURL: nil),
            NewsAlert(
                id: "sample-power", category: .community, time: at(8, 47), label: "Power",
                title: "About 1,200 Avista customers without power on the lower South Hill after equipment failure near Grand Blvd",
                pushText: nil,
                summary: "An equipment failure near Grand Blvd cut power to about 1,200 customers. Avista estimates restoration by 1 PM.",
                source: "Avista", sourceNote: "Restoration est. 1 PM",
                sourceURL: URL(string: "https://www.myavista.com/outage"),
                isBreaking: false, imageURL: nil),
            NewsAlert(
                id: "sample-city", category: .government, time: at(8, 41), label: "City Hall",
                title: "Council votes Monday on downtown parking rate changes that would raise meter prices and extend enforcement hours to 8 PM",
                pushText: nil,
                summary: "The proposal would raise downtown meter prices and extend paid parking hours to 8 PM. Public comment is open at Monday’s 6 PM meeting.",
                source: "City of Spokane", sourceNote: nil,
                sourceURL: URL(string: "https://my.spokanecity.org"),
                isBreaking: false, imageURL: nil),
            NewsAlert(
                id: "sample-weather", category: .weather, time: at(8, 10), label: "Weather",
                title: "First hard freeze of the season possible Saturday night, with lows in the mid-20s across Spokane and Spokane Valley",
                pushText: nil,
                summary: "Lows in the mid-20s are possible Saturday night. Cover sensitive plants and disconnect outdoor hoses.",
                source: "National Weather Service Spokane", sourceNote: nil,
                sourceURL: URL(string: "https://www.weather.gov/otx/"),
                isBreaking: false, imageURL: nil),
            NewsAlert(
                id: "sample-sports", category: .sports, time: at(7, 30), label: "Sports",
                title: "Gonzaga releases 2026–27 non-conference schedule, including a December home game against a ranked Big Ten opponent",
                pushText: nil,
                summary: "The schedule includes a December home game at the McCarthey Athletic Center against a ranked Big Ten opponent.",
                source: "Gonzaga Athletics", sourceNote: nil,
                sourceURL: URL(string: "https://gozags.com"),
                isBreaking: false, imageURL: photo("zags")),
        ]
    }
}
#endif
