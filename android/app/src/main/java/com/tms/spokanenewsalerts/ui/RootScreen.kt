package com.tms.spokanenewsalerts.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.AppContainer
import com.tms.spokanenewsalerts.AppTab
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.design.PaperSheet
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.TabBar
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.AppTheme
import com.tms.spokanenewsalerts.model.AskPlan
import com.tms.spokanenewsalerts.model.ReaderEvents
import com.tms.spokanenewsalerts.push.NotificationAuthorization
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.LocalEvents
import com.tms.spokanenewsalerts.model.SchoolTimeline
import com.tms.spokanenewsalerts.ui.ask.AskScreen
import com.tms.spokanenewsalerts.ui.events.EventScreen
import com.tms.spokanenewsalerts.ui.events.EventsScreen
import com.tms.spokanenewsalerts.ui.now.NowScreen
import com.tms.spokanenewsalerts.ui.roads.RoadsScreen
import com.tms.spokanenewsalerts.ui.saved.SavedScreen
import com.tms.spokanenewsalerts.ui.saved.SummaryScreen
import com.tms.spokanenewsalerts.ui.schools.SchoolPickerSheet
import com.tms.spokanenewsalerts.ui.settings.SettingsScreen
import com.tms.spokanenewsalerts.ui.signin.SignInSheet
import com.tms.spokanenewsalerts.ui.story.StoryScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/** The app's dependencies, for every screen (the iOS app's `.environment(...)` objects). */
val LocalApp = staticCompositionLocalOf<AppContainer> { error("AppContainer is not provided") }

/** Whether this app's appearance is dark: the reader's choice in Settings, or the phone's. */
@Composable
fun isAppInDarkTheme(app: AppContainer): Boolean {
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    return when (prefs.appTheme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        AppTheme.SYSTEM -> isSystemInDarkTheme()
    }
}

/** The tabs, the story stack above them, and the sheets (iOS `RootView`). */
@Composable
fun RootScreen(app: AppContainer) {
    val opener = LocalUriHandler.current
    // Every link the app opens goes through here, so links to other sites are counted in one place.
    val counted = remember(opener) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (!ReaderEvents.isOwnSite(uri)) {
                    val notices = app.roads.report.value?.alerts.orEmpty().mapNotNull { it.url }
                    ReaderAnalytics.followedLink(ReaderEvents.linkKind(uri, app.alerts.conditions.value, notices, app.alerts.lunchURL), uri)
                }
                opener.openUri(uri)
            }
        }
    }
    CompositionLocalProvider(LocalApp provides app, LocalUriHandler provides counted) {
        SpokaneTheme(darkTheme = isAppInDarkTheme(app)) { Root() }
    }
}

