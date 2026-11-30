package com.tms.spokanenewsalerts.model

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What a plain-sentence question is asking for ("I saw police on highway 2, whats going on?").
 * A language model reads the question and fills this in (`data/AskModel.kt`); the app then does the
 * looking ([AskSearch]). So every answer is a real listing from the app's own data, never something
 * a model wrote. (iOS `AskPlan`; the website's `site/src/ask.js`.)
 *
 * Build one with [of], [fromModel] or [fromWords], which clean what they are given.
 */
data class AskPlan(
    val topics: List<Topic> = Topic.entries,
    /** The days asked about. The model picks one; the app works out the dates ([days]). */
    val days: When = When.ANYTIME,
    val eventKinds: List<EventKind> = emptyList(),
    val categories: List<AlertCategory> = emptyList(),
    /** Places, roads, names and things to look for, lowercased. */
    val keywords: List<String> = emptyList(),
    val freeOnly: Boolean = false,
) {
    /** The parts of the app a question can be about. */
    enum class Topic(val rawValue: String) { EVENTS("events"), NEWS("news"), ROADS("roads") }

    /** The days a question is about. */
    enum class When(val rawValue: String) {
        ANYTIME("anytime"), TODAY("today"), TONIGHT("tonight"), TOMORROW("tomorrow"),
        THIS_WEEKEND("thisWeekend"), THIS_WEEK("thisWeek"), NEXT_WEEK("nextWeek"),
    }

    // --- Days

    /** The Spokane days the question is about, first through last; null for any time. Weeks end on Sunday. */
    fun days(now: Instant): ClosedRange<LocalDate>? {
        val today = SpokaneTime.localDate(now)
        // Monday is 1, Sunday 7.
        val weekday = today.dayOfWeek.value
        val toSunday = (7 - weekday).toLong()
        return when (days) {
            When.ANYTIME -> null
            When.TODAY, When.TONIGHT -> today..today
            When.TOMORROW -> today.plusDays(1)..today.plusDays(1)
            // Saturday and Sunday; on a Sunday, what is left of it.
            When.THIS_WEEKEND -> if (today.dayOfWeek == DayOfWeek.SUNDAY) today..today else today.plusDays(toSunday - 1)..today.plusDays(toSunday)
            When.THIS_WEEK -> today..today.plusDays(toSunday)
            When.NEXT_WEEK -> today.plusDays(toSunday + 1)..today.plusDays(toSunday + 7)
        }
    }

    // --- Held to the question

    /**
     * A model's reading, held to what the question itself says. A small model sometimes adds what
     * nobody asked for: "free" for a question about kids, or a keyword like "festival". Those can
     * be checked against the question's own words, so they are: `freeOnly` stays only when the
     * question asks for free things, a keyword stays only when one of its words is in the question,
     * and the days and kinds the question names outright are read from its words.
     */
    fun grounded(question: String): AskPlan {
        val asked = AskSearch.normalized(question).split(" ").filter { it.isNotEmpty() }
        fun wordsOf(keyword: String) = AskSearch.normalized(keyword).split(" ").filter { it.isNotEmpty() }
        val kept = keywords.filter { keyword ->
            wordsOf(keyword).any { word ->
                when {
                    word in genericWords -> false
                    // A road's number has to be the same road. Other words may be spelled a little
                    // differently than the reader typed them ("gonzaga" for "gonzga").
                    word.last().isDigit() -> word in asked
                    else -> asked.any { it.startsWith(word.take(4)) }
                }
            }
        }
        var about = topics
        var kinds = eventKinds
        var news = categories
        // "Something to do tonight downtown" has no word that could name a kind of event or of
        // news: only filler, the day and a place. So it names none, whatever the model picked.
        val places = kept.flatMap(::wordsOf).toSet()
        if (asked.all { it in fillerWords || it in places }) {
            kinds = emptyList()
            news = emptyList()
        }
        // Days said in so many words are not the model's to change ("this week" is not the
        // weekend). "When do the Chiefs play?" is asking for the day, so it is not about today.
        val asksWhen = daysNamed(question) ?: if (asked.firstOrNull() == "when") When.ANYTIME else days
        // The same for a kind the question names outright: "will it snow tomorrow" is weather and
        // "is there a fire near Mead" is fire, and nothing else, whatever the model made of them.
        // The model's kinds stand when no word names one ("someone got robbed on Monroe").
        val said = fromWords(question)
        if (said.eventKinds.isNotEmpty()) {
            kinds = said.eventKinds
            if (Topic.EVENTS !in about) about = listOf(Topic.EVENTS) + about
        }
        if (said.categories.isNotEmpty()) {
            news = said.categories
            if (Topic.NEWS !in about) about = about + Topic.NEWS
        }
        return AskPlan(about, asksWhen, kinds, news, kept, freeOnly && asksForFree(question))
    }

    // --- In plain words

    /**
     * What the app looked for, said back to the reader: "Family events · This weekend (Sat, Nov 28
     * to Sun, Nov 29)", "Crime & courts, Traffic, Road closures · “highway 2” · Today".
     */
    fun summary(now: Instant): String {
        val what = mutableListOf<String>()
        if (Topic.EVENTS in topics) {
            val kinds = eventKinds.joinToString(", ") { it.label }
            what += when (eventKinds.size) {
                0 -> "Events"
                1 -> "$kinds events"
                else -> "Events: $kinds"
            }
        }
        if (Topic.NEWS in topics) what += if (categories.isEmpty()) "Alerts" else categories.joinToString(", ") { it.label }
        if (Topic.ROADS in topics) what += "Road closures"
        val parts = mutableListOf(what.joinToString(", "))
        if (freeOnly) parts += "Free"
        if (keywords.isNotEmpty()) parts += keywords.joinToString(", ") { "“$it”" }
        days(now)?.let { range ->
            val span = if (range.start == range.endInclusive) shortDay.format(range.start) else "${shortDay.format(range.start)} to ${shortDay.format(range.endInclusive)}"
            parts += when (days) {
                When.ANYTIME -> ""
                When.TODAY -> "Today"
                When.TONIGHT -> "Tonight"
                When.TOMORROW -> "Tomorrow ($span)"
                When.THIS_WEEKEND -> "This weekend ($span)"
                When.THIS_WEEK -> "This week ($span)"
                When.NEXT_WEEK -> "Next week ($span)"
            }
        }
        return parts.filter { it.isNotEmpty() }.joinToString(" · ")
    }

    companion object {
        /** Ids on the router's stack that start with this are questions, not stories. */
        const val idPrefix = "ask:"

        private val shortDay = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

        /** A search that reads as a sentence, not a word or two to filter by. */
        fun isQuestion(text: String): Boolean {
            val trimmed = text.trim()
            return trimmed.endsWith("?") || trimmed.split(Regex("\\s+")).count { it.isNotEmpty() } >= 3
        }

        /** A plan with its keywords cleaned. No topic means all three. */
        fun of(
            topics: List<Topic> = Topic.entries, days: When = When.ANYTIME, eventKinds: List<EventKind> = emptyList(),
            categories: List<AlertCategory> = emptyList(), keywords: List<String> = emptyList(), freeOnly: Boolean = false,
        ): AskPlan = AskPlan(topics.ifEmpty { Topic.entries }, days, eventKinds, categories, cleaned(keywords), freeOnly)

        /**
         * From a model's words. Anything it made up (a topic or kind the app doesn't have) is dropped,
         * and so are repeats. A small model also fills in lists it should have left empty (kinds of
         * event for a question about police): each list counts only for its own topic.
         */
        fun fromModel(topics: List<String>, days: String, eventKinds: List<String>, categories: List<String>, keywords: List<String>, freeOnly: Boolean): AskPlan {
            fun key(text: String) = text.trim().lowercase(Locale.US)
            // A list of five or more kinds is every kind, which is no kind in particular. ("any", which
            // the model may pick when the question names no kind, is dropped like any word the app doesn't know.)
            fun <T> named(values: List<T>): List<T> = values.distinct().let { if (it.size >= 5) emptyList() else it }
            val found = topics.mapNotNull { word -> Topic.entries.firstOrNull { it.rawValue == key(word) } }.distinct()
            return of(
                topics = found,
                days = When.entries.firstOrNull { it.rawValue.lowercase(Locale.US) == key(days) } ?: When.ANYTIME,
                eventKinds = if (Topic.EVENTS in found) named(eventKinds.mapNotNull { EventKind.fromRaw(key(it)) }) else emptyList(),
                categories = if (Topic.NEWS in found) named(categories.mapNotNull { AlertCategory.fromRaw(key(it)) }) else emptyList(),
                keywords = keywords,
                freeOnly = Topic.EVENTS in found && freeOnly,
            )
        }

        // --- Keywords

        /** Words that say nothing about what is wanted ("what", "could", "fun"), or only when. The plan's `days` has the days. */
        val fillerWords: Set<String> = setOf(
            "a", "about", "alert", "alerts", "all", "am", "an", "and", "any", "anything", "are", "area", "around", "at", "be", "by", "can",
            "could", "do", "does", "doing", "event", "events", "for", "from", "fun", "get", "go", "going", "good",
            "happening", "happened", "has", "have", "here", "how", "i", "in", "is", "it", "know", "me", "my", "near",
            "nearby", "news", "of", "on", "or", "our", "saw", "see", "should", "so", "some", "something", "spokane",
            "take", "tell", "than", "that", "the", "their", "them", "there", "these", "they", "thing", "things",
            "this", "to", "up", "us", "want", "was", "we", "were", "what", "whats", "when", "where", "which", "who",
            "why", "will", "with", "would", "you", "your",
            "today", "tonight", "tomorrow", "weekend", "week", "now", "next", "morning", "afternoon", "evening", "night",
            "saturday", "sunday", "monday", "tuesday", "wednesday", "thursday", "friday",
        )

        /**
         * Words that say what kind of thing is wanted, or when, not what to look for. The kinds,
         * categories and days carry those, and a listing for a family event rarely says "kids".
         */
        val genericWords: Set<String> = fillerWords + setOf(
            "kid", "kids", "child", "children", "family", "families", "music", "concert", "concerts", "show", "shows",
            "sports", "sport", "game", "games", "art", "arts", "theater", "food", "drink", "drinks", "free", "cheap",
            "police", "cops", "cop", "officers", "crime", "fire", "firefighters", "traffic", "weather", "road", "roads",
        )

        /**
         * Lowercased, generic words and repeats dropped ("US 2" repeats "highway 2"), six at most.
         * A keyword made only of generic words ("this weekend", "the kids") is dropped too.
         */
        fun cleaned(keywords: List<String>): List<String> {
            val seen = mutableSetOf<String>()
            return keywords.map { it.trim().lowercase(Locale.US) }
                .filter { keyword -> keyword.length >= 2 && !keyword.split(" ").all { it in genericWords } && seen.add(AskSearch.normalized(keyword)) }
                .take(6)
        }

        /** The days the question names in so many words ("tonight", "this week"); null when it names none. */
        fun daysNamed(question: String): When? {
            val text = " ${AskSearch.normalized(question)} "
            fun says(vararg words: String) = words.any { text.contains(" $it ") }
            return when {
                says("tonight") -> When.TONIGHT
                says("tomorrow") -> When.TOMORROW
                says("next week", "next weekend") -> When.NEXT_WEEK
                says("weekend", "saturday", "sunday") -> When.THIS_WEEKEND
                says("this week") -> When.THIS_WEEK
                says("today", "now") -> When.TODAY
                else -> null
            }
        }

        /** True when the question asks for things that cost nothing. */
        fun asksForFree(question: String): Boolean {
            val text = " ${AskSearch.normalized(question)} "
            return listOf(" free ", " no cost ", " no charge ", " dont cost ", " doesnt cost ", " without paying ").any { text.contains(it) }
        }

        // --- Without a model

        /**
         * The words that name a kind of news. A question read by its words takes the kind from
         * them, and then they are not words to look for: "closed" is in every closure and "snow"
         * in every forecast, so "Is Division closed?" would list closures nowhere near Division.
         */
        val categoryWords: Map<AlertCategory, List<String>> = linkedMapOf(
            AlertCategory.CRIME to listOf("police", "cops", "cop", "officers", "crime", "arrest", "shooting"),
            AlertCategory.FIRE to listOf("fire", "firefighters", "smoke"),
            AlertCategory.TRAFFIC to listOf(
                "traffic", "crash", "crashes", "accident", "accidents", "wreck", "collision", "closed", "closure", "closures", "backup", "roadwork",
            ),
            AlertCategory.WEATHER to listOf(
                "weather", "forecast", "snow", "snowing", "rain", "raining", "wind", "windy", "storm", "storms", "icy", "freezing", "temperature",
            ),
        )

        /**
         * Words that ask, and name nothing ("when do the Chiefs play", "is the bridge open yet").
         * Only for a question read by its words: a model is told to hand back the names alone.
         */
        val askingWords: Set<String> = setOf(
            "play", "plays", "playing", "played", "open", "opens", "opened", "start", "starts", "starting", "time", "times",
            "did", "had", "been", "being", "just", "still", "yet", "ever", "again", "ago", "last", "right", "also", "too", "very", "really",
            "heard", "hear", "seen", "look", "looking", "find", "need", "like", "happen", "happens", "got", "getting", "went", "come",
            "coming", "goes", "not", "but", "its", "ive", "theres", "anyone", "someone", "somebody", "anywhere", "somewhere",
            "much", "many", "cost", "costs", "charge", "pay", "paying", "into", "out", "off", "over", "place", "places", "stuff",
            "please", "thanks", "wondering", "lately", "currently",
        )

        /**
         * Reads a question by its words alone, for a phone with no model to ask: the days and kinds
         * it names, and the rest as words to look for.
         */
        fun fromWords(question: String): AskPlan {
            val text = " ${AskSearch.normalized(question)} "
            fun says(vararg words: String) = words.any { text.contains(" $it ") }

            val days = daysNamed(question) ?: When.ANYTIME

            val kinds = mutableListOf<EventKind>()
            if (says("kid", "kids", "child", "children", "family", "families")) kinds += EventKind.FAMILY
            if (says("music", "concert", "concerts", "band", "bands")) kinds += EventKind.MUSIC
            if (says("sports", "game", "games")) kinds += EventKind.SPORTS
            if (says("art", "arts", "theater", "theatre", "musical", "museum", "gallery")) kinds += EventKind.ARTS   // not "play", which is also what teams do
            if (says("food", "drink", "drinks", "eat", "beer", "wine")) kinds += EventKind.FOOD

            val categories = categoryWords.filter { (_, words) -> says(*words.toTypedArray()) }.keys.toList()

            val topics = mutableListOf<Topic>()
            if (kinds.isNotEmpty() || says("event", "events", "to do")) topics += Topic.EVENTS
            if (categories.isNotEmpty()) topics += listOf(Topic.NEWS, Topic.ROADS)

            // The words left over, with a road and its number kept together ("highway 2"). Not the
            // ones that named a kind of news, which the categories now carry, nor the ones that only ask.
            val words = mutableListOf<String>()
            val rest = AskSearch.highway.replace(question.lowercase(Locale.US)) { match ->
                words += match.value.trim()
                " "
            }
            val named = categoryWords.values.flatten().toSet()
            words += AskSearch.normalized(rest).split(" ").filter { it.length >= 3 && it !in named && it !in askingWords }
            return of(topics, days, kinds, categories, words, freeOnly = asksForFree(question))
        }

        // --- The model

        /** What the model is told, word for word as the iPhone app tells it. It sorts the question; it does not answer it. */
        fun instructions(now: Instant): String = """
            You sort a reader's question for a local news app in Spokane, Washington into a search. You never answer the question and never add facts. Today is ${SpokaneTime.weekdayDate(now)}.

            The app has three things to search:
            - events: things to do (concerts, games, shows, markets, festivals, family activities).
            - news: alerts about what has happened (police, fires, crashes, weather, government).
            - roads: road work and closures.

            Fill in:
            - topics: only the ones the question is about. Something seen or happening right now (police, a fire, a crash, smoke, sirens) is news and roads. Things to do or go to are events.
            - when: the days asked about. Use anytime when the question names none. Something happening right now is today.
            - eventKinds: for events only, and only a kind the question names. Children or kids means family. "Fun", "something to do" or "what's happening" names no kind: say any.
            - categories: for news only. Police, an arrest or a shooting is crime. A crash or a closed road is traffic. "What happened" names no kind: say any.
            - keywords: the places, roads, venues, teams and names in the question, as short as possible ("highway 2", "manito park", "gonzaga"). Leave out words for the kind of thing or the day (kids, music, police, weekend). Often there are none.
            - freeOnly: true only when the question asks for free things.

            Examples:
            "What events could I take my kids to this weekend" -> topics events; when thisWeekend; eventKinds family; categories any; no keywords.
            "I saw police on highway 2, whats going on?" -> topics news, roads; when today; eventKinds any; categories crime, traffic; keywords "highway 2".
            "Any free concerts tonight?" -> topics events; when tonight; eventKinds music; freeOnly true.
            "Is Division closed?" -> topics roads, news; when today; categories traffic; keywords "division".
            "Anything fun going on Saturday at Riverfront Park?" -> topics events; when thisWeekend; eventKinds any; keywords "riverfront park".
        """.trimIndent()

        /**
         * How the model must write its answer. The phone's own model has no form to fill in, so the
         * form is asked for as JSON, and [fromModel] drops whatever is not allowed. The kinds have an
         * "any" to pick, because a small model asked to leave a list empty fills it with its first
         * value instead ("something to do tonight" came back as music events).
         */
        val replyFormat: String = """
            Reply with one JSON object and nothing else, with exactly these fields:
            {"topics": [], "when": "", "eventKinds": [], "categories": [], "keywords": [], "freeOnly": false}
            Allowed values:
            - topics: ${Topic.entries.joinToString(", ") { it.rawValue }}
            - when: ${When.entries.joinToString(", ") { it.rawValue }}
            - eventKinds: any, ${EventKind.entries.joinToString(", ") { it.rawValue }}
            - categories: any, ${AlertCategory.entries.joinToString(", ") { it.rawValue }}
            - keywords: at most 4 short pieces of text, lowercased
            - freeOnly: true or false
        """.trimIndent()

        /** The JSON object in a model's reply: a small model sometimes wraps it in a code fence or a sentence. Null when there is none. */
        fun jsonIn(reply: String): String? {
            val from = reply.indexOf('{')
            val to = reply.lastIndexOf('}')
            return if (from >= 0 && to > from) reply.substring(from, to + 1) else null
        }

        /** Everything the model is sent: the instructions, the form, and the question. */
        fun prompt(question: String, now: Instant): String = "${instructions(now)}\n\n$replyFormat\n\nThe reader's question: $question"
    }
}

/** What the app found for a question, in the app's own listings. */
data class AskResults(
    val stories: List<NewsAlert> = emptyList(),
    val roads: List<RoadAlert> = emptyList(),
    /** No alert mentions the question's words, so these are the category's latest. */
    val storiesMissedWords: Boolean = false,
    val events: List<LocalEvent> = emptyList(),
    /** Nothing listed mentions the question's words, so these events match only the rest of it (the kind and the days). */
    val eventsMissedWords: Boolean = false,
) {
    val isEmpty: Boolean get() = events.isEmpty() && stories.isEmpty() && roads.isEmpty()
    val count: Int get() = events.size + stories.size + roads.size
}

/** Looks through the app's listings for what a question asked for (iOS `AskSearch`). */
object AskSearch {
    const val mostEvents = 20
    const val mostStories = 8
    const val mostRoads = 8

    /**
     * [alerts]: the timeline entries the app has loaded (today, and any earlier day opened).
     * [roads]: the road closures, in the Roads tab's order.
     * [events]: the events listed (`meta/events`).
     */
    fun results(plan: AskPlan, alerts: List<NewsAlert>, roads: List<RoadAlert>, now: Instant, events: List<LocalEvent> = emptyList()): AskResults {
        val days = plan.days(now)
        val today = SpokaneTime.localDate(now)
        val words = plan.keywords.map(::normalized).filter { it.isNotEmpty() }
        var stories = emptyList<NewsAlert>()
        var storiesMissedWords = false

        var listed = emptyList<LocalEvent>()
        var eventsMissedWords = false
        if (AskPlan.Topic.EVENTS in plan.topics) {
            var found = events.filter { it.isCurrent(now) }
            if (days != null) found = found.filter { it.startDay <= days.endInclusive && it.lastDay >= days.start }
            if (plan.days == AskPlan.When.TONIGHT) {
                // Tonight: what starts from late afternoon on, and listings that give no time.
                val evening = SpokaneTime.at(16, now)
                found = found.filter { it.isAllDay || it.start >= evening }
            }
            if (plan.eventKinds.isNotEmpty()) found = found.filter { it.kind in plan.eventKinds }
            if (plan.freeOnly) found = found.filter { (it.price ?: "").lowercase(Locale.US).contains("free") }
            if (words.isNotEmpty()) {
                val mentioning = found.filter { mentions(words, "${it.title} ${it.venue} ${it.address ?: ""} ${it.details}") > 0 }
                // A question with a kind or days still has an answer when no listing says its words.
                val hasOtherLimits = plan.eventKinds.isNotEmpty() || days != null || plan.freeOnly
                when {
                    mentioning.isNotEmpty() -> found = mentioning
                    hasOtherLimits -> eventsMissedWords = found.isNotEmpty()
                    else -> found = emptyList()
                }
            }
            listed = found.sortedWith(LocalEvent.order).take(mostEvents)
        }

        // Alerts are what has happened: a question about days still to come has none.
        if (AskPlan.Topic.NEWS in plan.topics && (days == null || days.start <= today)) {
            var found = alerts
            if (days != null) found = found.filter { SpokaneTime.localDate(it.time) in days }
            val inCategory = if (plan.categories.isEmpty()) found else found.filter { it.category in plan.categories }
            if (words.isEmpty()) {
                found = inCategory
            } else {
                val scored = found.map { it to mentions(words, "${it.title} ${it.summary} ${it.location ?: ""} ${it.sourceLine}") }.filter { it.second > 0 }
                if (scored.isEmpty()) {
                    // Nothing says the words: the category's latest, when the question named one.
                    found = if (plan.categories.isEmpty()) emptyList() else inCategory
                    storiesMissedWords = found.isNotEmpty()
                } else {
                    // Most words first, then the ones in the question's categories, then newest.
                    stories = scored.sortedWith(
                        compareByDescending<Pair<NewsAlert, Int>> { it.second }
                            .thenBy { if (it.first.category in plan.categories) 0 else 1 }
                            .thenByDescending { it.first.time },
                    ).map { it.first }.take(mostStories)
                }
            }
            if (stories.isEmpty()) stories = found.sortedByDescending { it.time }.take(mostStories)
        }

        // Weather on a coming day ("will it snow tomorrow?") is not something that has happened,
        // but the latest morning forecast is about exactly that.
        if (AskPlan.Topic.NEWS in plan.topics && AlertCategory.WEATHER in plan.categories && days != null && days.start > today) {
            alerts.filter { it.tag == NewsAlert.Tag.FORECAST }.maxByOrNull { it.time }?.let { stories = listOf(it) }
        }

        // Closures are listed while they last. With words, only the ones that mention them, and
        // those are worth showing for a question about alerts too ("police on highway 2"). Every
        // closure only for a question about roads or traffic: one about the weather or a fire,
        // with no road named, is not asking for the list. A report that only says it has nothing
        // to report ("No current information available") answers nothing.
        var closures = emptyList<RoadAlert>()
        val wantsRoads = AskPlan.Topic.ROADS in plan.topics && (words.isNotEmpty() || plan.categories.isEmpty() || AlertCategory.TRAFFIC in plan.categories)
        if (wantsRoads || (AskPlan.Topic.NEWS in plan.topics && words.isNotEmpty())) {
            val listed = roads.filter { !it.text.contains("no current information", ignoreCase = true) }
            val found = if (words.isEmpty()) listed else listed.filter {
                mentions(words, "${it.title ?: ""} ${it.text} ${it.context ?: ""} ${it.roads.joinToString(" ")}") > 0
            }
            closures = found.take(mostRoads)
        }
        // "Is Division closed?": closures on Division answer it. Crashes somewhere else, listed
        // only because no alert mentions Division, do not.
        if (storiesMissedWords && closures.isNotEmpty() && plan.categories == listOf(AlertCategory.TRAFFIC)) {
            stories = emptyList()
            storiesMissedWords = false
        }
        return AskResults(stories, closures, storiesMissedWords, listed, eventsMissedWords)
    }

    /**
     * How many of the words (already normalized) the text has. A word matches the start of a word
     * ("market" finds "markets"); one that ends in a number matches whole, so highway 2 ("road2")
     * is not highway 27 or 290.
     */
    fun mentions(words: List<String>, text: String): Int {
        val haystack = " ${normalized(text)} "
        return words.count { word -> haystack.contains(" $word" + if (word.lastOrNull()?.isDigit() == true) " " else "") }
    }

    /** A numbered highway, however it is written; the number is the first group. */
    val highway = Regex("""(?<![a-z0-9])(?:u\.?\s?s\.?|us|hwy|highway|sr|state route|state highway|route|interstate|i)(?:\s(?:highway|hwy|route))?[\s.-]{0,2}(\d{1,3})(?![0-9])""")

    private val marks = Regex("""\p{M}+""")
    private val notWords = Regex("[^a-z0-9]+")

    /**
     * Lowercased, punctuation dropped, and a highway written any of its ways turned into one word,
     * so "Highway 2", "Hwy 2", "US 2", "U.S. 2" and "US-2" all read "road2", and "I-90" and
     * "Interstate 90" read "road90".
     */
    fun normalized(text: String): String {
        var result = " " + marks.replace(Normalizer.normalize(text.lowercase(Locale.US), Normalizer.Form.NFD), "") + " "
        result = result.replace("’", "").replace("'", "")
        result = highway.replace(result) { " road${it.groupValues[1]} " }
        return notWords.replace(result, " ").trim()
    }
}
