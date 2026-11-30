import FirebaseAppCheck
import FirebaseCore
import SwiftUI

@main
struct SpokaneNewsAlertsApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    @State private var router: AppRouter
    @State private var store: AlertsStore
    @State private var roads: RoadsStore
    @State private var events: EventsStore
    @State private var scores: ScoresStore
    @State private var schools: SchoolsStore
    @State private var saved: SavedStore
    @State private var accounts: AccountStore
    @State private var prefs: PrefsStore
    @State private var browse = BrowseState()
    @State private var preferences: AlertPreferences
    @State private var push: PushManager
    @State private var locations = LocationReader()

    init() {
        // Firebase AI Logic (the Ask search's cloud model) only answers apps that pass App Check.
        // App Store builds pass with App Attest (registered under App Check > Apps in the Firebase
        // console). Debug builds pass with a debug token: it is printed to the console on first
        // launch and has to be added there under Manage debug tokens.
        #if DEBUG
        AppCheck.setAppCheckProviderFactory(AppCheckDebugProviderFactory())
        #else
        AppCheck.setAppCheckProviderFactory(AppAttestFactory())
        #endif
        FirebaseApp.configure()
        Self.runAskProbe()
        ReaderAnalytics.configure()
        FontRegistry.registerBundledFonts()

        let router = AppRouter()
        let store = AlertsStore(source: Self.alertsSource)
        let preferences = AlertPreferences()
        let push = PushManager(preferences: preferences)
        push.onOpenAlert = { [router] id in router.open(alertID: id) }
        push.onOpenSummary = { [router] title, ids in
            router.open(summaryTitle: title.isEmpty ? "Today in Spokane" : title, alertIDs: ids)
        }
        push.onOpenRoads = { [router] ids in router.open(roadIDs: ids) }
        push.onOpenGameDay = { [router] in router.openGameDay() }
        push.onOpened = { [store] type, id, day in
            // How many readers a notification brought in, with its story when the app already has it.
            ReaderAnalytics.openedNotification(type: type, id: id, day: day, alert: store.loadedAlerts.first { $0.id == id })
        }
        push.start()
        #if DEBUG
        // `-ask "a question"` opens its answer on launch; the screen prints what it found (AskView).
        let arguments = ProcessInfo.processInfo.arguments
        if let flag = arguments.firstIndex(of: "-ask"), arguments.indices.contains(flag + 1) {
            router.ask(arguments[flag + 1])
        }
        #endif

        _router = State(initialValue: router)
        _store = State(initialValue: store)
        _roads = State(initialValue: RoadsStore(source: Self.useSampleData ? Self.sampleRoads : .firestore))
        _events = State(initialValue: EventsStore(source: Self.useSampleData ? Self.sampleEvents : .firestore))
        _scores = State(initialValue: ScoresStore(source: Self.useSampleData ? Self.sampleScores : .firestore))
        _schools = State(initialValue: SchoolsStore(source: Self.useSampleData ? Self.sampleSchools : .firestore))
        _saved = State(initialValue: SavedStore(source: Self.useSampleData ? .local : .firestore))
        _accounts = State(initialValue: AccountStore(isEnabled: !Self.useSampleData))
        _prefs = State(initialValue: PrefsStore(syncs: !Self.useSampleData))
        _preferences = State(initialValue: preferences)
        _push = State(initialValue: push)
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(router)
                .environment(store)
                .environment(roads)
                .environment(events)
                .environment(scores)
                .environment(schools)
                .environment(saved)
                .environment(accounts)
                .environment(prefs)
                .environment(browse)
                .environment(preferences)
                .environment(push)
                .environment(locations)
                .onChange(of: prefs.prefs.appTheme, initial: true) { _, theme in theme.apply() }
                // Google's sign-in page hands back to the app with a link.
                .onOpenURL { accounts.handle($0) }
        }
    }

    /// Debug builds launched with `-askProbe "a question"` print how the model reads it, and what
    /// read it, to the console ("ASK PROBE …"): a quick check of the on-device and cloud models.
    private static func runAskProbe() {
        #if DEBUG
        let arguments = ProcessInfo.processInfo.arguments
        guard let flag = arguments.firstIndex(of: "-askProbe"), arguments.indices.contains(flag + 1) else { return }
        let question = arguments[flag + 1]
        Task {
            print("ASK PROBE on-device model ready: \(AskModel.readsOnDevice)")
            let started = Date.now
            let reading = await AskModel.read(question)
            print("ASK PROBE \(reading.engine.rawValue) in \(String(format: "%.1f", Date.now.timeIntervalSince(started)))s: \(question)")
            print("ASK PROBE \(reading.plan)")
            print("ASK PROBE looked for: \(reading.plan.summary(now: .now))")
            // Each side by itself, with its error when it fails.
            if #available(iOS 26.0, *) {
                for route in [AskModel.Route.onDeviceOnly, .cloudOnly] {
                    let started = Date.now
                    do {
                        let reading = try await AskModel.readWithModel(question, now: .now, route: route)
                        print("ASK PROBE \(route.rawValue) in \(String(format: "%.1f", Date.now.timeIntervalSince(started)))s: \(reading.plan.summary(now: .now)) | \(reading.plan)")
                    } catch {
                        print("ASK PROBE \(route.rawValue) failed: \(String(describing: error).prefix(700))")
                    }
                }
            }
        }
        #endif
    }

    /// Debug builds launched with `-sampleData` show the design's sample content instead of Firestore.
    private static var useSampleData: Bool {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains("-sampleData")
        #else
        false
        #endif
    }

    private static var alertsSource: AlertsStore.Source {
        #if DEBUG
        if useSampleData { return .fixed(SampleData.alerts(), SampleData.conditions, reports: SampleData.reports, nws: SampleData.nws,
                                       finals: SampleData.finals, traffic: SampleData.traffic, forecast: SampleData.forecast,
                                       lunch: SampleData.lunch) }
        #endif
        return .firestore
    }

    private static var sampleRoads: RoadsStore.Source {
        #if DEBUG
        .fixed(SampleData.roads)
        #else
        .firestore
        #endif
    }

    private static var sampleEvents: EventsStore.Source {
        #if DEBUG
        .fixed(SampleData.events)
        #else
        .firestore
        #endif
    }

    private static var sampleSchools: SchoolsStore.Source {
        #if DEBUG
        .fixed(schools: SampleData.schools, events: SampleData.schoolEvents)
        #else
        .firestore
        #endif
    }

    private static var sampleScores: ScoresStore.Source {
        #if DEBUG
        .fixed(today: SampleData.scores, yesterday: .empty, college: SampleData.college, youth: SampleData.youth)
        #else
        .firestore
        #endif
    }
}

/// App Check for App Store builds: Apple's App Attest, so only this app can reach Firebase AI Logic.
private final class AppAttestFactory: NSObject, AppCheckProviderFactory {
    func createProvider(with app: FirebaseApp) -> AppCheckProvider? {
        AppAttestProvider(app: app)
    }
}
