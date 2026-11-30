package com.tms.spokanenewsalerts.ui.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.data.AskModel
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.PaperSheet
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.SubRule
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.AskPlan
import com.tms.spokanenewsalerts.model.AskSearch
import com.tms.spokanenewsalerts.model.ErrorReport
import com.tms.spokanenewsalerts.model.LocalEvents
import com.tms.spokanenewsalerts.model.ReaderEvents
import com.tms.spokanenewsalerts.model.RoadAlert
import com.tms.spokanenewsalerts.model.SpokaneTime
import com.tms.spokanenewsalerts.model.TimelineFeed
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.StatusBarFade
import com.tms.spokanenewsalerts.ui.events.DayHeading
import com.tms.spokanenewsalerts.ui.events.EventRow
import com.tms.spokanenewsalerts.ui.now.SkeletonRow
import com.tms.spokanenewsalerts.ui.now.TimelineRow
import com.tms.spokanenewsalerts.ui.report.ReportErrorSheet
import com.tms.spokanenewsalerts.ui.roads.RoadDetail
import com.tms.spokanenewsalerts.ui.roads.RoadRow
import java.time.Instant

/**
 * The answer to a plain-sentence question ("I saw police on highway 2, whats going on?").
 *
 * A language model reads the question ([AskModel]: on this phone when it can, Gemini when it can't)
 * and says what it is asking for. The screen says that back in plain words, then lists what the app
 * itself has: events, alerts and road closures. The model writes none of it. Draws over the tabs; back
 * closes it. (iOS `AskView`.)
 */
