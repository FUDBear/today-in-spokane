package com.tms.spokanenewsalerts.ui.story

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.ActionRow
import com.tms.spokanenewsalerts.design.CategoryBadge
import com.tms.spokanenewsalerts.design.EmptyNote
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.PaperSheet
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.accent
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.icon
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.ErrorReport
import com.tms.spokanenewsalerts.model.Forecast
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.SchoolLunch
import com.tms.spokanenewsalerts.model.TrafficFlow
import com.tms.spokanenewsalerts.model.RoadAlert
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.StatusBarFade
import com.tms.spokanenewsalerts.ui.now.TagPill
import com.tms.spokanenewsalerts.ui.report.ReportErrorSheet

/** Opens the phone's maps app at a spot (the in-app map waits for a Maps key, docs/SETUP.md §6). */
fun openInMaps(context: Context, location: RoadAlert.Location, label: String) {
    val uri = Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}(${Uri.encode(label)})")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onSuccess { ReaderAnalytics.followedLink("map", "geo:") }
}

/** One story, opened from the timeline, Saved, a summary or a notification. Draws over the tabs; back closes it. */
@Composable
fun StoryScreen(alertId: String, onBack: () -> Unit) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val timeline by app.alerts.timeline.collectAsStateWithLifecycle()
    val savedAlerts by app.saved.alerts.collectAsStateWithLifecycle()
    var fetched by remember(alertId) { mutableStateOf<NewsAlert?>(null) }
    var isMissing by remember(alertId) { mutableStateOf(false) }
    // The last copy shown, so the page stays put if the alert leaves the timeline while it's open
    // (a school event whose school was just dropped).
    var shown by remember(alertId) { mutableStateOf<NewsAlert?>(null) }
    // The live copy when the alert is on the timeline, then the saved copy, then whatever a deep link had to fetch.
    val alert = timeline.loadedAlerts.firstOrNull { it.id == alertId } ?: savedAlerts.firstOrNull { it.id == alertId } ?: fetched ?: shown
    LaunchedEffect(alert) { if (alert != null) shown = alert }
    LaunchedEffect(alertId) {
        val found = alert ?: app.alerts.alert(alertId).also {
            fetched = it
            isMissing = it == null
        }
        found?.let { ReaderAnalytics.openedStory(it, app.router.openedFrom(alertId)) }
    }

    Box(Modifier.fillMaxSize().background(colors.paper)) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = top + 52.dp, bottom = bottom + 32.dp).padding(horizontal = ScreenMargin),
        ) {
            when {
                alert != null -> StoryContent(alert)
                isMissing -> EmptyNote("This alert is no longer available.")
                else -> Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.secondary, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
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
}

@Composable
private fun StoryContent(alert: NewsAlert) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val savedAlerts by app.saved.alerts.collectAsStateWithLifecycle()
    val uid by app.saved.uid.collectAsStateWithLifecycle()
    val isSaved = savedAlerts.any { it.id == alert.id }
    var isReporting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryBadge(alert.category, diameter = 28.dp, iconSize = 18.dp, icon = alert.icon)
            MonoLabel(alert.metaLine(), color = if (alert.isBreaking) colors.accent else colors.secondary, modifier = Modifier.weight(1f, fill = false))
            alert.tag?.takeIf { it.showsPill }?.let { TagPill(it) }
        }
        // The morning forecast has a page of its own: "Rain likely", the numbers, then the Weather Service's text.
        val forecast = alert.forecast
        Text(
            forecast?.short ?: alert.title, style = appFont(Typeface.Newsreader(600), 26f, tracking = -0.015f, lineHeight = 1.15f), color = colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        alert.location?.let { Text(it, style = appFont(Typeface.PublicSans(600), 14f), color = colors.secondary) }
        if (forecast != null) {
            ForecastDetail(forecast)
        } else if (alert.summary.isNotEmpty()) {
            Text(alert.summary, style = appFont(Typeface.PublicSans(400), 16f, lineHeight = 1.55f), color = colors.body)
        }
        // Placed fire and traffic stories: the spot in the phone's maps app.
        val coordinate = alert.coordinate
        if (alert.showsMap && coordinate != null) {
            ActionButton("Open in Maps", onClick = { openInMaps(context, coordinate, alert.location ?: alert.label) }, kind = ActionKind.Quiet)
        }
        // A whole-street scanner report: say why there is no exact spot (the highlighted street map waits for a Maps key).
        // A slowdown's stretch has no caption until that map can show it.
        if (alert.showsStreet && alert.tag != NewsAlert.Tag.FLOW) {
            Text("The exact spot wasn't given, only the street.", style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.4f), color = colors.secondary)
        }
        // NWS alerts, freeway slowdowns and school lunches name where they come from.
        val credit = when (alert.tag) {
            NewsAlert.Tag.NWS -> "ISSUED BY" to "National Weather Service"
            NewsAlert.Tag.FLOW -> "SOURCE" to TrafficFlow.source
            NewsAlert.Tag.LUNCH -> "MENU FROM" to SchoolLunch.source
            NewsAlert.Tag.FORECAST -> "FORECAST FROM" to (forecast?.sender ?: Forecast.source)
            else -> null
        }
        if (credit != null) {
            Column(Modifier.fillMaxWidth()) {
                Rule()
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MonoLabel(credit.first)
                    Text(credit.second, style = appFont(Typeface.PublicSans(600), 15f), color = colors.ink)
                }
                Rule()
            }
        }
        Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // A school lunch links to the district's menus page (a saved one has lost the address).
            val menus = alert.sourceURL
            if (alert.tag == NewsAlert.Tag.LUNCH && menus != null) {
                ActionButton("All menus", onClick = { runCatching { uriHandler.openUri(menus) } }, kind = ActionKind.Filled)
            }
            // The forecast links to the Weather Service's page. It is the same address as the weather
            // in the conditions line, so it is counted here, by name, and opened directly.
            val fullForecast = forecast?.url
            if (fullForecast != null) {
                ActionButton("Full forecast", onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, fullForecast.toUri())) }
                        .onSuccess { ReaderAnalytics.followedLink("full_forecast", fullForecast) }
                }, kind = ActionKind.Filled)
            }
            ActionButton(
                if (isSaved) "Saved" else "Save",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (uid != null) {
                        app.saved.toggle(alert)
                    } else {
                        // Saving needs an account (as on the site): sign in, then it's saved.
                        app.saved.pendingSave = alert
                        app.router.isSigningIn = true
                        ReaderAnalytics.promptedSignIn("save", alert)
                    }
                },
                kind = ActionKind.Outlined, icon = if (isSaved) R.drawable.ic_tab_saved_fill else R.drawable.ic_tab_saved,
            )
            // School events: no Share (the link works only for readers who picked the school) and no
            // Report error (the calendar is the school's own); a small link to change schools instead.
            if (alert.tag == NewsAlert.Tag.SCHOOL) {
                Row(
                    Modifier.heightIn(min = 44.dp).plainClickable { app.router.isPickingSchools = true },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(painterResource(AlertCategory.SCHOOLS.icon), contentDescription = null, tint = colors.secondary, modifier = Modifier.size(14.dp))
                    Text("Change schools", style = appFont(Typeface.PublicSans(600), 14f), color = colors.secondary)
                }
            } else {
                ActionRow {
                    // The story on the website, as the site's own Share does.
                    ActionButton("Share", onClick = { share(context, alert) }, kind = ActionKind.Quiet, modifier = Modifier.weight(1f))
                    // Final scores, school lunches and the forecast: no Report error (they are ESPN's, the district's and the Weather Service's, as on the site).
                    if (alert.tag != NewsAlert.Tag.SCORE && alert.tag != NewsAlert.Tag.LUNCH && alert.tag != NewsAlert.Tag.FORECAST) {
                        ActionButton("Report error", onClick = { isReporting = true }, kind = ActionKind.Quiet, icon = R.drawable.ic_ui_flag, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (alert.tag == NewsAlert.Tag.FORECAST) {
                Text("Posted every morning at 6:00 AM. Turn it off in Settings.", style = appFont(Typeface.PublicSans(400), 13f, lineHeight = 1.4f), color = colors.secondary)
            }
        }
    }
    if (isReporting) {
        PaperSheet(onDismiss = { isReporting = false }) { ReportErrorSheet(ErrorReport.story(alert), onDismiss = { isReporting = false }) }
    }
}

private fun share(context: Context, alert: NewsAlert) {
    val url = Uri.parse(Backend.siteURL).buildUpon()
        .appendQueryParameter("day", alert.day ?: Backend.dayID(alert.time))
        .appendQueryParameter("alert", alert.id)
        .build().toString()
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, alert.label)
        .putExtra(Intent.EXTRA_TEXT, "${alert.title}\n$url")
    runCatching { context.startActivity(Intent.createChooser(send, null)) }.onSuccess { ReaderAnalytics.shared(alert) }
}
