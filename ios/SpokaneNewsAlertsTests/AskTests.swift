import XCTest
@testable import SpokaneNewsAlerts

/// Ask: a plain-sentence question is sorted into a search (by a model, or by its words), and the
/// app's own listings answer it. The model itself is not called here; what it hands back is.
final class AskTests: XCTestCase {
    /// Noon on Thursday, November 19, 2026 in Spokane.
    private let now = SpokaneTime.parseISO("2026-11-19T12:00:00")!

    private func at(_ day: Int, _ hour: Int, _ minute: Int = 0) -> Date {
        let date = SpokaneTime.calendar.date(byAdding: .day, value: day, to: SpokaneTime.startOfDay(for: now))!
        return SpokaneTime.calendar.date(bySettingHour: hour, minute: minute, second: 0, of: date)!
    }

    private func alert(_ id: String, _ category: AlertCategory, _ title: String, hoursAgo: Double = 1) -> NewsAlert {
        NewsAlert(id: id, category: category, time: now.addingTimeInterval(-hoursAgo * 3600), label: category.label, title: title,
                  pushText: nil, summary: "", source: "", sourceNote: nil, sourceURL: nil, isBreaking: false, imageURL: nil)
    }

    // MARK: Reading the question

    func testAHighwayReadsTheSameHoweverItIsWritten() {
        for text in ["Highway 2", "hwy 2", "US 2", "U.S. 2", "US-2", "US Highway 2", "SR 2", "State Route 2"] {
            XCTAssertEqual(AskSearch.normalized(text), "road2", text)
        }
        XCTAssertEqual(AskSearch.normalized("I-90 at Sunset Hill"), "road90 at sunset hill")
        XCTAssertEqual(AskSearch.normalized("Interstate 90"), "road90")
        XCTAssertEqual(AskSearch.normalized("Join us, 2 nights"), "join us 2 nights", "a comma keeps the words apart")
        XCTAssertEqual(AskSearch.normalized("Auntie’s Bookstore: story time!"), "aunties bookstore story time")

        // Highway 2 is not highway 27 or 290, but a plain word finds its longer forms.
        XCTAssertEqual(AskSearch.mentions(["road2"], in: "Police activity on US 2 at Farwell Road"), 1)
        XCTAssertEqual(AskSearch.mentions(["road2"], in: "Roadwork on SR 27 and SR 290"), 0)
        XCTAssertEqual(AskSearch.mentions(["market", "gonzaga"], in: "Winter markets downtown"), 1)
    }

    func testWhatAModelHandsBackIsCleanedUp() {
        // A small model fills in lists it should leave empty, repeats itself and invents values.
        let plan = AskPlan(topics: ["news", "roads", "News", "sports betting"], when: "today",
                           eventKinds: ["music", "sports"], categories: ["crime", "traffic", "crime", "aliens"],
                           keywords: ["Highway 2", "police", "US 2", "spokane", " "], freeOnly: true)
        XCTAssertEqual(plan.topics, [.news, .roads])
        XCTAssertEqual(plan.when, .today)
        XCTAssertEqual(plan.eventKinds, [], "kinds of event count only for a question about events")
        XCTAssertEqual(plan.categories, [.crime, .traffic])
        XCTAssertEqual(plan.keywords, ["highway 2"], "generic words go, and US 2 is highway 2 again")
        XCTAssertFalse(plan.freeOnly)

        let events = AskPlan(topics: ["events"], when: "thisWeekend", eventKinds: ["family"], categories: ["crime"],
                             keywords: ["kids", "music"], freeOnly: false)
        XCTAssertEqual(events, AskPlan(topics: [.events], when: .thisWeekend, eventKinds: [.family]))

        // Nothing usable: every topic, any time.
        XCTAssertEqual(AskPlan(topics: [], when: "someday", eventKinds: [], categories: [], keywords: [], freeOnly: false),
                       AskPlan())
    }

