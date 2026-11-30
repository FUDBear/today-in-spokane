package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PushTopicsTests, NearMeTests, QuietHoursTests, NotificationPromptTests and SiteAddressTests from iOS. */
class PushAndSettingsTests {
    // PushTopicsTests

    private val downtown = NearMeSettings(isOn = true, miles = 3, source = NearMeSettings.Source.PINNED,
                                          pinned = NearMeSettings.Point(lat = 47.6588, lng = -117.4260))

    @Test fun plainModeFollowsCategoriesAndSummaries() {
        val topics = PushTopics.wanted(listOf(AlertCategory.FIRE, AlertCategory.TRAFFIC), summaries = true, nearMe = NearMeSettings())
        assertEquals(setOf("fire", "traffic", "digest"), topics)
    }

    @Test fun summariesOffDropsTheDigestTopic() {
        val topics = PushTopics.wanted(listOf(AlertCategory.FIRE), summaries = false, nearMe = NearMeSettings())
        assertEquals(setOf("fire"), topics)
    }

    /** Near-me readers follow "_near" topics and exactly one square instead, never the plain ones. */
    @Test fun nearMeSwapsToNearTopicsAndOneSquare() {
        val topics = PushTopics.wanted(listOf(AlertCategory.FIRE, AlertCategory.CRIME), summaries = true, nearMe = downtown)
        assertEquals(setOf("fire_near", "crime_near", "digest", "near3_4765_-7829"), topics)
    }

    /** Turned on without a location or pin yet: stays on the plain topics so nothing is missed. */
    @Test fun nearMeWithoutAPlaceKeepsPlainTopics() {
        val settings = NearMeSettings(isOn = true)
        assertEquals(setOf("fire", "digest"), PushTopics.wanted(listOf(AlertCategory.FIRE), summaries = true, nearMe = settings))
    }

    @Test fun fixedTopicsCoverEveryCategoryBothWays() {
        assertEquals(AlertCategory.pushable.size * 2 + 10, PushTopics.fixed.size)
        assertFalse("school events are only shown in the timeline", PushTopics.fixed.contains("schools"))
        assertTrue(PushTopics.fixed.contains("community_near"))
    }

    /** The reader's choices: defaults on for fire, traffic and weather, plus summaries. */
    @Test fun preferencesAddUpToTopics() {
        val preferences = AlertPreferences()
        assertEquals(setOf("fire", "traffic", "weather", "digest", "gameday_gonzaga", "gameday_wsu", "gameday_ewu", "forecast"), preferences.topics())
        val changed = preferences.setting(AlertCategory.FIRE, on = false).setting(AlertCategory.CRIME, on = true).copy(summariesOn = false, gameDay = GameDayTeam.entries.associate { it.rawValue to false }, forecastOn = false)
        assertFalse(changed.isOn(AlertCategory.FIRE))
        assertEquals(setOf("traffic", "weather", "crime"), changed.topics())
        assertEquals(setOf("traffic_near", "weather_near", "crime_near", "near3_4765_-7829"), changed.copy(nearMe = downtown).topics())
    }

    /** Game day is a switch per team; the lunch notification starts off and its topic is the level picked under Schools (9x). */
    @Test fun gameDayAndLunchTopics() {
        val preferences = AlertPreferences()
        assertTrue(preferences.topics().containsAll(setOf("gameday_gonzaga", "gameday_wsu", "gameday_ewu")))
        assertFalse("nothing is sent to the old shared topic", preferences.topics().contains("gameday"))
        assertTrue("the lunch notification starts off", preferences.topics(lunchLevel = LunchLevel.ELEMENTARY).none { it.startsWith("lunch_") })
        val lunch = preferences.copy(lunchOn = true)
        assertTrue(lunch.topics(lunchLevel = LunchLevel.ELEMENTARY).contains("lunch_elementary"))
        assertTrue(lunch.topics(lunchLevel = LunchLevel.HIGH).contains("lunch_high"))
        assertFalse(lunch.topics(lunchLevel = LunchLevel.HIGH).contains("lunch_elementary"))
        assertTrue("lunch off in Settings: no lunch topic", lunch.topics(lunchLevel = LunchLevel.OFF).none { it.startsWith("lunch_") })
        val onlyGonzaga = preferences.setting(GameDayTeam.WSU, on = false).setting(GameDayTeam.EWU, on = false)
        assertTrue(onlyGonzaga.isOn(GameDayTeam.GONZAGA))
        assertEquals("only the team left on", listOf("gameday_gonzaga"), onlyGonzaga.topics().filter { it.startsWith("gameday") })
        val off = onlyGonzaga.setting(GameDayTeam.GONZAGA, on = false).copy(forecastOn = false).topics(lunchLevel = LunchLevel.MIDDLE)
        assertEquals(setOf("fire", "traffic", "weather", "digest"), off)
        assertTrue("a change of level unfollows the old one", PushTopics.fixed.containsAll(setOf("gameday", "gameday_gonzaga", "gameday_wsu", "gameday_ewu", "lunch_elementary", "lunch_middle", "lunch_high")))
        assertTrue("the old shared topic is always unfollowed", PushTopics.changes(preferences.topics(), emptySet()).unfollow.contains("gameday"))
        assertTrue(PushTopics.changes(off, emptySet()).unfollow.containsAll(setOf("gameday_wsu", "lunch_middle")))
        assertEquals(listOf("Gonzaga men’s basketball", "WSU football", "EWU football"), GameDayTeam.entries.map { it.label })
    }

