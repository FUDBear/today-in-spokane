package com.tms.spokanenewsalerts.model

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Notification state kept on the phone: the reader's quiet hours and the keys they are stored under. */
object NotificationSettings {
    /** Breaking alerts (the site's threshold) still make a sound during quiet hours. */
    const val breakingUrgency = 4

    object Key {
        const val unreadCount = "unreadCount"
        const val quietHoursOn = "quietHoursOn"
        const val quietHoursStart = "quietHoursStart"
        const val quietHoursEnd = "quietHoursEnd"
    }

    /** Quiet hours from the stored values, with the defaults for anything never set. */
    fun quietHours(isOn: Boolean?, start: Int?, end: Int?): QuietHours =
        QuietHours(isOn ?: false, start ?: QuietHours.defaultStart, end ?: QuietHours.defaultEnd)
}

/** A nightly window, in minutes after midnight on the phone's clock. */
data class QuietHours(val isOn: Boolean, val start: Int, val end: Int) {
    /** `zone` is the phone's own (quiet hours are the reader's night, not Spokane's). */
    fun contains(date: Instant, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (!isOn || start == end) return false
        val local = date.atZone(zone)
        val minute = local.hour * 60 + local.minute
        // A window like 10 PM–7 AM runs past midnight.
        return if (start < end) minute in start until end else (minute >= start || minute < end)
    }

    /**
     * Whether a push should arrive silently at `date`: summaries always do during quiet hours
     * (they're routine, whatever their stories' urgency); single alerts unless they're breaking.
     */
    fun silences(urgency: Int, isSummary: Boolean = false, at: Instant, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        (isSummary || urgency < NotificationSettings.breakingUrgency) && contains(at, zone)

    companion object {
        const val defaultStart = 22 * 60   // 10 PM
        const val defaultEnd = 7 * 60      // 7 AM
    }
}

/**
 * When the timeline asks for notifications: on first open (before the system has asked), and while
 * they're turned off in system Settings. "Not now" puts it away for two weeks.
 */
enum class NotificationAsk {
    /** The system hasn't asked yet: our button brings up its prompt. */
    TURN_ON,

    /** Turned off for this app: only system Settings can turn them back on. */
    OPEN_SETTINGS;

    /** Where the system stands on this app's notifications. */
    enum class Permission { NOT_ASKED, DENIED, GRANTED }

    companion object {
        const val snoozedUntilKey = "notificationPromptSnoozedUntil"
        val snooze: Duration = Duration.ofDays(14)

        /**
         * Nothing for readers who get notifications, or who switched every alert off in Settings.
         * `permission` is null until the system has been checked.
         */
        fun current(permission: Permission?, wantsAlerts: Boolean, snoozedUntil: Instant?, now: Instant = Instant.now()): NotificationAsk? {
            if (!wantsAlerts || permission == null) return null
            if (snoozedUntil != null && now < snoozedUntil) return null
            return when (permission) {
                Permission.NOT_ASKED -> TURN_ON
                Permission.DENIED -> OPEN_SETTINGS
                Permission.GRANTED -> null
            }
        }
    }
}

/** What a tapped notification opens, read from its data (push.py, digest.py and the road pushes on the PC). */
sealed class NotificationTap {
    /** A summary: its title ("Spokane this morning") and its stories, top first. */
    data class Summary(val title: String, val alertIDs: List<String>) : NotificationTap()

    /** Road closures near the reader: ids from `meta/roads` → `alerts[].id`, in the notification's order. */
    data class Roads(val roadIDs: List<String>) : NotificationTap()

    /** One alert's story screen. */
    data class Alert(val alertID: String) : NotificationTap()

    /**
     * Game day (gameday.py, one notification per team): it names the team's televised game and asks for the Scores view
     * (`tab: "scores"`), which is hidden for now (website checklist 9j), so it opens the timeline.
     */
    data object GameDay : NotificationTap()

    companion object {
        /** Null when the notification points at nothing the app can open. */
        fun from(data: Map<String, Any?>, title: String): NotificationTap? {
            val alertID = data[Backend.pushAlertIDKey] as? String
            // A summary lists its stories, top first ("alertIds").
            val summaryIDs = idList(data["alertIds"])
            // Road closures near the reader carry "roadIds" and no "alertId".
            val roadIDs = idList(data["roadIds"])
            val type = data["type"] as? String
            return when {
                type == "digest" && summaryIDs.isNotEmpty() -> Summary(title, summaryIDs)
                type == "road" && roadIDs.isNotEmpty() -> Roads(roadIDs)
                type == "gameday" -> GameDay
                !alertID.isNullOrEmpty() -> Alert(alertID)
                else -> null
            }
        }

        /** A comma-separated id list from a notification's data ("a, b,,c" → ["a", "b", "c"]). */
        fun idList(value: Any?): List<String> =
            (value as? String ?: "").split(",").map(Fields::trimSpaces).filter { it.isNotEmpty() }
    }
}