    /// Readings the on-device model gave on an iPhone 16 Pro (Nov 28), and what the app keeps.
    func testAModelsReadingIsHeldToTheQuestion() {
        let kids = "What events could I take my kids to this weekend"
        // "Free" and two keywords nobody asked for, and the day as a keyword.
        XCTAssertEqual(AskPlan(topics: ["events"], when: "thisWeekend", eventKinds: ["family"], categories: [],
                               keywords: ["park", "festival", "this weekend"], freeOnly: true).grounded(in: kids),
                       AskPlan(topics: [.events], when: .thisWeekend, eventKinds: [.family]))
        // Every kind is no kind.
        let everything = AskPlan(topics: ["events", "news", "roads"], when: "thisWeekend",
                                 eventKinds: ["music", "sports", "arts", "family", "food", "community"],
                                 categories: ["fire", "traffic", "weather", "crime", "government", "community", "schools", "sports"],
                                 keywords: [], freeOnly: false)
        XCTAssertEqual(everything, AskPlan(when: .thisWeekend))

        // A question that asks for free things keeps it, and a road keeps its number.
        XCTAssertTrue(AskPlan(topics: [.events], eventKinds: [.music], freeOnly: true).grounded(in: "Any free concerts tonight?").freeOnly)
        XCTAssertEqual(AskPlan(topics: [.news, .roads], keywords: ["highway 2", "highway 27"])
            .grounded(in: "I saw police on US 2, whats going on?").keywords, ["highway 2"])
        // A name the model spelled right stays; one it added to goes with its place.
        XCTAssertEqual(AskPlan(keywords: ["gonzaga"]).grounded(in: "when does gonzga play").keywords, ["gonzaga"])
        XCTAssertEqual(AskPlan(keywords: ["riverfront park"]).grounded(in: "whats at riverfront tonight").keywords, ["riverfront park"])

        // No word that could name a kind: the model's "music" goes. A word that could: it stays.
        XCTAssertEqual(AskPlan(topics: [.events], when: .tonight, eventKinds: [.music], keywords: ["downtown"])
            .grounded(in: "something to do tonight downtown"),
            AskPlan(topics: [.events], when: .tonight, keywords: ["downtown"]))
        XCTAssertEqual(AskPlan(topics: [.news], when: .today, categories: [.community], keywords: ["spokane valley"])
            .grounded(in: "what happened in Spokane Valley today").categories, [])
        XCTAssertEqual(AskPlan(topics: [.events], eventKinds: [.music]).grounded(in: "where can I hear live bands").eventKinds, [.music])

        // Days the question names are read from its words; ones it doesn't are the model's.
        XCTAssertEqual(AskPlan(topics: [.events], when: .thisWeekend, eventKinds: [.music])
            .grounded(in: "where can I hear live music this week").when, .thisWeek)
        XCTAssertEqual(AskPlan(topics: [.news, .roads], when: .today, categories: [.crime])
            .grounded(in: "I saw police on highway 2, whats going on?").when, .today)
        // Kinds the question names outright are read from its words too.
        XCTAssertEqual(AskPlan(topics: [.news], when: .tomorrow, keywords: ["snow"]).grounded(in: "will it snow tomorrow"),
                       AskPlan(topics: [.news], when: .tomorrow, categories: [.weather], keywords: ["snow"]))
        XCTAssertEqual(AskPlan(topics: [.news, .roads], when: .today, categories: [.fire, .traffic], keywords: ["mead"])
            .grounded(in: "is there a fire near Mead").categories, [.fire])
        XCTAssertEqual(AskPlan(topics: [.news, .roads], keywords: ["alerts"]).grounded(in: "any weather alerts today"),
                       AskPlan(topics: [.news, .roads], when: .today, categories: [.weather]))
        XCTAssertEqual(AskPlan(topics: [.events], eventKinds: [.sports], keywords: ["chiefs"])
            .grounded(in: "when do the Chiefs play").eventKinds, [.sports], "\"play\" is not the theater")
        XCTAssertEqual(AskPlan(topics: [.events], when: .today, eventKinds: [.sports], keywords: ["chiefs"])
            .grounded(in: "when do the Chiefs play").when, .anytime, "asking when is not asking about today")
        XCTAssertEqual(AskPlan(topics: [.roads], keywords: ["i-90"]).grounded(in: "any crashes on I-90"),
                       AskPlan(topics: [.roads, .news], categories: [.traffic], keywords: ["i-90"]))
        XCTAssertEqual(AskPlan.daysNamed(in: "anything next weekend?"), .nextWeek)
        XCTAssertNil(AskPlan.daysNamed(in: "Is Division closed?"))
    }

