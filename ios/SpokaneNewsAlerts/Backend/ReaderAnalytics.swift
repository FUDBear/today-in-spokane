import FirebaseAnalytics
import Foundation

/// Google Analytics for Firebase, linked without the advertising ID (no tracking prompt). The app
/// reports to the website's property with the website's event names and parameters
/// (`site/src/analytics.js`, listed in the pipeline repo's `docs/analytics.md`), so web and app add
/// up in one report, split by platform. Totals only; nothing here identifies a person.
enum ReaderAnalytics {
    /// Where a story was opened from (`opened_from`).
    enum OpenedFrom: String {
        case now, saved, notification
    }

    enum AccountEvent: String {
        case login, signUp = "sign_up", logout, deleteAccount = "delete_account"
    }

    /// Debug builds don't count as readers unless launched with -FIRAnalyticsDebugEnabled (which
    /// also streams events to the console's DebugView).
    static func configure() {
        #if DEBUG
        Analytics.setAnalyticsCollectionEnabled(ProcessInfo.processInfo.arguments.contains("-FIRAnalyticsDebugEnabled"))
        #endif
    }

    // MARK: Screens

    /// Tabs are screens named as the website's page titles: Now, Roads, Events, Saved, Settings.
    static func viewedTab(_ tab: AppTab) {
        log(AnalyticsEventScreenView, [AnalyticsParameterScreenName: tab.label, AnalyticsParameterScreenClass: "tab"])
    }

    /// A story screen: a screen view named by its headline (the 6 AM forecast is "Morning forecast"
    /// every day, not a new headline each morning), plus the site's `select_content`.
    static func openedStory(_ alert: NewsAlert, from source: OpenedFrom) {
        var parameters = storyParameters(alert)
        parameters["opened_from"] = source.rawValue
        log(AnalyticsEventSelectContent, parameters)
        parameters[AnalyticsParameterScreenName] = alert.tag == .forecast ? "Morning forecast" : alert.title
        parameters[AnalyticsParameterScreenClass] = "story"
        log(AnalyticsEventScreenView, parameters)
    }

    /// A road closure's detail (the site's /roads/<id> page).
    static func openedRoad(_ road: RoadAlert) {
        log(AnalyticsEventScreenView, [
            AnalyticsParameterScreenName: [road.title ?? "", road.text, "Road closure"].first { !$0.isEmpty } ?? "",
            AnalyticsParameterScreenClass: "road", "road_id": road.id, "road_impact": road.impact.rawValue,
        ])
    }

    // MARK: Stories

    /// The parameters every story event carries (storyParams on the site).
    static func storyParameters(_ alert: NewsAlert) -> [String: Any] {
        [
            "story_id": alert.id,
            "story_headline": alert.title,
            "story_category": alert.category.rawValue,
            "story_type": storyType(alert),
            "story_day": alert.day ?? Backend.dayID(for: alert.time),
            "breaking": yesNo(alert.isBreaking),
            "update": yesNo(alert.isUpdate == true),
        ]
    }

    /// What kind of entry it is, for "which kinds get read" (storyType on the site).
    static func storyType(_ alert: NewsAlert) -> String {
        switch alert.tag {
        case .forecast: "forecast"
        case .nws: "weather_alert"
        case .scanner: "scanner"
        case .flow: "traffic_flow"
        case .lunch: "school_lunch"
        case .school: "school"
        case .score: "final_score"
        case nil: "story"
        }
    }

    /// Share went through (not when the share sheet was dismissed).
    static func shared(_ alert: NewsAlert) {
        var parameters = storyParameters(alert)
        parameters["method"] = "share_sheet"
        log(AnalyticsEventShare, parameters)
    }

    static func saved(_ alert: NewsAlert, afterSignIn: Bool = false) {
        var parameters = storyParameters(alert)
        if afterSignIn { parameters["after_sign_in"] = "yes" }
        log("save_story", parameters)
    }

    static func unsaved(_ alert: NewsAlert) {
        log("unsave_story", storyParameters(alert))
    }

