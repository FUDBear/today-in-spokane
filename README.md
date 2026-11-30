# Today in Spokane

<p align="center"><img src="docs/media/ask-banner.gif" alt="Ask in plain English: on the device first, Gemini in the cloud as the fallback" width="860"></p>

**Demo video (2:58):** https://youtu.be/JieXv6PAkEI · **Devpost:** https://devpost.com/software/today-in-spokane

Local news alerts for Spokane, Washington: fires, traffic, weather, road closures, events, scores
and school calendars, on the web at [todayinspokane.com](https://todayinspokane.com), on Android and
on the iPhone.

This repository holds the three apps people use. The service that gathers the stories and writes
them to the database is not part of it.

<p>
  <img src="docs/screenshots/timeline.png" alt="The timeline of today's alerts" width="260">
  <img src="docs/screenshots/roads.png" alt="Road work and closures on a map" width="260">
</p>

## Ask: plain-sentence search with hybrid AI

Type a sentence into search, such as "What events could I take my kids to this weekend" or
"Is Division closed?", and the app shows its own events, alerts and road closures that answer it.

It is built on **Firebase AI Logic's hybrid inference** on all three platforms:

1. **A model on the device reads the question first**: Gemini Nano in Chrome, Gemini Nano on
   Android, and Apple's on-device model on the iPhone.
2. **Gemini in the cloud reads it when the device has no model**, or when the device's model fails
   on a question (`gemini-3.5-flash-lite` through the Gemini Developer API, behind App Check).
3. **With no model at all, the app reads the question by its words.** Ask always answers.

The model never writes the answer and never sees the listings. It fills in a small form: which
parts of the app the question is about, which days, which kinds of news or event, and any places
or names. The app then searches what it already has, so every result is a real listing. What a
model hands back is cleaned and held to the question's own words, because a small model adds
things nobody asked for.

Public builds use the full hybrid path on all three platforms: the iPhone app from 1.1.2, the
Android app from 1.1.0, and the website. Cloud calls pass Firebase App Check: App Attest on the
iPhone, Play Integrity on Android and reCAPTCHA v3 on the web. Development builds use debug tokens.

| | Reads the question | Searches | Checks |
|---|---|---|---|
| Website | [`web/src/askModel.js`](web/src/askModel.js) | [`web/src/ask.js`](web/src/ask.js) | [`web/tests/ask.test.mjs`](web/tests/ask.test.mjs) |
| Android | [`data/AskModel.kt`](android/app/src/main/java/com/tms/spokanenewsalerts/data/AskModel.kt) | [`model/AskPlan.kt`](android/app/src/main/java/com/tms/spokanenewsalerts/model/AskPlan.kt) | [`AskTests.kt`](android/app/src/test/java/com/tms/spokanenewsalerts/model/AskTests.kt) |
| iPhone | [`Backend/AskModel.swift`](ios/SpokaneNewsAlerts/Backend/AskModel.swift) | [`Models/AskPlan.swift`](ios/SpokaneNewsAlerts/Models/AskPlan.swift) | [`AskTests.swift`](ios/SpokaneNewsAlertsTests/AskTests.swift) |

The three apps are written in three languages, so what they must do alike is written down once in
[docs/ask-spec.md](docs/ask-spec.md): the form, the instructions word for word, the cleaning, the
search and the checks. Per platform: [website](docs/ask-web.md), [Android](android/docs/ASK.md),
[iPhone](ios/docs/ask.md).

## Gallery

| | |
|---|---|
| <img src="docs/media/read-on-iphone.jpg" alt="A question read on the iPhone by Apple's on-device model"> | <img src="docs/media/three-platforms.jpg" alt="The website and Android app beside the iPhone, with each platform's on-device model, cloud fallback and App Check"> |
| <img src="docs/media/ask.jpg" alt="Ask: the device's model first, Gemini in the cloud next, the question's words last"> | <img src="docs/media/timeline.jpg" alt="The Now timeline of today's alerts"> |

## What is here

| Folder | What it is | Built with |
|---|---|---|
| [`web/`](web) | The website | React, Vite, Firebase JS SDK |
| [`android/`](android) | The Android app | Kotlin, Jetpack Compose, Firebase Android SDK |
| [`ios/`](ios) | The iPhone app | Swift, SwiftUI, Firebase Apple SDK |

All three read the same Firestore database and show the same things: a timeline of the day's
alerts, road work on a map, events, scores, school calendars, saved stories and notifications.

## Running it

None of the apps ships with a Firebase project's settings. Add your own to run against live data.

### Website

```sh
cd web
npm install
npm run demo     # sample data, no Firebase project needed
npm test         # the Ask checks
```

To run against a Firebase project, copy `.env.example` to `.env.local`, fill it in, and use
`npm run dev`.

### Android

Open `android/` in Android Studio, or:

```sh
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Put your project's `google-services.json` in `android/app/`. The app builds without it, and then
shows no data.

### iPhone

Open `ios/SpokaneNewsAlerts.xcodeproj` in Xcode. Add your project's `GoogleService-Info.plist` to
`ios/SpokaneNewsAlerts/Resources/`, and set your own development team and the reversed client ID
(`YOUR_TEAM_ID` and `YOUR_REVERSED_CLIENT_ID` in `project.yml` and the project file).

### Firebase setup for Ask

In the Firebase console: turn on **AI Logic** with the Gemini Developer API, and register each app
with **App Check**. Without these the cloud model refuses every call and questions are read on the
device or by their words.

## License

[MIT](LICENSE). The fonts (Newsreader, Public Sans, IBM Plex Mono) are under the SIL Open Font
License; see [`android/licenses`](android/licenses). Map data is © OpenStreetMap contributors.

Made by Tower Mountain Studios.
