package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ask: a plain-sentence question is sorted into a search (by a model, or by its words), and the
 * app's own listings answer it. The model itself is not called here; what it hands back is.
 * The iOS AskTests, without the events (Android does not list them yet).
 */
class AskTests {
    /** Noon on Thursday, November 19, 2026 in Spokane. */
    private val now: Instant = SpokaneTime.parseISO("2026-11-19T12:00:00")!!
    private val today: LocalDate = SpokaneTime.localDate(now)

    private fun at(day: Int, hour: Int): Instant = SpokaneTime.at(hour, SpokaneTime.addingDays(day, now))

    private fun alert(id: String, category: AlertCategory, title: String, hoursAgo: Double = 1.0) =
        NewsAlert(id = id, category = category, time = now.minusSeconds((hoursAgo * 3600).toLong()), label = category.label, title = title)

    // --- Reading the question

    @Test fun aHighwayReadsTheSameHoweverItIsWritten() {
        for (text in listOf("Highway 2", "hwy 2", "US 2", "U.S. 2", "US-2", "US Highway 2", "SR 2", "State Route 2")) {
            assertEquals(text, "road2", AskSearch.normalized(text))
        }
        assertEquals("road90 at sunset hill", AskSearch.normalized("I-90 at Sunset Hill"))
        assertEquals("road90", AskSearch.normalized("Interstate 90"))
        assertEquals("a comma keeps the words apart", "join us 2 nights", AskSearch.normalized("Join us, 2 nights"))
        assertEquals("aunties bookstore story time", AskSearch.normalized("Auntie’s Bookstore: story time!"))
        assertEquals("cafe", AskSearch.normalized("Café"))

        // Highway 2 is not highway 27 or 290, but a plain word finds its longer forms.
        assertEquals(1, AskSearch.mentions(listOf("road2"), "Police activity on US 2 at Farwell Road"))
        assertEquals(0, AskSearch.mentions(listOf("road2"), "Roadwork on SR 27 and SR 290"))
        assertEquals(1, AskSearch.mentions(listOf("market", "gonzaga"), "Winter markets downtown"))
    }

    @Test fun whatAModelHandsBackIsCleanedUp() {
        // A small model fills in lists it should leave empty, repeats itself and invents values.
        val plan = AskPlan.fromModel(
            topics = listOf("news", "roads", "News", "sports betting"), days = "today", eventKinds = listOf("music", "sports"),
            categories = listOf("crime", "traffic", "crime", "aliens"), keywords = listOf("Highway 2", "police", "US 2", "spokane", " "), freeOnly = true,
        )
        assertEquals(listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS), plan.topics)
        assertEquals(AskPlan.When.TODAY, plan.days)
        assertEquals("kinds of event count only for a question about events", emptyList<EventKind>(), plan.eventKinds)
        assertEquals(listOf(AlertCategory.CRIME, AlertCategory.TRAFFIC), plan.categories)
        assertEquals("generic words go, and US 2 is highway 2 again", listOf("highway 2"), plan.keywords)
        assertFalse(plan.freeOnly)