    func testAQuestionIsReadByItsWordsWhenThereIsNoModel() {
        let kids = AskPlan.fromWords("What events could I take my kids to this weekend")
        XCTAssertEqual(kids, AskPlan(topics: [.events], when: .thisWeekend, eventKinds: [.family]))

        let police = AskPlan.fromWords("I saw police on highway 2, whats going on?")
        XCTAssertEqual(police, AskPlan(topics: [.news, .roads], categories: [.crime], keywords: ["highway 2"]))

        let concerts = AskPlan.fromWords("Any free concerts tonight?")
        XCTAssertEqual(concerts, AskPlan(topics: [.events], when: .tonight, eventKinds: [.music], freeOnly: true))

        // Nothing it knows: every topic, the words as they are.
        XCTAssertEqual(AskPlan.fromWords("Gonzaga Manito"), AskPlan(keywords: ["gonzaga", "manito"]))
    }

    func testOnlySentencesAreQuestions() {
        XCTAssertTrue(AskView.isQuestion("What could I take my kids to"))
        XCTAssertTrue(AskView.isQuestion("Division closed?"))
        XCTAssertFalse(AskView.isQuestion("division"))
        XCTAssertFalse(AskView.isQuestion("  I-90 crash "))
    }

    func testTheModelIsToldTheDateAndNotToAnswer() {
        let instructions = AskModel.instructions(now: now)
        XCTAssertTrue(instructions.contains("Today is Thursday, November 19."))
        XCTAssertTrue(instructions.contains("You never answer the question"))
        XCTAssertLessThan(instructions.count, 4000, "well inside the on-device model's room")
    }

    // MARK: The days

    func testTheDaysAQuestionIsAbout() {
        func days(_ when: AskPlan.When, from date: Date? = nil) -> ClosedRange<Date>? {
            AskPlan(when: when).days(now: date ?? now)
        }
        XCTAssertNil(days(.anytime))
        XCTAssertEqual(days(.today), at(0, 0)...at(0, 0))
        XCTAssertEqual(days(.tonight), at(0, 0)...at(0, 0))
        XCTAssertEqual(days(.tomorrow), at(1, 0)...at(1, 0))
        XCTAssertEqual(days(.thisWeekend), at(2, 0)...at(3, 0), "Saturday and Sunday")
        XCTAssertEqual(days(.thisWeek), at(0, 0)...at(3, 0), "through Sunday")
        XCTAssertEqual(days(.nextWeek), at(4, 0)...at(10, 0), "Monday through Sunday")
        // On the weekend itself.
        XCTAssertEqual(days(.thisWeekend, from: at(2, 9)), at(2, 0)...at(3, 0))
        XCTAssertEqual(days(.thisWeekend, from: at(3, 9)), at(3, 0)...at(3, 0), "on a Sunday, what is left of it")
        XCTAssertEqual(days(.thisWeek, from: at(3, 9)), at(3, 0)...at(3, 0))
    }