    /// Save while signed out, which opens sign-in.
    static func promptedSignIn(reason: String, alert: NewsAlert? = nil) {
        var parameters = alert.map(storyParameters) ?? [:]
        parameters["reason"] = reason
        log("sign_in_prompt", parameters)
    }

    /// A reader sent a Report error: which kind of item and why.
    static func reportedError(_ report: ErrorReport, reasons: [String], alert: NewsAlert? = nil) {
        var parameters = alert.map(storyParameters) ?? [:]
        parameters["kind"] = report.kind.rawValue
        parameters["reasons"] = reasons.joined(separator: ",")
        parameters["item_id"] = report.itemID
        log("report_error", parameters)
    }

    /// App-only: a tapped notification, with its `type` ("alert", "digest", "road", "forecast",
    /// "gameday", "lunch") and the story it opened when the app already has it.
    static func openedNotification(type: String, id: String, day: String? = nil, alert: NewsAlert? = nil) {
        var parameters = alert.map(storyParameters) ?? ["story_id": id]
        if alert == nil, let day { parameters["story_day"] = day }
        parameters["type"] = type
        log("notification_open", parameters)
    }

    // MARK: Events

    /// What every event's statistics carry. `event_source` is the site it was listed on.
    static func eventParameters(_ event: LocalEvent) -> [String: Any] {
        [
            "event_id": event.listingID,
            "event_title": event.title,
            "event_kind": event.kind.rawValue,
            "event_day": Backend.dayID(for: event.start),
            "event_source": event.source,
        ]
    }

    /// An event's screen: a screen view named by the event, plus `select_content`.
    static func openedEvent(_ event: LocalEvent) {
        var parameters = eventParameters(event)
        parameters[AnalyticsParameterContentType] = "event"
        log(AnalyticsEventSelectContent, parameters)
        parameters[AnalyticsParameterScreenName] = event.title
        parameters[AnalyticsParameterScreenClass] = "event"
        log(AnalyticsEventScreenView, parameters)
    }

    /// "Add to calendar" went through (not when the calendar screen was cancelled).
    static func addedToCalendar(_ event: LocalEvent) {
        log("add_to_calendar", eventParameters(event))
    }

    static func shared(_ event: LocalEvent) {
        var parameters = eventParameters(event)
        parameters[AnalyticsParameterContentType] = "event"
        parameters["method"] = "share_sheet"
        log(AnalyticsEventShare, parameters)
    }

    /// The Events tab was switched between its list and its calendar.
    static func changedEventsLayout(_ layout: EventsLayout) {
        log("events_layout", ["layout": layout.rawValue])
    }

    /// "Show later events": `days` is how many more days it opened.
    static func showedLaterEvents(days: Int) {
        log("show_later_events", ["days": days])
    }

    /// A day was picked on the Events strip or calendar ("2026-11-21"), or every day again ("all_days").
    static func filteredEvents(day: Date?) {
        filtered(view: .events, value: day.map(Backend.dayID(for:)) ?? "all_days")
    }

    // MARK: Around the app

    /// A link that leaves the app: `kind` says what it is (weather, air_quality,
    /// gas_prices, full_forecast, school_menus, map, road_notice, privacy_policy, event_page).
    /// `about` adds what the link belongs to (an event's page carries the event's parameters).
    static func openedLink(kind: String, url: URL, about: [String: Any] = [:]) {
        var host = url.host() ?? ""
        if host.hasPrefix("www.") { host.removeFirst(4) }
        log("outbound_click", about.merging(["link_kind": kind, "link_domain": host, "link_url": url.absoluteString]) { _, link in link })
    }

    /// Search words, once the reader has stopped typing. See `searchTerm` for what is left out.
    static func searched(_ query: String, view: AppTab, results: Int?) {
        guard let term = searchTerm(query) else { return }
        var parameters: [String: Any] = [AnalyticsParameterSearchTerm: term, "view": view.rawValue]
        if let results { parameters["results"] = results }
        log(AnalyticsEventSearch, parameters)
    }

