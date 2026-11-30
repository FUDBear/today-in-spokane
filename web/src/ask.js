// Ask: a plain-sentence question typed into the search box ("What events could I take my kids to
// this weekend", "I saw police on highway 2, whats going on?").
//
// A language model sorts the question into a small search form (askModel.js: the browser's own
// model first, Google's Gemini when there is none, through Firebase AI Logic's hybrid inference).
// It never answers and never sees the listings. This file is the rest: cleaning what the model
// hands back, reading a question by its words when no model can, and looking through the site's
// own events, alerts and road closures. So every result is a real listing.
//
// The iPhone app is the reference (AskPlan.swift, AskSearch); tests/ask.test.mjs has its checks.
import { CATEGORIES, EVENT_KINDS } from "./categories.js";

export const TOPICS = ["events", "news", "roads"];
export const WHENS = ["anytime", "today", "tonight", "tomorrow", "thisWeekend", "thisWeek", "nextWeek"];
export const KINDS = Object.keys(EVENT_KINDS);        // music, sports, arts, family, food, community
export const NEWS_CATEGORIES = Object.keys(CATEGORIES);   // fire, traffic, weather, crime, government, community, schools, sports

export const MOST_EVENTS = 20, MOST_STORIES = 8, MOST_ROADS = 8;

/** A search that reads as a sentence, not a word or two to filter by. */
export function isQuestion(text) {
  const trimmed = (text ?? "").trim();
  return trimmed.endsWith("?") || trimmed.split(/\s+/).filter(Boolean).length >= 3;
}

// ------------------------------------------------------------------ days
const TZ = "America/Los_Angeles";
const pacificDay = (date) => new Intl.DateTimeFormat("en-CA", { timeZone: TZ }).format(date);
const noon = (day) => new Date(`${day}T12:00:00Z`);
function shiftDay(day, by) {
  const date = noon(day);
  date.setUTCDate(date.getUTCDate() + by);
  return date.toISOString().slice(0, 10);
}
const pacificHour = (date) => Number(new Intl.DateTimeFormat("en-US", { hour: "numeric", hourCycle: "h23", timeZone: TZ }).format(date));
/** The moment a Spokane day reaches an hour (standard or daylight time, whichever the day has). */
function pacificAt(day, hour) {
  const hh = String(hour).padStart(2, "0");
  const standard = new Date(`${day}T${hh}:00:00-08:00`);
  return pacificHour(standard) === hour ? standard : new Date(`${day}T${hh}:00:00-07:00`);
}

/** The Spokane days a plan is about, { first, last } as YYYY-MM-DD; null for any time. Weeks end on Sunday. */
export function planDays(plan, now = new Date()) {
  const today = pacificDay(now);
  const weekday = noon(today).getUTCDay();   // Sunday is 0, Saturday 6
  const toSunday = (7 - weekday) % 7;
  const day = (offset) => shiftDay(today, offset);
  switch (plan.when) {
    case "today": case "tonight": return { first: today, last: today };
    case "tomorrow": return { first: day(1), last: day(1) };
    // Saturday and Sunday; on a Sunday, what is left of it.
    case "thisWeekend": return weekday === 0 ? { first: today, last: today } : { first: day(6 - weekday), last: day(7 - weekday) };
    case "thisWeek": return { first: today, last: day(toSunday) };
    case "nextWeek": return { first: day(toSunday + 1), last: day(toSunday + 7) };
    default: return null;
  }
}

// ----------------------------------------------------------------- words
// A numbered highway, however it is written; the number is the first group.
const HIGHWAY = String.raw`(?<![a-z0-9])(?:u\.?\s?s\.?|us|hwy|highway|sr|state route|state highway|route|interstate|i)(?:\s(?:highway|hwy|route))?[\s.-]{0,2}(\d{1,3})(?![0-9])`;

/**
 * Lowercased, punctuation dropped, and a highway written any of its ways turned into one word, so
 * "Highway 2", "Hwy 2", "US 2", "U.S. 2" and "US-2" all read "road2", and "I-90" and "Interstate 90"
 * read "road90".
 */
