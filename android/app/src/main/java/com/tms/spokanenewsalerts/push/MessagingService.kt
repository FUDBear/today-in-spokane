package com.tms.spokanenewsalerts.push

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.tms.spokanenewsalerts.MainActivity
import com.tms.spokanenewsalerts.R
import com.tms.spokanenewsalerts.SpokaneApplication

/**
 * FCM callbacks. Android shows the PC's notifications itself while the app is in the background;
 * this runs only while the app is open, and posts the same notification on the right channel
 * (summaries, the morning forecast, game day and school lunch on "Daily summaries", everything else on "Breaking news").
 */
class MessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        (application as? SpokaneApplication)?.container?.push?.tokenArrived(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification ?: return
        val data = message.data
        val isRoutine = data["type"] in setOf("digest", "forecast", "gameday", "lunch")
        // The same extras Android passes when it shows the notification itself, so one tap handler serves both.
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        data.forEach { (key, value) -> intent.putExtra(key, value) }
        intent.putExtra(EXTRA_TITLE, notification.title)
        val id = (message.messageId ?: data["alertId"] ?: notification.title.orEmpty()).hashCode()
        val pending = PendingIntent.getActivity(this, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val built = NotificationCompat.Builder(this, if (isRoutine) PushManager.CHANNEL_SUMMARIES else PushManager.CHANNEL_BREAKING)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setGroup(data["type"] ?: "alerts")
            .build()
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) {
            try {
                manager.notify(id, built)
            } catch (_: SecurityException) {
                // Permission was withdrawn between the check and the post.
            }
        }
    }

    companion object {
        /** The notification's title, passed along for a summary's heading when the app posted it itself. */
        const val EXTRA_TITLE = "notificationTitle"
    }
}
