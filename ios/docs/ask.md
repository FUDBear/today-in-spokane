# Ask: plain-sentence search

Type a sentence into the app's search box ("What events could I take my kids to this weekend",
"I saw police on highway 2, whats going on?") and tap **Ask**, or press return. The app shows its
own events, alerts and road closures that answer it.

## How it works

1. **A model reads the question** (`SpokaneNewsAlerts/Backend/AskModel.swift`) through Firebase AI
   Logic's hybrid inference (`FirebaseAILogic`, `HybridModel`):
   - first Apple's on-device model (Foundation Models), when the iPhone has Apple Intelligence;
   - otherwise, or when the on-device model fails, Google's Gemini (`gemini-3.5-flash-lite`, the
     Gemini Developer API).
2. The model fills in a small form (`QuestionReading`): which parts of the app the question is
   about, which days, which kinds of event or news, and any places or names. It is never asked for
   the answer and never sees the app's listings. Both models are asked for their likeliest reading
   (greedy sampling on the iPhone, temperature 0 for Gemini), so a question reads the same way
   every time.
   - The app then holds the reading to the question's own words (`AskPlan.grounded(in:)`): "free"
     only when the question asks for free things, a keyword only when the question has it, no kind
     of event when no word names one, and the days and kinds the question names outright ("will it
     snow tomorrow" is weather, whatever the model made of it).
3. **The app does the looking** (`AskSearch` in `SpokaneNewsAlerts/Models/AskPlan.swift`): it filters
   the events, alerts and road closures it already has. Every result is a real listing.
4. The screen (`SpokaneNewsAlerts/Views/AskView.swift`) says back what it looked for ("Family events
   · This weekend (Sat, Nov 28 to Sun, Nov 29)") and where the question was read: on the iPhone, or
   by Gemini.

Only the question's own words and today's date go to the model. With no model at all (before
iOS 26, or offline on a phone without Apple Intelligence) the app reads the question by its words
(`AskPlan.fromWords`).

## Firebase setup (once, in the Firebase console)

- **AI Logic:** Build > AI Logic > Get started, and choose the Gemini Developer API. Until this is
  done the cloud model answers "403 Firebase AI Logic API has not been used in project…".
- **App Check:** AI Logic only answers apps that pass App Check. Debug builds use the debug provider:
  the first launch prints `App Check debug token: '…'` to the Xcode console; add it under
  App Check > Apps > the iOS app > Manage debug tokens. Never commit a debug token.
- Release builds use **App Attest** (`AppAttestFactory` in `SpokaneNewsAlertsApp.swift`, the
  `appattest-environment` entitlement set to `production`). Register the iOS app under App Check >
  Apps > App Attest. The on-device model needs none of this.

**Since 1.1.2 every build uses the whole hybrid** (`AskModel.usesCloud` is always true). An iPhone
with Apple Intelligence reads a question itself and only falls back to Gemini when its model
fails. An iPhone without it sends the question's words (and today's date) to Gemini. The search
box says which before anything is sent, and the privacy page says a question may be sent to
Google. With AI Logic off or App Check failing, Gemini's error falls back to reading the words.
Up to 1.1.1, App Store builds never asked Gemini.

## Trying it

- Sample data: launch a debug build with `-sampleData`.
- `-askProbe "a question"` prints how the hybrid model, the on-device model alone and the cloud
  model alone each read the question (lines starting `ASK PROBE`).
- The iOS Simulator reports the on-device model as ready but (on the Mac this was built on) fails
  to generate with it, so the simulator shows the cloud path. Use an iPhone with Apple Intelligence
  to see the on-device path.
- `-ask "a question"` opens the answer on launch and prints what it found in the live listings
  (lines starting `ASK ANSWER`): the whole feature, checked from the Mac.
- On a connected iPhone: build for it, `xcrun devicectl device install app`, then
  `xcrun devicectl device process launch --device <id> --console --terminate-existing
  com.tms.spokanenewsalerts -- -askProbe "a question"`.
- Checked on an iPhone 16 Pro on Nov 28, 2026: the on-device model reads a question in 1 to 2
  seconds. With default sampling it read the same question differently each time (adding "free",
  or keywords nobody typed); with greedy sampling and the checks above, 10 of 10 test questions
  read correctly, and 12 questions run with `-ask` against the live listings gave sensible answers
  (family events for the weekend, closures on Division, the forecast for "will it snow tomorrow"). In one launch out of about 45 the model failed with an error from Apple's safety
  check and worked on the next try; that is when hybrid inference hands the question to Gemini.
- Tests: `SpokaneNewsAlertsTests/AskTests.swift`.
