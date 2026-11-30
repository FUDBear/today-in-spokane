import { useCallback, useEffect, useRef, useState } from "react";
import { onAuthStateChanged } from "firebase/auth";
import { Timestamp, addDoc, collection, deleteField, doc, getDocFromServer, getDocs, onSnapshot, serverTimestamp, setDoc, writeBatch } from "firebase/firestore";
import pkg from "../package.json";
import { auth, db, registerClient } from "./firebase.js";
import { CATEGORIES, reportCategory, siteCategory } from "./categories.js";

// `vite --mode demo` shows sample alerts without signing in (layout work only; never deployed).
export const DEMO = import.meta.env.VITE_DEMO === "1";

// Alerts are filed by Pacific calendar day: one Firestore document per day (days/YYYY-MM-DD),
// so showing a day costs a single read however many alerts it holds.
const TZ = "America/Los_Angeles";
export const pacificDay = (date) => new Intl.DateTimeFormat("en-CA", { timeZone: TZ }).format(date);

export function shiftDay(day, by) {
  const date = new Date(`${day}T12:00:00Z`);
  date.setUTCDate(date.getUTCDate() + by);
  return date.toISOString().slice(0, 10);
}

export const longDate = (day) =>
  new Date(`${day}T12:00:00Z`).toLocaleDateString("en-US", { weekday: "long", month: "long", day: "numeric", timeZone: "UTC" });

export const clock = (date) => date.toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit", timeZone: TZ });
export const hourLabel = (date) => date.toLocaleTimeString("en-US", { hour: "numeric", timeZone: TZ });

/** One entry of a day document -> the shape the screens use. */
function toAlert(day, raw) {
  // Shown: when the alert was posted; older entries have only reportedAt.
  const when = raw.postedAt ?? raw.reportedAt;
  const time = when?.toDate ? when.toDate() : new Date(when);
  return {
    id: String(raw.id),
    day,
    category: siteCategory(raw.category),
    time,
    headline: raw.headline || raw.alert,
    summary: raw.detail || raw.alert,   // the fuller paragraph when there is one, else the short alert
    where: raw.where || "",
    isUpdate: raw.kind === "update",
    breaking: (raw.urgency ?? 0) >= 4,
    lat: typeof raw.lat === "number" ? raw.lat : undefined,   // fire and traffic alerts placed at a corner
    lng: typeof raw.lng === "number" ? raw.lng : undefined,
    sources: [],
    sourceLine: "",
  };
}

/** Live alerts for each requested day: { [day]: alerts[] } (a day is missing until it has loaded). */
export function useDays(days) {
  const [byDay, setByDay] = useState({});
  const [denied, setDenied] = useState(false);
  const subscriptions = useRef(new Map());
  const key = days.join(",");

  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) =>
        setByDay(Object.fromEntries(days.map((day) => [day, demo.alertsFor(day).map((a) => toAlert(day, a))]))));
      return;
    }
    const wanted = new Set(days);
    for (const [day, unsubscribe] of subscriptions.current) {
      if (!wanted.has(day)) {
        unsubscribe();
        subscriptions.current.delete(day);
      }
    }
    // Only days not already open are subscribed: every subscribe is a billed read.
    for (const day of days) {
      if (subscriptions.current.has(day)) continue;
      subscriptions.current.set(day, onSnapshot(
        doc(db, "days", day),
        (snapshot) => setByDay((prev) => ({
          ...prev, [day]: (snapshot.exists() ? snapshot.data().alerts ?? [] : []).map((a) => toAlert(day, a)),
        })),
        (error) => (error.code === "permission-denied" ? setDenied(true) : setByDay((prev) => ({ ...prev, [day]: [] })))
      ));
    }
  }, [key]);   // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => () => {
    for (const unsubscribe of subscriptions.current.values()) unsubscribe();
    subscriptions.current.clear();
  }, []);

  // Pull-to-refresh: ask the server directly instead of waiting for the live connection (one read per day shown).
  const refresh = useCallback(async () => {
    if (DEMO) return;
    const fresh = await Promise.all(key.split(",").map(async (day) => {
      const snapshot = await getDocFromServer(doc(db, "days", day));
      return [day, (snapshot.exists() ? snapshot.data().alerts ?? [] : []).map((a) => toAlert(day, a))];
    }));
    setByDay((prev) => ({ ...prev, ...Object.fromEntries(fresh) }));
  }, [key]);

  return { byDay, denied, refresh };
}