        val events = AskPlan.fromModel(listOf("events"), "thisWeekend", listOf("family"), listOf("crime"), listOf("kids", "music"), false)
        assertEquals(AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS), days = AskPlan.When.THIS_WEEKEND, eventKinds = listOf(EventKind.FAMILY)), events)
        assertEquals(AskPlan.When.THIS_WEEKEND, AskPlan.fromModel(listOf("events"), "THISWEEKEND", emptyList(), emptyList(), emptyList(), false).days)

        // Nothing usable: every topic, any time.
        assertEquals(AskPlan(), AskPlan.fromModel(emptyList(), "someday", emptyList(), emptyList(), emptyList(), false))
        assertEquals("six at most", 6, AskPlan.cleaned(listOf("aa", "bb", "cc", "dd", "ee", "ff", "gg", "hh")).size)
    }

    @Test fun aQuestionIsReadByItsWordsWhenThereIsNoModel() {
        assertEquals(
            AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS), days = AskPlan.When.THIS_WEEKEND, eventKinds = listOf(EventKind.FAMILY)),
            AskPlan.fromWords("What events could I take my kids to this weekend"),
        )
        assertEquals(
            AskPlan.of(topics = listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS), categories = listOf(AlertCategory.CRIME), keywords = listOf("highway 2")),
            AskPlan.fromWords("I saw police on highway 2, whats going on?"),
        )
        assertEquals(
            AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS), days = AskPlan.When.TONIGHT, eventKinds = listOf(EventKind.MUSIC), freeOnly = true),
            AskPlan.fromWords("Any free concerts tonight?"),
        )
        // Nothing it knows: every topic, the words as they are.
        assertEquals(AskPlan.of(keywords = listOf("gonzaga", "manito")), AskPlan.fromWords("Gonzaga Manito"))
        assertEquals(AskPlan.When.NEXT_WEEK, AskPlan.fromWords("anything to do next week").days)
    }

    @Test fun byItsWordsAWordThatNamedAKindOfNewsOrOnlyAsksIsNotLookedFor() {
        val newsAndRoads = listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS)
        // "closed" is in every closure: it says traffic, and the place is the word to look for.
        assertEquals(
            AskPlan.of(topics = newsAndRoads, categories = listOf(AlertCategory.TRAFFIC), keywords = listOf("division")),
            AskPlan.fromWords("Is Division closed?"),
        )
        assertEquals(
            AskPlan.of(topics = newsAndRoads, categories = listOf(AlertCategory.TRAFFIC), keywords = listOf("i-90")),
            AskPlan.fromWords("any crashes on I-90"),
        )
        assertEquals(
            AskPlan.of(topics = newsAndRoads, days = AskPlan.When.TOMORROW, categories = listOf(AlertCategory.WEATHER)),
            AskPlan.fromWords("will it snow tomorrow"),
        )
        // "play" asks; it would find The Nutcracker among the games.
        assertEquals(AskPlan.of(keywords = listOf("chiefs")), AskPlan.fromWords("when do the Chiefs play"))
        assertEquals(AskPlan.of(keywords = listOf("monroe", "bridge")), AskPlan.fromWords("is the Monroe bridge open yet"))
        // A word that names a kind of event still narrows the events of that kind.
        assertEquals(listOf("beer", "festivals"), AskPlan.fromWords("any beer festivals this weekend").keywords)
    }

    @Test fun onlySentencesAreQuestions() {
        assertTrue(AskPlan.isQuestion("What could I take my kids to"))
        assertTrue(AskPlan.isQuestion("Division closed?"))
        assertFalse(AskPlan.isQuestion("division"))
        assertFalse(AskPlan.isQuestion("  I-90 crash "))
    }

    @Test fun theModelIsToldTheDateAndNotToAnswer() {
        val instructions = AskPlan.instructions(now)
        assertTrue(instructions.contains("Today is Thursday, November 19."))
        assertTrue(instructions.contains("You never answer the question"))
        val prompt = AskPlan.prompt("Is Division closed?", now)
        assertTrue(prompt.endsWith("The reader's question: Is Division closed?"))
        assertTrue(prompt.contains("- when: anytime, today, tonight, tomorrow, thisWeekend, thisWeek, nextWeek"))
        assertTrue(prompt.contains("- categories: any, fire, traffic, weather, crime, government, community, schools, sports"))
        assertTrue("well inside the on-device model's room", prompt.length < 4000)
    }

    // --- The days

    @Test fun theDaysAQuestionIsAbout() {
        fun days(asked: AskPlan.When, from: Instant = now) = AskPlan.of(days = asked).days(from)
        fun span(first: Long, last: Long) = today.plusDays(first)..today.plusDays(last)
        assertNull(days(AskPlan.When.ANYTIME))
        assertEquals(span(0, 0), days(AskPlan.When.TODAY))
        assertEquals(span(0, 0), days(AskPlan.When.TONIGHT))
        assertEquals(span(1, 1), days(AskPlan.When.TOMORROW))
        assertEquals("Saturday and Sunday", span(2, 3), days(AskPlan.When.THIS_WEEKEND))
        assertEquals("through Sunday", span(0, 3), days(AskPlan.When.THIS_WEEK))
        assertEquals("Monday through Sunday", span(4, 10), days(AskPlan.When.NEXT_WEEK))
        // On the weekend itself.
        assertEquals(span(2, 3), days(AskPlan.When.THIS_WEEKEND, at(2, 9)))
        assertEquals("on a Sunday, what is left of it", span(3, 3), days(AskPlan.When.THIS_WEEKEND, at(3, 9)))
        assertEquals(span(3, 3), days(AskPlan.When.THIS_WEEK, at(3, 9)))
        // Late evening in Spokane is still that day (it is already tomorrow in UTC).
        assertEquals(span(0, 0), days(AskPlan.When.TODAY, at(0, 23)))
    }

    @Test fun whatWasLookedForIsSaidBack() {
        assertEquals(
            "Family events · This weekend (Sat, Nov 21 to Sun, Nov 22)",
            AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS), days = AskPlan.When.THIS_WEEKEND, eventKinds = listOf(EventKind.FAMILY)).summary(now),
        )
        assertEquals(
            "Crime & courts, Traffic, Road closures · “highway 2” · Today",
            AskPlan.of(topics = listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS), days = AskPlan.When.TODAY, categories = listOf(AlertCategory.CRIME, AlertCategory.TRAFFIC), keywords = listOf("highway 2")).summary(now),
        )
        assertEquals(
            "Music events · Free · Tonight",
            AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS), days = AskPlan.When.TONIGHT, eventKinds = listOf(EventKind.MUSIC), freeOnly = true).summary(now),
        )
        assertEquals("Events · Tomorrow (Fri, Nov 20)", AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS), days = AskPlan.When.TOMORROW).summary(now))
        assertEquals("Events, Alerts, Road closures · “gonzaga”", AskPlan.of(keywords = listOf("gonzaga")).summary(now))
    }

    // --- The answer

    @Test fun policeOnHighwayTwo() {
        val alerts = listOf(
            alert("scanner-4", AlertCategory.CRIME, "Police activity reported on US 2 at North Farwell Road", hoursAgo = 0.2),
            alert("2", AlertCategory.CRIME, "Arrest after a chase on Division", hoursAgo = 3.0),
            alert("3", AlertCategory.TRAFFIC, "Crash blocks a lane of U.S. 2 near Airway Heights", hoursAgo = 2.0),
            alert("4", AlertCategory.COMMUNITY, "Food drive on Saturday", hoursAgo = 1.0),
        )
        val roads = listOf(
            RoadAlert(id = "r1", source = RoadAlert.Source.WSDOT, text = "Roadwork on SR 27 at milepost 87.", impact = RoadAlert.Impact.MEDIUM, roads = listOf("SR 27")),
            RoadAlert(id = "r2", source = RoadAlert.Source.WSDOT, text = "US 2 westbound: right lane closed at Flint Road.", impact = RoadAlert.Impact.LOW, roads = listOf("US 2")),
        )
        val plan = AskPlan.of(
            topics = listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS), days = AskPlan.When.TODAY,
            categories = listOf(AlertCategory.CRIME, AlertCategory.TRAFFIC), keywords = listOf("highway 2"),
        )
        val results = AskSearch.results(plan, alerts, roads, now)
        assertEquals("the alerts that mention it, newest first", listOf("scanner-4", "3"), results.stories.map { it.id })
        assertEquals("highway 2, not highway 27", listOf("r2"), results.roads.map { it.id })
        assertFalse(results.storiesMissedWords)
        assertEquals(3, results.count)

        // Nothing mentions the road: the latest police alerts, and the screen says so.
        val other = AskSearch.results(
            AskPlan.of(topics = listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS), days = AskPlan.When.TODAY, categories = listOf(AlertCategory.CRIME), keywords = listOf("highway 395")),
            alerts, roads, now,
        )
        assertEquals(listOf("scanner-4", "2"), other.stories.map { it.id })
        assertTrue(other.storiesMissedWords)
        assertTrue(other.roads.isEmpty())
    }

    @Test fun alertsAreOnlyWhatHasHappened() {
        val alerts = listOf(alert("1", AlertCategory.CRIME, "Arrest downtown"), alert("2", AlertCategory.FIRE, "Brush fire near Cheney", hoursAgo = 30.0))
        // Tomorrow has no alerts yet.
        assertTrue(AskSearch.results(AskPlan.of(topics = listOf(AskPlan.Topic.NEWS), days = AskPlan.When.TOMORROW), alerts, emptyList(), now).isEmpty)
        // Today leaves out yesterday's.
        assertEquals(listOf("1"), AskSearch.results(AskPlan.of(topics = listOf(AskPlan.Topic.NEWS), days = AskPlan.When.TODAY), alerts, emptyList(), now).stories.map { it.id })
        // A kind of news, any time.
        assertEquals(listOf("2"), AskSearch.results(AskPlan.of(topics = listOf(AskPlan.Topic.NEWS), categories = listOf(AlertCategory.FIRE)), alerts, emptyList(), now).stories.map { it.id })
        // A question about events only finds no alerts or closures: Android has no events to list yet.
        assertTrue(AskSearch.results(AskPlan.of(topics = listOf(AskPlan.Topic.EVENTS)), alerts, emptyList(), now).isEmpty)
    }

    @Test fun everyRoadClosureWhenTheQuestionNamesNoRoad() {
        val roads = listOf(
            RoadAlert(id = "r1", source = RoadAlert.Source.WSDOT, text = "I-90 closed at Sunset Hill.", impact = RoadAlert.Impact.HIGH, roads = listOf("I-90")),
            RoadAlert(id = "r2", source = RoadAlert.Source.SPOKANE, text = "Washington Street closed.", impact = RoadAlert.Impact.HIGH),
        )
        assertEquals(listOf("r1", "r2"), AskSearch.results(AskPlan.of(topics = listOf(AskPlan.Topic.ROADS), days = AskPlan.When.TODAY), emptyList(), roads, now).roads.map { it.id })
        assertEquals(listOf("r1"), AskSearch.results(AskPlan.of(topics = listOf(AskPlan.Topic.ROADS), keywords = listOf("interstate 90")), emptyList(), roads, now).roads.map { it.id })
    }

    @Test fun aModelsReplyIsReadEvenWhenItIsWrapped() {
        assertEquals("""{"topics":["news"],"when":"today"}""", AskPlan.jsonIn("```json\n{\"topics\":[\"news\"],\"when\":\"today\"}\n```"))
        assertNull(AskPlan.jsonIn("I can't help with that."))
    }

    // --- Held to the question (Nov 28)

    private fun plan(
        topics: List<AskPlan.Topic> = AskPlan.Topic.entries, days: AskPlan.When = AskPlan.When.ANYTIME, eventKinds: List<EventKind> = emptyList(),
        categories: List<AlertCategory> = emptyList(), keywords: List<String> = emptyList(), freeOnly: Boolean = false,
    ) = AskPlan.of(topics, days, eventKinds, categories, keywords, freeOnly)

    /** Readings the on-device model gave on an iPhone 16 Pro (Nov 28), and what the app keeps. */
    @Test fun aModelsReadingIsHeldToTheQuestion() {
        val events = listOf(AskPlan.Topic.EVENTS)
        val news = listOf(AskPlan.Topic.NEWS)
        val newsAndRoads = listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS)
        val kids = "What events could I take my kids to this weekend"
        // "Free" and two keywords nobody asked for, and the day as a keyword.
        assertEquals(
            plan(events, AskPlan.When.THIS_WEEKEND, listOf(EventKind.FAMILY)),
            AskPlan.fromModel(listOf("events"), "thisWeekend", listOf("family"), emptyList(), listOf("park", "festival", "this weekend"), true).grounded(kids),
        )
        // Every kind is no kind, and "any" is dropped like a word the app doesn't know.
        assertEquals(
            plan(days = AskPlan.When.THIS_WEEKEND),
            AskPlan.fromModel(
                listOf("events", "news", "roads"), "thisWeekend", listOf("music", "sports", "arts", "family", "food", "community"),
                listOf("fire", "traffic", "weather", "crime", "government", "community", "schools", "sports"), emptyList(), false,
            ),
        )
        assertEquals(
            plan(listOf(AskPlan.Topic.EVENTS, AskPlan.Topic.NEWS), categories = listOf(AlertCategory.CRIME)),
            AskPlan.fromModel(listOf("events", "news"), "anytime", listOf("any"), listOf("any", "crime"), emptyList(), false),
        )

        // A question that asks for free things keeps it, and a road keeps its number.
        assertTrue(plan(events, eventKinds = listOf(EventKind.MUSIC), freeOnly = true).grounded("Any free concerts tonight?").freeOnly)
        assertEquals(listOf("highway 2"), plan(newsAndRoads, keywords = listOf("highway 2", "highway 27")).grounded("I saw police on US 2, whats going on?").keywords)
        // A name the model spelled right stays; one it added to goes with its place.
        assertEquals(listOf("gonzaga"), plan(keywords = listOf("gonzaga")).grounded("when does gonzga play").keywords)
        assertEquals(listOf("riverfront park"), plan(keywords = listOf("riverfront park")).grounded("whats at riverfront tonight").keywords)

        // No word that could name a kind: the model's "music" goes. A word that could: it stays.
        assertEquals(
            plan(events, AskPlan.When.TONIGHT, keywords = listOf("downtown")),
            plan(events, AskPlan.When.TONIGHT, listOf(EventKind.MUSIC), keywords = listOf("downtown")).grounded("something to do tonight downtown"),
        )
        assertEquals(
            emptyList<AlertCategory>(),
            plan(news, AskPlan.When.TODAY, categories = listOf(AlertCategory.COMMUNITY), keywords = listOf("spokane valley")).grounded("what happened in Spokane Valley today").categories,
        )
        assertEquals(listOf(EventKind.MUSIC), plan(events, eventKinds = listOf(EventKind.MUSIC)).grounded("where can I hear live bands").eventKinds)

        // Days the question names are read from its words; ones it doesn't are the model's.
        assertEquals(
            AskPlan.When.THIS_WEEK,
            plan(events, AskPlan.When.THIS_WEEKEND, listOf(EventKind.MUSIC)).grounded("where can I hear live music this week").days,
        )
        assertEquals(
            AskPlan.When.TODAY,
            plan(newsAndRoads, AskPlan.When.TODAY, categories = listOf(AlertCategory.CRIME)).grounded("I saw police on highway 2, whats going on?").days,
        )
        // Kinds the question names outright are read from its words too.
        assertEquals(
            plan(news, AskPlan.When.TOMORROW, categories = listOf(AlertCategory.WEATHER), keywords = listOf("snow")),
            plan(news, AskPlan.When.TOMORROW, keywords = listOf("snow")).grounded("will it snow tomorrow"),
        )
        assertEquals(
            listOf(AlertCategory.FIRE),
            plan(newsAndRoads, AskPlan.When.TODAY, categories = listOf(AlertCategory.FIRE, AlertCategory.TRAFFIC), keywords = listOf("mead")).grounded("is there a fire near Mead").categories,
        )
        assertEquals(
            plan(newsAndRoads, AskPlan.When.TODAY, categories = listOf(AlertCategory.WEATHER)),
            plan(newsAndRoads, keywords = listOf("alerts")).grounded("any weather alerts today"),
        )
        val chiefs = plan(events, AskPlan.When.TODAY, listOf(EventKind.SPORTS), keywords = listOf("chiefs")).grounded("when do the Chiefs play")
        assertEquals("\"play\" is not the theater", listOf(EventKind.SPORTS), chiefs.eventKinds)
        assertEquals("asking when is not asking about today", AskPlan.When.ANYTIME, chiefs.days)
        assertEquals(
            plan(listOf(AskPlan.Topic.ROADS, AskPlan.Topic.NEWS), categories = listOf(AlertCategory.TRAFFIC), keywords = listOf("i-90")),
            plan(listOf(AskPlan.Topic.ROADS), keywords = listOf("i-90")).grounded("any crashes on I-90"),
        )
        assertEquals(AskPlan.When.NEXT_WEEK, AskPlan.daysNamed("anything next weekend?"))
        assertNull(AskPlan.daysNamed("Is Division closed?"))
        assertFalse(AskPlan.asksForFree("what could we do this weekend"))
        assertTrue(AskPlan.asksForFree("what doesn't cost money this weekend"))
        // The model is given "any" to pick, and told when.
        assertTrue(AskPlan.replyFormat.contains("- eventKinds: any, music"))
        assertTrue(AskPlan.replyFormat.contains("- categories: any, fire"))
        assertTrue(AskPlan.instructions(now).contains("\"What happened\" names no kind: say any."))
    }

    @Test fun weatherOnAComingDayIsTheLatestForecast() {
        val forecast = alert("forecast-1", AlertCategory.WEATHER, "Snow showers tomorrow, high of 34", hoursAgo = 5.0).copy(tag = NewsAlert.Tag.FORECAST)
        val older = alert("forecast-0", AlertCategory.WEATHER, "Cloudy, high of 40", hoursAgo = 29.0).copy(tag = NewsAlert.Tag.FORECAST)
        val alerts = listOf(alert("1", AlertCategory.CRIME, "Arrest downtown"), older, forecast, alert("nws-1", AlertCategory.WEATHER, "Wind advisory until 6 PM", hoursAgo = 2.0))
        val news = listOf(AskPlan.Topic.NEWS)
        val tomorrow = AskSearch.results(plan(news, AskPlan.When.TOMORROW, categories = listOf(AlertCategory.WEATHER), keywords = listOf("snow")), alerts, emptyList(), now)
        assertEquals(listOf("forecast-1"), tomorrow.stories.map { it.id })
        // Today is what has been posted today: the advisory and the forecast.
        val today = AskSearch.results(plan(news, AskPlan.When.TODAY, categories = listOf(AlertCategory.WEATHER)), alerts, emptyList(), now)
        assertEquals(listOf("nws-1", "forecast-1"), today.stories.map { it.id })
        // Not for other kinds of news: nothing has happened tomorrow.
        assertTrue(AskSearch.results(plan(news, AskPlan.When.TOMORROW, categories = listOf(AlertCategory.CRIME)), alerts, emptyList(), now).isEmpty)
    }

    @Test fun closuresAnswerAQuestionAboutARoad() {
        val alerts = listOf(alert("1", AlertCategory.TRAFFIC, "Crash reported on East Empire Avenue"), alert("2", AlertCategory.TRAFFIC, "Crash on North Washington Street"))
        val roads = listOf(
            RoadAlert(id = "r1", source = RoadAlert.Source.WSDOT, text = "Division St., right lane closed at Lincoln.", impact = RoadAlert.Impact.LOW, roads = listOf("Division")),
            RoadAlert(id = "r2", source = RoadAlert.Source.WSDOT, text = "Roadwork on SR 27 at milepost 87.", impact = RoadAlert.Impact.MEDIUM, roads = listOf("SR 27")),
        )
        val roadsAndNews = listOf(AskPlan.Topic.ROADS, AskPlan.Topic.NEWS)
        val division = AskSearch.results(plan(roadsAndNews, AskPlan.When.TODAY, categories = listOf(AlertCategory.TRAFFIC), keywords = listOf("division")), alerts, roads, now)
        assertEquals(listOf("r1"), division.roads.map { it.id })
        assertTrue("crashes somewhere else do not answer it", division.stories.isEmpty())
        assertFalse(division.storiesMissedWords)
        // No closure there either: the latest crashes, and the screen says none mentions it.
        val monroe = AskSearch.results(plan(roadsAndNews, AskPlan.When.TODAY, categories = listOf(AlertCategory.TRAFFIC), keywords = listOf("monroe")), alerts, roads, now)
        assertEquals(2, monroe.stories.size)
        assertTrue(monroe.storiesMissedWords)

        // A question about the weather is not asking for every closure, and a report with nothing
        // to report is not an answer.
        val weather = AskSearch.results(plan(listOf(AskPlan.Topic.NEWS, AskPlan.Topic.ROADS), AskPlan.When.TODAY, categories = listOf(AlertCategory.WEATHER)), emptyList(), roads, now)
        assertTrue(weather.roads.isEmpty())
        val nothing = RoadAlert(
            id = "r3", source = RoadAlert.Source.WSDOT, text = "US2 FROM SPOKANE TO NEWPORT: There is no current information available at this time.",
            impact = RoadAlert.Impact.LOW, roads = listOf("US 2"),
        )
        assertTrue(AskSearch.results(plan(listOf(AskPlan.Topic.ROADS), keywords = listOf("highway 2")), emptyList(), listOf(nothing), now).isEmpty)
    }
}
