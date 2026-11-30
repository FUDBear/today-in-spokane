package com.tms.spokanenewsalerts.ui.saved

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.AppRouter
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.CloseButton
import com.tms.spokanenewsalerts.design.EmptyNote
import com.tms.spokanenewsalerts.design.FilterChips
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SheetTitle
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.model.BrowseState
import com.tms.spokanenewsalerts.model.NewsAlert
import com.tms.spokanenewsalerts.model.TimelineFeed
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.ScreenScroll
import com.tms.spokanenewsalerts.ui.StatusBarFade
import com.tms.spokanenewsalerts.ui.now.TimelineRow
import com.tms.spokanenewsalerts.ui.now.categoryFilters

/** The stories the reader saved, newest first. Saving needs an account, as on the site. */
@Composable
fun SavedScreen(listState: LazyListState, bottomPadding: Dp) {
    val app = LocalApp.current
    val browse = app.browse
    val router = app.router
    val saved by app.saved.alerts.collectAsStateWithLifecycle()
    val uid by app.saved.uid.collectAsStateWithLifecycle()
    val isChecking by app.accounts.isChecking.collectAsStateWithLifecycle()
    val visible = saved.filter(browse::matches)
    val filters = categoryFilters(saved)

    ScreenScroll(title = "Saved", section = "SAVED${browse.categorySuffix}", status = TimelineFeed.plural(visible.size), listState = listState, bottomPadding = bottomPadding) {
        if (uid == null) {
            item(key = "signed-out") {
                Column(Modifier.padding(horizontal = ScreenMargin)) {
                    EmptyNote("Sign in to save stories and read them later on any device.", Modifier.padding(bottom = 0.dp))
                    ActionButton("Sign in or create an account", onClick = { router.isSigningIn = true }, kind = ActionKind.Filled, enabled = !isChecking)
                }
            }
        } else {
            item(key = "filters") {
                FilterChips(
                    allKey = BrowseState.all, allLabel = "All alerts", total = saved.size, items = filters,
                    selection = browse.category,
                    onSelect = {
                        browse.category = it
                        ReaderAnalytics.filtered("saved", it)
                    },
                )
            }
            if (visible.isEmpty()) {
                item(key = "empty") {
                    EmptyNote(if (browse.isFilteringAlerts) "Nothing saved in this category yet." else "Nothing saved yet.", Modifier.padding(horizontal = ScreenMargin))
                }
            } else {
                item(key = "gap") { Box(Modifier.padding(top = 18.dp)) }
                items(visible, key = { it.id }) { alert ->
                    TimelineRow(alert, isSaved = true, onClick = { router.open(alert.id, "saved") }, modifier = Modifier.padding(horizontal = ScreenMargin))
                }
            }
        }
    }
}

/**
 * The stories in a tapped summary notification ("Spokane this morning"), top first. Each opens its
 * story, as in the timeline. Draws over the Now tab; back closes it.
 */
@Composable
fun SummaryScreen(summary: AppRouter.Summary, onClose: () -> Unit) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val savedAlerts by app.saved.alerts.collectAsStateWithLifecycle()
    var alerts by remember(summary) { mutableStateOf<List<NewsAlert>?>(null) }
    LaunchedEffect(summary) { alerts = summary.alertIds.mapNotNull { app.alerts.alert(it) } }

    Box(Modifier.fillMaxSize().background(colors.paper)) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = top + 8.dp, bottom = bottom + 32.dp)) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = ScreenMargin)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MonoLabel("SUMMARY", modifier = Modifier.weight(1f))
                        CloseButton(onClose)
                    }
                    SheetTitle(summary.title)
                    Rule(Modifier.padding(top = 12.dp, bottom = 18.dp), color = colors.ink, thickness = 2.dp)
                }
            }
            val found = alerts
            when {
                found == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.secondary, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    }
                }
                found.isEmpty() -> item(key = "empty") { EmptyNote("These stories are no longer available.", Modifier.padding(horizontal = ScreenMargin)) }
                else -> items(found, key = { it.id }) { alert ->
                    TimelineRow(
                        alert, isSaved = savedAlerts.any { it.id == alert.id }, onClick = { app.router.open(alert.id, "notification") },
                        modifier = Modifier.padding(horizontal = ScreenMargin),
                    )
                }
            }
        }
        StatusBarFade()
    }
}