/** Temperature, AQI and gas prices published by the PC to meta/conditions. null when missing or older than 3 hours. */
export function useConditions() {
  const [conditions, setConditions] = useState(null);
  const accept = useCallback((snapshot) => {
    const data = snapshot.data();
    const updated = data?.updatedAt?.toDate?.();
    setConditions(updated && Date.now() - updated < 3 * 3600 * 1000 ? data : null);
  }, []);
  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) => setConditions(demo.conditions));
      return;
    }
    return onSnapshot(doc(db, "meta", "conditions"), accept, () => setConditions(null));
  }, [accept]);
  const refresh = useCallback(async () => {
    if (!DEMO) accept(await getDocFromServer(doc(db, "meta", "conditions")));
  }, [accept]);
  return [conditions, refresh];
}

/**
 * Local sports scores, one document per day (scores/YYYY-MM-DD), copied from The Spokesman-Review's
 * scoreboard. Loaded only once the Scores view has been opened, so other visits cost nothing extra.
 */
export function useScores(days, wanted) {
  const [byDay, setByDay] = useState({});
  const key = days.join(",");
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setByDay(Object.fromEntries(days.map((day) => [day, demo.scoresFor(day)]))));
      return;
    }
    const stops = days.map((day) => onSnapshot(
      doc(db, "scores", day),
      (snapshot) => setByDay((prev) => ({ ...prev, [day]: snapshot.exists() ? snapshot.data() : { sections: [], count: 0 } })),
      () => setByDay((prev) => ({ ...prev, [day]: { sections: [], count: 0 } }))
    ));
    return () => stops.forEach((stop) => stop());
  }, [key, wanted]);   // eslint-disable-line react-hooks/exhaustive-deps

  const refresh = useCallback(async () => {
    if (DEMO || !wanted) return;
    const fresh = await Promise.all(key.split(",").map(async (day) => {
      const snapshot = await getDocFromServer(doc(db, "scores", day));
      return [day, snapshot.exists() ? snapshot.data() : { sections: [], count: 0 }];
    }));
    setByDay((prev) => ({ ...prev, ...Object.fromEntries(fresh) }));
  }, [key, wanted]);

  return [byDay, refresh];
}

/** WSDOT highway work and closures around Spokane (meta/roads), loaded once the Roads view is opened. */
// Live college scores (meta/college): the PC updates it about once a minute while a game is on,
// and onSnapshot moves the score on screen as it changes.
export function useCollege(wanted) {
  const [college, setCollege] = useState(null);
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setCollege(demo.college));
      return;
    }
    return onSnapshot(doc(db, "meta", "college"), (snapshot) => setCollege(snapshot.data() ?? { games: [] }),
      () => setCollege({ games: [] }));
  }, [wanted]);
  return college;
}

// Youth football (meta/youth): games and standings by grade.
export function useYouth(wanted) {
  const [youth, setYouth] = useState(null);
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setYouth(demo.youth));
      return;
    }
    return onSnapshot(doc(db, "meta", "youth"), (snapshot) => setYouth(snapshot.data() ?? { divisions: [] }),
      () => setYouth({ divisions: [] }));
  }, [wanted]);
  return youth;
}

// Reports heard on public safety radio (meta/reports): unconfirmed, built from fixed wording on the PC.
const REPORT_NOTE = "Heard on police, fire and State Patrol dispatch radio and transcribed by software. Unconfirmed: "
  + "a call can be cancelled, misheard or turn out to be nothing.";

/** Scanner reports (meta/reports) as timeline entries, by Pacific day: { [day]: alerts[] }. */
export function reportsByDay(reports) {
  const out = {};
  for (const r of reports?.reports ?? []) {
    const time = new Date(r.ts);
    const day = pacificDay(time);
    (out[day] ??= []).push({
      id: String(r.id), day, category: reportCategory(r.type), report: true, reportType: r.type, time, headline: r.text,
      // The PC's fixed-wording line (agency, neighborhood, calls, advice), then the "unconfirmed" note.
      summary: r.details ? `${r.details}\n\n${REPORT_NOTE}` : REPORT_NOTE,
      where: r.area || "", lat: r.lat, lng: r.lng, line: r.line,   // line: a whole street (encoded polylines), no exact spot
      isUpdate: false, breaking: false, sources: [], sourceLine: "Heard on dispatch radio",
    });
  }
  return out;
}

export function useReports(wanted) {
  const [reports, setReports] = useState(null);
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setReports(demo.reports));
      return;
    }
    return onSnapshot(doc(db, "meta", "reports"), (snapshot) => setReports(snapshot.data() ?? { reports: [] }),
      () => setReports({ reports: [] }));
  }, [wanted]);
  return reports;
}

// National Weather Service alerts for the Spokane area (meta/nws, nws.py), shown as Weather items.
export function useNws() {
  const [nws, setNws] = useState(null);
  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) => setNws(demo.nws));
      return;
    }
    return onSnapshot(doc(db, "meta", "nws"), (snapshot) => setNws(snapshot.data() ?? { alerts: [] }),
      () => setNws({ alerts: [] }));
  }, []);
  return nws;
}

