package com.tms.spokanenewsalerts.ui.roads

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.ActionRow
import com.tms.spokanenewsalerts.design.CloseButton
import com.tms.spokanenewsalerts.design.EmptyNote
import com.tms.spokanenewsalerts.design.FilterChips
import com.tms.spokanenewsalerts.design.FilterItem
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.PaperSheet
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.color
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.BrowseState
import com.tms.spokanenewsalerts.model.ErrorReport
import com.tms.spokanenewsalerts.model.RoadAlert
import com.tms.spokanenewsalerts.model.RoadPin
import com.tms.spokanenewsalerts.model.RoadsReport
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.ScreenScroll
import com.tms.spokanenewsalerts.ui.now.SkeletonRow
import com.tms.spokanenewsalerts.ui.report.ReportErrorSheet
import com.tms.spokanenewsalerts.ui.story.openInMaps
import kotlinx.coroutines.delay

/** Rows before the closures in the list (brand bar, masthead, sub-rule, filters), for scrolling to one. */
private const val HEADER_ITEMS = 4

/**
 * Road work and closures from WSDOT and the local governments, newest first. The pin map at the
 * top (iOS `RoadsMapCard`) needs a Maps key (docs/SETUP.md §6); until then each closure's detail
 * offers Open in Maps.
 */
@Composable
fun RoadsScreen(listState: LazyListState, bottomPadding: Dp) {
    val app = LocalApp.current
    val browse = app.browse
    val router = app.router
    val report by app.roads.report.collectAsStateWithLifecycle()
    // The closure whose detail is open (RoadDetail on the site).
    var opened by remember { mutableStateOf<RoadAlert?>(null) }
    var isReporting by remember { mutableStateOf<RoadAlert?>(null) }

    val all = report?.alerts.orEmpty()
    val visible = all.filter { (browse.roadSource == BrowseState.all || it.source.rawValue == browse.roadSource) && it.matches(browse.needle) }
    val filters = RoadAlert.Source.entries.map { source -> FilterItem(source.rawValue, source.filterLabel, source.color, all.count { it.source == source }) }

    // One closure from a tapped notification opens its detail; several scroll the list to the
    // first. Closures that have since been cleared are skipped; if none are left, just the list.
    val request = router.roads
    LaunchedEffect(request, report != null) {
        val loaded = report ?: return@LaunchedEffect
        if (request == null) return@LaunchedEffect
        router.roads = null
        when (val target = loaded.target(request.roadIds)) {
            is RoadsReport.Target.Detail -> opened = target.alert
            is RoadsReport.Target.ListAt -> {
                // Make sure the source filter or a search isn't hiding it.
                browse.roadSource = BrowseState.all
                loaded.alerts.firstOrNull { it.id == target.id }?.let { if (!it.matches(browse.needle)) browse.endSearch() }
                // After the tab has slid in and the rows are laid out.
                delay(400)
                val index = loaded.alerts.indexOfFirst { it.id == target.id }
                if (index >= 0) listState.animateScrollToItem(HEADER_ITEMS + index)
            }
            RoadsReport.Target.None -> Unit
        }
    }

    ScreenScroll(
        title = "Roads", section = "ROAD WORK & CLOSURES", status = report?.statusLine(visible.size), listState = listState, bottomPadding = bottomPadding,
        onRefresh = {
            ReaderAnalytics.refreshed()
            app.roads.refresh()
        },
    ) {
        item(key = "filters") {
            FilterChips(
                allKey = BrowseState.all, allLabel = "All roads", total = all.size, items = filters,
                selection = browse.roadSource,
                onSelect = {
                    browse.roadSource = it
                    ReaderAnalytics.filtered("roads", it)
                },
            )
        }
        when {
            report == null -> items(4, key = { "skeleton-$it" }) { SkeletonRow(Modifier.padding(horizontal = ScreenMargin).padding(top = if (it == 0) 18.dp else 0.dp)) }
            visible.isEmpty() -> item(key = "empty") {
                EmptyNote(
                    if (browse.needle.isEmpty() && browse.roadSource == BrowseState.all) "No road work reported around Spokane." else "No road alerts match.",
                    Modifier.padding(horizontal = ScreenMargin),
                )
            }
            else -> items(visible, key = { it.id }) { alert -> RoadRow(alert, onClick = { opened = alert }, modifier = Modifier.padding(horizontal = ScreenMargin)) }
        }
    }

    opened?.let { alert ->
        PaperSheet(onDismiss = { opened = null }) {
            RoadDetail(alert, onClose = { opened = null }, onReport = {
                opened = null
                isReporting = alert
            })
        }
    }
    isReporting?.let { alert ->
        PaperSheet(onDismiss = { isReporting = null }) { ReportErrorSheet(ErrorReport.road(alert), onDismiss = { isReporting = null }) }
    }
}