    func testWhatWasLookedForIsSaidBack() {
        XCTAssertEqual(AskPlan(topics: [.events], when: .thisWeekend, eventKinds: [.family]).summary(now: now),
                       "Family events · This weekend (Sat, Nov 21 to Sun, Nov 22)")
        XCTAssertEqual(AskPlan(topics: [.news, .roads], when: .today, categories: [.crime, .traffic], keywords: ["highway 2"]).summary(now: now),
                       "Crime & courts, Traffic, Road closures · “highway 2” · Today")
        XCTAssertEqual(AskPlan(topics: [.events], when: .tonight, eventKinds: [.music], freeOnly: true).summary(now: now),
                       "Music events · Free · Tonight")
        XCTAssertEqual(AskPlan(topics: [.events], when: .tomorrow).summary(now: now), "Events · Tomorrow (Fri, Nov 20)")
        XCTAssertEqual(AskPlan(keywords: ["gonzaga"]).summary(now: now), "Events, Alerts, Road closures · “gonzaga”")
    }

    // MARK: The answer

    private var events: [LocalEvent] {
        [
            LocalEvent(id: "event-skate", title: "Skate Ribbon opening", start: at(0, 0), end: at(2, 0), isAllDay: true,
                       venue: "Riverfront Park", kind: .family),
            LocalEvent(id: "event-story", title: "Story time", start: at(1, 11), venue: "Auntie’s Bookstore", kind: .family, price: "Free"),
            LocalEvent(id: "event-build", title: "Family build day", start: at(3, 10), venue: "Mobius Discovery Center", kind: .family, price: "$12"),
            LocalEvent(id: "event-zags", title: "Gonzaga vs. Saint Mary’s", start: at(2, 18), venue: "McCarthey Athletic Center", kind: .sports),
            LocalEvent(id: "event-jazz", title: "Jazz night", start: at(0, 19), venue: "Zola", kind: .music, price: "Free"),
            LocalEvent(id: "event-matinee", title: "Lunch concert", start: at(0, 12), venue: "The Fox", kind: .music, price: "Free"),
            LocalEvent(id: "event-gone", title: "Last week’s fair", start: at(-3, 10), kind: .family),
        ]
    }

    func testEventsForKidsThisWeekend() {
        let plan = AskPlan(topics: [.events], when: .thisWeekend, eventKinds: [.family])
        let results = AskSearch.results(for: plan, events: events, alerts: [alert("1", .crime, "Arrest downtown")], roads: [], now: now)
        // The ribbon started Thursday and runs through Saturday; story time is Friday.
        XCTAssertEqual(results.events.map(\.id), ["event-skate", "event-build"])
        XCTAssertTrue(results.stories.isEmpty && results.roads.isEmpty, "only what the question is about")
        XCTAssertFalse(results.eventsMissedWords)
    }

    func testEventsTonightFreeAndByName() {
        let tonight = AskSearch.results(for: AskPlan(topics: [.events], when: .tonight, eventKinds: [.music], freeOnly: true),
                                        events: events, alerts: [], roads: [], now: now)
        XCTAssertEqual(tonight.events.map(\.id), ["event-jazz"], "the lunch concert is not tonight")

        // A name narrows the list when a listing has it.
        let zags = AskSearch.results(for: AskPlan(topics: [.events], when: .thisWeek, eventKinds: [.sports], keywords: ["gonzaga"]),
                                     events: events, alerts: [], roads: [], now: now)
        XCTAssertEqual(zags.events.map(\.id), ["event-zags"])

        // When no listing has it, the rest of the question still answers, and the screen says so.
        let chiefs = AskSearch.results(for: AskPlan(topics: [.events], when: .thisWeek, eventKinds: [.sports], keywords: ["chiefs"]),
                                       events: events, alerts: [], roads: [], now: now)
        XCTAssertEqual(chiefs.events.map(\.id), ["event-zags"])
        XCTAssertTrue(chiefs.eventsMissedWords)

        // A name alone that nothing has finds nothing.
        let nothing = AskSearch.results(for: AskPlan(topics: [.events], keywords: ["lollapalooza"]), events: events, alerts: [], roads: [], now: now)
        XCTAssertTrue(nothing.isEmpty)
    }