    /** PushManager.syncTopics on iOS: unfollow what is no longer wanted, follow a square only when it changes. */
    @Test fun syncingTopics() {
        val wanted = AlertPreferences(nearMe = downtown).topics()
        val first = PushTopics.changes(wanted, followedCells = setOf("near3_1_1"))
        assertTrue(first.unfollow.containsAll(setOf("fire", "traffic", "weather", "near_test", "near3_1_1", "crime_near")))
        assertEquals(setOf("fire_near", "traffic_near", "weather_near", "digest", "gameday_gonzaga", "gameday_wsu", "gameday_ewu", "forecast", "near3_4765_-7829"), first.follow)
        assertEquals(setOf("near3_4765_-7829"), first.followedCells)

        val again = PushTopics.changes(wanted, followedCells = first.followedCells)
        assertEquals("the square is not sent again", setOf("fire_near", "traffic_near", "weather_near", "digest", "gameday_gonzaga", "gameday_wsu", "gameday_ewu", "forecast"), again.follow)
        assertFalse(again.unfollow.contains("near3_4765_-7829"))
        val newToken = PushTopics.changes(wanted, followedCells = first.followedCells, everything = true)
        assertTrue("a new token follows nothing yet", newToken.follow.contains("near3_4765_-7829"))
        assertTrue("never both modes", (first.follow intersect first.unfollow).isEmpty())
    }

    // NearMeTests

    /** The server's example (docs/ios-app-changes.md 9b): downtown at 1 mile. */
    @Test fun downtownSquareMatchesTheServer() {
        assertEquals("near1_4765_-7829", NearMeGrid.topic(lat = 47.6588, lng = -117.4260, miles = 1))
        assertEquals("near5_4765_-7829", NearMeGrid.topic(lat = 47.6588, lng = -117.4260, miles = 5))
    }

    /** floor, not truncation: a longitude just west of a square's edge is in the next square west. */
    @Test fun negativeLongitudesRoundDown() {
        assertEquals("near2_4766_-7830", NearMeGrid.topic(lat = 47.66, lng = -117.4351, miles = 2))
    }

    @Test fun notActiveWithoutAPlace() {
        var settings = NearMeSettings(isOn = true)
        assertFalse(settings.isActive)
        assertNull(settings.squareTopic)
        settings = settings.copy(source = NearMeSettings.Source.PINNED, pinned = NearMeSettings.Point(lat = 47.6588, lng = -117.4260))
        assertTrue(settings.isActive)
        assertEquals("near2_4765_-7829", settings.squareTopic)
    }

    /** Earlier builds offered 5 or 10 (and 2 to 25) miles; the slider runs 1 to 5. */
    @Test fun oldRangesMoveOntoTheSlider() {
        for ((old, new) in listOf(10 to 5, 25 to 5, 5 to 5, 2 to 2, 0 to 1)) {
            assertEquals("$old miles", new, NearMeSettings(miles = old).withSupportedRange.miles)
        }
    }

    @Test fun rangeLabel() {
        assertEquals("Within 1 mile", NearMeSettings.label(miles = 1))
        assertEquals("Within 3 miles", NearMeSettings.label(miles = 3))
    }

    /** What is kept on the phone reads back, and an old range is moved when loaded. */
    @Test fun savedOldRangeIsMovedWhenLoaded() {
        val old = downtown.copy(miles = 10, lastLocation = NearMeSettings.Point(47.7, -117.4))
        val loaded = NearMeSettings.fromFields(old.fields)
        assertEquals(old, loaded)
        assertEquals(5, loaded.withSupportedRange.miles)
        assertEquals(NearMeSettings(), NearMeSettings.fromFields(emptyMap()))
    }

    /** Debug builds follow the dashboard's test topic; it is managed (unfollowed) like the others. */
    @Test fun debugBuildsFollowTheTestTopic() {
        assertTrue(AlertPreferences().topics(debugBuild = true).contains("near_test"))
        assertFalse(AlertPreferences().topics(debugBuild = false).contains("near_test"))
        assertTrue(PushTopics.fixed.contains("near_test"))
    }

    // QuietHoursTests

    private val zone = ZoneId.of("America/Los_Angeles")

    private fun at(hour: Int, minute: Int = 0): Instant = LocalDateTime.of(2026, 10, 14, hour, minute).atZone(zone).toInstant()

