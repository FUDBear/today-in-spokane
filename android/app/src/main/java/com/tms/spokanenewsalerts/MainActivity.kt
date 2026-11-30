package com.tms.spokanenewsalerts

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import com.tms.spokanenewsalerts.analytics.ReaderAnalytics
import com.tms.spokanenewsalerts.model.LunchLevel
import com.tms.spokanenewsalerts.model.NotificationTap
import com.tms.spokanenewsalerts.push.MessagingService
import com.tms.spokanenewsalerts.ui.RootScreen
import com.tms.spokanenewsalerts.ui.isAppInDarkTheme
import kotlinx.coroutines.CompletableDeferred

/** The single activity: edge to edge, the app's own chrome, and what a tapped notification points at. */
class MainActivity : ComponentActivity() {
    private val app: AppContainer get() = (application as SpokaneApplication).container

    /** The permission prompt on screen, if any; completed when the reader answers it. */
    private var permissionAnswer: CompletableDeferred<Unit>? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionAnswer?.complete(Unit)
        permissionAnswer = null
    }

    private suspend fun ask(permission: String) {
        val answer = CompletableDeferred<Unit>()
        permissionAnswer = answer
        permissionLauncher.launch(permission)
        answer.await()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.push.permissionRequester = { if (Build.VERSION.SDK_INT >= 33) ask(Manifest.permission.POST_NOTIFICATIONS) }
        app.locations.permissionRequester = { ask(Manifest.permission.ACCESS_COARSE_LOCATION) }
        if (savedInstanceState == null) open(intent)
        setContent {
            val dark = isAppInDarkTheme(app)
            // Status and navigation bar icons follow the app's appearance, which can differ from the phone's.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            RootScreen(app)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    override fun onDestroy() {
        if (isFinishing) {
            app.push.permissionRequester = null
            app.locations.permissionRequester = null
        }
        super.onDestroy()
    }

    /**
     * A tapped notification: Android (or [MessagingService], while the app is open) passes the
     * message's data as extras. A summary opens its list, a road closure the Roads tab, game day
     * the timeline, anything else with an `alertId` its story (the morning forecast its own screen).
     */
    private fun open(intent: Intent?) {
        val extras = intent?.extras ?: return
        val data = extras.keySet().associateWith { extras.getString(it) }
        // Android shows the PC's notification itself in the background and doesn't pass its title.
        val title = extras.getString(MessagingService.EXTRA_TITLE) ?: when (data["slot"]) {
            "morning" -> "Spokane this morning"
            "midday" -> "Spokane at midday"
            "evening" -> "Spokane this evening"
            else -> "Today in Spokane"
        }
        when (val tap = NotificationTap.from(data, title)) {
            is NotificationTap.Summary -> {
                ReaderAnalytics.openedNotification(tap.alertIDs.firstOrNull().orEmpty(), data["type"] ?: "summary")
                app.router.openSummary(tap.title, tap.alertIDs)
            }
            is NotificationTap.Roads -> {
                ReaderAnalytics.openedNotification("road:" + tap.roadIDs.firstOrNull().orEmpty(), data["type"] ?: "road")
                app.router.openRoads(tap.roadIDs)
            }
            is NotificationTap.Alert -> {
                ReaderAnalytics.openedNotification(tap.alertID, data["type"])
                // School lunch turned off in Settings (everyone gets the elementary notification for now): no entry to open.
                if (data["type"] == "lunch" && app.prefs.prefs.value.lunchLevel == LunchLevel.OFF) return app.router.openNow()
                app.router.openAlert(tap.alertID)
            }
            NotificationTap.GameDay -> {
                ReaderAnalytics.openedNotification("", "gameday")
                app.router.openNow()
            }
            null -> Unit
        }
    }
}
