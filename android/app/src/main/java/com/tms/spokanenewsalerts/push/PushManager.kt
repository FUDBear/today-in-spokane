package com.tms.spokanenewsalerts.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.tms.spokanenewsalerts.data.FirebaseSupport
import com.tms.spokanenewsalerts.data.LocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Whether notifications can reach this phone (the iOS `UNAuthorizationStatus` cases the app uses). */
enum class NotificationAuthorization { NotDetermined, Denied, Authorized }

/**
 * Notification permission, the two channels, and FCM topic subscriptions (summaries, breaking
 * alerts per category, and the "near me" square). Android shows the PC's notifications itself while
 * the app is in the background (docs/ANDROID_DECISIONS.md §1); [MessagingService] shows them while it is open.
 */
class PushManager(
    private val context: Context,
    private val store: LocalStore,
    private val scope: CoroutineScope,
    /** Every topic other than the near-me square that the app manages; anything here and not wanted is unfollowed. */
    private val fixedTopics: Set<String>,
    /** The topics the reader's choices add up to, right now. */
    private val wantedTopics: () -> Set<String>,
) {
    private val isEnabled = FirebaseSupport.isConfigured(context)
    private val state = MutableStateFlow(currentAuthorization())
    val authorization: StateFlow<NotificationAuthorization> = state

    /** Set by the activity on screen: shows Android 13's permission prompt and returns once it is answered. */
    var permissionRequester: (suspend () -> Unit)? = null

    fun start() {
        createChannels()
        if (!isEnabled) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> token?.let(::tokenArrived) }
    }

    private fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_BREAKING, "Breaking news", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Fires, crashes, road closures and severe weather, as they happen."
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARIES, "Daily summaries", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "The top 3 stories at 7:30 AM, 12:45 PM and 7 PM."
            },
        )
    }

    private fun currentAuthorization(): NotificationAuthorization = when {
        NotificationManagerCompat.from(context).areNotificationsEnabled() -> NotificationAuthorization.Authorized
        // Before Android 13 there is no prompt: notifications are on unless turned off in Settings.
        Build.VERSION.SDK_INT >= 33 && store.bool(LocalStore.Key.NOTIFICATIONS_ASKED) != true &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
            NotificationAuthorization.NotDetermined
        else -> NotificationAuthorization.Denied
    }

    fun refreshAuthorization() {
        state.value = currentAuthorization()
    }

    /** Shows the system prompt the first time; afterwards only Settings can change the answer. */
    suspend fun requestAuthorizationIfNeeded() {
        refreshAuthorization()
        if (state.value != NotificationAuthorization.NotDetermined) return
        permissionRequester?.invoke() ?: return
        store.set(LocalStore.Key.NOTIFICATIONS_ASKED, true)
        refreshAuthorization()
    }

    /** The system's notification settings for this app (and its channels). */
    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /**
     * Brings this phone's topics in line with the reader's choices. Call after any change in Alert
     * settings, and with [everything] when FCM hands out a new token (which follows nothing). The
     * handful of category and summary topics are always sent again; the square only when it changes.
     */
    fun syncTopics(everything: Boolean = false) {
        val wanted = wantedTopics()
        val wantedCells = wanted - fixedTopics
        val followedCells = store.strings(LocalStore.Key.PUSH_FOLLOWED_CELLS)
        val unfollow = (fixedTopics - wanted) + (followedCells - wantedCells)
        val follow = (wanted intersect fixedTopics) + (if (everything) wantedCells else wantedCells - followedCells)
        store.set(LocalStore.Key.PUSH_FOLLOWED_CELLS, wantedCells)
        if (!isEnabled) return
        // One call per topic, off the main thread. Unfollow first, so switching modes or squares never doubles an alert.
        scope.launch(Dispatchers.IO) {
            val messaging = FirebaseMessaging.getInstance()
            unfollow.forEach { messaging.unsubscribeFromTopic(it) }
            follow.forEach { messaging.subscribeToTopic(it) }
        }
    }

    fun tokenArrived(token: String) {
        val isNew = store.string(LocalStore.Key.PUSH_LAST_TOKEN) != token
        store.set(LocalStore.Key.PUSH_LAST_TOKEN, token)
        syncTopics(everything = isNew)
    }

    companion object {
        /** Channel IDs the PC can name in its messages (docs/SERVER_CHANGES.md #1). */
        const val CHANNEL_BREAKING = "breaking"
        const val CHANNEL_SUMMARIES = "summaries"
    }
}