    /// A plain-sentence question was asked: what read it (on_device, cloud or words), which parts
    /// of the app it was about, and how many listings answered it. The question's words go through
    /// the same filter as search words.
    static func asked(_ question: String, reading: AskModel.Reading, results: Int) {
        var parameters: [String: Any] = [
            "engine": reading.engine.rawValue,
            "topics": reading.plan.topics.map(\.rawValue).joined(separator: ","),
            "when": reading.plan.when.rawValue,
            "results": results,
        ]
        if let term = searchTerm(question) { parameters[AnalyticsParameterSearchTerm] = term }
        log("ask", parameters)
    }

    /// Lowercased, at most 60 characters, and nil when it is under 3 characters or looks like an
    /// email address or a phone or house number (an "@" or 4+ digits in a row), which could
    /// identify a person (cleanSearch on the site).
    static func searchTerm(_ query: String) -> String? {
        let term = query.lowercased().split(whereSeparator: \.isWhitespace).joined(separator: " ")
        guard term.count >= 3, !term.contains("@"), term.range(of: #"\d{4,}"#, options: .regularExpression) == nil else { return nil }
        return String(term.prefix(60))
    }

    /// A category, road source or sport was picked.
    static func filtered(view: AppTab, value: String) {
        log("filter", ["view": view.rawValue, "filter_value": value])
    }

    /// A setting changed: `theme`, `category_traffic`, `notify_fire`, `daily_summaries`,
    /// `morning_forecast`, `game_day`, `school_lunch`, `near_me`, `quiet_hours`, `schools`.
    static func changedSetting(_ setting: String, value: String) {
        log("change_setting", ["setting": setting, "value": value])
    }

    static func changedSetting(_ setting: String, isOn: Bool) {
        changedSetting(setting, value: isOn ? "on" : "off")
    }

    /// `method`: apple or password. `reason`: save or schools, when sign-in was opened for one.
    static func account(_ event: AccountEvent, method: String? = nil, reason: String? = nil) {
        var parameters: [String: Any] = [:]
        if let method { parameters[AnalyticsParameterMethod] = method }
        if let reason { parameters["reason"] = reason }
        log(event.rawValue, parameters)
    }

    static func showedEarlierDay(daysBack: Int) {
        log("show_earlier_day", ["days_back": daysBack])
    }

    static func refreshed() {
        log("refresh", [:])
    }

    // MARK: The reader, in broad strokes

    /// User properties: lets reports compare signed-in readers, themes and so on.
    struct Reader: Equatable {
        var signedIn: Bool
        var theme: String
        var morningForecast: Bool
        var hiddenCategories: Int
        var schoolsPicked: Int
        var schoolLunch: String
        var notifications: Bool
        var nearMe: Bool

        var properties: [String: String] {
            [
                "signed_in": yesNo(signedIn), "theme": theme, "morning_forecast": onOff(morningForecast),
                "hidden_categories": String(hiddenCategories), "schools_picked": String(schoolsPicked),
                "school_lunch": schoolLunch, "notifications": onOff(notifications), "near_me": onOff(nearMe),
            ]
        }
    }

    static func setReader(_ reader: Reader) {
        for (name, value) in reader.properties {
            Analytics.setUserProperty(value, forName: name)
        }
    }

    // MARK: Sending

    /// Analytics keeps at most 100 characters of a value; empty values are left out.
    static func clean(_ parameters: [String: Any]) -> [String: Any] {
        parameters.compactMapValues { value in
            guard let text = value as? String else { return value }
            return text.isEmpty ? nil : String(text.prefix(100))
        }
    }

    private static func log(_ name: String, _ parameters: [String: Any]) {
        let cleaned = clean(parameters)
        Analytics.logEvent(name, parameters: cleaned.isEmpty ? nil : cleaned)
    }

    private static func yesNo(_ value: Bool) -> String { value ? "yes" : "no" }
    private static func onOff(_ value: Bool) -> String { value ? "on" : "off" }
}