@Composable
private fun Root() {
    val app = LocalApp.current
    val router = app.router
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val account by app.accounts.account.collectAsStateWithLifecycle()
    val schoolList by app.schools.schools.collectAsStateWithLifecycle()
    val schoolEvents by app.schools.events.collectAsStateWithLifecycle()

    // Each tab keeps its scroll position across tab switches.
    val listStates = AppTab.entries.associateWith { rememberLazyListState() }
    var tabBarHeight by remember { mutableIntStateOf(0) }
    val bottomPadding = with(density) { tabBarHeight.toDp() }
    // The system's "remove animations" setting: tabs fade instead of sliding.
    val reduceMotion = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }

    LaunchedEffect(Unit) {
        app.accounts.start()
        app.alerts.start()
        app.push.refreshAuthorization()
    }
    // Ticks each minute, so a school event joins the timeline once its 6 AM has come.
    var minute by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            minute = Instant.now()
        }
    }
    LaunchedEffect(prefs.schools, schoolEvents, schoolList, minute) {
        val names = schoolList.orEmpty().associate { it.id to it.name }
        app.alerts.setSchoolEntries(SchoolTimeline.entriesByDay(prefs.schools, schoolEvents, names, Instant.now()))
    }
    LaunchedEffect(prefs.lunch) { app.lunchLevelChanged() }
    LaunchedEffect(router.tab) {
        ReaderAnalytics.viewedTab(router.tab.key, router.tab.label)
        // Each tab's data is read the first time it is opened, as on the website. The school list is
        // needed for Settings (the picked schools' names).
        when (router.tab) {
            AppTab.Roads -> app.roads.start()
            AppTab.Events -> app.events.start()
            AppTab.Settings -> app.schools.start(prefs.schools)
            else -> Unit
        }
    }
    // A search is counted once the reader stops typing; words that could identify a person never are.
    LaunchedEffect(app.browse.query) {
        delay(ReaderEvents.searchPauseMillis)
        ReaderEvents.cleanSearch(app.browse.query)?.let { ReaderAnalytics.searched(it, router.tab.key) }
    }
    val authorization by app.push.authorization.collectAsStateWithLifecycle()
    val nearMeOn = app.pushPreferences.value.nearMe.isOn
    LaunchedEffect(account?.uid, prefs, authorization, nearMeOn) {
        ReaderAnalytics.setReader(
            mapOf(
                "signed_in" to ReaderEvents.yesNo(account != null),
                "theme" to prefs.appTheme.rawValue,
                "hidden_categories" to (AlertCategory.entries.size - prefs.shownCategoryCount).toString(),
                "schools_picked" to prefs.schools.size.toString(),
                "school_lunch" to prefs.lunchLevel.rawValue,
                "morning_forecast" to ReaderEvents.onOff(prefs.forecast),
                "notifications" to ReaderEvents.onOff(authorization == NotificationAuthorization.Authorized),
                "near_me" to ReaderEvents.onOff(nearMeOn),
            ),
        )
    }
    LaunchedEffect(router.isPickingSchools) { if (router.isPickingSchools) app.schools.start(prefs.schools) }
    LaunchedEffect(prefs.schools) {
        // Picks change on this phone or arrive from the website. Picked schools' events go into the
        // timeline, so their calendars are read from launch.
        if (prefs.schools.isEmpty()) app.schools.watch(prefs.schools) else app.schools.start(prefs.schools)
    }
    LaunchedEffect(account?.uid) {
        // Saved stories and Settings follow the signed-in account, as on the website.
        app.saved.bind(account?.uid)
        app.prefs.bind(account?.uid)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        app.alerts.rolloverIfNeeded()
        app.push.refreshAuthorization()
        // "Near me" from the phone's location: re-read it each time the app opens.
        scope.launch { app.refreshNearMeLocation() }
    }

    BackHandler(enabled = router.path.isNotEmpty() || router.summary != null || router.tab != AppTab.Now) { router.back() }

    Box(Modifier.fillMaxSize().background(colors.paper)) {
        // The new tab slides in from the side it sits on in the tab bar; the old one slides out.
        AnimatedContent(
            targetState = router.tab,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                } else {
                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    slideInHorizontally(tween(340)) { it * direction } togetherWith slideOutHorizontally(tween(340)) { -it * direction }
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "tab",
        ) { tab ->
            val listState = listStates.getValue(tab)
            when (tab) {
                AppTab.Now -> NowScreen(listState, bottomPadding)
                AppTab.Roads -> RoadsScreen(listState, bottomPadding)
                AppTab.Events -> EventsScreen(listState, bottomPadding)
                AppTab.Saved -> SavedScreen(listState, bottomPadding)
                AppTab.Settings -> SettingsScreen(listState, bottomPadding)
            }
        }
        StatusBarFade(Modifier.align(Alignment.TopCenter))
        TabBar(
            selection = router.tab, onSelect = { router.tab = it },
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { tabBarHeight = it.height },
        )

        // A tapped summary notification's stories, over the tabs.
        AnimatedVisibility(router.summary != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            var last by remember { mutableStateOf(router.summary) }
            router.summary?.let { last = it }
            last?.let { SummaryScreen(it, onClose = { router.summary = null }) }
        }
        // An asked question's answer (Ask), under any story opened from it.
        val asked = router.path.lastOrNull { it.startsWith(AskPlan.idPrefix) }?.removePrefix(AskPlan.idPrefix)
        AnimatedVisibility(
            asked != null,
            enter = if (reduceMotion) fadeIn(tween(200)) else slideInHorizontally(tween(300)) { it },
            exit = if (reduceMotion) fadeOut(tween(200)) else slideOutHorizontally(tween(300)) { it },
        ) {
            var last by remember { mutableStateOf(asked) }
            asked?.let { last = it }
            last?.let { AskScreen(it, onBack = { router.back() }) }
        }
        // The story stack: the last opened story on top.
        val storyId = router.path.lastOrNull()?.takeUnless { it.startsWith(AskPlan.idPrefix) }
        AnimatedVisibility(
            storyId != null,
            enter = if (reduceMotion) fadeIn(tween(200)) else slideInHorizontally(tween(300)) { it },
            exit = if (reduceMotion) fadeOut(tween(200)) else slideOutHorizontally(tween(300)) { it },
        ) {
            var last by remember { mutableStateOf(storyId) }
            storyId?.let { last = it }
            // Ids that start "event-" are events, not stories (as on iOS).
            last?.let { if (it.startsWith(LocalEvents.idPrefix)) EventScreen(it, onBack = { router.back() }) else StoryScreen(it, onBack = { router.back() }) }
        }
    }

    if (router.isSigningIn) {
        val close = {
            router.isSigningIn = false
            router.isSigningInForSchools = false
            // Closing the sheet without signing in drops a save that was waiting on it.
            if (app.accounts.account.value == null) app.saved.pendingSave = null
        }
        PaperSheet(onDismiss = close) {
            SignInSheet(app.accounts, forSchools = router.isSigningInForSchools, privacyUrl = Backend.privacyURL, onDismiss = close)
        }
    }
    if (router.isPickingSchools) {
        PaperSheet(onDismiss = { router.isPickingSchools = false }) { SchoolPickerSheet(onDismiss = { router.isPickingSchools = false }) }
    }
}