const until = (iso) => {
  if (!iso) return "";
  const end = new Date(iso);
  const sameDay = pacificDay(end) === pacificDay(new Date());
  const day = end.toLocaleDateString("en-US", { weekday: "short", timeZone: TZ });
  return ` until ${sameDay ? "" : `${day} `}${clock(end)}`;
};

/** NWS alerts as timeline entries, by Pacific day sent: { [day]: alerts[] }. */
export function nwsByDay(nws) {
  const out = {};
  for (const a of nws?.alerts ?? []) {
    const time = new Date(a.sent);
    const day = pacificDay(time);
    (out[day] ??= []).push({
      id: String(a.id), day, category: "weather", nws: true, nwsEvent: a.event, time, headline: `${a.event}${until(a.ends)}`,
      summary: [a.description, a.instruction && `What to do: ${a.instruction}`].filter(Boolean).join("\n\n"),
      where: a.area.length > 90 ? `${a.area.slice(0, 87)}…` : a.area,
      isUpdate: false, breaking: a.severity === "Severe" || a.severity === "Extreme",
      sources: [], sourceLine: "National Weather Service",
    });
  }
  return out;
}

// Freeway slowdowns from WSDOT's road sensors (meta/traffic, traffic_flow.py), shown as Traffic items.
export function useTraffic() {
  const [traffic, setTraffic] = useState(null);
  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) => setTraffic(demo.traffic));
      return;
    }
    return onSnapshot(doc(db, "meta", "traffic"), (snapshot) => setTraffic(snapshot.data() ?? { events: [] }),
      () => setTraffic({ events: [] }));
  }, []);
  return traffic;
}

const FLOW_NOTE = "From WSDOT's road sensors, which rate traffic every few minutes as wide open, moderate, heavy "
  + "or stop-and-go. This entry follows the slowdown while it lasts.";

/** Freeway slowdowns as timeline entries, by Pacific day started: { [day]: alerts[] }. */
export function trafficByDay(traffic) {
  const out = {};
  for (const e of traffic?.events ?? []) {
    const time = new Date(e.started);
    const day = pacificDay(time);
    const how = (level) => (level === "stop_and_go" ? "stop-and-go" : "heavy");
    const status = e.ended
      ? `Cleared about ${clock(new Date(e.ended))}. Traffic was ${how(e.worst)} at its worst.`
      : `Still ${how(e.level)} as of the latest reading. Slow since ${clock(time)}.`;
    (out[day] ??= []).push({
      id: String(e.id), day, category: "traffic", flow: true, time, headline: e.text,
      summary: `${status}\n\n${FLOW_NOTE}`,
      where: `${e.road} ${e.direction}`, lat: e.lat ?? undefined, lng: e.lng ?? undefined, line: e.line ?? [],
      isUpdate: false, breaking: false, sources: [], sourceLine: "WSDOT road sensors",
    });
  }
  return out;
}

// The day's forecast, posted by the PC every morning at 6 (meta/forecast, forecast.py), shown as a
// Weather entry with its own panel. The document holds the latest day only.
export function useForecast() {
  const [forecast, setForecast] = useState(null);
  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) => setForecast(demo.forecast));
      return;
    }
    return onSnapshot(doc(db, "meta", "forecast"), (snapshot) => setForecast(snapshot.data() ?? null), () => setForecast(null));
  }, []);
  return forecast;
}

/** The forecast as a timeline entry on its day: { [day]: [entry] }. */
export function forecastByDay(forecast, today) {
  if (!forecast?.day || !forecast.headline) return {};
  const time = forecast.postedAt?.toDate?.() ?? new Date(forecast.postedAt ?? `${forecast.day}T06:00:00-08:00`);
  return {
    [forecast.day]: [{
      id: `forecast-${forecast.day}`, day: forecast.day, category: "weather", forecast, time,
      metaLine: `${clock(time)} · ${forecast.day === today ? "TODAY'S FORECAST" : "FORECAST"}`,
      headline: forecast.headline, summary: forecast.summary ?? "", where: "",
      isUpdate: false, breaking: false, sources: [], sourceLine: forecast.sender ?? "National Weather Service",
    }],
  };
}

// Today's school lunch, posted by the PC at 6:30 on school days (meta/lunch, schoollunch.py): the
// featured lunch of each level (elementary, middle, high) as a Schools entry, for the levels of the
// reader's picked schools (as the iOS app does since 1.0.2). The document holds the latest school day only.
export function useLunch() {
  const [lunch, setLunch] = useState(null);
  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) => setLunch(demo.lunch));
      return;
    }
    return onSnapshot(doc(db, "meta", "lunch"), (snapshot) => setLunch(snapshot.data() ?? null), () => setLunch(null));
  }, []);
  return lunch;
}

