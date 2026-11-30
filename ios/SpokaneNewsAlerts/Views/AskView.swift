import SwiftUI

/// The answer to a plain-sentence question ("What could I take my kids to this weekend?").
///
/// A language model reads the question (`AskModel`: on this iPhone when it can, Gemini when it
/// can't) and says what it is asking for. The screen says that back in plain words, then lists what
/// the app itself has: events, alerts and road closures. The model writes none of it.
struct AskView: View {
    /// Ids on the navigation stack that start with this are questions, not stories.
    static let idPrefix = "ask:"

    /// A search that reads as a sentence, not a word or two to filter by.
    static func isQuestion(_ text: String) -> Bool {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return text.hasSuffix("?") || text.split(whereSeparator: \.isWhitespace).count >= 3
    }

    let question: String

    @Environment(AlertsStore.self) private var store
    @Environment(RoadsStore.self) private var roads
    @Environment(EventsStore.self) private var events

    /// nil while the question is being read.
    @State private var reading: AskModel.Reading?
    @State private var openedRoad: RoadAlert?

    var body: some View {
        let now = Date.now
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("YOU ASKED")
                    .monoLabel()
                Text(question)
                    .appFont(.newsreader(600), size: 26, relativeTo: .title1, tracking: -0.015, lineHeight: 1.15)
                    .foregroundStyle(Palette.ink)
                    .padding(.top, 10)
                    .accessibilityAddTraits(.isHeader)

                if let reading {
                    let results = AskSearch.results(for: reading.plan, events: events.events?.events ?? [],
                                                    alerts: store.loadedAlerts, roads: roads.report?.alerts ?? [], now: now)
                    lookedFor(reading.plan.summary(now: now))
                    answer(results, plan: reading.plan, now: now)
                    readBy(reading.engine)
                } else {
                    HStack(spacing: 10) {
                        ProgressView()
                        Text(AskModel.readsOnDevice ? "Reading your question on this iPhone…" : "Reading your question…")
                            .appFont(.publicSans(400), size: 15, relativeTo: .subheadline)
                            .foregroundStyle(Palette.secondary)
                    }
                    .padding(.top, 22)
                    VStack(spacing: 0) {
                        ForEach(0..<3, id: \.self) { _ in SkeletonRow() }
                    }
                    .padding(.top, 18)
                    .accessibilityHidden(true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .padding(.bottom, 32)
        }
        .hidingTopScrollEdgeEffect()
        .overlay { StatusBarFade() }
        .background(Palette.paper.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackgroundVisibility(.hidden, for: .navigationBar)
        .sheet(item: $openedRoad) { alert in
            RoadDetailView(alert: alert)
                .onAppear { ReaderAnalytics.openedRoad(alert) }
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .task(id: question) {
            // The listings a question can be about, read as each tab would read them.
            events.start()
            roads.start()
            guard reading == nil else { return }
            let read = await AskModel.read(question)
            guard !Task.isCancelled else { return }
            reading = read
            let results = AskSearch.results(for: read.plan, events: events.events?.events ?? [], alerts: store.loadedAlerts,
                                            roads: roads.report?.alerts ?? [], now: .now)
            ReaderAnalytics.asked(question, reading: read, results: results.count)
            #if DEBUG
            if ProcessInfo.processInfo.arguments.contains("-ask") { await printAnswer(read) }
            #endif
        }
    }

    #if DEBUG
    /// For a debug build launched with `-ask "a question"`: the answer this screen shows, printed
    /// once the listings have loaded ("ASK ANSWER …"), so the whole feature can be checked on a
    /// phone from the Mac.
    private func printAnswer(_ read: AskModel.Reading) async {
        for _ in 0..<40 where events.events == nil || roads.report == nil || store.loadedAlerts.isEmpty {
            try? await Task.sleep(for: .milliseconds(250))
        }
        let now = Date.now
        let results = AskSearch.results(for: read.plan, events: events.events?.events ?? [], alerts: store.loadedAlerts,
                                        roads: roads.report?.alerts ?? [], now: now)
        print("ASK ANSWER \(read.engine.rawValue): \(question)")
        print("ASK ANSWER looked for: \(read.plan.summary(now: now))")
        print("ASK ANSWER searched \(events.events?.events.count ?? -1) events, \(store.loadedAlerts.count) alerts, \(roads.report?.alerts.count ?? -1) closures")
        print("ASK ANSWER found \(results.events.count) events\(results.eventsMissedWords ? " (missed words)" : ""), \(results.stories.count) alerts\(results.storiesMissedWords ? " (missed words)" : ""), \(results.roads.count) closures")
        for event in results.events.prefix(5) { print("ASK ANSWER   event: \(event.title) | \(event.whenLine) | \(event.venue)") }
        for story in results.stories.prefix(4) { print("ASK ANSWER   alert: [\(story.category.rawValue)] \(story.title)") }
        for road in results.roads.prefix(3) { print("ASK ANSWER   road: \((road.title ?? road.text).prefix(90))") }
        print("ASK ANSWER end")
    }
    #endif

    /// "LOOKED FOR / Family events · This weekend (Sat, Nov 28 to Sun, Nov 29)": how the question
    /// was read, so a wrong reading is plain to see.
    private func lookedFor(_ summary: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text("LOOKED FOR")
                .monoLabel()
            Text(summary)
                .appFont(.publicSans(600), size: 15, relativeTo: .subheadline, lineHeight: 1.35)
                .foregroundStyle(Palette.ink)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 12)
        .overlay(alignment: .top) { Rectangle().fill(Palette.rule).frame(height: 1) }
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.rule).frame(height: 1) }
        .padding(.top, 16)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private func answer(_ results: AskResults, plan: AskPlan, now: Date) -> some View {
        let today = SpokaneTime.startOfDay(for: now)
        let words = plan.keywords.map { "“\($0)”" }.joined(separator: ", ")
        let isLoadingEvents = plan.topics.contains(.events) && events.events == nil
        let isLoadingRoads = plan.topics.contains(.roads) && roads.report == nil

        if results.isEmpty && !isLoadingEvents && !isLoadingRoads {
            EmptyNote(text: "Nothing listed right now matches.")
            Text("Try it another way, or search for one word: a road, a place or a name.")
                .appFont(.publicSans(400), size: 14, relativeTo: .footnote, lineHeight: 1.4)
                .foregroundStyle(Palette.secondary)
                .padding(.top, -28)
        }

        if isLoadingEvents {
            VStack(spacing: 0) {
                ForEach(0..<3, id: \.self) { _ in SkeletonRow() }
            }
            .padding(.top, 18)
        } else if !results.events.isEmpty {
            if results.eventsMissedWords {
                note("No listing mentions \(words). These fit the rest of your question.")
            }
            // Under the first day asked about: a festival that began Thursday answers a question
            // about the weekend under Saturday, not under today.
            ForEach(LocalEvents.byDay(results.events, now: max(now, plan.days(now: now)?.lowerBound ?? now))) { day in
                VStack(spacing: 0) {
                    DayHeading(title: LocalEvents.heading(for: day.day, today: today), count: day.events.count)
                    EventList(events: day.events)
                        .padding(.top, 18)
                }
                .padding(.top, 8)
            }
        }

        if !results.stories.isEmpty {
            if results.storiesMissedWords {
                note("No alert mentions \(words). These are the latest of that kind.")
            }
            heading("ALERTS", count: results.stories.count, unit: ("ALERT", "ALERTS"))
            TimelineList(alerts: results.stories)
                .padding(.top, 18)
        }

        if !results.roads.isEmpty {
            heading("ROAD CLOSURES", count: results.roads.count, unit: ("CLOSURE", "CLOSURES"))
            VStack(spacing: 0) {
                ForEach(results.roads) { alert in
                    RoadRow(alert: alert) { openedRoad = alert }
                }
            }
        }
    }

    private func heading(_ title: String, count: Int, unit: (one: String, many: String)) -> some View {
        VStack(spacing: 0) {
            HStack {
                Text(title)
                Spacer(minLength: 12)
                Text("\(count) \(count == 1 ? unit.one : unit.many)")
            }
            .monoLabel()
            .lineLimit(1)
            .padding(.vertical, 9)
            Rectangle()
                .fill(Palette.ink)
                .frame(height: 1)
        }
        .padding(.top, 8)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }

    private func note(_ text: String) -> some View {
        Text(text)
            .appFont(.publicSans(400), size: 14, relativeTo: .footnote, lineHeight: 1.4)
            .foregroundStyle(Palette.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 14)
    }

    /// Where the question went, said plainly: on the phone, to Google, or nowhere.
    private func readBy(_ engine: AskModel.Engine) -> some View {
        let text = switch engine {
        case .onDevice:
            "Your question was read on this iPhone, by Apple’s on-device model. It did not leave your phone."
        case .cloud:
            AskModel.readsOnDevice
                ? "This iPhone’s own model could not read this question, so Google’s Gemini read it. Only the question was sent, with nothing about you."
                : "This iPhone has no on-device model, so Google’s Gemini read your question. Only the question was sent, with nothing about you."
        case .words:
            // Nothing read it: the phone has no model (or it failed), and Gemini wasn't asked or reachable.
            "No model read your question on this iPhone, so the app looked for its words."
        }
        // A model only ever sorts the question; said where one did.
        return Text(text + (engine == .words ? "" : " The listings are the app’s own: the model only sorts the question."))
            .appFont(.publicSans(400), size: 13, relativeTo: .footnote, lineHeight: 1.4)
            .foregroundStyle(Palette.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 24)
    }
}

#if DEBUG
#Preview {
    NavigationStack {
        AskView(question: "What events could I take my kids to this weekend")
    }
    .environment(EventsStore.preview)
    .environment(AlertsStore.preview)
    .environment(RoadsStore(source: .fixed(SampleData.roads)))
    .environment(SavedStore(source: .local))
    .environment(AppRouter())
}
#endif
