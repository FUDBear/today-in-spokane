package com.tms.spokanenewsalerts.ui.settings

import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tms.spokanenewsalerts.data.AccountRepository
import com.tms.spokanenewsalerts.design.ActionButton
import com.tms.spokanenewsalerts.design.ActionKind
import com.tms.spokanenewsalerts.design.ActionRow
import com.tms.spokanenewsalerts.design.MonoLabel
import com.tms.spokanenewsalerts.design.Rule
import com.tms.spokanenewsalerts.design.ScreenMargin
import com.tms.spokanenewsalerts.design.SettingsToggle
import com.tms.spokanenewsalerts.design.SpokaneTheme
import com.tms.spokanenewsalerts.design.SubRule
import com.tms.spokanenewsalerts.design.Typeface
import com.tms.spokanenewsalerts.design.accent
import com.tms.spokanenewsalerts.design.appFont
import com.tms.spokanenewsalerts.design.color
import com.tms.spokanenewsalerts.design.icon
import com.tms.spokanenewsalerts.design.plainClickable
import com.tms.spokanenewsalerts.model.AlertCategory
import com.tms.spokanenewsalerts.model.AppTheme
import com.tms.spokanenewsalerts.model.Backend
import com.tms.spokanenewsalerts.model.GameDayTeam
import com.tms.spokanenewsalerts.model.LunchLevel
import com.tms.spokanenewsalerts.model.ReaderEvents
import com.tms.spokanenewsalerts.model.NearMeSettings
import com.tms.spokanenewsalerts.push.NotificationAuthorization
import com.tms.spokanenewsalerts.ui.LocalApp
import com.tms.spokanenewsalerts.ui.ScreenScroll
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = SpokaneTheme.colors.body,
        modifier = modifier.fillMaxWidth().padding(vertical = 14.dp),
    )
}

@Composable
private fun StatusText(text: String) {
    Text(text, style = appFont(Typeface.PublicSans(400), 14f, lineHeight = 1.4f), color = SpokaneTheme.colors.secondary, modifier = Modifier.fillMaxWidth())
}

