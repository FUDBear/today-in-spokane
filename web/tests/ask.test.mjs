// Ask: a plain-sentence question is sorted into a search (by a model, or by its words), and the
// site's own listings answer it. The model itself is not called here; what it hands back is.
// The same checks as the iPhone app's AskTests.swift. Run: node --test tests/
import assert from "node:assert/strict";
import { test } from "node:test";
import {
  ASK_SCHEMA, askResults, asksForFree, cleanedKeywords, daysNamed, eventsByDay, groundedPlan, instructions, isQuestion, makePlan, mentions,
  normalized, parseReply, planDays, planFromModel, planFromWords, planSummary,
} from "../src/ask.js";

// Noon on Thursday, November 19, 2026 in Spokane.
const now = new Date("2026-11-19T12:00:00-08:00");
const TODAY = "2026-11-19";
const dayOf = (offset) => {
  const date = new Date(`${TODAY}T12:00:00Z`);
  date.setUTCDate(date.getUTCDate() + offset);
  return date.toISOString().slice(0, 10);
};
const at = (offset, hour, minute = 0) =>
  new Date(`${dayOf(offset)}T${String(hour).padStart(2, "0")}:${String(minute).padStart(2, "0")}:00-08:00`);
const span = (first, last) => ({ first: dayOf(first), last: dayOf(last) });

const alert = (id, category, headline, hoursAgo = 1) =>
  ({ id, category, headline, summary: "", where: "", sourceLine: "", time: new Date(now.getTime() - hoursAgo * 3600000), day: TODAY });
// An event as data.js hands it out (toEvents): an all-day event's end is its last day.
const event = (id, title, start, { end = null, allDay = false, venue = "", kind = "community", price } = {}) => {
  const startDay = dayOf(Math.round((start - at(0, 0)) / 86400000 - 0.49));
  const endDay = allDay && end ? dayOf(Math.round((end - at(0, 0)) / 86400000 - 0.49)) : startDay;
  return { id, key: id, title, start, end, allDay, venue, kind, price, startDay, endDay };
};
const ids = (list) => list.map((item) => item.id);

// ------------------------------------------------- reading the question
test("a highway reads the same however it is written", () => {
  for (const text of ["Highway 2", "hwy 2", "US 2", "U.S. 2", "US-2", "US Highway 2", "SR 2", "State Route 2"]) {
    assert.equal(normalized(text), "road2", text);
  }
  assert.equal(normalized("I-90 at Sunset Hill"), "road90 at sunset hill");
  assert.equal(normalized("Interstate 90"), "road90");
  assert.equal(normalized("Join us, 2 nights"), "join us 2 nights", "a comma keeps the words apart");
  assert.equal(normalized("Auntie’s Bookstore: story time!"), "aunties bookstore story time");

  // Highway 2 is not highway 27 or 290, but a plain word finds its longer forms.
  assert.equal(mentions(["road2"], "Police activity on US 2 at Farwell Road"), 1);
  assert.equal(mentions(["road2"], "Roadwork on SR 27 and SR 290"), 0);
  assert.equal(mentions(["market", "gonzaga"], "Winter markets downtown"), 1);
});

