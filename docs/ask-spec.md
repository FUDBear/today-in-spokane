# Ask: what the website, the Android app and the iPhone app do alike

Ask is plain-sentence search, read by a model on the device first and by Gemini in the cloud
second, through Firebase AI Logic's hybrid inference. The three apps are written in three
languages, so what they must do alike is written down here once: the form the model fills in, the
instructions word for word, the cleaning, the search, the wording and the checks.

- Website: `web/src/ask.js`, `web/src/askModel.js`, `web/tests/ask.test.mjs` ([ask-web.md](ask-web.md))
- Android: `model/AskPlan.kt`, `data/AskModel.kt`, `AskTests.kt` ([android/docs/ASK.md](../android/docs/ASK.md))
- iPhone: `Models/AskPlan.swift`, `Backend/AskModel.swift`, `AskTests.swift` ([ios/docs/ask.md](../ios/docs/ask.md))

## What Ask does

The reader types a sentence in the search box:

- "What events could I take my kids to this weekend"
- "I saw police on highway 2, whats going on?"

1. A model **sorts the question into a search**. It fills in a small form and nothing else. It never
   answers, and it never sees the app's listings.
2. **The app does the looking** in the events, alerts and road closures it already has, so every
   result is a real listing.
3. The answer says back what it looked for, lists the results, and says where the question was read
   (on the device, or by Google).

Only the question's words and today's date go to the model.

## 1. When a search is a question

Three or more words, or it ends with "?". Then an **Ask** row shows under the search box:
"Ask: <the question>", with a second line saying where it will be read (section 7). Clicking it, or
pressing return, opens the answer and clears the search. Fewer words filter the list as today.

## 2. The form the model fills in

| Field | Allowed values |
|---|---|
| `topics` (list) | `events`, `news`, `roads` |
| `when` | `anytime`, `today`, `tonight`, `tomorrow`, `thisWeekend`, `thisWeek`, `nextWeek` |
| `eventKinds` (list) | `any`, `music`, `sports`, `arts`, `family`, `food`, `community` |
| `categories` (list) | `any`, `fire`, `traffic`, `weather`, `crime`, `government`, `community`, `schools`, `sports` |
| `keywords` (list of text, 4 at most) | places, roads, venues, teams and names from the question, lowercased |
| `freeOnly` | true or false |

Ask for it as structured output (a JSON schema), on the device and in the cloud.

`any` is there for the model to pick when the question names no kind; the app drops it (section 3).
Without it, a small model asked to leave the list empty put `music` in it ("something to do
tonight" came back as music events).

**Ask for the likeliest reading, not a sampled one** (changed Nov 28, after the first runs on an
iPhone): temperature 0 for Gemini, and greedy sampling for the on-device model where the platform
has the option. With the default sampling, Apple's model read "What events could I take my kids to
this weekend" six different ways in six tries.

The instructions, sent ahead of the question (use them word for word, with today's date as
"Thursday, November 26"):

```
You sort a reader's question for a local news app in Spokane, Washington into a search. You never answer the question and never add facts. Today is <weekday, month day>.

The app has three things to search:
- events: things to do (concerts, games, shows, markets, festivals, family activities).
- news: alerts about what has happened (police, fires, crashes, weather, government).
- roads: road work and closures.

Fill in:
- topics: only the ones the question is about. Something seen or happening right now (police, a fire, a crash, smoke, sirens) is news and roads. Things to do or go to are events.
- when: the days asked about. Use anytime when the question names none. Something happening right now is today.
- eventKinds: for events only, and only a kind the question names. Children or kids means family. "Fun", "something to do" or "what's happening" names no kind: say any.
- categories: for news only. Police, an arrest or a shooting is crime. A crash or a closed road is traffic. "What happened" names no kind: say any.
- keywords: the places, roads, venues, teams and names in the question, as short as possible ("highway 2", "manito park", "gonzaga"). Leave out words for the kind of thing or the day (kids, music, police, weekend). Often there are none.
- freeOnly: true only when the question asks for free things.

Examples:
"What events could I take my kids to this weekend" -> topics events; when thisWeekend; eventKinds family; categories any; no keywords.
"I saw police on highway 2, whats going on?" -> topics news, roads; when today; eventKinds any; categories crime, traffic; keywords "highway 2".
"Any free concerts tonight?" -> topics events; when tonight; eventKinds music; freeOnly true.
"Is Division closed?" -> topics roads, news; when today; categories traffic; keywords "division".
"Anything fun going on Saturday at Riverfront Park?" -> topics events; when thisWeekend; eventKinds any; keywords "riverfront park".
```

## 3. Cleaning what the model hands back

Small models fill in lists they should leave empty and repeat themselves. Before searching:

- Drop any value not in the table, and repeats. No usable topic means all three. An unknown `when`
  is `anytime`.
- `eventKinds` and `freeOnly` count only when `topics` has `events`; `categories` only when it has
  `news`.
- Five or more kinds, or five or more categories, is every kind: use none.
- Keywords: trim, lowercase, drop any under 2 letters, drop repeats (compared after section 5's
  normalizing, so "US 2" repeats "highway 2"), keep 6 at most, and drop the generic words in
  generic words below. A keyword made only of generic words ("this weekend") goes too.

The **filler words** (they say nothing about what is wanted, or only when):

```
a about alert alerts all am an and any anything are area around at be by can could do does doing
event events for from fun get go going good happening happened has have here how i in is it know me
my near nearby news of on or our saw see should so some something spokane take tell than that the
their them there these they thing things this to up us want was we were what whats when where which
who why will with would you your
today tonight tomorrow weekend week now next morning afternoon evening night
saturday sunday monday tuesday wednesday thursday friday
```

The **generic words** are the filler words and these, which name a kind (the form's lists carry
those, and a listing for a family event rarely says "kids"):

```
kid kids child children family families music concert concerts show shows sports sport game games
art arts theater food drink drinks free cheap police cops cop officers crime fire firefighters
traffic weather road roads
```

**Then hold the reading to the question's own words** (`AskPlan.grounded(in:)`, added Nov 28; only
for a reading a model made). A small model adds things nobody asked for, and these four can be
checked against the question. Apply them in this order:

