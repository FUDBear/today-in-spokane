package com.tms.spokanenewsalerts.ui.now

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.data.LocalStore
import com.tms.spokanenewsalerts.data.Timeline
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.ActionRow
import com.tms.spokanenewsalerts.design.EmptyNote
import com.tms.spokanenewsalerts.design.FilterChips
import com.tms.spokanenewsalerts.design.FilterItem
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.SubRule
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.color
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.BrowseState
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.NotificationAsk
import com.tms.spokanenewsalerts.model.SpokaneTime
import com.tms.spokanenewsalerts.model.TimelineFeed
import com.tms.spokanenewsalerts.push.NotificationAuthorization
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.ScreenScroll
import kotlinx.coroutines.launch
import java.time.Instant

/** The category filters with how many of [alerts] fall in each, in the categories' colors. */
@Composable
fun categoryFilters(alerts: List<NewsAlert>): List<FilterItem> {
    val colors = SpokaneTheme.colors
    return AlertCategory.entries.map { category ->
        FilterItem(category.rawValue, category.label, category.color(colors), alerts.count { it.category == category })
    }
}

/** "Today in Spokane": today's alerts newest first, then yesterday and any earlier days opened. */
@Composable
fun NowScreen(listState: LazyListState, bottomPadding: Dp) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val browse = app.browse
    val router = app.router
    val scope = rememberCoroutineScope()
    val timeline by app.alerts.timeline.collectAsStateWithLifecycle()
    val isOffline by app.alerts.isOffline.collectAsStateWithLifecycle()
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val savedAlerts by app.saved.alerts.collectAsStateWithLifecycle()
    val savedIds = remember(savedAlerts) { savedAlerts.map { it.id }.toSet() }

    var feed by remember { mutableStateOf(TimelineFeed()) }
    val isScrolledDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }
    LaunchedEffect(timeline.alerts) { feed = feed.receive(timeline.alerts, holdNewArrivals = isScrolledDown) }
    LaunchedEffect(isScrolledDown) { if (!isScrolledDown) feed = feed.showPending() }

    // Every loaded alert the reader's Settings let into the feed.
    val wanted = timeline.loadedAlerts.filter(prefs::wants)
    // Today's alerts as shown: the feed (which may be holding new arrivals) through Settings and the filters.
    val todays = feed.visible.filter(prefs::wants).filter(browse::matches)
    val isShowingSchools = browse.category == AlertCategory.SCHOOLS.rawValue && browse.needle.isEmpty()
    // The categories Settings shows; tapping a selected Schools again opens the school picker.
    val filters = categoryFilters(wanted)
        .filter { item -> AlertCategory.fromRaw(item.key)?.let(prefs::shows) ?: true }
        .map { if (it.key == AlertCategory.SCHOOLS.rawValue) it.copy(editLabel = "Pick your schools") else it }
    // Normally the day's count; offline, when the timeline on screen was last confirmed.
    val status = when {
        isOffline && timeline.lastUpdated != null -> "LAST UPDATED ${SpokaneTime.clock(timeline.lastUpdated!!)}"
        timeline.phase == Timeline.Phase.Loaded -> TimelineFeed.countLabel(todays)
        else -> null
    }

    Box(Modifier.fillMaxSize()) {
        ScreenScroll(
            title = "Today in Spokane", section = "TIMELINE${browse.categorySuffix}", status = status, listState = listState, bottomPadding = bottomPadding,
            onRefresh = {
                ReaderAnalytics.refreshed()
                app.alerts.refresh()
                feed = feed.receive(app.alerts.timeline.value.alerts, holdNewArrivals = false)
            },
        ) {
            item(key = "filters") {
                FilterChips(
                    allKey = BrowseState.all, allLabel = "All alerts", total = wanted.size, items = filters, selection = browse.category,
                    onSelect = { key ->
                        browse.category = key
                        ReaderAnalytics.filtered("now", key)
                        // Schools has nothing to show until schools are picked.
                        if (key == AlertCategory.SCHOOLS.rawValue && prefs.schools.isEmpty()) router.isPickingSchools = true
                    },
                    onEdit = { router.isPickingSchools = true },
                )
            }
            item(key = "notification-prompt") { NotificationPrompt(Modifier.padding(horizontal = ScreenMargin).padding(top = 16.dp)) }
            item(key = "today-gap") { Box(Modifier.padding(top = 18.dp)) }
            if (todays.isNotEmpty()) {
                items(todays, key = { "today/${it.id}" }) { alert ->
                    TimelineRow(alert, isSaved = alert.id in savedIds, onClick = { router.open(alert.id, "now") }, modifier = Modifier.padding(horizontal = ScreenMargin))
                }
            } else {
                when (timeline.phase) {
                    Timeline.Phase.Loading -> items(3, key = { "today-skeleton-$it" }) { SkeletonRow(Modifier.padding(horizontal = ScreenMargin)) }
                    Timeline.Phase.Loaded -> if (!isShowingSchools) item(key = "today-empty") {
                        EmptyNote(if (browse.isFilteringAlerts) "No alerts match." else "No alerts yet today.", Modifier.padding(horizontal = ScreenMargin))
                    }
                    Timeline.Phase.Failed -> item(key = "today-failed") {
                        EmptyNote("Couldn’t load alerts. Pull down to try again.", Modifier.padding(horizontal = ScreenMargin))
                    }
                }
                // Under an empty Schools filter: why it's empty.
                if (isShowingSchools) item(key = "school-prompt") {
                    val style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f)
                    if (prefs.schools.isEmpty()) {
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = colors.ink, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)) { append("Pick your schools") }
                                append(" to see their games, no-school days and events here.")
                            },
                            style = style, color = colors.secondary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin).padding(top = 24.dp).plainClickable { router.isPickingSchools = true },
                        )
                    } else {
                        Text(
                            "No school events today. Each one shows up at 6 AM on its day.", style = style, color = colors.secondary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin).padding(top = 24.dp),
                        )
                    }
                }
            }
            timeline.earlierDays.forEach { date ->
                val dayId = Backend.dayID(date)
                val alerts = timeline.alertsOn(date)?.filter(prefs::wants)?.filter(browse::matches)
                item(key = "day/$dayId") {
                    Column(Modifier.padding(top = 8.dp)) {
                        SubRule(TimelineFeed.heading(date, timeline.day), trailing = alerts?.let { TimelineFeed.plural(it.size) })
                        Box(Modifier.padding(top = 18.dp))
                    }
                }
                if (alerts == null) {
                    item(key = "day/$dayId/skeleton") { SkeletonRow(Modifier.padding(horizontal = ScreenMargin)) }
                } else {
                    items(alerts, key = { "day/$dayId/${it.id}" }) { alert ->
                        TimelineRow(alert, isSaved = alert.id in savedIds, onClick = { router.open(alert.id, "now") }, modifier = Modifier.padding(horizontal = ScreenMargin))
                    }
                }
            }
            item(key = "earlier-day") {
                ActionButton("Show an earlier day", onClick = {
                    app.alerts.showEarlierDay()
                    ReaderAnalytics.showedEarlierDay(app.alerts.timeline.value.extraDays + 1)
                }, kind = ActionKind.Quiet, modifier = Modifier.padding(horizontal = ScreenMargin).padding(top = 28.dp))
            }
        }
        AnimatedVisibility(
            visible = feed.pendingCount > 0,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 6.dp),
        ) {
            NewAlertsPill(feed.pendingCount) {
                feed = feed.showPending()
                scope.launch { listState.animateScrollToItem(0) }
            }
        }
    }
}

