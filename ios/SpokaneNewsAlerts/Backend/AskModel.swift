import FirebaseAILogic
import Foundation
import OSLog
#if canImport(FoundationModels)
import FoundationModels
#endif

/// Reads a plain-sentence question with Firebase AI Logic's hybrid inference: Apple's on-device
/// model where the phone has one, and Google's Gemini where it doesn't.
///
/// The model only says what the question is asking for (an `AskPlan`). It is never asked for the
/// answer and never sees the app's listings: `AskSearch` finds those. Only the question's own
/// words and today's date are sent to it.
enum AskModel {
    /// What read the question.
    enum Engine: String, Equatable {
        /// Apple's on-device model: the question did not leave the phone.
        case onDevice = "on_device"
        /// Gemini, through Firebase AI Logic: this phone has no on-device model.
        case cloud
        /// No model could be reached: the question's words were looked up as they are.
        case words
    }

    struct Reading: Equatable {
        let plan: AskPlan
        let engine: Engine
    }

    /// The cloud model: Gemini's fast, low-cost one, which is enough to sort a sentence into a search.
    static let cloudModelName = "gemini-3.5-flash-lite"

    private static let log = Logger(subsystem: "com.tms.spokanenewsalerts", category: "ask")

    /// True when this phone can read a question itself (Apple Intelligence is on and ready).
    static var readsOnDevice: Bool {
        FirebaseAI.SystemLanguageModel.default.isAvailable
    }

    /// Whether a question may go to Gemini when the phone can't read it. Debug builds only for
    /// now: an App Store build stays on the phone until the Firebase project has AI Logic turned
    /// on, the app has a production App Check provider, and the privacy page says a question may
    /// be sent to Google (docs/ask.md, docs/pc-requests.md item 6). Then this becomes `true`.
    static var usesCloud: Bool {
        #if DEBUG
        true
        #else
        false
        #endif
    }

    /// True when Gemini can be asked: the cloud is allowed, and the phone can ask for the
    /// structured answers it gives (iOS 26).
    static var readsInCloud: Bool {
        guard usesCloud else { return false }
        if #available(iOS 26.0, *) { return true } else { return false }
    }

