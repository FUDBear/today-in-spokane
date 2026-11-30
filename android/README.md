# Today in Spokane for Android

The Android app: Kotlin and Jetpack Compose, reading the same Firestore database as the website and
the iPhone app.

| | |
|---|---|
| Store name | Today in Spokane: Local News |
| Application ID | `com.tms.spokanenewsalerts` |
| Min / target SDK | 26 / 37 |
| Build | Java 21, the Gradle wrapper in this folder |

## Build

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

`app/google-services.json` (your Firebase project) and `local.properties` (SDK path,
`MAPS_API_KEY`) are your own and are never committed. Without `google-services.json` the app still
builds.

## Ask

Plain-sentence search, read by Gemini Nano on the phone or by Gemini in the cloud, through Firebase
AI Logic's hybrid inference: [docs/ASK.md](docs/ASK.md).

## Assets

Icons in `app/src/main/res/drawable` are converted from SVG by `tools/svg2vector.py`. The fonts
(Newsreader, Public Sans, IBM Plex Mono) are under the SIL Open Font License; see `licenses/`.
