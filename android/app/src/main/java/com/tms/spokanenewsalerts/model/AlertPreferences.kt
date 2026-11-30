package com.tms.spokanenewsalerts.model

/**
 * A team with a game day notification of its own: gameday.py sends one per team, to
 * `gameday_<team>`, at 8 AM on days that team has a game on TV (website checklist 9x).
 */
enum class GameDayTeam(val rawValue: String, /** The Settings switch: the team and the sport its notification covers. */ val label: String) {
    GONZAGA("gonzaga", "Gonzaga men’s basketball"),
    WSU("wsu", "WSU football"),
    EWU("ewu", "EWU football");

    val topic: String get() = "gameday_$rawValue"
}

/**
 * The reader's push choices, kept on this phone: breaking alerts per category, the daily summary,
 * the morning weather, game day per team, school lunch and "Only alerts near me". Plain values;
 * the data layer stores them and syncs the topics.
 */
data class AlertPreferences(
    /** Category key → on, for the categories the reader has switched; the rest follow their defaults. */
    val overrides: Map<String, Boolean> = emptyMap(),
    /** The daily summary at 7 PM (three a day until November 14, 2026). On unless turned off. */
    val summariesOn: Boolean = true,
    /** Game day per team: team key → on, for the teams the reader has switched. A team is on unless turned off. */
    val gameDay: Map<String, Boolean> = emptyMap(),
    /** Today's school lunch at 6:30 AM, for the level picked under Schools (schoollunch.py). Off unless turned on. */
    val lunchOn: Boolean = false,
    /** "Morning weather": the day's forecast at 6:00 AM (forecast.py). On unless turned off. */
    val forecastOn: Boolean = true,
    val nearMe: NearMeSettings = NearMeSettings(),
) {
    fun isOn(category: AlertCategory): Boolean = overrides[category.rawValue] ?: category.pushEnabledByDefault

    fun setting(category: AlertCategory, on: Boolean): AlertPreferences =
        copy(overrides = overrides + (category.rawValue to on))

    fun isOn(team: GameDayTeam): Boolean = gameDay[team.rawValue] ?: true

    fun setting(team: GameDayTeam, on: Boolean): AlertPreferences = copy(gameDay = gameDay + (team.rawValue to on))

    /**
     * The push topics these choices add up to ([PushTopics.wanted]), plus each team's game day, the lunch
     * topic of the reader's [lunchLevel] (a display setting, shared with the website) and, in
     * debug builds, the dashboard's test topic.
     */
    fun topics(debugBuild: Boolean = false, lunchLevel: LunchLevel = LunchLevel.OFF): Set<String> {
        val topics = PushTopics.wanted(AlertCategory.pushable.filter(::isOn), summariesOn, nearMe).toMutableSet()
        topics += GameDayTeam.entries.filter(::isOn).map { it.topic }
        if (forecastOn) topics += PushTopics.forecast
        if (lunchOn) lunchLevel.topic?.let { topics += it }
        if (debugBuild) topics += PushTopics.nearTest
        return topics
    }
}

/** The FCM topics the PC sends to (newsalerts/push.py, digest.py, nearby.py, gameday.py, schoollunch.py). */
object PushTopics {
    /** The daily summary. */
    const val summaries = "digest"

    /**
     * Game day for every team in one notification: what builds before November 14, 2026 followed.
     * Nothing is sent to it any more; it is never wanted, so a phone that followed it unfollows it.
     */
    const val gameDay = "gameday"

    /** The 6:00 AM forecast ("Morning weather"). */
    const val forecast = "forecast"

    /** Breaking alerts in a category, for every reader: "fire". */
    fun everywhere(category: AlertCategory): String = Backend.topic(category)

    /**
     * Breaking alerts in a category for "near me" readers: "fire_near", which the server pairs
     * with a square topic (or sends alone when the alert is area-wide).
     */
    fun near(category: AlertCategory): String = "${Backend.topic(category)}_near"

    /**
     * The PC dashboard's "Send a test near-me push" goes to this plus one square topic. Debug
     * builds follow it; release builds unfollow it.
     */
    const val nearTest = "near_test"

    /** Every topic other than the near-me square that the app manages; anything here and not wanted is unfollowed. */
    val fixed: Set<String>
        get() = (AlertCategory.pushable.flatMap { listOf(everywhere(it), near(it)) } + listOf(summaries, gameDay, forecast, nearTest) + GameDayTeam.entries.map { it.topic } + LunchLevel.topics).toSet()

    /**
     * A reader follows either the plain category topics or the "_near" ones plus exactly one
     * square, never both, or they would get each alert twice. Summaries are the same for everyone.
     */
    fun wanted(categories: List<AlertCategory>, summaries: Boolean, nearMe: NearMeSettings): Set<String> {
        val topics = mutableSetOf<String>()
        if (summaries) topics += this.summaries
        if (nearMe.isActive) {
            topics += categories.map(::near)
            nearMe.squareTopic?.let { topics += it }
        } else {
            topics += categories.map(::everywhere)
        }
        return topics
    }

    /** What one sync does. Unfollow first, so switching modes or squares never doubles an alert. */
    data class Changes(
        val unfollow: Set<String>,
        val follow: Set<String>,
        /** The near-me square topics now followed, to remember for the next sync. */
        val followedCells: Set<String>,
    )

    /**
     * Brings this phone's topics in line with `wanted`. The handful of category and summary topics
     * are always sent again; the square only when it changes, or with `everything` (a new FCM
     * token follows nothing). `followedCells` is what the last sync remembered.
     */
    fun changes(wanted: Set<String>, followedCells: Set<String>, everything: Boolean = false): Changes {
        val wantedCells = wanted - fixed
        return Changes(
            unfollow = (fixed - wanted) + (followedCells - wantedCells),
            follow = (wanted intersect fixed) + (if (everything) wantedCells else wantedCells - followedCells),
            followedCells = wantedCells,
        )
    }
}