@Composable
private fun NewAlertsPill(count: Int, onClick: () -> Unit) {
    val colors = SpokaneTheme.colors
    Box(Modifier.heightIn(min = 44.dp).plainClickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(CircleShape).background(colors.ink).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(R.drawable.ic_ui_arrow_up), contentDescription = null, tint = colors.onInk, modifier = Modifier.size(12.dp))
            Text(TimelineFeed.pendingLabel(count), style = appFont(Typeface.PublicSans(600), 13f), color = colors.onInk)
        }
    }
}

/**
 * The card at the top of the timeline that asks for notifications: on first open (before Android
 * has asked), and while they're turned off in Settings. "Not now" puts it away for two weeks.
 */
@Composable
fun NotificationPrompt(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val scope = rememberCoroutineScope()
    val authorization by app.push.authorization.collectAsStateWithLifecycle()
    var snoozedUntil by remember { mutableStateOf(app.store.long(LocalStore.Key.NOTIFICATION_PROMPT_SNOOZED_UNTIL)?.let(Instant::ofEpochMilli)) }
    val ask = NotificationAsk.current(
        permission = when (authorization) {
            NotificationAuthorization.NotDetermined -> NotificationAsk.Permission.NOT_ASKED
            NotificationAuthorization.Denied -> NotificationAsk.Permission.DENIED
            NotificationAuthorization.Authorized -> NotificationAsk.Permission.GRANTED
        },
        wantsAlerts = app.pushTopics.isNotEmpty(),
        snoozedUntil = snoozedUntil,
    ) ?: return

    fun putAway() {
        val until = Instant.now().plus(NotificationAsk.snooze)
        app.store.set(LocalStore.Key.NOTIFICATION_PROMPT_SNOOZED_UNTIL, until.toEpochMilli())
        snoozedUntil = until
    }

    val turnOn = ask == NotificationAsk.TURN_ON
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(colors.field).border(1.dp, colors.timelineLine, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(if (turnOn) R.drawable.ic_ui_bell else R.drawable.ic_ui_bell_off), contentDescription = null, tint = colors.secondary, modifier = Modifier.size(16.dp))
            MonoLabel(if (turnOn) "BREAKING ALERTS" else "NOTIFICATIONS ARE OFF")
        }
        Text(
            if (turnOn) "Know what’s happening in Spokane as it happens" else "Breaking alerts can’t reach this phone",
            style = appFont(Typeface.Newsreader(600), 21f, tracking = -0.01f, lineHeight = 1.2f), color = colors.ink, modifier = Modifier.semantics { heading() },
        )
        Text(
            if (turnOn) {
                "Fires, crashes, road closures and severe weather" +
                    (if (app.pushPreferences.value.summariesOn) ", plus a short summary each evening" else "") + ". You pick which ones in Settings."
            } else {
                "Notifications are turned off for Today in Spokane. Turn them on in Android Settings to get the alerts you picked."
            },
            style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body,
        )
        ActionRow(Modifier.padding(top = 4.dp)) {
            ActionButton(
                if (turnOn) "Turn on notifications" else "Open Settings",
                onClick = {
                    if (turnOn) {
                        scope.launch {
                            app.push.requestAuthorizationIfNeeded()
                            // "Don't allow": don't follow straight up with "Notifications are off".
                            if (app.push.authorization.value == NotificationAuthorization.Denied) putAway()
                        }
                    } else {
                        app.push.openNotificationSettings()
                    }
                },
                kind = ActionKind.Filled, modifier = Modifier.weight(1f),
            )
            ActionButton("Not now", onClick = ::putAway, kind = ActionKind.Quiet, modifier = Modifier.width(110.dp))
        }
    }
}