- `freeOnly` stays only when the question says "free", "no cost", "no charge", "don't cost",
  "doesn't cost" or "without paying".
- A keyword stays only when one of its words that is not a generic word is in the question: the
  first 4 letters of the word start a word of the question (so "gonzaga" stands for a typed
  "gonzga"); a road with a number must be the same road after section 5's normalizing.
- If every word of the question is a filler word (the first list above) or a word of a kept
  keyword, the question names no kind:
  drop `eventKinds` and `categories`. "Something to do tonight downtown" is events, tonight,
  "downtown", with no kind.
- Days the question names outright win over the model's `when`: tonight; tomorrow; next week or
  next weekend (`nextWeek`); weekend, saturday or sunday (`thisWeekend`); this week; today or now.
  When it names none, the model's `when` stands ("I saw police…" is today), except that a
  question starting with "when" is `anytime` ("When do the Chiefs play?" is asking for the day).
- Kinds the question names outright win too. Read the question by its words (section 4): if that
  finds any event kinds, they replace the model's, and `events` joins the topics; if it finds any
  categories, they replace the model's, and `news` joins the topics. So "will it snow tomorrow" is
  weather, "is there a fire near Mead" is fire and nothing else, and "any crashes on I-90" is
  traffic. The model's kinds stand when no word names one ("someone got robbed on Monroe").

## 4. With no model at all

If neither model can be asked (or both fail), read the question by its words
(`AskPlan.fromWords`): `when` from tonight / tomorrow / next week, next weekend / weekend,
saturday, sunday / this week / today, now (in that order; none of them is `anytime`); kinds from
kid, kids, child, children, family, families (family), music, concert, concerts, band, bands
(music), sports, game, games (sports), art, theater, theatre, musical, museum, gallery (arts; not "play", which is
also what teams do), food, drink, drinks, eat, beer, wine (food); categories from police, cops,
cop, officers, crime, arrest, shooting (crime), fire, firefighters, smoke (fire), traffic, crash, crashes, accident, accidents, wreck,
collision, closed, closure, closures, backup, roadwork (traffic), weather, forecast, snow, snowing,
rain, raining, wind, windy, storm, storms, icy, freezing, temperature (weather). Topics: `events`
when a kind was found or it says "event" or "to do"; `news` and `roads` when a category was found;
otherwise all three. `freeOnly` as in section 3. Highway names are kept whole ("highway 2"), then
the remaining words of 3 letters or more are the keywords, cleaned as in section 3. Each word must
match a whole word of the question ("play" is not "playing").

## 5. The search

**Days** (Spokane time; weeks end on Sunday):

| `when` | Days |
|---|---|
| `today`, `tonight` | today |
| `tomorrow` | tomorrow |
| `thisWeekend` | the coming Saturday and Sunday; on a Saturday, both; on a Sunday, that day |
| `thisWeek` | today through Sunday |
| `nextWeek` | the Monday after this Sunday, through the next Sunday |
| `anytime` | no limit |

