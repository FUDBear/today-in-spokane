# Ask: plain-sentence search

Open search, type a sentence ("I saw police on highway 2, whats going on?", "Is Division closed?")
and tap the **Ask** row under the box, or the keyboard's search key. The app shows its own events,
alerts and road closures that answer it.

Three or more words, or a question mark, make a search a question. Fewer words filter the lists as
before.

The iPhone app and the website have the same feature. What all three must do alike is written down
in [docs/ask-spec.md](../../docs/ask-spec.md): the form the model fills in, the instructions word
for word, the cleaning, the search, the wording and the checks.

## How it works

1. **A model reads the question** (`data/AskModel.kt`) through Firebase AI Logic's hybrid inference
   (`firebase-ai` with `firebase-ai-ondevice`, `OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE)`):
   - first Gemini Nano on the phone, when the phone has it;
   - otherwise Google's Gemini (`gemini-3.5-flash-lite`, the Gemini Developer API). If the phone's
     model fails on a question, Gemini gets one try of its own.
2. The model fills in a small form: which parts of the app the question is about, which days,
   which kinds of news, and any places or names. It is asked for the form as JSON
   (`AskPlan.replyFormat`), since the phone's model has no form to fill in. It is never asked for
   the answer and never sees the app's listings.
3. What it hands back is cleaned (`AskPlan.fromModel`): anything not allowed is dropped, and five
   or more kinds is every kind, so none. Then it is held to the question's own words
   (`AskPlan.grounded`, added Nov 28 after the first runs on an iPhone): "free" stays only when the
   question asks for free things, a keyword only when one of its words is in the question, and the
   days and kinds the question names outright win over the model's. Both models are asked for the
   likeliest reading (temperature 0; top choice only on the phone), so the same question does not
   read one way now and another way a minute later.
4. **The app does the looking** (`AskSearch` in `model/AskPlan.kt`): it filters the events, alerts
   and road closures it already has. Every result is a real listing.
5. The screen (`ui/ask/AskScreen.kt`) says back what it looked for ("Crime & courts, Traffic, Road
   closures · “highway 2” · Today") and where the question was read: on the phone, or by Gemini.

Only the question's own words and today's date go to the model. With no model at all the app reads
the question by its words (`AskPlan.fromWords`): the days and kinds it names, and the words left
over as words to look for. A word that named a kind of news ("closed", "crashes", "snow") or that
only asks ("play", "open", "yet") is not one of them, so "Is Division closed?" looks for "division"
alone (`AskPlan.categoryWords`, `AskPlan.askingWords`). The website does the same; the iPhone does
not yet.

## Firebase setup (once, in the Firebase console)

- **AI Logic:** Build > AI Logic > Get started, and choose the Gemini Developer API. Until this is
  done the cloud model refuses every call and questions fall back to their words.
- **App Check:** AI Logic only answers apps that pass App Check. Debug builds use the debug
  provider (`app/src/debug/.../AppCheckSetup.kt`): the first question that goes to Gemini prints
  a debug token in Logcat (tag `DebugAppCheckProvider`); add it under App Check > Apps > the
  Android app > Manage debug tokens. Never commit a debug token.

**Every build uses the whole hybrid, since 1.1.0** (`AskModel.usesCloud` is true whenever Firebase
is configured). A phone with Gemini Nano ready reads a question itself and falls back to Gemini
only when its model fails; any other phone sends the question's words (and today's date) to
Gemini. The Ask screen says which before anything is sent. Play builds pass App Check with
**Play Integrity** (`app/src/release/.../AppCheckSetup.kt`); register the Android app under
App Check > Apps > Play Integrity. Play's Data safety form must say a question may be sent to
Google (the privacy page already does). With AI Logic off or App Check failing, Gemini's error
falls back to reading the words.

## The phone's own model

- Phones that have Gemini Nano: developers.google.com/ml-kit/genai#prompt-device. On other phones,
  and on the emulator, there is none.
- `model.onDeviceExtension?.checkStatus()` says `AVAILABLE`, `DOWNLOADABLE`, `DOWNLOADING` or
  `UNAVAILABLE`. The Ask row under the search box says which will read the question before it is asked.
- The model is several gigabytes, kept by Android and shared between apps. The SDK does not fetch it
  by itself. **Debug builds start the download** the first time a question is asked on a phone
  where it is `DOWNLOADABLE` (Logcat tag `ask` shows the progress); Play builds use the model only
  when it is already there.

## Trying it

- Logcat tag `ask` says why a model could not read a question; tag `analytics` prints
  `ask {engine=on_device|cloud|words, …}` with what read it (debug builds send nothing to Analytics).
- For the on-device path, use a phone from Google's list with the model downloaded. For the cloud
  path, any phone or the emulator, with AI Logic on and the debug token registered.
- Tests: `app/src/test/.../model/AskTests.kt` and the Ask cases in `EventsTests.kt`, the same as
  the iOS `AskTests`.