test("what a model hands back is cleaned up", () => {
  // A small model fills in lists it should leave empty, repeats itself and invents values.
  const plan = planFromModel({
    topics: ["news", "roads", "News", "sports betting"], when: "today", eventKinds: ["music", "sports"],
    categories: ["crime", "traffic", "crime", "aliens"], keywords: ["Highway 2", "police", "US 2", "spokane", " "], freeOnly: true,
  });
  assert.deepEqual(plan.topics, ["news", "roads"]);
  assert.equal(plan.when, "today");
  assert.deepEqual(plan.eventKinds, [], "kinds of event count only for a question about events");
  assert.deepEqual(plan.categories, ["crime", "traffic"]);
  assert.deepEqual(plan.keywords, ["highway 2"], "generic words go, and US 2 is highway 2 again");
  assert.equal(plan.freeOnly, false);

  assert.deepEqual(
    planFromModel({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"], categories: ["crime"], keywords: ["kids", "music"], freeOnly: false }),
    makePlan({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"] }));
  assert.equal(planFromModel({ topics: ["events"], when: "THISWEEKEND" }).when, "thisWeekend");

  // Nothing usable: every topic, any time.
  assert.deepEqual(planFromModel({ topics: [], when: "someday", eventKinds: [], categories: [], keywords: [], freeOnly: false }), makePlan());
  assert.deepEqual(planFromModel(null), makePlan());
  assert.deepEqual(planFromModel({ topics: "events", keywords: "gonzaga" }), makePlan(), "a list that is not a list is dropped");
  assert.equal(cleanedKeywords(["a", "b", "c", "dd", "ee", "ff", "gg", "hh", "ii"]).length, 6, "six at most");
});

test("a question is read by its words when there is no model", () => {
  assert.deepEqual(planFromWords("What events could I take my kids to this weekend"),
    makePlan({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"] }));
  assert.deepEqual(planFromWords("I saw police on highway 2, whats going on?"),
    makePlan({ topics: ["news", "roads"], categories: ["crime"], keywords: ["highway 2"] }));
  assert.deepEqual(planFromWords("Any free concerts tonight?"),
    makePlan({ topics: ["events"], when: "tonight", eventKinds: ["music"], freeOnly: true }));
  // Nothing it knows: every topic, the words as they are.
  assert.deepEqual(planFromWords("Gonzaga Manito"), makePlan({ keywords: ["gonzaga", "manito"] }));
  assert.equal(planFromWords("anything to do next week").when, "nextWeek");
});

test("by its words, a word that named a kind of news or only asks is not looked for", () => {
  // "closed" is in every closure: it says traffic, and the place is the word to look for.
  assert.deepEqual(planFromWords("Is Division closed?"),
    makePlan({ topics: ["news", "roads"], categories: ["traffic"], keywords: ["division"] }));
  assert.deepEqual(planFromWords("any crashes on I-90"),
    makePlan({ topics: ["news", "roads"], categories: ["traffic"], keywords: ["i-90"] }));
  assert.deepEqual(planFromWords("will it snow tomorrow"),
    makePlan({ topics: ["news", "roads"], when: "tomorrow", categories: ["weather"] }));
  // "play" asks; it would find The Nutcracker among the games.
  assert.deepEqual(planFromWords("when do the Chiefs play"), makePlan({ keywords: ["chiefs"] }));
  assert.deepEqual(planFromWords("is the Monroe bridge open yet"), makePlan({ keywords: ["monroe", "bridge"] }));
  // A word that names a kind of event still narrows the events of that kind.
  assert.deepEqual(planFromWords("any beer festivals this weekend").keywords, ["beer", "festivals"]);
});

test("only sentences are questions", () => {
  assert.equal(isQuestion("What could I take my kids to"), true);
  assert.equal(isQuestion("Division closed?"), true);
  assert.equal(isQuestion("division"), false);
  assert.equal(isQuestion("  I-90 crash "), false);
});

test("the model is told the date and not to answer", () => {
  const text = instructions(now);
  assert.ok(text.includes("Today is Thursday, November 19."));
  assert.ok(text.includes("You never answer the question"));
  assert.ok(text.length < 4000, "well inside the on-device model's room");
  assert.deepEqual(ASK_SCHEMA.required, Object.keys(ASK_SCHEMA.properties));
});

test("a model's reply is read even when it is wrapped", () => {
  assert.deepEqual(parseReply('```json\n{"topics":["events"],"when":"tonight"}\n```'), { topics: ["events"], when: "tonight" });
  assert.throws(() => parseReply("I can't help with that."));
});

// ------------------------------------------------------------- the days
test("the days a question is about", () => {
  const days = (when, from = now) => planDays(makePlan({ when }), from);
  assert.equal(days("anytime"), null);
  assert.deepEqual(days("today"), span(0, 0));
  assert.deepEqual(days("tonight"), span(0, 0));
  assert.deepEqual(days("tomorrow"), span(1, 1));
  assert.deepEqual(days("thisWeekend"), span(2, 3), "Saturday and Sunday");
  assert.deepEqual(days("thisWeek"), span(0, 3), "through Sunday");
  assert.deepEqual(days("nextWeek"), span(4, 10), "Monday through Sunday");
  // On the weekend itself.
  assert.deepEqual(days("thisWeekend", at(2, 9)), span(2, 3));
  assert.deepEqual(days("thisWeekend", at(3, 9)), span(3, 3), "on a Sunday, what is left of it");
  assert.deepEqual(days("thisWeek", at(3, 9)), span(3, 3));
  // Late evening in Spokane is still that day (it is already tomorrow in UTC).
  assert.deepEqual(days("today", at(0, 23, 30)), span(0, 0));
});

test("what was looked for is said back", () => {
  assert.equal(planSummary(makePlan({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"] }), now),
    "Family events · This weekend (Sat, Nov 21 to Sun, Nov 22)");
  assert.equal(planSummary(makePlan({ topics: ["news", "roads"], when: "today", categories: ["crime", "traffic"], keywords: ["highway 2"] }), now),
    "Crime & courts, Traffic, Road closures · “highway 2” · Today");
  assert.equal(planSummary(makePlan({ topics: ["events"], when: "tonight", eventKinds: ["music"], freeOnly: true }), now),
    "Music events · Free · Tonight");
  assert.equal(planSummary(makePlan({ topics: ["events"], when: "tomorrow" }), now), "Events · Tomorrow (Fri, Nov 20)");
  assert.equal(planSummary(makePlan({ keywords: ["gonzaga"] }), now), "Events, Alerts, Road closures · “gonzaga”");
});

// ----------------------------------------------------------- the answer
const events = [
  event("event-skate", "Skate Ribbon opening", at(0, 0), { end: at(2, 0), allDay: true, venue: "Riverfront Park", kind: "family" }),
  event("event-story", "Story time", at(1, 11), { venue: "Auntie’s Bookstore", kind: "family", price: "Free" }),
  event("event-build", "Family build day", at(3, 10), { venue: "Mobius Discovery Center", kind: "family", price: "$12" }),
  event("event-zags", "Gonzaga vs. Saint Mary’s", at(2, 18), { venue: "McCarthey Athletic Center", kind: "sports" }),
  event("event-jazz", "Jazz night", at(0, 19), { venue: "Zola", kind: "music", price: "Free" }),
  event("event-matinee", "Lunch concert", at(0, 12), { venue: "The Fox", kind: "music", price: "Free" }),
  event("event-gone", "Last week’s fair", at(-3, 10), { kind: "family" }),
];

test("events for kids this weekend", () => {
  const plan = makePlan({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"] });
  const results = askResults(plan, { events, alerts: [alert("1", "crime", "Arrest downtown")], roads: [], now });
  // The ribbon started Thursday and runs through Saturday; story time is Friday.
  assert.deepEqual(ids(results.events), ["event-skate", "event-build"]);
  assert.ok(!results.stories.length && !results.roads.length, "only what the question is about");
  assert.equal(results.eventsMissedWords, false);
  // The ribbon goes under Saturday, the first day asked about, not under the Thursday it began.
  assert.deepEqual(eventsByDay(results.events, planDays(plan, now).first).map(([day, list]) => [day, ids(list)]),
    [[dayOf(2), ["event-skate"]], [dayOf(3), ["event-build"]]]);
});

test("events tonight, free and by name", () => {
  const tonight = askResults(makePlan({ topics: ["events"], when: "tonight", eventKinds: ["music"], freeOnly: true }), { events, now });
  assert.deepEqual(ids(tonight.events), ["event-jazz"], "the lunch concert is not tonight");

  // A name narrows the list when a listing has it.
  const zags = askResults(makePlan({ topics: ["events"], when: "thisWeek", eventKinds: ["sports"], keywords: ["gonzaga"] }), { events, now });
  assert.deepEqual(ids(zags.events), ["event-zags"]);

  // When no listing has it, the rest of the question still answers, and the screen says so.
  const chiefs = askResults(makePlan({ topics: ["events"], when: "thisWeek", eventKinds: ["sports"], keywords: ["chiefs"] }), { events, now });
  assert.deepEqual(ids(chiefs.events), ["event-zags"]);
  assert.equal(chiefs.eventsMissedWords, true);

  // A name alone that nothing has finds nothing.
  const nothing = askResults(makePlan({ topics: ["events"], keywords: ["lollapalooza"] }), { events, now });
  assert.equal(nothing.count, 0);
});

test("police on highway 2", () => {
  const alerts = [
    alert("scanner-4", "crime", "Police activity reported on US 2 at North Farwell Road", 0.2),
    alert("2", "crime", "Arrest after a chase on Division", 3),
    alert("3", "traffic", "Crash blocks a lane of U.S. 2 near Airway Heights", 2),
    alert("4", "community", "Food drive on Saturday", 1),
  ];
  const roads = [
    { id: "r1", source: "WSDOT", text: "Roadwork on SR 27 at milepost 87.", impact: "medium", roads: ["SR 27"] },
    { id: "r2", source: "WSDOT", text: "US 2 westbound: right lane closed at Flint Road.", impact: "low", roads: ["US 2"] },
  ];
  const plan = makePlan({ topics: ["news", "roads"], when: "today", categories: ["crime", "traffic"], keywords: ["highway 2"] });
  const results = askResults(plan, { events, alerts, roads, now });
  assert.deepEqual(ids(results.stories), ["scanner-4", "3"], "the alerts that mention it, newest first");
  assert.deepEqual(ids(results.roads), ["r2"], "highway 2, not highway 27");
  assert.equal(results.events.length, 0);
  assert.equal(results.storiesMissedWords, false);
  assert.equal(results.count, 3);

  // Nothing mentions the road: the latest police alerts, and the screen says so.
  const other = askResults(makePlan({ topics: ["news", "roads"], when: "today", categories: ["crime"], keywords: ["highway 395"] }),
    { alerts, roads, now });
  assert.deepEqual(ids(other.stories), ["scanner-4", "2"]);
  assert.equal(other.storiesMissedWords, true);
  assert.equal(other.roads.length, 0);
});

test("alerts are only what has happened", () => {
  const alerts = [alert("1", "crime", "Arrest downtown"), { ...alert("2", "fire", "Brush fire near Cheney", 30), day: dayOf(-1) }];
  // Tomorrow has no alerts yet.
  assert.equal(askResults(makePlan({ topics: ["news"], when: "tomorrow" }), { alerts, now }).count, 0);
  // Today leaves out yesterday's.
  assert.deepEqual(ids(askResults(makePlan({ topics: ["news"], when: "today" }), { alerts, now }).stories), ["1"]);
  // A kind of news, any time.
  assert.deepEqual(ids(askResults(makePlan({ topics: ["news"], categories: ["fire"] }), { alerts, now }).stories), ["2"]);
});

test("every road closure when the question names no road", () => {
  const roads = [
    { id: "r1", source: "WSDOT", text: "I-90 closed at Sunset Hill.", impact: "high", roads: ["I-90"] },
    { id: "r2", source: "City of Spokane", text: "Washington Street closed.", impact: "high", roads: [] },
  ];
  assert.deepEqual(ids(askResults(makePlan({ topics: ["roads"], when: "today" }), { roads, now }).roads), ["r1", "r2"]);
  assert.deepEqual(ids(askResults(makePlan({ topics: ["roads"], keywords: ["interstate 90"] }), { roads, now }).roads), ["r1"]);
});

// ---------------------------------------- held to the question (Nov 28)
// Readings the on-device model gave on an iPhone 16 Pro (Nov 28), and what the site keeps.
test("a model's reading is held to the question", () => {
  const held = (raw, question) => groundedPlan(planFromModel(raw), question);
  const kids = "What events could I take my kids to this weekend";
  // "Free" and two keywords nobody asked for, and the day as a keyword.
  assert.deepEqual(
    held({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"], categories: [], keywords: ["park", "festival", "this weekend"], freeOnly: true }, kids),
    makePlan({ topics: ["events"], when: "thisWeekend", eventKinds: ["family"] }));
  // Every kind is no kind, and "any" is dropped like a word the site doesn't know.
  assert.deepEqual(
    planFromModel({ topics: ["events", "news", "roads"], when: "thisWeekend", eventKinds: ["music", "sports", "arts", "family", "food", "community"],
      categories: ["fire", "traffic", "weather", "crime", "government", "community", "schools", "sports"], keywords: [], freeOnly: false }),
    makePlan({ when: "thisWeekend" }));
  assert.deepEqual(planFromModel({ topics: ["events", "news"], eventKinds: ["any"], categories: ["any", "crime"] }),
    makePlan({ topics: ["events", "news"], categories: ["crime"] }));

  // A question that asks for free things keeps it, and a road keeps its number.
  assert.equal(groundedPlan(makePlan({ topics: ["events"], eventKinds: ["music"], freeOnly: true }), "Any free concerts tonight?").freeOnly, true);
  assert.deepEqual(groundedPlan(makePlan({ topics: ["news", "roads"], keywords: ["highway 2", "highway 27"] }), "I saw police on US 2, whats going on?").keywords,
    ["highway 2"]);
  // A name the model spelled right stays; one it added to goes with its place.
  assert.deepEqual(groundedPlan(makePlan({ keywords: ["gonzaga"] }), "when does gonzga play").keywords, ["gonzaga"]);
  assert.deepEqual(groundedPlan(makePlan({ keywords: ["riverfront park"] }), "whats at riverfront tonight").keywords, ["riverfront park"]);

  // No word that could name a kind: the model's "music" goes. A word that could: it stays.
  assert.deepEqual(
    groundedPlan(makePlan({ topics: ["events"], when: "tonight", eventKinds: ["music"], keywords: ["downtown"] }), "something to do tonight downtown"),
    makePlan({ topics: ["events"], when: "tonight", keywords: ["downtown"] }));
  assert.deepEqual(
    groundedPlan(makePlan({ topics: ["news"], when: "today", categories: ["community"], keywords: ["spokane valley"] }), "what happened in Spokane Valley today").categories, []);
  assert.deepEqual(groundedPlan(makePlan({ topics: ["events"], eventKinds: ["music"] }), "where can I hear live bands").eventKinds, ["music"]);

  // Days the question names are read from its words; ones it doesn't are the model's.
  assert.equal(groundedPlan(makePlan({ topics: ["events"], when: "thisWeekend", eventKinds: ["music"] }), "where can I hear live music this week").when, "thisWeek");
  assert.equal(groundedPlan(makePlan({ topics: ["news", "roads"], when: "today", categories: ["crime"] }), "I saw police on highway 2, whats going on?").when, "today");
  // Kinds the question names outright are read from its words too.
  assert.deepEqual(groundedPlan(makePlan({ topics: ["news"], when: "tomorrow", keywords: ["snow"] }), "will it snow tomorrow"),
    makePlan({ topics: ["news"], when: "tomorrow", categories: ["weather"], keywords: ["snow"] }));
  assert.deepEqual(
    groundedPlan(makePlan({ topics: ["news", "roads"], when: "today", categories: ["fire", "traffic"], keywords: ["mead"] }), "is there a fire near Mead").categories, ["fire"]);
  assert.deepEqual(groundedPlan(makePlan({ topics: ["news", "roads"], keywords: ["alerts"] }), "any weather alerts today"),
    makePlan({ topics: ["news", "roads"], when: "today", categories: ["weather"] }));
  const chiefs = groundedPlan(makePlan({ topics: ["events"], when: "today", eventKinds: ["sports"], keywords: ["chiefs"] }), "when do the Chiefs play");
  assert.deepEqual(chiefs.eventKinds, ["sports"], "play is not the theater");
  assert.equal(chiefs.when, "anytime", "asking when is not asking about today");
  assert.deepEqual(groundedPlan(makePlan({ topics: ["roads"], keywords: ["i-90"] }), "any crashes on I-90"),
    makePlan({ topics: ["roads", "news"], categories: ["traffic"], keywords: ["i-90"] }));
  assert.equal(daysNamed("anything next weekend?"), "nextWeek");
  assert.equal(daysNamed("Is Division closed?"), null);
  assert.equal(asksForFree("what could we do this weekend"), false);
  assert.equal(asksForFree("what doesn't cost money this weekend"), true);
});

test("weather on a coming day is the latest forecast", () => {
  const alerts = [
    alert("1", "crime", "Arrest downtown"),
    { ...alert("forecast-0", "weather", "Cloudy, high of 40", 29), day: dayOf(-1), forecast: {} },
    { ...alert("forecast-1", "weather", "Snow showers tomorrow, high of 34", 5), forecast: {} },
    alert("nws-1", "weather", "Wind advisory until 6 PM", 2),
  ];
  const tomorrow = askResults(makePlan({ topics: ["news"], when: "tomorrow", categories: ["weather"], keywords: ["snow"] }), { alerts, now });
  assert.deepEqual(ids(tomorrow.stories), ["forecast-1"]);
  // Today is what has been posted today: the advisory and the forecast.
  assert.deepEqual(ids(askResults(makePlan({ topics: ["news"], when: "today", categories: ["weather"] }), { alerts, now }).stories), ["nws-1", "forecast-1"]);
  // Not for other kinds of news: nothing has happened tomorrow.
  assert.equal(askResults(makePlan({ topics: ["news"], when: "tomorrow", categories: ["crime"] }), { alerts, now }).count, 0);
});

test("closures answer a question about a road", () => {
  const alerts = [alert("1", "traffic", "Crash reported on East Empire Avenue"), alert("2", "traffic", "Crash on North Washington Street")];
  const roads = [
    { id: "r1", source: "WSDOT", text: "Division St., right lane closed at Lincoln.", impact: "low", roads: ["Division"] },
    { id: "r2", source: "WSDOT", text: "Roadwork on SR 27 at milepost 87.", impact: "medium", roads: ["SR 27"] },
  ];
  const division = askResults(makePlan({ topics: ["roads", "news"], when: "today", categories: ["traffic"], keywords: ["division"] }), { alerts, roads, now });
  assert.deepEqual(ids(division.roads), ["r1"]);
  assert.equal(division.stories.length, 0, "crashes somewhere else do not answer it");
  assert.equal(division.storiesMissedWords, false);
  assert.equal(division.count, 1);
  // No closure there either: the latest crashes, and the screen says none mentions it.
  const monroe = askResults(makePlan({ topics: ["roads", "news"], when: "today", categories: ["traffic"], keywords: ["monroe"] }), { alerts, roads, now });
  assert.equal(monroe.stories.length, 2);
  assert.equal(monroe.storiesMissedWords, true);

  // A question about the weather is not asking for every closure, and a report with nothing to
  // report is not an answer.
  assert.equal(askResults(makePlan({ topics: ["news", "roads"], when: "today", categories: ["weather"] }), { roads, now }).roads.length, 0);
  const nothing = { id: "r3", source: "WSDOT", text: "US2 FROM SPOKANE TO NEWPORT: There is no current information available at this time.", impact: "low", roads: ["US 2"] };
  assert.equal(askResults(makePlan({ topics: ["roads"], keywords: ["highway 2"] }), { roads: [nothing], now }).count, 0);
});

test("the model is given any to pick, and told when", () => {
  assert.equal(ASK_SCHEMA.properties.eventKinds.items.enum[0], "any");
  assert.equal(ASK_SCHEMA.properties.categories.items.enum[0], "any");
  assert.ok(instructions(now).includes("names no kind: say any."));
  assert.ok(instructions(now).includes("Anything fun going on Saturday at Riverfront Park?"));
});