export function normalized(text) {
  return ` ${String(text ?? "").toLowerCase().normalize("NFD").replace(/[̀-ͯ]/g, "")} `
    .replace(/[’']/g, "")
    .replace(new RegExp(HIGHWAY, "g"), " road$1 ")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

/**
 * How many of the words (already normalized) the text has. A word matches the start of a word
 * ("market" finds "markets"); one that ends in a number matches whole, so highway 2 ("road2") is
 * not highway 27 or 290.
 */
export function mentions(words, text) {
  const haystack = ` ${normalized(text)} `;
  return words.filter((word) => haystack.includes(` ${word}${/\d$/.test(word) ? " " : ""}`)).length;
}

// Words that say nothing about what is wanted ("what", "could", "fun"), or only when. The plan's
// `when` has the days.
export const FILLER_WORDS = new Set([
  "a", "about", "alert", "alerts", "all", "am", "an", "and", "any", "anything", "are", "area", "around", "at", "be", "by", "can",
  "could", "do", "does", "doing", "event", "events", "for", "from", "fun", "get", "go", "going", "good",
  "happening", "happened", "has", "have", "here", "how", "i", "in", "is", "it", "know", "me", "my", "near",
  "nearby", "news", "of", "on", "or", "our", "saw", "see", "should", "so", "some", "something", "spokane",
  "take", "tell", "than", "that", "the", "their", "them", "there", "these", "they", "thing", "things",
  "this", "to", "up", "us", "want", "was", "we", "were", "what", "whats", "when", "where", "which", "who",
  "why", "will", "with", "would", "you", "your",
  "today", "tonight", "tomorrow", "weekend", "week", "now", "next", "morning", "afternoon", "evening", "night",
  "saturday", "sunday", "monday", "tuesday", "wednesday", "thursday", "friday",
]);

// Words that say what kind of thing is wanted, or when, not what to look for. The kinds, categories
// and days carry those, and a listing for a family event rarely says "kids".
export const GENERIC_WORDS = new Set([
  ...FILLER_WORDS,
  "kid", "kids", "child", "children", "family", "families", "music", "concert", "concerts", "show", "shows",
  "sports", "sport", "game", "games", "art", "arts", "theater", "food", "drink", "drinks", "free", "cheap",
  "police", "cops", "cop", "officers", "crime", "fire", "firefighters", "traffic", "weather", "road", "roads",
]);

/**
 * Lowercased, generic words and repeats dropped ("US 2" repeats "highway 2"), six at most. A keyword
 * made only of generic words ("this weekend", "the kids") is dropped too.
 */
export function cleanedKeywords(keywords) {
  const seen = new Set();
  return (Array.isArray(keywords) ? keywords : [])
    .map((word) => String(word ?? "").trim().toLowerCase())
    .filter((word) => {
      if (word.length < 2 || word.split(" ").every((part) => GENERIC_WORDS.has(part))) return false;
      const same = normalized(word);
      if (seen.has(same)) return false;
      seen.add(same);
      return true;
    })
    .slice(0, 6);
}

// ------------------------------------------------------------------ plan
/** What a question is asking for. No usable topic means all three. */
export function makePlan({ topics = [], when = "anytime", eventKinds = [], categories = [], keywords = [], freeOnly = false } = {}) {
  return {
    topics: topics.length ? topics : [...TOPICS],
    when,
    eventKinds,
    categories,
    keywords: cleanedKeywords(keywords),
    freeOnly: Boolean(freeOnly),
  };
}

/**
 * From a model's words. Anything it made up (a topic or kind the site doesn't have) is dropped, and
 * so are repeats. A small model also fills in lists it should have left empty (kinds of event for
 * a question about police): each list counts only for its own topic.
 */
export function planFromModel(raw) {
  const key = (value) => String(value ?? "").trim().toLowerCase();
  const allowed = (values, list) => [...new Set((Array.isArray(values) ? values : []).map(key))].filter((v) => list.includes(v));
  // A list of five or more kinds is every kind, which is no kind in particular. ("any", which the
  // model may pick when the question names no kind, is dropped like any word the site doesn't know.)
  const named = (values) => (values.length >= 5 ? [] : values);
  const topics = allowed(raw?.topics, TOPICS);
  return makePlan({
    topics,
    when: WHENS.find((w) => w.toLowerCase() === key(raw?.when)) ?? "anytime",
    eventKinds: topics.includes("events") ? named(allowed(raw?.eventKinds, KINDS)) : [],
    categories: topics.includes("news") ? named(allowed(raw?.categories, NEWS_CATEGORIES)) : [],
    keywords: raw?.keywords,
    freeOnly: topics.includes("events") && (raw?.freeOnly === true || key(raw?.freeOnly) === "true"),
  });
}

/** The days the question names in so many words ("tonight", "this week"); null when it names none. */
export function daysNamed(question) {
  const text = ` ${normalized(question)} `;
  const says = (...words) => words.some((word) => text.includes(` ${word} `));
  if (says("tonight")) return "tonight";
  if (says("tomorrow")) return "tomorrow";
  if (says("next week", "next weekend")) return "nextWeek";
  if (says("weekend", "saturday", "sunday")) return "thisWeekend";
  if (says("this week")) return "thisWeek";
  if (says("today", "now")) return "today";
  return null;
}

/** True when the question asks for things that cost nothing. */
export function asksForFree(question) {
  const text = ` ${normalized(question)} `;
  return [" free ", " no cost ", " no charge ", " dont cost ", " doesnt cost ", " without paying "].some((words) => text.includes(words));
}

/**
 * A model's reading, held to what the question itself says. A small model sometimes adds what
 * nobody asked for: "free" for a question about kids, or a keyword like "festival". Those can be
 * checked against the question's own words, so they are: `freeOnly` stays only when the question
 * asks for free things, a keyword stays only when one of its words is in the question, and the days
 * and kinds the question names outright are read from its words. (iOS `AskPlan.grounded(in:)`.)
 */
export function groundedPlan(plan, question) {
  const asked = normalized(question).split(" ").filter(Boolean);
  const wordsOf = (keyword) => normalized(keyword).split(" ").filter(Boolean);
  const keywords = plan.keywords.filter((keyword) => wordsOf(keyword).some((word) => {
    if (GENERIC_WORDS.has(word)) return false;
    // A road's number has to be the same road. Other words may be spelled a little differently
    // than the reader typed them ("gonzaga" for "gonzga").
    if (/\d$/.test(word)) return asked.includes(word);
    return asked.some((typed) => typed.startsWith(word.slice(0, 4)));
  }));
  let { when, eventKinds, categories } = plan;
  const topics = [...plan.topics];
  // "Something to do tonight downtown" has no word that could name a kind of event or of news:
  // only filler, the day and a place. So it names none, whatever the model picked.
  const places = new Set(keywords.flatMap(wordsOf));
  if (asked.every((word) => FILLER_WORDS.has(word) || places.has(word))) {
    eventKinds = [];
    categories = [];
  }
  // Days said in so many words are not the model's to change ("this week" is not the weekend).
  // "When do the Chiefs play?" is asking for the day, so it is not about today.
  const named = daysNamed(question);
  if (named) when = named;
  else if (asked[0] === "when") when = "anytime";
  // The same for a kind the question names outright: "will it snow tomorrow" is weather and "is
  // there a fire near Mead" is fire, and nothing else, whatever the model made of them. The model's
  // kinds stand when no word names one ("someone got robbed on Monroe").
  const said = planFromWords(question);
  if (said.eventKinds.length) {
    eventKinds = said.eventKinds;
    if (!topics.includes("events")) topics.unshift("events");
  }
  if (said.categories.length) {
    categories = said.categories;
    if (!topics.includes("news")) topics.push("news");
  }
  return { topics, when, eventKinds, categories, keywords, freeOnly: plan.freeOnly && asksForFree(question) };
}

// The words that name a kind of news. A question read by its words takes the kind from them, and
// then they are not words to look for: "closed" is in every closure and "snow" in every forecast,
// so "Is Division closed?" would list closures nowhere near Division.
export const CATEGORY_WORDS = {
  crime: ["police", "cops", "cop", "officers", "crime", "arrest", "shooting"],
  fire: ["fire", "firefighters", "smoke"],
  traffic: ["traffic", "crash", "crashes", "accident", "accidents", "wreck", "collision", "closed", "closure", "closures", "backup", "roadwork"],
  weather: ["weather", "forecast", "snow", "snowing", "rain", "raining", "wind", "windy", "storm", "storms", "icy", "freezing", "temperature"],
};

// Words that ask, and name nothing ("when do the Chiefs play", "is the bridge open yet"). Only
// for a question read by its words: a model is told to hand back the names alone.
export const ASKING_WORDS = new Set([
  "play", "plays", "playing", "played", "open", "opens", "opened", "start", "starts", "starting", "time", "times",
  "did", "had", "been", "being", "just", "still", "yet", "ever", "again", "ago", "last", "right", "also", "too", "very", "really",
  "heard", "hear", "seen", "look", "looking", "find", "need", "like", "happen", "happens", "got", "getting", "went", "come",
  "coming", "goes", "not", "but", "its", "ive", "theres", "anyone", "someone", "somebody", "anywhere", "somewhere",
  "much", "many", "cost", "costs", "charge", "pay", "paying", "into", "out", "off", "over", "place", "places", "stuff",
  "please", "thanks", "wondering", "lately", "currently",
]);

/**
 * Reads a question by its words alone, for a browser with no model to ask: the days and kinds it
 * names, and the rest as words to look for.
 */
export function planFromWords(question) {
  const text = ` ${normalized(question)} `;
  const says = (...words) => words.some((word) => text.includes(` ${word} `));

  const when = daysNamed(question) ?? "anytime";

  const kinds = [];
  if (says("kid", "kids", "child", "children", "family", "families")) kinds.push("family");
  if (says("music", "concert", "concerts", "band", "bands")) kinds.push("music");
  if (says("sports", "game", "games")) kinds.push("sports");
  if (says("art", "arts", "theater", "theatre", "musical", "museum", "gallery")) kinds.push("arts");   // not "play", which is also what teams do
  if (says("food", "drink", "drinks", "eat", "beer", "wine")) kinds.push("food");

  const categories = Object.keys(CATEGORY_WORDS).filter((category) => says(...CATEGORY_WORDS[category]));

  const topics = [];
  if (kinds.length || says("event", "events", "to do")) topics.push("events");
  if (categories.length) topics.push("news", "roads");

  // The words left over, with a road and its number kept together ("highway 2"). Not the ones
  // that named a kind of news, which the categories now carry, nor the ones that only ask.
  const words = [];
  const rest = String(question ?? "").toLowerCase().replace(new RegExp(HIGHWAY, "g"), (highway) => {
    words.push(highway.trim());
    return " ";
  });
  const named = new Set(Object.values(CATEGORY_WORDS).flat());
  words.push(...normalized(rest).split(" ").filter((word) => word.length >= 3 && !named.has(word) && !ASKING_WORDS.has(word)));
  return makePlan({ topics, when, eventKinds: kinds, categories, keywords: words, freeOnly: asksForFree(question) });
}

// ---------------------------------------------------------- in plain words
const shortDay = (day) => `${noon(day).toLocaleDateString("en-US", { weekday: "short", timeZone: "UTC" })}, ${
  noon(day).toLocaleDateString("en-US", { month: "short", day: "numeric", timeZone: "UTC" })}`;

/**
 * What the site looked for, said back to the reader: "Family events · This weekend (Sat, Nov 28 to
 * Sun, Nov 29)", "Crime & courts, Traffic, Road closures · “highway 2” · Today".
 */
export function planSummary(plan, now = new Date()) {
  const what = [];
  if (plan.topics.includes("events")) {
    const kinds = plan.eventKinds.map((k) => EVENT_KINDS[k].label).join(", ");
    what.push(!plan.eventKinds.length ? "Events" : plan.eventKinds.length === 1 ? `${kinds} events` : `Events: ${kinds}`);
  }
  if (plan.topics.includes("news")) {
    what.push(plan.categories.length ? plan.categories.map((c) => CATEGORIES[c].label).join(", ") : "Alerts");
  }
  if (plan.topics.includes("roads")) what.push("Road closures");
  const parts = [what.join(", ")];
  if (plan.freeOnly) parts.push("Free");
  if (plan.keywords.length) parts.push(plan.keywords.map((word) => `“${word}”`).join(", "));
  const days = planDays(plan, now);
  if (days) {
    const span = days.first === days.last ? shortDay(days.first) : `${shortDay(days.first)} to ${shortDay(days.last)}`;
    parts.push({ today: "Today", tonight: "Tonight", tomorrow: `Tomorrow (${span})`, thisWeekend: `This weekend (${span})`,
      thisWeek: `This week (${span})`, nextWeek: `Next week (${span})` }[plan.when]);
  }
  return parts.filter(Boolean).join(" · ");
}

// ---------------------------------------------------------------- search
/**
 * Looks through the site's listings for what a question asked for.
 *   events: as data.js hands them out (start a Date, startDay/endDay Spokane days, kind, price…)
 *   alerts: the timeline entries the site has loaded (today, and any earlier day opened)
 *   roads:  the road closures, in the Roads tab's order
 * `eventsMissedWords` / `storiesMissedWords`: nothing listed mentions the question's words, so
 * these match only the rest of it (the kind and the days; the category's latest).
 */
export function askResults(plan, { events = [], alerts = [], roads = [], now = new Date() } = {}) {
  const out = { events: [], stories: [], roads: [], eventsMissedWords: false, storiesMissedWords: false, count: 0 };
  const today = pacificDay(now);
  const days = planDays(plan, now);
  const words = plan.keywords.map(normalized).filter(Boolean);

  if (plan.topics.includes("events")) {
    let found = events.filter((e) => e.endDay >= today);   // still listed
    if (days) found = found.filter((e) => e.startDay <= days.last && e.endDay >= days.first);
    if (plan.when === "tonight") {
      // Tonight: what starts from late afternoon on, and listings that give no time.
      const evening = pacificAt(today, 16);
      found = found.filter((e) => e.allDay || e.start >= evening);
    }
    if (plan.eventKinds.length) found = found.filter((e) => plan.eventKinds.includes(EVENT_KINDS[e.kind] ? e.kind : "community"));
    if (plan.freeOnly) found = found.filter((e) => (e.price ?? "").toLowerCase().includes("free"));
    if (words.length) {
      const mentioning = found.filter((e) => mentions(words, `${e.title} ${e.venue ?? ""} ${e.address ?? ""} ${e.description ?? ""}`) > 0);
      // A question with a kind or days still has an answer when no listing says its words.
      const hasOtherLimits = plan.eventKinds.length > 0 || days !== null || plan.freeOnly;
      if (mentioning.length) found = mentioning;
      else if (hasOtherLimits) out.eventsMissedWords = found.length > 0;
      else found = [];
    }
    out.events = [...found].sort((a, b) => a.start - b.start || String(a.title).localeCompare(String(b.title))).slice(0, MOST_EVENTS);
  }

  // Alerts are what has happened: a question about days still to come has none.
  if (plan.topics.includes("news") && (!days || days.first <= today)) {
    const newestFirst = (a, b) => b.time - a.time;
    let found = alerts;
    if (days) found = found.filter((a) => { const day = a.day ?? pacificDay(a.time); return day >= days.first && day <= days.last; });
    const inCategory = plan.categories.length ? found.filter((a) => plan.categories.includes(a.category)) : found;
    if (!words.length) {
      found = inCategory;
    } else {
      const scored = found.map((a) => [a, mentions(words, `${a.headline} ${a.summary ?? ""} ${a.where ?? ""} ${a.sourceLine ?? ""}`)])
        .filter(([, count]) => count > 0);
      if (!scored.length) {
        // Nothing says the words: the category's latest, when the question named one.
        found = plan.categories.length ? inCategory : [];
        out.storiesMissedWords = found.length > 0;
      } else {
        // Most words first, then the ones in the question's categories, then newest.
        const wanted = (a) => (plan.categories.includes(a.category) ? 0 : 1);
        out.stories = scored.sort(([a, countA], [b, countB]) => countB - countA || wanted(a) - wanted(b) || newestFirst(a, b))
          .map(([a]) => a).slice(0, MOST_STORIES);
      }
    }
    if (!out.stories.length) out.stories = [...found].sort(newestFirst).slice(0, MOST_STORIES);
  }

  // Weather on a coming day ("will it snow tomorrow?") is not something that has happened, but the
  // latest morning forecast is about exactly that.
  if (plan.topics.includes("news") && plan.categories.includes("weather") && days && days.first > today) {
    const forecast = alerts.filter((a) => a.forecast).sort((a, b) => b.time - a.time)[0];
    if (forecast) out.stories = [forecast];
  }

  // Closures are listed while they last. With words, only the ones that mention them, and those
  // are worth showing for a question about alerts too ("police on highway 2"). Every closure only
  // for a question about roads or traffic: one about the weather or a fire, with no road named, is
  // not asking for the list. A report that only says it has nothing to report ("No current
  // information available") answers nothing.
  const wantsRoads = plan.topics.includes("roads") && (words.length > 0 || !plan.categories.length || plan.categories.includes("traffic"));
  if (wantsRoads || (plan.topics.includes("news") && words.length)) {
    const listed = roads.filter((r) => !String(r.text ?? "").toLowerCase().includes("no current information"));
    const found = words.length
      ? listed.filter((r) => mentions(words, `${r.title ?? ""} ${r.text ?? ""} ${r.context ?? ""} ${(r.roads ?? []).join(" ")}`) > 0)
      : listed;
    out.roads = found.slice(0, MOST_ROADS);
  }
  // "Is Division closed?": closures on Division answer it. Crashes somewhere else, listed only
  // because no alert mentions Division, do not.
  if (out.storiesMissedWords && out.roads.length && plan.categories.length === 1 && plan.categories[0] === "traffic") {
    out.stories = [];
    out.storiesMissedWords = false;
  }
  out.count = out.events.length + out.stories.length + out.roads.length;
  return out;
}

/**
 * The found events under day headings, [[day, events], …]. One that began before the first asked
 * day goes under that day: a festival that began Thursday answers a question about the weekend
 * under Saturday, not under today.
 */
export function eventsByDay(events, firstDay) {
  const groups = {};
  for (const e of events) (groups[e.startDay < firstDay ? firstDay : e.startDay] ??= []).push(e);
  return Object.entries(groups).sort(([a], [b]) => a.localeCompare(b));
}

// ----------------------------------------------------------------- model
/** What the model is told, word for word as the iPhone app tells it. It sorts the question; it does not answer it. */
export function instructions(now = new Date()) {
  const today = now.toLocaleDateString("en-US", { weekday: "long", month: "long", day: "numeric", timeZone: TZ });
  return `You sort a reader's question for a local news app in Spokane, Washington into a search. You never answer the question and never add facts. Today is ${today}.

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
"Anything fun going on Saturday at Riverfront Park?" -> topics events; when thisWeekend; eventKinds any; keywords "riverfront park".`;
}

// The kinds have an "any" to pick, because a small model asked to leave a list empty fills it with
// its first value instead ("something to do tonight" came back as music events).
export const KINDS_ASKED = ["any", ...KINDS];
export const CATEGORIES_ASKED = ["any", ...NEWS_CATEGORIES];

/** The form the model fills in, as a JSON schema (the browser's own model takes it as it is). */
export const ASK_SCHEMA = {
  type: "object",
  properties: {
    topics: { type: "array", description: "The parts of the app the question is about.", items: { type: "string", enum: TOPICS } },
    when: { type: "string", description: "The days the question is about.", enum: WHENS },
    eventKinds: { type: "array", description: "Kinds of event wanted. any when the question is not about events or names no kind.",
      items: { type: "string", enum: KINDS_ASKED } },
    categories: { type: "array", description: "Kinds of news wanted. any when the question is not about news or names no kind.",
      items: { type: "string", enum: CATEGORIES_ASKED } },
    keywords: { type: "array", description: "Places, roads, venues, teams and names from the question, lowercased. Often empty.",
      items: { type: "string" }, maxItems: 4 },
    freeOnly: { type: "boolean", description: "True only when the question asks for free things." },
  },
  required: ["topics", "when", "eventKinds", "categories", "keywords", "freeOnly"],
  additionalProperties: false,
};

/** The model's reply as an object: a small model sometimes wraps its JSON in a code fence or a sentence. */
export function parseReply(text) {
  const reply = String(text ?? "");
  const from = reply.indexOf("{"), to = reply.lastIndexOf("}");
  if (from < 0 || to <= from) throw new Error("the model's reply has no form in it");
  return JSON.parse(reply.slice(from, to + 1));
}