    func testPoliceOnHighwayTwo() {
        let alerts = [
            alert("scanner-4", .crime, "Police activity reported on US 2 at North Farwell Road", hoursAgo: 0.2),
            alert("2", .crime, "Arrest after a chase on Division", hoursAgo: 3),
            alert("3", .traffic, "Crash blocks a lane of U.S. 2 near Airway Heights", hoursAgo: 2),
            alert("4", .community, "Food drive on Saturday", hoursAgo: 1),
        ]
        let roads = [
            RoadAlert(id: "r1", source: .wsdot, text: "Roadwork on SR 27 at milepost 87.", impact: .medium, roads: ["SR 27"]),
            RoadAlert(id: "r2", source: .wsdot, text: "US 2 westbound: right lane closed at Flint Road.", impact: .low, roads: ["US 2"]),
        ]
        let plan = AskPlan(topics: [.news, .roads], when: .today, categories: [.crime, .traffic], keywords: ["highway 2"])
        let results = AskSearch.results(for: plan, events: events, alerts: alerts, roads: roads, now: now)
        XCTAssertEqual(results.stories.map(\.id), ["scanner-4", "3"], "the alerts that mention it, newest first")
        XCTAssertEqual(results.roads.map(\.id), ["r2"], "highway 2, not highway 27")
        XCTAssertTrue(results.events.isEmpty)
        XCTAssertFalse(results.storiesMissedWords)
        XCTAssertEqual(results.count, 3)

        // Nothing mentions the road: the latest police and traffic alerts, and the screen says so.
        let other = AskSearch.results(for: AskPlan(topics: [.news, .roads], when: .today, categories: [.crime], keywords: ["highway 395"]),
                                      events: [], alerts: alerts, roads: roads, now: now)
        XCTAssertEqual(other.stories.map(\.id), ["scanner-4", "2"])
        XCTAssertTrue(other.storiesMissedWords)
        XCTAssertTrue(other.roads.isEmpty)
    }

    func testAlertsAreOnlyWhatHasHappened() {
        let alerts = [alert("1", .crime, "Arrest downtown"), alert("2", .fire, "Brush fire near Cheney", hoursAgo: 30)]
        // Tomorrow has no alerts yet.
        XCTAssertTrue(AskSearch.results(for: AskPlan(topics: [.news], when: .tomorrow), events: [], alerts: alerts, roads: [], now: now).isEmpty)
        // Today leaves out yesterday's.
        XCTAssertEqual(AskSearch.results(for: AskPlan(topics: [.news], when: .today), events: [], alerts: alerts, roads: [], now: now).stories.map(\.id), ["1"])
        // A kind of news, any time.
        XCTAssertEqual(AskSearch.results(for: AskPlan(topics: [.news], categories: [.fire]), events: [], alerts: alerts, roads: [], now: now).stories.map(\.id), ["2"])
    }

    func testWeatherOnAComingDayIsTheLatestForecast() {
        var forecast = alert("forecast-1", .weather, "Snow showers tomorrow, high of 34", hoursAgo: 5)
        forecast.tag = .forecast
        var older = alert("forecast-0", .weather, "Cloudy, high of 40", hoursAgo: 29)
        older.tag = .forecast
        let alerts = [alert("1", .crime, "Arrest downtown"), older, forecast, alert("nws-1", .weather, "Wind advisory until 6 PM", hoursAgo: 2)]
        let tomorrow = AskSearch.results(for: AskPlan(topics: [.news], when: .tomorrow, categories: [.weather], keywords: ["snow"]),
                                         events: [], alerts: alerts, roads: [], now: now)
        XCTAssertEqual(tomorrow.stories.map(\.id), ["forecast-1"])
        // Today is what has been posted today: the advisory and the forecast.
        let today = AskSearch.results(for: AskPlan(topics: [.news], when: .today, categories: [.weather]),
                                      events: [], alerts: alerts, roads: [], now: now)
        XCTAssertEqual(today.stories.map(\.id), ["nws-1", "forecast-1"])
        // Not for other kinds of news: nothing has happened tomorrow.
        XCTAssertTrue(AskSearch.results(for: AskPlan(topics: [.news], when: .tomorrow, categories: [.crime]),
                                        events: [], alerts: alerts, roads: [], now: now).isEmpty)
    }