    /// Reads the question. Never fails: with no model to ask, it reads the words as they are.
    static func read(_ question: String, now: Date = .now) async -> Reading {
        #if canImport(FoundationModels)
        if #available(iOS 26.0, *), usesCloud || readsOnDevice {
            do {
                return try await readWithModel(question, now: now, route: usesCloud ? .hybrid : .onDeviceOnly)
            } catch is CancellationError {
                // The reader left the screen.
            } catch {
                log.notice("No model could read the question: \(String(describing: error), privacy: .public)")
            }
        }
        #endif
        return Reading(plan: .fromWords(question), engine: .words)
    }

    #if canImport(FoundationModels)
    /// Which model to ask. The app always asks `hybrid`; the others are for checking each side
    /// by itself (`-askProbe`).
    enum Route: String, CaseIterable {
        case hybrid, onDeviceOnly, cloudOnly

        @available(iOS 26.0, *)
        var model: any LanguageModelProvider {
            switch self {
            // Hybrid inference: the on-device model first, and Gemini when it is unavailable or fails.
            case .hybrid: .hybridModel(primary: .systemModel(), secondary: .geminiModel(name: AskModel.cloudModelName))
            case .onDeviceOnly: .systemModel()
            case .cloudOnly: .geminiModel(name: AskModel.cloudModelName)
            }
        }
    }

    @available(iOS 26.0, *)
    static func readWithModel(_ question: String, now: Date, route: Route = .hybrid) async throws -> Reading {
        let ai = FirebaseAI.firebaseAI(backend: .googleAI())
        let session = ai.generativeModelSession(model: route.model, instructions: instructions(now: now))
        // The likeliest reading every time, on both models: the same question should not read
        // one way now and another way a minute later.
        let steady = ResponseGenerationOptions.hybrid(gemini: GenerationConfig(temperature: 0),
                                                      foundationModels: FirebaseAI.GenerationOptions(sampling: .greedy))
        let response = try await session.respond(to: question, generating: QuestionReading.self, options: steady)
        let reading = response.content
        let plan = AskPlan(topics: reading.topics, when: reading.when, eventKinds: reading.eventKinds,
                           categories: reading.categories, keywords: reading.keywords, freeOnly: reading.freeOnly)
            .grounded(in: question)
        // The on-device model names itself; anything else answered from the cloud.
        let engine: Engine = response.rawResponse.modelVersion.hasPrefix("apple") ? .onDevice : .cloud
        return Reading(plan: plan, engine: engine)
    }
    #endif

    /// What the model is told. It sorts the question; it does not answer it.
    static func instructions(now: Date) -> String {
        """
        You sort a reader's question for a local news app in Spokane, Washington into a search. \
        You never answer the question and never add facts. Today is \(SpokaneTime.weekdayDate(now)).

        The app has three things to search:
        - events: things to do (concerts, games, shows, markets, festivals, family activities).
        - news: alerts about what has happened (police, fires, crashes, weather, government).
        - roads: road work and closures.

        Fill in:
        - topics: only the ones the question is about. Something seen or happening right now \
        (police, a fire, a crash, smoke, sirens) is news and roads. Things to do or go to are events.
        - when: the days asked about. Use anytime when the question names none. Something \
        happening right now is today.
        - eventKinds: for events only, and only a kind the question names. Children or kids \
        means family. "Fun", "something to do" or "what's happening" names no kind: say any.
        - categories: for news only. Police, an arrest or a shooting is crime. A crash or a \
        closed road is traffic. "What happened" names no kind: say any.
        - keywords: the places, roads, venues, teams and names in the question, as short as \
        possible ("highway 2", "manito park", "gonzaga"). Leave out words for the kind of thing \
        or the day (kids, music, police, weekend). Often there are none.
        - freeOnly: true only when the question asks for free things.

        Examples:
        "What events could I take my kids to this weekend" -> topics events; when thisWeekend; \
        eventKinds family; categories any; no keywords.
        "I saw police on highway 2, whats going on?" -> topics news, roads; when today; \
        eventKinds any; categories crime, traffic; keywords "highway 2".
        "Any free concerts tonight?" -> topics events; when tonight; eventKinds music; freeOnly true.
        "Is Division closed?" -> topics roads, news; when today; categories traffic; keywords "division".
        "Anything fun going on Saturday at Riverfront Park?" -> topics events; when thisWeekend; \
        eventKinds any; keywords "riverfront park".
        """
    }
}

#if canImport(FoundationModels)
/// What the model fills in. Plain strings with the allowed values spelled out, which both Apple's
/// model and Gemini follow; `AskPlan` drops anything else. The kinds have an "any" to pick,
/// because a small model asked to leave a list empty fills it with its first value instead
/// ("something to do tonight" came back as music); `AskPlan` drops "any" like any other word
/// it doesn't know.
@available(iOS 26.0, *)
@Generable
struct QuestionReading {
    @Guide(description: "The parts of the app the question is about.", .element(.anyOf(["events", "news", "roads"])))
    var topics: [String]

    @Guide(description: "The days the question is about.",
           .anyOf(["anytime", "today", "tonight", "tomorrow", "thisWeekend", "thisWeek", "nextWeek"]))
    var when: String

    @Guide(description: "Kinds of event wanted. any when the question is not about events or names no kind.",
           .element(.anyOf(["any", "music", "sports", "arts", "family", "food", "community"])))
    var eventKinds: [String]

    @Guide(description: "Kinds of news wanted. any when the question is not about news or names no kind.",
           .element(.anyOf(["any", "fire", "traffic", "weather", "crime", "government", "community", "schools", "sports"])))
    var categories: [String]

    @Guide(description: "Places, roads, venues, teams and names from the question, lowercased. Often empty.", .maximumCount(4))
    var keywords: [String]

    @Guide(description: "True only when the question asks for free things.")
    var freeOnly: Bool
}
#endif
