package com.tms.spokanenewsalerts.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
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
import com.tms.spokanenewsalerts.design.icon
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.BrowseState
import com.tms.spokanenewsalerts.model.EventDay
import com.tms.spokanenewsalerts.model.EventKind
import com.tms.spokanenewsalerts.model.LocalEvent
import com.tms.spokanenewsalerts.model.LocalEvents
import com.tms.spokanenewsalerts.model.SpokaneTime
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.ScreenScroll
import com.tms.spokanenewsalerts.ui.now.SkeletonRow
import com.tms.spokanenewsalerts.ui.now.TimelineMetrics
import com.tms.spokanenewsalerts.ui.now.TimelineRail
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/**
 * Things to do in Spokane, as on the website: the kinds of event, a strip of the coming days, then
 * the events day by day (iOS `EventsView`, its list layout; the month calendar is not on Android yet).
 */
@Composable
fun EventsScreen(listState: LazyListState, bottomPadding: Dp) {
    val app = LocalApp.current
    val browse = app.browse
    val colors = SpokaneTheme.colors
    val loaded by app.events.events.collectAsStateWithLifecycle()
    // "Show later events" was tapped: the list runs past the first two weeks.
    var showsLater by remember { mutableStateOf(false) }

    val now = Instant.now()
    val today = SpokaneTime.localDate(now)
    // The picked day, unless it has passed (the app was left open overnight).
    val day = browse.eventDay?.takeIf { it >= today }
    val kind = EventKind.fromRaw(browse.eventKind)
    val searched = loaded?.events.orEmpty().filter { it.isCurrent(now) && it.matches(browse.needle) }
    val ofKind = searched.filter { kind == null || it.kind == kind }
    // Everything the day and search let through: the kind filters count against it.
    val scoped = day?.let { LocalEvents.on(it, searched, now) } ?: searched
    val groups = day?.let { listOf(EventDay(it, LocalEvents.on(it, ofKind, now))) } ?: LocalEvents.byDay(ofKind, now)
    // One picked day shows whole; the list of days shows the first two weeks, then "Show later
    // events". Searching looks through everything.
    val near = groups.filter { it.day < today.plusDays(LocalEvents.nearDays.toLong()) }
    val shown = if (day != null || showsLater || browse.needle.isNotEmpty() || near.isEmpty()) groups else near
    val count = shown.sumOf { it.events.size }
    val busyDays = LocalEvents.stripDays(today).filter { stripDay -> ofKind.any { it.covers(stripDay) } }.toSet()
    val filters = EventKind.entries.map { item -> FilterItem(item.rawValue, item.label, item.color, scoped.count { it.kind == item }) }

    ScreenScroll(
        title = "Events", section = kind?.label?.uppercase(Locale.US) ?: "THINGS TO DO",
        // "12 EVENTS · 9:14 AM": how many are showing, and when the list was last read.
        status = loaded?.let { LocalEvents.plural(count) + (it.updatedAt?.let { read -> " · ${SpokaneTime.clockWithPeriod(read)}" } ?: "") },
        listState = listState, bottomPadding = bottomPadding,
        onRefresh = {
            ReaderAnalytics.refreshed()
            app.events.refresh()
        },
    ) {
        item(key = "filters") {
            FilterChips(
                allKey = BrowseState.all, allLabel = "All events", total = scoped.size, items = filters, selection = browse.eventKind,
                onSelect = {
                    browse.eventKind = it
                    ReaderAnalytics.filtered("events", it)
                },
            )
        }
        item(key = "strip") {
            DayStrip(today, day, busyDays) { picked ->
                browse.eventDay = picked
                ReaderAnalytics.filtered("events", picked?.toString() ?: "all_days")
            }
        }
        if (loaded == null) {
            items(3, key = { "skeleton-$it" }) { SkeletonRow(Modifier.padding(horizontal = ScreenMargin).padding(top = if (it == 0) 18.dp else 0.dp)) }
        } else {
            if (count == 0) {
                item(key = "empty") {
                    EmptyNote(
                        when {
                            browse.needle.isNotEmpty() || kind != null -> "No events match."
                            day != null -> "Nothing listed for this day."
                            else -> "No events listed right now."
                        },
                        Modifier.padding(horizontal = ScreenMargin),
                    )
                }
            }
            shown.filter { it.events.isNotEmpty() }.forEach { group ->
                item(key = "day/${group.day}") { DayHeading(LocalEvents.heading(group.day, today), group.events.size) }
                items(group.events, key = { "event/${group.day}/${it.id}" }) { event ->
                    EventRow(event, onClick = { app.router.open(event.id, "events") }, modifier = Modifier.padding(horizontal = ScreenMargin))
                }
            }
            if (shown.size < groups.size) {
                item(key = "later") {
                    ActionButton("Show later events", onClick = {
                        showsLater = true
                        ReaderAnalytics.showedLaterEvents(groups.size - shown.size)
                    }, kind = ActionKind.Quiet, modifier = Modifier.padding(horizontal = ScreenMargin).padding(top = 20.dp))
                }
            }
        }
        item(key = "note") {
            Text(
                "Listed from venues’ and organizers’ own pages. Times and prices can change, so check the event’s page before you go.",
                style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.4f), color = colors.secondary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin).padding(top = 20.dp),
            )
        }
    }
}