const LUNCH_ORDER = ["elementary", "middle", "high"];
const LUNCH_WORDS = { elementary: "ELEMENTARY", middle: "MIDDLE SCHOOL", high: "HIGH SCHOOL" };

/** The lunch levels of the picked schools, from each school's `level` in meta/schools
 *  ("Elementary", "Middle", "High"; "Other" has no menu). No schools picked: none. */
export function lunchLevels(picked, list) {
  const level = Object.fromEntries((list?.schools ?? []).map((s) => [String(s.id), String(s.level ?? "").toLowerCase()]));
  const mine = new Set((picked ?? []).map((id) => level[String(id)]));
  return LUNCH_ORDER.filter((l) => mine.has(l));
}

/** Today's lunch of each of these levels as timeline entries on its day: { [day]: [entry, …] }. */
export function lunchByDay(lunch, levels) {
  if (!lunch?.day) return {};
  const time = lunch.postedAt?.toDate?.() ?? (lunch.postedAt ? new Date(lunch.postedAt) : new Date(pacificAt(lunch.day, 6).getTime() + 30 * 60000));
  const entries = levels.filter((level) => lunch.levels?.[level]?.featured?.length).map((level) => {
    const menu = lunch.levels[level];
    const alternate = menu.alternate ?? [];
    const summary = [
      alternate.length > 0 && (menu.everyday ? `Every day: ${alternate.join(", ")}` : `Or ${alternate.join(", ")}`),
      menu.also?.length > 0 && `Also: ${menu.also.join(", ")}`,
    ].filter(Boolean).join("\n\n");
    return {
      id: `lunch-${lunch.day}-${level}`, day: lunch.day, category: "schools", lunch: { level, url: lunch.url }, time,
      metaLine: `${clock(time)} · ${LUNCH_WORDS[level]} LUNCH`,
      headline: menu.featured.join(", "), summary, where: "",
      isUpdate: false, breaking: false, sources: [], sourceLine: "Spokane Public Schools",
    };
  });
  return entries.length ? { [lunch.day]: entries } : {};
}

// Final scores of the area's teams (meta/finals, college.py): written by the PC from ESPN's
// scores in fixed wording ("Gonzaga beats Portland 78-65"), never by the AI. Small, and changed
// only when a game ends.
export function useFinals() {
  const [finals, setFinals] = useState(null);
  useEffect(() => {
    if (DEMO) {
      import("./demo.js").then((demo) => setFinals(demo.finals));
      return;
    }
    return onSnapshot(doc(db, "meta", "finals"), (snapshot) => setFinals(snapshot.data() ?? { finals: [] }),
      () => setFinals({ finals: [] }));
  }, []);
  return finals;
}

/** Final scores as Sports entries in the timeline, by Pacific day the game ended: { [day]: alerts[] }. */
export function finalsByDay(finals) {
  const out = {};
  for (const f of finals?.finals ?? []) {
    const time = new Date(f.ended);
    if (Number.isNaN(time.getTime())) continue;
    const day = pacificDay(time);
    (out[day] ??= []).push({
      id: `score-${f.id}`, day, category: "sports", score: true, sport: f.sport || "", time, headline: f.headline,
      metaLine: [clock(time), (f.sport || "FINAL").toUpperCase()].join(" · "),
      summary: f.summary || "", where: "", isUpdate: false, breaking: false, sources: [], sourceLine: "Final score",
    });
  }
  return out;
}

// School calendars: the list of schools (meta/schools) and the picked schools' events (schools/{id}).
export function useSchoolList(wanted) {
  const [list, setList] = useState(null);
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setList(demo.schoolList));
      return;
    }
    return onSnapshot(doc(db, "meta", "schools"), (snapshot) => setList(snapshot.data() ?? { schools: [] }),
      () => setList({ schools: [] }));
  }, [wanted]);
  return list;
}

export function useSchoolEvents(ids) {
  const [bySchool, setBySchool] = useState({});
  const key = [...ids].sort().join(",");
  useEffect(() => {
    if (!key) {
      setBySchool({});
      return;
    }
    if (DEMO) {
      import("./demo.js").then((demo) => setBySchool(Object.fromEntries(key.split(",").map((id) => [id, demo.schoolEvents[id]]).filter(([, v]) => v))));
      return;
    }
    const stops = key.split(",").map((id) => onSnapshot(doc(db, "schools", id),
      (snapshot) => setBySchool((prev) => ({ ...prev, [id]: snapshot.data() ?? { events: [] } })), () => {}));
    return () => stops.forEach((stop) => stop());
  }, [key]);
  return bySchool;
}

