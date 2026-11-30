import UserNotifications

/// Runs on every incoming push (they're sent with mutable-content): sets the icon badge to the
/// number of alerts since the app was last opened, and delivers summaries and routine alerts
/// silently during the reader's quiet hours. Pushes go to topics, so every phone gets the same message; these
/// per-phone touches have to happen here.
final class NotificationService: UNNotificationServiceExtension {
    private var contentHandler: ((UNNotificationContent) -> Void)?
    private var content: UNMutableNotificationContent?

    override func didReceive(_ request: UNNotificationRequest,
                             withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void) {
        guard let content = request.content.mutableCopy() as? UNMutableNotificationContent else {
            contentHandler(request.content)
            return
        }
        self.contentHandler = contentHandler
        self.content = content

        let count = NotificationSettings.unreadCount + 1
        NotificationSettings.unreadCount = count
        content.badge = NSNumber(value: count)

        let urgency = Int(content.userInfo["urgency"] as? String ?? "") ?? 0
        let isSummary = content.userInfo["type"] as? String == "digest"
        if NotificationSettings.quietHours.silences(urgency: urgency, isSummary: isSummary, at: .now) {
            content.sound = nil
            content.interruptionLevel = .passive   // straight to Notification Center, screen stays dark
        }

        contentHandler(content)
    }

    override func serviceExtensionTimeWillExpire() {
        if let content, let contentHandler {
            contentHandler(content)
        }
    }
}