/** "SATURDAY, NOVEMBER 21 … 6 EVENTS" over a day's events. */
@Composable
fun DayHeading(title: String, count: Int) {
    Column(Modifier.padding(top = 8.dp)) {
        SubRule(title, trailing = LocalEvents.plural(count))
        Box(Modifier.padding(top = 18.dp))
    }
}

/** The next two weeks, a day per cell. Tapping one shows only that day; tapping it again shows them all. */
@Composable
private fun DayStrip(today: LocalDate, selection: LocalDate?, busyDays: Set<LocalDate>, onSelect: (LocalDate?) -> Unit) {
    val colors = SpokaneTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LocalEvents.stripDays(today).forEach { day ->
            val isSelected = selection == day
            val isToday = day == today
            val isBusy = day in busyDays
            val start = day.atStartOfDay(SpokaneTime.zone).toInstant()
            Column(
                Modifier.width(46.dp).heightIn(min = 44.dp)
                    .plainClickable(role = Role.Tab) { onSelect(if (isSelected) null else day) }
                    .clearAndSetSemantics {
                        contentDescription = SpokaneTime.weekdayDate(start) + if (isToday) ", today" else ""
                        stateDescription = if (isBusy) "Has events" else "Nothing listed"
                        selected = isSelected
                        role = Role.Tab
                        onClick { onSelect(if (isSelected) null else day); true }
                    },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(SpokaneTime.weekdayShort(start), style = appFont(Typeface.PlexMono, 10f, tracking = 0.06f), color = if (isToday) colors.ink else colors.secondary, maxLines = 1)
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .then(if (isSelected) Modifier.background(colors.ink) else if (isToday) Modifier.border(1.5.dp, colors.ink, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        day.dayOfMonth.toString(), style = appFont(Typeface.Newsreader(if (isSelected || isToday) 600 else 500), 18f),
                        color = if (isSelected) colors.onInk else if (isBusy) colors.ink else colors.tertiary, maxLines = 1,
                    )
                }
                Box(Modifier.size(4.dp).clip(CircleShape).background(if (isBusy) colors.ink else Color.Transparent))
            }
        }
    }
}

/** An event kind's icon in white on a circle of its color. */
@Composable
fun EventBadge(kind: EventKind, diameter: Dp = 38.dp, iconSize: Dp = 23.dp) {
    Box(Modifier.size(diameter).clip(CircleShape).background(kind.color), contentAlignment = Alignment.Center) {
        Icon(painterResource(kind.icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

/** A timeline row for an event: when and what kind, its name, then where and the price. */
@Composable
fun EventRow(event: LocalEvent, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    // The time as TalkBack should say it; nothing for a date-only listing of one day.
    val spokenTime = when {
        event.isAllDay -> if (event.isMultiDay) "Through ${SpokaneTime.weekdayDate(event.lastDay.atStartOfDay(SpokaneTime.zone).toInstant())}" else ""
        else -> SpokaneTime.clockWithPeriod(event.start) + (event.end?.let { " to ${SpokaneTime.clockWithPeriod(it)}" } ?: "")
    }
    val spoken = listOf(event.kind.label, event.title, event.placeLine, spokenTime).filter { it.isNotEmpty() }.joinToString(". ")
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).plainClickable(onClick = onClick).clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick { onClick(); true }
        },
        horizontalArrangement = Arrangement.spacedBy(TimelineMetrics.railGap),
    ) {
        TimelineRail { EventBadge(event.kind) }
        Column(Modifier.weight(1f).padding(top = 7.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MonoLabel(event.metaLine, maxLines = 1)
            Text(
                event.title, style = appFont(Typeface.Newsreader(500), 19f, tracking = -0.01f, lineHeight = 1.22f), color = colors.ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (event.placeLine.isNotEmpty()) {
                Text(event.placeLine, style = appFont(Typeface.PublicSans(400), 13f), color = colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