// The picked schools' events go into the Now timeline, each posted at 6 AM on its day (before
// school starts), or at its start if that is earlier. Practices are left out.
export const SCHOOL_HOUR = 6;
const SCHOOL_KINDS = new Set(["game", "schedule", "event"]);
const pacificHour = (date) => Number(new Intl.DateTimeFormat("en-US", { hour: "numeric", hourCycle: "h23", timeZone: TZ }).format(date));

/** `hour`:00 on a Pacific day, whatever the visitor's own time zone (Pacific is UTC-7 or UTC-8). */
export function pacificAt(day, hour) {
  const utc = Date.parse(`${day}T${String(hour).padStart(2, "0")}:00:00Z`);
  for (const offset of [7, 8]) {
    const t = new Date(utc + offset * 3600000);
    if (pacificDay(t) === day && pacificHour(t) === hour) return t;
  }
  return new Date(utc + 8 * 3600000);
}

const KIND_LABEL = { game: "GAME", schedule: "SCHEDULE", event: "SCHOOL EVENT" };
const weekdayDate = (date) => date.toLocaleDateString("en-US", { weekday: "long", month: "long", day: "numeric", timeZone: TZ });

/**
 * School events as timeline entries, by Pacific day: { [day]: alerts[] }. Only entries whose
 * 6 AM (or start) has come by `now` are included, so an evening dance shows up that morning.
 * `names` maps a school id to its name (meta/schools).
 */
export function schoolsByDay(picked, bySchool, names, now = new Date()) {
  const out = {};
  for (const id of picked) {
    const school = names[String(id)] ?? "";
    for (const e of bySchool[String(id)]?.events ?? []) {
      if (!SCHOOL_KINDS.has(e.kind) || !e.start) continue;
      const start = new Date(e.start);
      if (Number.isNaN(start.getTime())) continue;
      const day = pacificDay(start);
      const posted = pacificAt(day, SCHOOL_HOUR);
      const time = !e.allDay && start < posted ? start : posted;
      if (time > now) continue;
      const end = e.end ? new Date(e.end) : null;
      // All-day events end at the next midnight; several days long, say through which day.
      const lastDay = e.allDay && end ? pacificDay(new Date(end.getTime() - 1)) : day;
      const when = e.allDay ? "ALL DAY" : clock(start) + (end && end > start && pacificDay(end) === day ? ` TO ${clock(end)}` : "");
      (out[day] ??= []).push({
        id: `school-${id}-${e.id}`, day, category: "schools", school: true, sport: e.kind === "game" ? e.sport || "" : "", time, headline: e.title,
        metaLine: [when, e.kind === "game" ? (e.sport || "GAME").toUpperCase() : KIND_LABEL[e.kind]].join(" · "),
        summary: [school, lastDay !== day && `Through ${weekdayDate(new Date(end.getTime() - 1))}`].filter(Boolean).join(" · "),
        where: e.place || "", isUpdate: false, breaking: false, sources: [], sourceLine: school,
      });
    }
  }
  return out;
}

export function useRoads(wanted) {
  const [roads, setRoads] = useState(null);
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setRoads(demo.roads));
      return;
    }
    return onSnapshot(doc(db, "meta", "roads"), (snapshot) => setRoads(snapshot.data() ?? { alerts: [] }),
      () => setRoads({ alerts: [] }));
  }, [wanted]);
  const refresh = useCallback(async () => {
    if (DEMO || !wanted) return;
    const snapshot = await getDocFromServer(doc(db, "meta", "roads"));
    setRoads(snapshot.data() ?? { alerts: [] });
  }, [wanted]);
  return [roads, refresh];
}

/**
 * Things to do in Spokane (meta/events, written every 6 hours by the PC): read the first time the
 * Events view is opened. Times come back as Dates; `startDay`/`endDay` are Spokane days, and an
 * all-day event's end is its last day.
 */
export function useEvents(wanted) {
  const [events, setEvents] = useState(null);
  useEffect(() => {
    if (!wanted) return;
    if (DEMO) {
      import("./demo.js").then((demo) => setEvents(toEvents(demo.events)));
      return;
    }
    return onSnapshot(doc(db, "meta", "events"), (snapshot) => setEvents(toEvents(snapshot.data())),
      () => setEvents(toEvents(null)));
  }, [wanted]);
  const refresh = useCallback(async () => {
    if (DEMO || !wanted) return;
    const snapshot = await getDocFromServer(doc(db, "meta", "events"));
    setEvents(toEvents(snapshot.data()));
  }, [wanted]);
  return [events, refresh];
}

