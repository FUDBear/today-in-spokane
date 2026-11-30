# Ask: plain-sentence search on the website

Type a sentence into the site's search box ("What events could I take my kids to this weekend",
"I saw police on highway 2, whats going on?") and press Enter, or click the **Ask** row under the
box. The site shows its own events, alerts and road closures that answer it.

Three or more words, or a question mark, make a search a question. Fewer words filter the list as
before. The search box is not shown on phones (the apps have their own).

The Android and iPhone apps have the same feature, and what all three must do alike is written
down in [ask-spec.md](ask-spec.md).

## How it works

1. **A model reads the question** (`web/src/askModel.js`) through Firebase AI Logic's hybrid
   inference (`firebase/ai`, `InferenceMode.PREFER_ON_DEVICE`):
   - first the browser's own model (Gemini Nano in Chrome), when the browser has one;
   - otherwise Google's Gemini (`gemini-3.5-flash-lite`, the Gemini Developer API). If the
     browser's model fails on a question, Gemini gets one try of its own.
2. The model fills in a small form (`ASK_SCHEMA` in `web/src/ask.js`): which parts of the site
   the question is about, which days, which kinds of event or news, and any places or names. It is
   never asked for the answer and never sees the site's listings.
3. **The site does the looking** (`askResults` in `web/src/ask.js`): it filters the events, alerts
   and road closures it already has. Every result is a real listing.
4. The answer says back what it looked for ("Family events · This weekend (Sat, Nov 28 to Sun,
   Nov 29)") and where the question was read: in the browser, or by Gemini.

Only the question's own words and today's date go to the model. With no model at all the site
reads the question by its words (`planFromWords`): the days and kinds it names, and the words left
over as words to look for. A word that named a kind of news ("closed", "crashes", "snow") or that
only asks ("play", "open", "yet") is not one of them, so "Is Division closed?" looks for "division"
alone (`CATEGORY_WORDS`, `ASKING_WORDS`).

The Firebase libraries for this are loaded the first time a question is asked, so a reader who
never asks downloads none of them.

## Firebase setup (once, in the Firebase console)

- **AI Logic:** Build > AI Logic > Get started, and choose the Gemini Developer API. Until this is
  done the cloud model answers "The Firebase AI SDK requires the Firebase AI API … to be enabled"
  and every question falls back to its words.
- **App Check:** AI Logic only answers apps that pass App Check.
  - `npm run dev` and the demo use the debug provider. The browser console prints
    `Firebase App Check debug token: …` once per browser; add it under App Check > Apps > the web
    app > Manage debug tokens. To reuse one token, put it in `web/.env.local` as
    `VITE_APPCHECK_DEBUG_TOKEN` (that file is never committed). Never commit a debug token.

**The live site does not use the cloud model yet** (`usesCloud` in `web/src/askModel.js` is true
only when the site is run locally). It reads a question in the browser when the browser has a
model, and by its words when it doesn't, so nothing is sent to Google. That is the iPhone's rule
for App Store builds and Android's for Play builds. Three things have to be true first, and all
three are the owner's call:

- the privacy page says a question may be sent to Google (`web/public/privacy.html` does, since
  Nov 28);
- the site has a real App Check provider, not a debug token: register the web app under App Check
  with reCAPTCHA, and put the site key (it is public) in `web/.env.production` as
  `VITE_APPCHECK_ENTERPRISE_KEY` (reCAPTCHA Enterprise) or `VITE_APPCHECK_V3_KEY` (reCAPTCHA v3);
- the owner turns it on: `VITE_ASK_CLOUD=1` in `web/.env.production`.

## What a model's reading is held to

A small model adds things nobody asked for, and reads the same question differently from one try to
the next. So Gemini is asked at temperature 0, and what any model hands back is cleaned
(`planFromModel`) and then held to the question's own words (`groundedPlan`):

- "free" stays only when the question asks for free things;
- a keyword stays only when one of its words is in the question (a road must be the same road);
- days and kinds the question names outright win over the model's ("this week" is not the weekend,
  "will it snow tomorrow" is weather);
- a question made only of filler words and a place names no kind at all.

The rules, with the readings that led to them, are in [ask-spec.md](ask-spec.md) (sections 3 to 5). Chrome's own model has no supported setting for greedy
sampling (its `topK` and `temperature` options are deprecated), so it runs on its defaults.

## The browser's own model

Chrome on a desktop computer has one (the Prompt API; version 139 or later). The site asks for it
with text only, in English.

- `LanguageModel.availability(…)` says `available`, `downloadable`, `downloading` or `unavailable`.
  The Ask row under the search box says which will read the question before it is asked.
- Chrome fetches the model the first time a page asks for one after a click or key press. Asking a
  question is one: when the model is `downloadable` the site starts the download, sends that
  question to Gemini, and says so under the answer. Later questions are read in the browser.
- The model is several gigabytes and runs on the graphics card.
- `chrome://on-device-internals` shows the model's state.

## Trying it

- The demo (`cd web && npm run demo`) has sample events, alerts and closures.
- The browser console prints `[ask] …` when a model could not read a question, with the reason,
  and `[analytics] ask {engine: …}` with what read it (`on_device`, `cloud` or `words`).
- Checks: `cd web && npm test` (`web/tests/ask.test.mjs`, the same cases as the iPhone app's
  `AskTests.swift`). The model itself is not called there; what it hands back is.