**Matching words.** Normalize both the keyword and the text: lowercase; drop apostrophes; turn a
numbered highway written any way into one word, `road<number>`, so "Highway 2", "Hwy 2", "US 2",
"U.S. 2", "US-2", "SR 2" and "State Route 2" are all `road2`, and "I-90" and "Interstate 90" are
`road90` (the pattern is `AskSearch.highwayPattern`); then everything that is not a letter or digit
becomes a space. A keyword matches at the start of a word ("market" finds "markets"). One ending in
a digit must match the whole word, so `road2` does not match `road27` or `road290`.

**Events** (only when `topics` has `events`): the events still listed, then by the days (an event
counts when it runs on any of them; for `tonight`, only those starting at 4 PM or later, or with no
time), by kind, by `freeOnly` (price contains "free"). With keywords: if any event mentions one
(title, venue, address, description), keep only those. If none does and the question also had a
kind, days or free, keep the list and show "No listing mentions “x”. These fit the rest of your
question." If none does and there was nothing else, no events. 20 at most, in the Events tab's order,
under day headings; one that began before the first asked day goes under that day.

**Alerts** (only when `topics` has `news`, and only when the days include today or earlier, or there
are none): the timeline entries the app has loaded (today, and any earlier day opened), limited to
the days. With keywords: the entries that mention one (headline, summary, location, source line),
most keywords first, then the question's categories first, then newest. If none mentions one and
the question had categories, the newest of those categories, with "No alert mentions “x”. These are
the latest of that kind." If it had none, no alerts. Without keywords: the newest of the categories
(all, when none). 8 at most.

- **Weather on a coming day:** when the categories have `weather` and the first asked day is after
  today, the alerts are the latest morning forecast (the `forecast-` entry), alone. "Will it snow
  tomorrow" shows today's forecast. No other kind of news has anything for a coming day.

**Road closures:**

- With keywords, when `topics` has `roads` or `news`: the closures that mention one (title, text,
  context, road names).
- Without keywords, when `topics` has `roads` and the categories are empty or have `traffic`: all
  of them. A question about the weather or a fire with no road named gets no closures.
- A closure whose text says "no current information" is never an answer: leave it out.
- 8 at most.

**Closures answer a question about a road.** If the alerts are only the category's latest (nothing
mentions the keywords), the categories are exactly `traffic`, and closures did match the keywords,
show the closures alone. "Is Division closed?" is answered by the closures on Division, not by
crashes somewhere else.

**What the iPhone found on Nov 28,** for a sense of right answers: "What events could I take my
kids to this weekend" gave 7 family events; "will it snow tomorrow" the day's forecast; "Is
Division closed?" 8 closures that mention Division; "when do the Chiefs play" 11 Chiefs games,
the next one first; "any crashes on I-90" the I-90 crash report.

## 6. The answer

- "YOU ASKED" and the question as the headline.
- "LOOKED FOR" and the search in plain words: "Family events · This weekend (Sat, Nov 28 to Sun,
  Nov 29)", "Crime & courts, Traffic, Road closures · “highway 2” · Today". Format in
  `AskPlan.summary`: the topics (events with their kinds; alerts as their category names, or
  "Alerts"; "Road closures"), then "Free", the keywords in quotes, then the days.
- The results in the app's own rows: events under day headings, then "ALERTS · n", then
  "ROAD CLOSURES · n". Each opens what it opens elsewhere.
- Nothing found: "Nothing listed right now matches." and "Try it another way, or search for one
  word: a road, a place or a name."
- While the model reads: "Reading your question…" over placeholder rows.
- Last, where it was read (section 7).

## 7. Saying where the question is read

Before (under the Ask row) and after (under the answer), in the platform's own words:

| | Before | After |
|---|---|---|
| Device model, with cloud fallback | "Read on this <device>. If it can’t be, Google’s Gemini reads it." | "Your question was read on this <device>… It did not leave it." |
| No device model | "Read by Google’s Gemini. Only the question is sent." | "This <device> has no on-device model, so Google’s Gemini read your question. Only the question was sent, with nothing about you." |
| Neither | "Looks for these words in events, alerts and roads." | "No model read your question on this <device>, so the app looked for its words." |

After a model read it, add: "The listings are the app’s own: the model only sorts the question."