@Composable
fun AskScreen(question: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val timeline by app.alerts.timeline.collectAsStateWithLifecycle()
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val report by app.roads.report.collectAsStateWithLifecycle()
    val loadedEvents by app.events.events.collectAsStateWithLifecycle()
    val savedAlerts by app.saved.alerts.collectAsStateWithLifecycle()
    val savedIds = remember(savedAlerts) { savedAlerts.map { it.id }.toSet() }

    // Null while the question is being read.
    var reading by remember(question) { mutableStateOf<AskModel.Reading?>(null) }
    var openedRoad by remember { mutableStateOf<RoadAlert?>(null) }
    var reportingRoad by remember { mutableStateOf<RoadAlert?>(null) }
    val now = remember(question, reading) { Instant.now() }

    // The alerts the reader's Settings let into the feed, as on Now.
    val alerts = timeline.loadedAlerts.filter(prefs::wants)
    val roads = report?.alerts.orEmpty()

    LaunchedEffect(question) {
        // The listings a question can be about, read as each tab would read them.
        app.events.start()
        app.roads.start()
        val read = app.ask.read(question)
        reading = read
        val found = AskSearch.results(
            read.plan, app.alerts.timeline.value.loadedAlerts.filter(app.prefs.prefs.value::wants), app.roads.report.value?.alerts.orEmpty(), Instant.now(),
            events = app.events.events.value?.events.orEmpty(),
        )
        ReaderAnalytics.asked(
            ReaderEvents.cleanSearch(question), read.engine.rawValue, read.plan.topics.joinToString(",") { it.rawValue }, read.plan.days.rawValue, found.count,
        )
    }

    Box(Modifier.fillMaxSize().background(colors.paper)) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val read = reading
        val results = read?.let { AskSearch.results(it.plan, alerts, roads, now, events = loadedEvents?.events.orEmpty()) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + 52.dp, bottom = bottom + 32.dp)) {
            item(key = "question") {
                Column(Modifier.padding(horizontal = ScreenMargin)) {
                    MonoLabel("YOU ASKED")
                    Text(
                        question, style = appFont(Typeface.Newsreader(600), 26f, tracking = -0.015f, lineHeight = 1.15f), color = colors.ink,
                        modifier = Modifier.padding(top = 10.dp).semantics { heading() },
                    )
                }
            }
            if (read == null || results == null) {
                item(key = "reading") {
                    Row(
                        Modifier.padding(horizontal = ScreenMargin).padding(top = 22.dp, bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = colors.secondary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            if (app.ask.readsOnDevice == true) "Reading your question on this phone…" else "Reading your question…",
                            style = appFont(Typeface.PublicSans(400), 15f), color = colors.secondary,
                        )
                    }
                }
                items(3, key = { "reading-skeleton-$it" }) { SkeletonRow(Modifier.padding(horizontal = ScreenMargin)) }
            } else {
                val plan = read.plan
                val words = plan.keywords.joinToString(", ") { "“$it”" }
                val isLoadingEvents = AskPlan.Topic.EVENTS in plan.topics && loadedEvents == null
                val isLoadingRoads = AskPlan.Topic.ROADS in plan.topics && report == null
                // "LOOKED FOR": how the question was read, so a wrong reading is plain to see.
                item(key = "looked-for") {
                    Column(Modifier.padding(horizontal = ScreenMargin).padding(top = 16.dp)) {
                        Rule()
                        Column(Modifier.padding(vertical = 12.dp).semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            MonoLabel("LOOKED FOR")
                            Text(plan.summary(now), style = appFont(Typeface.PublicSans(600), 15f, lineHeight = 1.35f), color = colors.ink)
                        }
                        Rule()
                    }
                }
                if (results.isEmpty && !isLoadingEvents && !isLoadingRoads) {
                    item(key = "nothing") {
                        Column(Modifier.padding(horizontal = ScreenMargin)) {
                            // EmptyNote's serif line, with the hint close under it.
                            Text(
                                "Nothing listed right now matches.", style = appFont(Typeface.Newsreader(500), 22f, lineHeight = 1.25f),
                                color = colors.secondary, modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                            )
                            Text(
                                "Try it another way, or search for one word: a road, a place or a name.",
                                style = appFont(Typeface.PublicSans(400), 14f, lineHeight = 1.4f), color = colors.secondary,
                                modifier = Modifier.padding(top = 10.dp, bottom = 16.dp),
                            )
                        }
                    }
                }
                if (isLoadingEvents) {
                    items(3, key = { "events-skeleton-$it" }) { SkeletonRow(Modifier.padding(horizontal = ScreenMargin).padding(top = if (it == 0) 18.dp else 0.dp)) }
                } else if (results.events.isNotEmpty()) {
                    if (results.eventsMissedWords) {
                        item(key = "events-missed") { Note("No listing mentions $words. These fit the rest of your question.", Modifier.padding(horizontal = ScreenMargin)) }
                    }
                    // Under the first day asked about: a festival that began Thursday answers a
                    // question about the weekend under Saturday, not under today.
                    val today = SpokaneTime.localDate(now)
                    LocalEvents.byDay(results.events, now, from = plan.days(now)?.start).forEach { group ->
                        item(key = "event-day/${group.day}") { DayHeading(LocalEvents.heading(group.day, today), group.events.size) }
                        items(group.events, key = { "event/${group.day}/${it.id}" }) { event ->
                            EventRow(event, onClick = { app.router.open(event.id, "ask") }, modifier = Modifier.padding(horizontal = ScreenMargin))
                        }
                    }
                }
                if (results.stories.isNotEmpty()) {
                    item(key = "alerts-heading") {
                        Column(Modifier.padding(top = 8.dp)) {
                            if (results.storiesMissedWords) {
                                Note("No alert mentions $words. These are the latest of that kind.", Modifier.padding(horizontal = ScreenMargin).padding(bottom = 6.dp))
                            }
                            SubRule("ALERTS", trailing = TimelineFeed.plural(results.stories.size))
                            Box(Modifier.padding(top = 18.dp))
                        }
                    }
                    items(results.stories, key = { "alert/${it.id}" }) { alert ->
                        TimelineRow(alert, isSaved = alert.id in savedIds, onClick = { app.router.open(alert.id, "ask") }, modifier = Modifier.padding(horizontal = ScreenMargin))
                    }
                }
                if (isLoadingRoads) {
                    items(2, key = { "roads-skeleton-$it" }) { SkeletonRow(Modifier.padding(horizontal = ScreenMargin)) }
                } else if (results.roads.isNotEmpty()) {
                    item(key = "roads-heading") {
                        SubRule(
                            "ROAD CLOSURES", Modifier.padding(top = 8.dp),
                            trailing = "${results.roads.size} ${if (results.roads.size == 1) "CLOSURE" else "CLOSURES"}",
                        )
                    }
                    items(results.roads, key = { "road/${it.id}" }) { road ->
                        RoadRow(road, onClick = { openedRoad = road }, modifier = Modifier.padding(horizontal = ScreenMargin))
                    }
                }
                // Last, where the question went, said plainly: on the phone, to Google, or nowhere.
                item(key = "read-by") {
                    Text(
                        app.ask.noteAfterAsking(read), style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.4f), color = colors.secondary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenMargin).padding(top = 24.dp),
                    )
                }
            }
        }
        // The timeline's soft fade under the status bar and back button, not a hard edge.
        StatusBarFade()
        Box(
            Modifier.padding(top = top + 2.dp, start = 8.dp).size(44.dp).plainClickable(onClick = onBack).semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_ui_back), contentDescription = null, tint = colors.ink, modifier = Modifier.size(24.dp))
        }
    }

    openedRoad?.let { road ->
        PaperSheet(onDismiss = { openedRoad = null }) {
            RoadDetail(road, onClose = { openedRoad = null }, onReport = {
                openedRoad = null
                reportingRoad = road
            })
        }
    }
    reportingRoad?.let { road ->
        PaperSheet(onDismiss = { reportingRoad = null }) { ReportErrorSheet(ErrorReport.road(road), onDismiss = { reportingRoad = null }) }
    }
}

/** A quiet line of explanation inside the answer. */
@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = appFont(Typeface.PublicSans(400), 14f, lineHeight = 1.4f), color = SpokaneTheme.colors.secondary,
        modifier = modifier.fillMaxWidth().padding(top = 14.dp),
    )
}