const asDate = (value) => (value?.toDate ? value.toDate() : value ? new Date(value) : null);
function toEvents(data) {
  const list = (data?.events ?? []).map((e) => {
    const start = asDate(e.start);
    const end = asDate(e.end);
    const startDay = pacificDay(start);   // a late show that runs past midnight still belongs to its start day
    return { ...e, start, end, startDay, endDay: e.allDay && end ? pacificDay(end) : startDay };
  }).filter((e) => !Number.isNaN(e.start?.getTime()));
  list.sort((a, b) => a.start - b.start || a.title.localeCompare(b.title));
  // A listing that repeats (a weekly show) comes with one id for all its dates: `key` tells them apart.
  const uses = {};
  for (const e of list) uses[e.id] = (uses[e.id] ?? 0) + 1;
  for (const e of list) e.key = uses[e.id] > 1 ? `${e.id}@${e.startDay}` : e.id;
  return { updatedAt: asDate(data?.updatedAt), events: list };
}

/** The event a `key` (or a shared link's id, with or without its day) names. */
export function findEvent(list, key) {
  if (!key) return null;
  const [id, day] = String(key).split("@");
  return (list ?? []).find((e) => e.id === id && (!day || e.startDay === day)) ?? null;
}

/**
 * Pull down at the top of the page to refresh, as in a mobile app (touch screens only).
 * Returns how far the page is pulled (px) and whether a refresh is running.
 */
export function usePullToRefresh(onRefresh, { threshold = 64, disabled = false } = {}) {
  const [pull, setPull] = useState(0);
  const [refreshing, setRefreshing] = useState(false);
  const gesture = useRef({ startY: null, pull: 0, busy: false });

  useEffect(() => {
    const g = gesture.current;
    const start = (e) => {
      // Only from the very top of the page, with one finger, and not inside something that scrolls by itself.
      const blocked = disabled || g.busy || window.scrollY > 0 || e.touches.length !== 1
        || e.target.closest?.("aside, .cat-list, input, .linescore");
      g.startY = blocked ? null : e.touches[0].clientY;
      g.pull = 0;
    };
    const move = (e) => {
      if (g.startY === null) return;
      const distance = e.touches[0].clientY - g.startY;
      g.pull = distance > 0 && window.scrollY <= 0 ? Math.min(distance * 0.5, threshold * 1.5) : 0;   // resists like a native list
      setPull(g.pull);
    };
    const end = async () => {
      if (g.startY === null) return;
      g.startY = null;
      if (g.pull >= threshold) {
        g.busy = true;
        setRefreshing(true);
        setPull(threshold);
        // Keep the spinner up long enough to be seen even when the fetch is instant.
        await Promise.allSettled([onRefresh(), new Promise((done) => setTimeout(done, 650))]);
        setRefreshing(false);
        g.busy = false;
      }
      g.pull = 0;
      setPull(0);
    };
    window.addEventListener("touchstart", start, { passive: true });
    window.addEventListener("touchmove", move, { passive: true });
    window.addEventListener("touchend", end);
    window.addEventListener("touchcancel", end);
    return () => {
      window.removeEventListener("touchstart", start);
      window.removeEventListener("touchmove", move);
      window.removeEventListener("touchend", end);
      window.removeEventListener("touchcancel", end);
    };
  }, [onRefresh, threshold, disabled]);

  return { pull, refreshing, threshold };
}

/** Saved alerts live in this browser (localStorage), stored whole so they need no reads later. */
/** The signed-in account: undefined while checking, null when signed out. */
export function useAuth() {
  const [user, setUser] = useState(DEMO ? null : undefined);
  useEffect(() => (DEMO ? undefined : onAuthStateChanged(auth, (u) => { setUser(u); if (u) registerClient(); })), []);
  return user;
}

// Saved stories live in the account (users/{uid}/saved/{alertId}), so they follow the reader to
// any device. Only the fields needed to show the story are kept. (Demo mode keeps them in the browser.)
const LOCAL_KEY = "sna.saved.v1";
const SAVED_FIELDS = ["id", "day", "category", "headline", "summary", "where"];

function readLocal() {
  try {
    const stored = JSON.parse(localStorage.getItem(LOCAL_KEY) ?? "{}");
    return Object.fromEntries(Object.entries(stored).map(([id, a]) => [id, { ...a, time: new Date(a.time) }]));
  } catch {
    return {};
  }
}

const SAVED_LIMITS = { headline: 300, summary: 2500, where: 200 };   // 200 entries stay well under 1 MB

function toSavedDoc(alert) {
  const out = Object.fromEntries(SAVED_FIELDS.map((key) => [key, String(alert[key] ?? "").slice(0, SAVED_LIMITS[key] ?? 100)]));
  return { ...out, isUpdate: Boolean(alert.isUpdate), breaking: Boolean(alert.breaking),
           time: Timestamp.fromDate(alert.time instanceof Date ? alert.time : new Date(alert.time)), savedAt: serverTimestamp() };
}