    @Test fun overnightWindowRunsPastMidnight() {
        val night = QuietHours(isOn = true, start = 22 * 60, end = 7 * 60)
        assertTrue(night.contains(at(23, 30), zone))
        assertTrue(night.contains(at(2), zone))
        assertTrue("the start minute is quiet", night.contains(at(22), zone))
        assertFalse("the end minute is not", night.contains(at(7), zone))
        assertFalse(night.contains(at(12), zone))
    }

    @Test fun sameDayWindow() {
        val afternoon = QuietHours(isOn = true, start = 13 * 60, end = 15 * 60)
        assertTrue(afternoon.contains(at(14), zone))
        assertFalse(afternoon.contains(at(16), zone))
    }

    @Test fun offOrEmptyWindowIsNeverQuiet() {
        assertFalse(QuietHours(isOn = false, start = 22 * 60, end = 7 * 60).contains(at(23), zone))
        assertFalse(QuietHours(isOn = true, start = 9 * 60, end = 9 * 60).contains(at(9), zone))
    }

    @Test fun breakingAlertsStillSound() {
        val night = QuietHours(isOn = true, start = 22 * 60, end = 7 * 60)
        assertTrue(night.silences(urgency = 3, at = at(23), zone = zone))
        assertFalse(night.silences(urgency = 4, at = at(23), zone = zone))
        assertFalse(night.silences(urgency = 5, at = at(23), zone = zone))
        assertFalse(night.silences(urgency = 3, at = at(12), zone = zone))
        // Summaries are routine even when a story in them is urgent.
        assertTrue(night.silences(urgency = 5, isSummary = true, at = at(23), zone = zone))
        assertFalse(night.silences(urgency = 5, isSummary = true, at = at(12), zone = zone))
    }

    @Test fun defaultsAreTenToSeven() {
        assertEquals(22 * 60, QuietHours.defaultStart)
        assertEquals(7 * 60, QuietHours.defaultEnd)
        assertEquals(QuietHours(isOn = false, start = 22 * 60, end = 7 * 60), NotificationSettings.quietHours(null, null, null))
    }

    // NotificationPromptTests

    private val now = Instant.ofEpochSecond(1_800_000_000)

    @Test fun asksOnFirstOpenBeforeTheSystemHas() {
        assertEquals(NotificationAsk.TURN_ON,
                     NotificationAsk.current(NotificationAsk.Permission.NOT_ASKED, wantsAlerts = true, snoozedUntil = null, now = now))
    }

    @Test fun pointsToSettingsWhenTurnedOff() {
        assertEquals(NotificationAsk.OPEN_SETTINGS,
                     NotificationAsk.current(NotificationAsk.Permission.DENIED, wantsAlerts = true, snoozedUntil = null, now = now))
    }

    @Test fun quietWhenNotificationsAreOn() {
        assertNull(NotificationAsk.current(NotificationAsk.Permission.GRANTED, wantsAlerts = true, snoozedUntil = null, now = now))
    }

    @Test fun quietUntilTheSystemHasBeenChecked() {
        assertNull(NotificationAsk.current(null, wantsAlerts = true, snoozedUntil = null, now = now))
    }

    @Test fun quietWhenEveryAlertIsSwitchedOff() {
        assertNull(NotificationAsk.current(NotificationAsk.Permission.DENIED, wantsAlerts = false, snoozedUntil = null, now = now))
    }

    @Test fun notNowLastsTwoWeeks() {
        val until = now.plus(NotificationAsk.snooze)
        assertNull(NotificationAsk.current(NotificationAsk.Permission.DENIED, wantsAlerts = true, snoozedUntil = until,
                                           now = now.plusSeconds(13 * 86_400)))
        assertEquals(NotificationAsk.OPEN_SETTINGS,
                     NotificationAsk.current(NotificationAsk.Permission.DENIED, wantsAlerts = true, snoozedUntil = until,
                                             now = now.plusSeconds(15 * 86_400)))
    }

    // SiteAddressTests. Sections 9n and 9o: the site lives at todayinspokane.com, with the privacy policy at /privacy.

    @Test fun siteAddress() {
        assertEquals("https://todayinspokane.com/", Backend.siteURL)
    }

    @Test fun privacyPolicyAddress() {
        assertEquals("https://todayinspokane.com/privacy", Backend.privacyURL)
    }

    @Test fun backendNames() {
        assertEquals("fire", Backend.topic(AlertCategory.FIRE))
        assertEquals("alertId", Backend.pushAlertIDKey)
        assertEquals(listOf("days", "alerts", "meta", "conditions", "roads", "reports", "nws", "finals", "schools", "schools"),
                     listOf(Backend.daysCollection, Backend.dayAlertsField, Backend.metaCollection, Backend.conditionsDocument,
                            Backend.roadsDocument, Backend.reportsDocument, Backend.nwsDocument, Backend.finalsDocument,
                            Backend.schoolListDocument, Backend.schoolsCollection))
    }
}