A public build only ever shows the first row without its second sentence ("Read on this
<device>.") or the third row: see "What goes out to the public" under Start here.

## 8. Firebase

- **Console, once (the owner):** Build > AI Logic > Get started, Gemini Developer API. Until then
  every cloud call answers 403 "Firebase AI Logic API has not been used in project…".
- **App Check** is required by AI Logic. Debug tokens are accepted for the hackathon: each
  platform's debug provider prints a token to register under App Check > Apps > Manage debug tokens.
  Never commit a token.
- **Cloud model:** `gemini-3.5-flash-lite`.
- The rules ask for the Firebase AI Logic library to be imported and called at run time, in a
  public repository with an open source license.

The details below are from Firebase's guides as read on Nov 27. Both are new; check the guide
before relying on a name here.

**Website** (firebase.google.com/docs/ai-logic/hybrid/web/get-started):

- `firebase` 12.5.0 or later (the site has `^12.0.0`). From `firebase/ai`: `getAI`,
  `getGenerativeModel`, `GoogleAIBackend`, `InferenceMode`, `Schema`.
- `getAI(app, { backend: new GoogleAIBackend() })`, then `getGenerativeModel(ai, { mode:
  InferenceMode.PREFER_ON_DEVICE, inCloudParams: { model, generationConfig: { responseMimeType:
  "application/json", responseSchema } }, onDeviceParams: { promptOptions: { responseConstraint:
  schema } } })`. The schema is given twice: once for the cloud, once for the device.
- `result.response.inferenceSource` says `ON_DEVICE` or `IN_CLOUD`.
- On-device is Chrome on a desktop, version 139 or later, with
  `chrome://flags/#prompt-api-for-gemini-nano-multimodal-input` enabled, and the model downloaded
  (the first request starts the download; `LanguageModel.availability()` reports it). One turn only,
  9,216 tokens. Everywhere else it is the cloud.
- App Check on the web: `self.FIREBASE_APPCHECK_DEBUG_TOKEN = true` before `initializeAppCheck`
  for the debug token.
- The on-device side takes no separate system instruction in the guide's sample: send the
  instructions and the question as one prompt.

**Android** (firebase.google.com/docs/ai-logic/hybrid/android/get-started; marked Experimental):

- `com.google.firebase:firebase-ai` 18.2.0 and `firebase-ai-ondevice` 16.0.0-beta08 (API 26);
  `firebase-appcheck-debug` for the debug provider; `firebase-ai-ksp-processor` for structured
  output on the device.
- `Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(modelName =
  "gemini-3.5-flash-lite", onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE))`,
  with `@OptIn(PublicPreviewAPI::class)`. There is no default cloud model.
- Structured output on the device needs a `@Serializable @Generable` data class and
  `generateObject`; enums are not supported there, so use text fields and let section 3 drop what
  is not allowed.
- `FirebaseAIOnDevice.checkStatus()` and `.download()`: the SDK does not download the model by
  itself. 4,000 tokens; English and Korean; foreground only.
- Devices with the on-device model: developers.google.com/ml-kit/genai#prompt-device. On other
  phones it is the cloud.
- `response.inferenceSource` says which read it.

## 9. Checks

Each platform should give these for the same listings (`AskTests.swift` has them all, with
Thursday, November 19, 2026 as today):

| Question or form | Result |
|---|---|
| "What events could I take my kids to this weekend" by its words | `events`, `thisWeekend`, `family`, no keywords |
| "I saw police on highway 2, whats going on?" by its words | `news` + `roads`, `anytime`, `crime`, keyword "highway 2" |
| "Any free concerts tonight?" by its words | `events`, `tonight`, `music`, free |
| topics news, roads, News, sports betting; kinds music, sports; categories crime, traffic, crime, aliens; keywords Highway 2, police, US 2, spokane | `news` + `roads`, no kinds, `crime` + `traffic`, keyword "highway 2" |
| `thisWeekend` on Thu Nov 19 | Sat Nov 21 to Sun Nov 22 |
| `nextWeek` on Thu Nov 19 | Mon Nov 23 to Sun Nov 29 |
| keyword "highway 2" against "Police activity on US 2", "Roadwork on SR 27 and SR 290" | matches the first only |
| kind sports, this week, keyword "chiefs", with only a Gonzaga game listed | the Gonzaga game, with the "No listing mentions" note |
| news, `tomorrow` | no alerts |
| A model's events, `thisWeekend`, family, keywords park, festival, this weekend, free, for "What events could I take my kids to this weekend" | `events`, `thisWeekend`, `family`, no keywords, not free |
| A model's events, tonight, music, keyword downtown, for "something to do tonight downtown" | `events`, `tonight`, no kind, "downtown" |
| A model's `thisWeekend` for "where can I hear live music this week" | `thisWeek` |
| A model's keywords highway 2, highway 27 for "I saw police on US 2, whats going on?" | "highway 2" only |
| A model's `news`, `tomorrow`, keyword snow, for "will it snow tomorrow" | `news`, `tomorrow`, `weather`, "snow"; the answer is the latest forecast |
| A model's fire, traffic for "is there a fire near Mead" | `fire` only |
| A model's `today` for "when do the Chiefs play" | `anytime` |
| A model's `roads`, keyword i-90, for "any crashes on I-90" | `roads` + `news`, `traffic`, "i-90" |
| `news` + `roads`, `today`, `weather`, no keywords | no closures |