/**
 * The website's Settings tab (account, what appears in the feed, schools, appearance, about), plus
 * the app's push notification choices.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(listState: LazyListState, bottomPadding: Dp) {
    val app = LocalApp.current
    val colors = SpokaneTheme.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val router = app.router
    val account by app.accounts.account.collectAsStateWithLifecycle()
    val isChecking by app.accounts.isChecking.collectAsStateWithLifecycle()
    val prefs by app.prefs.prefs.collectAsStateWithLifecycle()
    val schools by app.schools.schools.collectAsStateWithLifecycle()
    val authorization by app.push.authorization.collectAsStateWithLifecycle()
    val locationDenied by app.locations.isDenied.collectAsStateWithLifecycle()
    val push = app.pushPreferences
    var isConfirmingDelete by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var accountMessage by remember { mutableStateOf<String?>(null) }
    val inset = Modifier.padding(horizontal = ScreenMargin)

    fun askForNotifications() {
        scope.launch { app.push.requestAuthorizationIfNeeded() }
    }

    ScreenScroll(title = "Settings", section = "ACCOUNT", listState = listState, isNewsScreen = false, bottomPadding = bottomPadding) {
        item(key = "account") {
            Column(inset, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val signedIn = account
                if (signedIn != null) {
                    Text(
                        buildAnnotatedString {
                            append("Signed in as ")
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(signedIn.email ?: if (signedIn.usesApple) "your Apple ID" else "your account") }
                            append(". Your saved stories and these settings follow you to any device.")
                        },
                        style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body, modifier = Modifier.padding(top = 14.dp),
                    )
                    ActionRow {
                        ActionButton("Sign out", onClick = {
                            accountMessage = null
                            app.accounts.signOut()
                            ReaderAnalytics.signedOut()
                        }, kind = ActionKind.Outlined, modifier = Modifier.weight(1f))
                        ActionButton(
                            if (isDeleting) "Deleting…" else "Delete account", onClick = { isConfirmingDelete = true },
                            kind = ActionKind.Quiet, enabled = !isDeleting, textColor = colors.accent, modifier = Modifier.weight(1f),
                        )
                    }
                    accountMessage?.let { Text(it, style = appFont(Typeface.PublicSans(400), 14f), color = colors.accent) }
                } else {
                    Note("Sign in to save stories and keep these settings on all your devices. Reading the news never needs an account.", Modifier.padding(bottom = 0.dp))
                    ActionButton("Sign in or create an account", onClick = { router.isSigningIn = true }, kind = ActionKind.Filled, enabled = !isChecking)
                }
            }
        }

        item(key = "alerts") {
            Column {
                SubRule("ALERTS", Modifier.padding(top = 32.dp), trailing = "${prefs.shownCategoryCount} OF ${AlertCategory.entries.size} CATEGORIES")
                Column(inset) {
                    Note("Choose what appears in your feed.")
                    AlertCategory.entries.forEach { category ->
                        SettingsToggle(
                            category.label, checked = prefs.shows(category), color = category.color(colors),
                            onCheckedChange = { isOn ->
                                app.prefs.update { it.copy(categories = it.categories + (category.rawValue to isOn)) }
                                ReaderAnalytics.changedSetting("category_${category.rawValue}", ReaderEvents.onOff(isOn))
                            },
                        )
                    }
                    SettingsToggle(
                        "Morning forecast", checked = prefs.showsForecast, note = "The day's weather in Now, posted every morning at 6.",
                        modifier = Modifier.padding(top = 12.dp),
                        onCheckedChange = { isOn ->
                            app.prefs.update { it.showingForecast(isOn) }
                            ReaderAnalytics.changedSetting("morning_forecast", ReaderEvents.onOff(isOn))
                        },
                    )
                }
            }
        }

        item(key = "push") {
            Column {
                SubRule("PUSH NOTIFICATIONS", Modifier.padding(top = 32.dp))
                Column(inset) {
                    if (authorization == NotificationAuthorization.Denied) {
                        Column(
                            Modifier.padding(vertical = 14.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.card).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                "Notifications are turned off for this app, so these alerts won’t reach you.",
                                style = appFont(Typeface.PublicSans(400), 14f, lineHeight = 1.4f), color = colors.body,
                            )
                            ActionButton("Open Settings", onClick = { app.push.openNotificationSettings() }, kind = ActionKind.Outlined)
                        }
                    }
                    SettingsToggle(
                        "Daily summary", checked = push.value.summariesOn, note = "The day’s top 3 stories, at 7 PM.",
                        onCheckedChange = { isOn ->
                            push.setSummaries(isOn)
                            app.push.syncTopics()
                            if (isOn) askForNotifications()
                        },
                    )
                    SettingsToggle(
                        "Morning weather", checked = push.value.forecastOn, note = "The day's forecast, every day at 6:00 AM.",
                        onCheckedChange = { isOn ->
                            push.setForecast(isOn)
                            app.push.syncTopics()
                            if (isOn) askForNotifications()
                        },
                    )
                    SettingsToggle(
                        "School lunch", checked = push.value.lunchOn && prefs.lunchLevel != LunchLevel.OFF,
                        note = if (prefs.lunchLevel == LunchLevel.OFF) "Today's lunch at 6:30 AM on school days. Pick a level under Schools first."
                        else "Today's ${prefs.lunchLevel.word.lowercase()} lunch at 6:30 AM on school days. The level is under Schools.",
                        onCheckedChange = { isOn ->
                            if (prefs.lunchLevel != LunchLevel.OFF) {
                                push.setLunch(isOn)
                                app.push.syncTopics()
                                if (isOn) askForNotifications()
                            }
                        },
                    )
                    // A switch per team: a Gonzaga basketball fan may not want EWU football.
                    Note("Game day: when these teams play on TV, at 8 AM that day.", Modifier.padding(top = 8.dp))
                    GameDayTeam.entries.forEach { team ->
                        SettingsToggle(
                            team.label, checked = push.value.isOn(team), color = AlertCategory.SPORTS.color(colors),
                            onCheckedChange = { isOn ->
                                push.set(team, isOn)
                                app.push.syncTopics()
                                if (isOn) askForNotifications()
                            },
                        )
                    }
                    Note("Breaking news in these categories, as it happens.", Modifier.padding(top = 8.dp))
                    AlertCategory.pushable.forEach { category ->
                        SettingsToggle(
                            category.label, checked = push.value.isOn(category), color = category.color(colors),
                            onCheckedChange = { isOn ->
                                push.set(category, isOn)
                                app.push.syncTopics()
                                if (isOn) askForNotifications()
                            },
                        )
                    }
                    SettingsToggle(
                        "Only alerts near me", checked = push.value.nearMe.isOn,
                        note = "Breaking alerts within a range you pick, plus ones for the whole area. Your location stays on this phone.",
                        modifier = Modifier.padding(top = 12.dp),
                        onCheckedChange = { isOn ->
                            push.updateNearMe { it.copy(isOn = isOn, source = NearMeSettings.Source.CURRENT) }
                            app.push.syncTopics()
                            if (isOn) scope.launch { app.refreshNearMeLocation() }
                        },
                    )
                    if (push.value.nearMe.isOn) {
                        val nearMe = push.value.nearMe
                        Column {
                            Column(Modifier.padding(start = 22.dp).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    MonoLabel("RANGE", modifier = Modifier.weight(1f))
                                    Text(NearMeSettings.label(nearMe.miles), style = appFont(Typeface.PublicSans(600), 15f), color = colors.ink)
                                }
                                // Whole miles. The topics follow when the reader lets go, not on every step of a drag.
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MonoLabel(NearMeSettings.ranges.first.toString())
                                    Slider(
                                        value = nearMe.miles.toFloat(),
                                        onValueChange = { value ->
                                            val miles = value.roundToInt()
                                            if (miles != push.value.nearMe.miles) push.updateNearMe { it.copy(miles = miles) }
                                        },
                                        onValueChangeFinished = { app.push.syncTopics() },
                                        valueRange = NearMeSettings.ranges.first.toFloat()..NearMeSettings.ranges.last.toFloat(),
                                        steps = NearMeSettings.ranges.last - NearMeSettings.ranges.first - 1,
                                        colors = SliderDefaults.colors(
                                            thumbColor = colors.ink, activeTrackColor = colors.ink, inactiveTrackColor = colors.photoPlaceholder,
                                            activeTickColor = colors.onInk, inactiveTickColor = colors.tertiary,
                                        ),
                                        modifier = Modifier.weight(1f).semantics { stateDescription = NearMeSettings.label(nearMe.miles) },
                                    )
                                    MonoLabel(NearMeSettings.ranges.last.toString())
                                }
                                when {
                                    locationDenied -> {
                                        StatusText("Location is off for this app, so you'll get every breaking alert. Turn it on in Settings.")
                                        ActionButton("Open Settings", onClick = {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                        }, kind = ActionKind.Outlined)
                                    }
                                    nearMe.lastLocation == null -> StatusText("Finding your location…")
                                    else -> StatusText("Your location is checked each time you open the app, while you use it.")
                                }
                            }
                            Rule()
                        }
                    }
                    // Android can't silence single notifications the way the iOS app's quiet hours do
                    // (docs/ANDROID_DECISIONS.md §1): the reader sets each channel's sound instead.
                    Column(Modifier.plainClickable { app.push.openNotificationSettings() }.padding(top = 12.dp)) {
                        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Notification sounds", style = appFont(Typeface.PublicSans(600), 16f), color = colors.ink)
                            Text(
                                "Choose how breaking news and daily summaries sound. Use Do Not Disturb to silence alerts at night.",
                                style = appFont(Typeface.PublicSans(400), 13f), color = colors.secondary,
                            )
                        }
                        Rule()
                    }
                }
            }
        }

        item(key = "schools") {
            val picked = prefs.schools
            val names = schools.orEmpty().associate { it.id to it.name }
            Column {
                SubRule("SCHOOLS", Modifier.padding(top = 32.dp), trailing = if (picked.isEmpty()) null else "${picked.size} PICKED")
                Column(inset.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Games, no-school days, dances and other events from Spokane Public Schools calendars appear in your timeline at 6 AM on the day.",
                        style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body,
                    )
                    if (picked.isNotEmpty()) {
                        Text(picked.joinToString(" · ") { names[it] ?: "School" }, style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.5f), color = colors.body)
                    }
                    ActionButton(
                        if (picked.isEmpty()) "Pick schools" else "Change schools", onClick = { router.isPickingSchools = true },
                        kind = ActionKind.Outlined, icon = AlertCategory.SCHOOLS.icon,
                    )
                    Text(
                        "School lunch: today's lunch in your timeline at 6:30 AM on school days.",
                        style = appFont(Typeface.PublicSans(400), 15f, lineHeight = 1.45f), color = colors.body, modifier = Modifier.padding(top = 6.dp),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        LunchLevel.entries.forEachIndexed { index, level ->
                            SegmentedButton(
                                selected = prefs.lunchLevel == level,
                                onClick = {
                                    app.prefs.update { it.copy(lunch = level.rawValue) }
                                    ReaderAnalytics.changedSetting("lunch", level.rawValue)
                                },
                                shape = SegmentedButtonDefaults.itemShape(index, LunchLevel.entries.size, RoundedCornerShape(8.dp)),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = colors.ink, activeContentColor = colors.onInk, activeBorderColor = colors.ink,
                                    inactiveContainerColor = colors.paper, inactiveContentColor = colors.ink, inactiveBorderColor = colors.timelineLine,
                                ),
                                // Four across: less padding than the default, so "Elementary" fits on a narrow phone.
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                icon = {},
                            ) { Text(level.label, style = appFont(Typeface.PublicSans(600), 13f), maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }
        }

        item(key = "appearance") {
            Column {
                SubRule("APPEARANCE", Modifier.padding(top = 32.dp))
                SingleChoiceSegmentedButtonRow(inset.fillMaxWidth().padding(vertical = 16.dp)) {
                    AppTheme.entries.forEachIndexed { index, theme ->
                        SegmentedButton(
                            selected = prefs.appTheme == theme,
                            onClick = {
                                app.prefs.update { it.copy(theme = theme.rawValue) }
                                ReaderAnalytics.changedSetting("theme", theme.rawValue)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, AppTheme.entries.size, RoundedCornerShape(8.dp)),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = colors.ink, activeContentColor = colors.onInk, activeBorderColor = colors.ink,
                                inactiveContainerColor = colors.paper, inactiveContentColor = colors.ink, inactiveBorderColor = colors.timelineLine,
                            ),
                            icon = {},
                        ) { Text(theme.label, style = appFont(Typeface.PublicSans(600), 14f)) }
                    }
                }
            }
        }

        item(key = "about") {
            Column {
                SubRule("ABOUT", Modifier.padding(top = 32.dp))
                Note("Short summaries of what is being reported around Spokane. Spot a mistake? Use Report error on the story.", inset)
                Box(
                    inset.fillMaxWidth().heightIn(min = 44.dp).plainClickable { runCatching { uriHandler.openUri(Backend.privacyURL) } },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text("Privacy policy", style = appFont(Typeface.PublicSans(400), 15f).copy(textDecoration = TextDecoration.Underline), color = colors.body)
                }
            }
        }

        item(key = "contact") {
            Column {
                SubRule("CONTACT US", Modifier.padding(top = 32.dp))
                Note("Questions, corrections or feedback? Email us. Today in Spokane is made by Tower Mountain Studios.", inset)
                Box(
                    inset.fillMaxWidth().heightIn(min = 44.dp).plainClickable { runCatching { uriHandler.openUri("mailto:" + Backend.contactEmail) } },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(Backend.contactEmail, style = appFont(Typeface.PublicSans(400), 15f).copy(textDecoration = TextDecoration.Underline), color = colors.body)
                }
                Box(
                    inset.fillMaxWidth().heightIn(min = 44.dp).plainClickable { runCatching { uriHandler.openUri(Backend.contactURL) } },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text("todayinspokane.com/contact", style = appFont(Typeface.PublicSans(400), 15f).copy(textDecoration = TextDecoration.Underline), color = colors.body)
                }
            }
        }
    }

    if (isConfirmingDelete) {
        AlertDialog(
            onDismissRequest = { isConfirmingDelete = false },
            containerColor = colors.paper,
            title = { Text("Delete your account and saved stories?", style = appFont(Typeface.PublicSans(600), 17f), color = colors.ink) },
            confirmButton = {
                TextButton(onClick = {
                    isConfirmingDelete = false
                    isDeleting = true
                    accountMessage = null
                    scope.launch {
                        try {
                            app.accounts.deleteAccount()
                            ReaderAnalytics.deletedAccount()
                        } catch (failure: Exception) {
                            accountMessage = AccountRepository.message(failure)?.let {
                                if (it == AccountRepository.GENERIC_ERROR) "Couldn't delete the account. Please try again." else it
                            }
                        }
                        isDeleting = false
                    }
                }) { Text("Delete", style = appFont(Typeface.PublicSans(600), 15f), color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { isConfirmingDelete = false }) { Text("Cancel", style = appFont(Typeface.PublicSans(600), 15f), color = colors.ink) }
            },
        )
    }
}