@Composable
private fun SourceLine(alert: RoadAlert, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(alert.source.color))
        MonoLabel(alert.sourceLine)
    }
}

@Composable
internal fun RoadRow(alert: RoadAlert, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SpokaneTheme.colors
    Column(modifier.fillMaxWidth().plainClickable(onClick = onClick).semantics(mergeDescendants = true) { }) {
        Column(Modifier.padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (alert.metaLine.isNotEmpty()) MonoLabel(alert.metaLine, color = alert.impact.color(colors))
            alert.title?.let { Text(it, style = appFont(Typeface.Newsreader(600), 19f, tracking = -0.01f, lineHeight = 1.22f), color = colors.ink) }
            // Notices run long (WSDOT's especially), so they're set as body text, not headlines.
            Text(
                alert.text, style = appFont(Typeface.PublicSans(if (alert.title == null) 500 else 400), 15f, lineHeight = 1.45f),
                color = if (alert.title == null) colors.ink else colors.body,
            )
            alert.context?.let { Text(it, style = appFont(Typeface.PublicSans(400), 14f, lineHeight = 1.4f), color = colors.secondary) }
            SourceLine(alert, Modifier.padding(top = 2.dp))
        }
        Rule()
    }
}

/**
 * One closure: impact line, the agency's heading, the notice, Open in Maps / View notice, and
 * Report error (RoadDetail on the site).
 */
@Composable
internal fun RoadDetail(alert: RoadAlert, onClose: () -> Unit, onReport: () -> Unit) {
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(alert.id) { ReaderAnalytics.openedRoad(alert) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = ScreenMargin).padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (alert.metaLine.isNotEmpty()) MonoLabel(alert.metaLine, color = alert.impact.color(colors)) }
            CloseButton(onClose)
        }
        alert.title?.let { Text(it, style = appFont(Typeface.PublicSans(600), 14f), color = colors.secondary) }
        Text(
            alert.text, style = appFont(Typeface.Newsreader(600), 24f, tracking = -0.015f, lineHeight = 1.2f), color = colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        alert.context?.let { Text(it, style = appFont(Typeface.PublicSans(400), 16f, lineHeight = 1.5f), color = colors.body) }
        SourceLine(alert)
        val location = alert.location
        val url = alert.url
        if (location != null || url != null) {
            ActionRow {
                if (location != null) {
                    ActionButton(
                        "Open in Maps", onClick = { openInMaps(context, location, RoadPin(location, listOf(alert)).mapsQuery) },
                        kind = ActionKind.Outlined, modifier = Modifier.weight(1f),
                    )
                }
                if (url != null) {
                    ActionButton("View notice", onClick = { runCatching { uriHandler.openUri(url) } }, kind = ActionKind.Quiet, modifier = Modifier.weight(1f))
                }
            }
        }
        ActionButton("Report error", onClick = onReport, kind = ActionKind.Quiet, icon = R.drawable.ic_ui_flag)
    }
}
