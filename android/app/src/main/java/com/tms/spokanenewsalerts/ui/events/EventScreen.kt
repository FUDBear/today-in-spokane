package com.tms.spokanenewsalerts.ui.events

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.EmptyNote
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.LocalEvent
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.StatusBarFade
import com.tms.spokanenewsalerts.ui.story.openInMaps
import java.time.ZoneOffset
import java.util.Locale

/**
 * One event: what, when and where, the listing's own description, and its page on the site it was
 * listed on. "Add to calendar" hands it to the phone's calendar. Draws over the tabs; back closes
 * it. (iOS `EventDetailView`, without the map, which waits for a Maps key like the story's.)
 */
@Composable
fun EventScreen(eventId: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val loaded by app.events.events.collectAsStateWithLifecycle()
    // The last copy shown, so the page stays put if the event leaves the list while it's open.
    var shown by remember(eventId) { mutableStateOf<LocalEvent?>(null) }
    val event = loaded?.event(eventId) ?: shown
    LaunchedEffect(event) { if (event != null) shown = event }
    LaunchedEffect(eventId) { app.events.start() }   // opened from an answer before the Events tab was
    LaunchedEffect(eventId, event != null) { event?.let { ReaderAnalytics.openedEvent(it) } }

    Box(Modifier.fillMaxSize().background(colors.paper)) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = top + 52.dp, bottom = bottom + 32.dp).padding(horizontal = ScreenMargin),
        ) {
            when {
                event != null -> EventContent(event)
                loaded != null -> EmptyNote("This event is no longer listed.")
                else -> Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.secondary, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
            }
        }
        StatusBarFade()
        Box(
            Modifier.padding(top = top + 2.dp, start = 8.dp).size(44.dp).plainClickable(onClick = onBack).semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_ui_back), contentDescription = null, tint = colors.ink, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun EventContent(event: LocalEvent) {
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EventBadge(event.kind, diameter = 28.dp, iconSize = 18.dp)
            MonoLabel(event.kind.label.uppercase(Locale.US))
        }
        Text(
            event.title, style = appFont(Typeface.Newsreader(600), 26f, tracking = -0.015f, lineHeight = 1.15f), color = colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        Column {
            Rule()
            Fact("WHEN", event.whenLine, note = if (event.timesAreOnItsPage) "times on the event page" else null)
            if (event.whereLines.isNotEmpty()) Fact("WHERE", event.whereLines.joinToString("\n"))
            event.price?.let { Fact("PRICE", it) }
        }
        if (event.details.isNotEmpty()) {
            Text(event.details, style = appFont(Typeface.PublicSans(400), 16f, lineHeight = 1.55f), color = colors.body)
        }
        if (event.source.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MonoLabel("LISTED BY")
                Text(event.source, style = appFont(Typeface.PublicSans(600), 15f), color = colors.ink)
            }
        }
        Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            event.url?.let { url -> ActionButton("Event page", onClick = { runCatching { uriHandler.openUri(url) } }, kind = ActionKind.Filled) }
            ActionButton("Add to calendar", onClick = { addToCalendar(context, event) }, kind = ActionKind.Outlined, icon = R.drawable.ic_tab_events)
            ActionButton("Share", onClick = { share(context, event) }, kind = ActionKind.Quiet)
            event.mapsQuery?.let { query -> ActionButton("Open in Maps", onClick = { openEventInMaps(context, event, query) }, kind = ActionKind.Quiet) }
        }
        Text(
            "Times and prices can change. Check the event’s page before you go.",
            style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.4f), color = colors.secondary,
        )
    }
}

/**
 * "WHEN / Saturday, November 21 · 7:00 PM", with a rule under it. A note follows the value in a
 * lighter color ("· times on the event page").
 */
@Composable
private fun Fact(label: String, value: String, note: String? = null) {
    val colors = SpokaneTheme.colors
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MonoLabel(label)
            Text(
                buildAnnotatedString {
                    append(value)
                    if (note != null) withStyle(SpanStyle(color = colors.secondary)) { append(" · $note") }
                },
                style = appFont(Typeface.PublicSans(600), 15f, lineHeight = 1.35f), color = colors.ink,
            )
        }
        Rule()
    }
}

/**
 * The phone's calendar, with a new entry filled in. It runs outside the app, so the app never asks
 * to read the reader's calendar: the reader looks it over and saves it there.
 */
private fun addToCalendar(context: Context, event: LocalEvent) {
    // The calendar takes an all-day entry as whole days in UTC, ending the morning after its last day.
    val begin = if (event.isAllDay) event.startDay.atStartOfDay(ZoneOffset.UTC).toInstant() else event.start
    val end = if (event.isAllDay) event.lastDay.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant() else event.calendarEnd
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, event.title)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, event.isAllDay)
    if (event.whereLines.isNotEmpty()) intent.putExtra(CalendarContract.Events.EVENT_LOCATION, event.whereLines.joinToString(", "))
    val notes = listOfNotNull(event.details.ifEmpty { null }, event.url).joinToString("\n\n")
    if (notes.isNotEmpty()) intent.putExtra(CalendarContract.Events.DESCRIPTION, notes)
    runCatching { context.startActivity(intent) }.onSuccess { ReaderAnalytics.addedToCalendar(event) }
}

/** The event on the website, as a story's Share sends the story there. */
private fun share(context: Context, event: LocalEvent) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, event.title)
        .putExtra(Intent.EXTRA_TEXT, "${event.title}\n${event.siteURL}")
    runCatching { context.startActivity(Intent.createChooser(send, null)) }.onSuccess { ReaderAnalytics.sharedEvent(event) }
}

/** The spot when the listing has one, else a search for the venue and its street address. */
private fun openEventInMaps(context: Context, event: LocalEvent, query: String) {
    val location = event.location
    if (location != null) {
        openInMaps(context, location, query)
    } else {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(query)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onSuccess { ReaderAnalytics.followedLink("map", "geo:") }
    }
}