    func testClosuresAnswerAQuestionAboutARoad() {
        let alerts = [alert("1", .traffic, "Crash reported on East Empire Avenue"), alert("2", .traffic, "Crash on North Washington Street")]
        let roads = [
            RoadAlert(id: "r1", source: .wsdot, text: "Division St., right lane closed at Lincoln.", impact: .low, roads: ["Division"]),
            RoadAlert(id: "r2", source: .wsdot, text: "Roadwork on SR 27 at milepost 87.", impact: .medium, roads: ["SR 27"]),
        ]
        let division = AskSearch.results(for: AskPlan(topics: [.roads, .news], when: .today, categories: [.traffic], keywords: ["division"]),
                                         events: [], alerts: alerts, roads: roads, now: now)
        XCTAssertEqual(division.roads.map(\.id), ["r1"])
        XCTAssertTrue(division.stories.isEmpty, "crashes somewhere else do not answer it")
        XCTAssertFalse(division.storiesMissedWords)
        // No closure there either: the latest crashes, and the screen says none mentions it.
        let monroe = AskSearch.results(for: AskPlan(topics: [.roads, .news], when: .today, categories: [.traffic], keywords: ["monroe"]),
                                       events: [], alerts: alerts, roads: roads, now: now)
        XCTAssertEqual(monroe.stories.count, 2)
        XCTAssertTrue(monroe.storiesMissedWords)
    }

    func testEveryRoadClosureWhenTheQuestionNamesNoRoad() {
        let roads = [
            RoadAlert(id: "r1", source: .wsdot, text: "I-90 closed at Sunset Hill.", impact: .high, roads: ["I-90"]),
            RoadAlert(id: "r2", source: .spokane, text: "Washington Street closed.", impact: .high),
        ]
        let all = AskSearch.results(for: AskPlan(topics: [.roads], when: .today), events: [], alerts: [], roads: roads, now: now)
        XCTAssertEqual(all.roads.map(\.id), ["r1", "r2"])
        let interstate = AskSearch.results(for: AskPlan(topics: [.roads], keywords: ["interstate 90"]), events: [], alerts: [], roads: roads, now: now)
        XCTAssertEqual(interstate.roads.map(\.id), ["r1"])
        // A question about the weather is not asking for every closure, and a report with
        // nothing to report is not an answer.
        let weather = AskSearch.results(for: AskPlan(topics: [.news, .roads], when: .today, categories: [.weather]),
                                        events: [], alerts: [], roads: roads, now: now)
        XCTAssertTrue(weather.roads.isEmpty)
        let nothing = RoadAlert(id: "r3", source: .wsdot, text: "US2 FROM SPOKANE TO NEWPORT: There is no current information available at this time.",
                                impact: .low, roads: ["US 2"])
        XCTAssertTrue(AskSearch.results(for: AskPlan(topics: [.roads], keywords: ["highway 2"]), events: [], alerts: [], roads: [nothing], now: now).isEmpty)
    }

    func testAnAskedQuestionIsCountedWithoutPersonalDetails() {
        XCTAssertEqual(AskModel.Engine.onDevice.rawValue, "on_device")
        XCTAssertNil(ReaderAnalytics.searchTerm("call me at 5095551234 about the fire"), "a phone number is never logged")
        XCTAssertEqual(AskView.idPrefix, "ask:")
        XCTAssertFalse("ask:what is on".hasPrefix(LocalEvents.idPrefix))
    }
}