function fromSavedDoc(data) {
  return { ...data, time: data.time?.toDate ? data.time.toDate() : new Date(data.time), sources: [], sourceLine: "",
           report: String(data.id ?? "").startsWith("scanner-"), school: String(data.id ?? "").startsWith("school-"),
           score: String(data.id ?? "").startsWith("score-"),
           // School events saved before they had their own category were filed under Community.
           category: String(data.id ?? "").startsWith("school-") ? "schools"
             : CATEGORIES[data.category] ? data.category : "community" };   // e.g. the retired "reports" category
}

// Alert preferences: kept on this device, and in the account (users/{uid}.prefs) when signed in,
// so they follow the reader to other devices.
const PREFS_KEY = "sna.prefs.v1";
// Set when schools are picked while signed out: at the next sign-in they are added to the
// account's picks, so they aren't lost to the account's own settings.
const SIGNED_OUT_SCHOOLS_KEY = "sna.prefs.signedOutSchools";
export const DEFAULT_PREFS = {
  categories: { fire: true, traffic: true, weather: true, crime: true, government: true, community: true, schools: true, sports: true },
  scanner: true,          // scanner reports in the timeline
  updates: true,          // show follow-up alerts on a story
  forecast: true,         // the day's forecast at the top of Today (forecast.py)
  lunch: "on",            // today's lunch for the picked schools' levels in Today; "off" hides it (older level values mean on)
  importantOnly: false,   // only alerts marked important (urgent)
  schools: [],            // Apptegy ids of the schools picked in Settings (their events go into Now)
  theme: "system",        // "system" | "light" | "dark" (theme.js)
};

function withDefaults(prefs) {
  return { ...DEFAULT_PREFS, ...prefs, categories: { ...DEFAULT_PREFS.categories, ...(prefs?.categories ?? {}) } };
}

function readLocalPrefs() {
  try {
    return withDefaults(JSON.parse(localStorage.getItem(PREFS_KEY) ?? "{}"));
  } catch {
    return DEFAULT_PREFS;
  }
}

/** [prefs, update(changes)]. */
export function usePrefs(user) {
  const [prefs, setPrefs] = useState(readLocalPrefs);
  useEffect(() => {
    if (DEMO || !user) return;
    const ref = doc(db, "users", user.uid);
    let first = true;
    return onSnapshot(ref, (snapshot) => {
      const stored = snapshot.data()?.prefs;
      if (stored) {
        let merged = withDefaults(stored);
        let keep = false;
        try { keep = first && localStorage.getItem(SIGNED_OUT_SCHOOLS_KEY) === "1"; } catch { /* storage blocked */ }
        if (keep) {   // picked on this device before signing in: add them to the account's
          const schools = [...new Set([...merged.schools, ...readLocalPrefs().schools])];
          if (schools.length > merged.schools.length) {
            merged = { ...merged, schools };
            setDoc(ref, { prefs: merged, updatedAt: serverTimestamp() }).catch(() => {});
          }
        }
        try { localStorage.removeItem(SIGNED_OUT_SCHOOLS_KEY); } catch { /* storage blocked */ }
        setPrefs(merged);
        try { localStorage.setItem(PREFS_KEY, JSON.stringify(merged)); } catch { /* storage blocked */ }
      } else if (first) {
        // A new account starts with this device's choices.
        setDoc(ref, { prefs: readLocalPrefs(), updatedAt: serverTimestamp() }).catch(() => {});
        try { localStorage.removeItem(SIGNED_OUT_SCHOOLS_KEY); } catch { /* storage blocked */ }
      }
      first = false;
    }, () => {});
  }, [user]);
  const update = useCallback((changes) => {
    setPrefs((prev) => {
      const next = withDefaults({ ...prev, ...changes, categories: { ...prev.categories, ...(changes.categories ?? {}) } });
      try {
        localStorage.setItem(PREFS_KEY, JSON.stringify(next));
        if (!user && changes.schools?.length) localStorage.setItem(SIGNED_OUT_SCHOOLS_KEY, "1");
      } catch { /* storage blocked */ }
      if (!DEMO && user) setDoc(doc(db, "users", user.uid), { prefs: next, updatedAt: serverTimestamp() }).catch(() => {});
      return next;
    });
  }, [user]);
  return [prefs, update];
}

/** Remove everything stored for this account (saved stories, preferences). */
export async function deleteAccountData(user) {
  const old = await getDocs(collection(db, "users", user.uid, "saved"));   // from before the one-document list
  const batch = writeBatch(db);
  old.forEach((d) => batch.delete(d.ref));
  batch.delete(savedRef(user.uid));
  batch.delete(doc(db, "users", user.uid));
  await batch.commit();
}

// Each reader's saved stories live in ONE document (users/{uid}/lists/saved: { items: {alertId: entry} }),
// so opening the site costs one read however many there are. At most SAVED_MAX; saving one more
// drops the oldest.
export const SAVED_MAX = 200;
const savedRef = (uid) => doc(db, "users", uid, "lists", "saved");
const savedTime = (entry) => (entry.savedAt?.toMillis?.() ?? entry.savedAt?.getTime?.() ?? (entry.time?.getTime?.() ?? 0));

/** Moves stories saved the old ways (one document each, or in this browser) into the list, once. */
async function migrateSaved(user) {
  const old = await getDocs(collection(db, "users", user.uid, "saved"));
  const local = readLocal();
  if (old.empty && !Object.keys(local).length) return;
  const items = {};
  for (const alert of Object.values(local)) items[alert.id] = toSavedDoc(alert);
  old.forEach((d) => { items[d.id] = d.data(); });
  const keep = Object.entries(items).sort((a, b) => savedTime(b[1]) - savedTime(a[1])).slice(0, SAVED_MAX);
  const batch = writeBatch(db);
  batch.set(savedRef(user.uid), { items: Object.fromEntries(keep), updatedAt: serverTimestamp() }, { merge: true });
  old.forEach((d) => batch.delete(d.ref));
  await batch.commit();
  try { localStorage.removeItem(LOCAL_KEY); } catch { /* storage blocked */ }
}

/** [saved stories by id, toggle(alert), save(alert)]. Signed out: nothing is saved. */
export function useSaved(user) {
  const [saved, setSaved] = useState(() => (DEMO ? readLocal() : {}));
  useEffect(() => {
    if (DEMO) return;
    if (!user) {
      setSaved({});
      return;
    }
    migrateSaved(user).catch(() => {});
    return onSnapshot(savedRef(user.uid),
      (snapshot) => setSaved(Object.fromEntries(Object.entries(snapshot.data()?.items ?? {})
        .map(([id, entry]) => [id, fromSavedDoc({ ...entry, id })]))),
      () => setSaved({}));
  }, [user]);

  const save = useCallback((alert) => {
    if (DEMO) {
      setSaved((prev) => {
        const next = { ...prev, [alert.id]: alert };
        try { localStorage.setItem(LOCAL_KEY, JSON.stringify(next)); } catch { /* storage blocked */ }
        return next;
      });
    } else if (user) {
      const items = { [alert.id]: toSavedDoc(alert) };
      const others = Object.values(saved).filter((a) => a.id !== alert.id);
      if (others.length >= SAVED_MAX) {   // full: the oldest makes room
        const oldest = others.sort((a, b) => savedTime(a) - savedTime(b))[0];
        items[oldest.id] = deleteField();
      }
      setDoc(savedRef(user.uid), { items, updatedAt: serverTimestamp() }, { merge: true }).catch(() => {});
    }
  }, [user, saved]);

  const toggle = useCallback((alert) => {
    if (!saved[alert.id]) return save(alert);
    if (DEMO) {
      setSaved((prev) => {
        const next = { ...prev };
        delete next[alert.id];
        try { localStorage.setItem(LOCAL_KEY, JSON.stringify(next)); } catch { /* storage blocked */ }
        return next;
      });
    } else if (user) {
      setDoc(savedRef(user.uid), { items: { [alert.id]: deleteField() }, updatedAt: serverTimestamp() }, { merge: true })
        .catch(() => {});
    }
  }, [user, saved, save]);

  return [saved, toggle, save];
}

// Error reports from readers (the "Report error" button): one document each in errorReports,
// which only the PC can read (firestore.rules); the dashboard's User reports page lists them.
// The reason keys are checked by the rules too: keep the two lists the same.
export const REPORT_REASONS = {
  alert: [["wrong_location", "Wrong location"], ["missing_info", "Missing information"], ["wrong_details", "Wrong details"],
          ["outdated", "Outdated or already over"], ["not_local", "Not in the Spokane area"], ["duplicate", "Duplicate story"],
          ["names_person", "Names a private person"], ["other", "Something else"]],
  road: [["wrong_location", "Wrong location"], ["reopened", "Already reopened"], ["wrong_details", "Wrong details"],
         ["not_local", "Not in the Spokane area"], ["other", "Something else"]],
};

/** Save one report. kind: "alert" | "report" (scanner) | "nws" | "road". */
export async function sendErrorReport({ kind, item, reasons, message, user }) {
  if (DEMO) return;
  await addDoc(collection(db, "errorReports"), {
    kind,
    itemId: String(item.id ?? "").slice(0, 100),
    day: String(item.day ?? "").slice(0, 10),
    headline: String(item.headline ?? item.text ?? "").slice(0, 300),
    reasons: reasons.slice(0, 8),
    message: message.trim().slice(0, 1000),
    uid: user?.uid ?? null,
    platform: "web",
    appVersion: String(pkg.version).slice(0, 20),
    status: "new",
    createdAt: serverTimestamp(),
  });
}
