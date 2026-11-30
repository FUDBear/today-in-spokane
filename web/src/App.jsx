import { Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { createUserWithEmailAndPassword, deleteUser, getAdditionalUserInfo, sendPasswordResetEmail, signInWithEmailAndPassword, signInWithPopup, signOut, updateProfile } from "firebase/auth";
import { appleProvider, auth, googleProvider, registerClient } from "./firebase.js";
import { TAB_TITLES, cleanSearch, eventParams, eventView, pageView, returnTo, roadView, setReader, storyParams, storyView, tabView, track, watchOutboundLinks } from "./analytics.js";
import { BREAKING_COLOR, CATEGORIES, EVENT_KINDS, ICONS, aqiColor, entryIcon, eventKind, skyIcon } from "./categories.js";
import { THEMES, useTheme } from "./theme.js";
import { streetPlaces } from "./streetLine.js";
import { askResults, eventsByDay, isQuestion, planDays, planSummary } from "./ask.js";
import { deviceModel, readQuestion, usesCloud } from "./askModel.js";
import { DEMO, clock, hourLabel, longDate, pacificDay, shiftDay, useCollege, useConditions, useYouth, useDays, usePullToRefresh, useAuth, usePrefs, reportsByDay, nwsByDay, trafficByDay, forecastByDay, lunchByDay, useLunch, lunchLevels, schoolsByDay, finalsByDay, useFinals, useNws, useTraffic, useForecast, useReports, useRoads, useEvents, findEvent, useSchoolEvents, useSchoolList, useSaved, useScores, deleteAccountData, REPORT_REASONS, sendErrorReport } from "./data.js";

function Icon({ name, size = 18, filled = false }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill={filled ? "currentColor" : "none"} stroke="currentColor"
         strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={ICONS[name]} />
    </svg>
  );
}

// Some entries carry their own line: a school event its time and kind ("7:00 PM · GAME", not the
// 6 AM it was posted), a final score its sport ("9:14 PM · MEN'S BASKETBALL").
const metaText = (alert) => alert.metaLine ??
  [clock(alert.time), CATEGORIES[alert.category].label.toUpperCase(), alert.isUpdate && "UPDATE"].filter(Boolean).join(" · ");

// The small tag on National Weather Service alerts.
const NwsTag = () => <span className="scanner-tag" title="National Weather Service alert">NWS</span>;

// ---------------------------------------------------------------- header
function Header({ query, onQuery, onAsk, askNote, conditions, onSettings, theme, onTheme }) {
  // A sentence in the search box can be asked (ask.js): the Ask row under the box, or the Enter key.
  const question = isQuestion(query) ? query.trim() : "";
  return (
    <header className="top">
      <div className="brand">
        <img src="/header-logo.svg" alt="Spokane News Alerts" width="40" height="44" />
      </div>
      <div className="search-wrap">
        <label className="search">
          <Icon name="search" size={16} />
          <input value={query} onChange={(e) => onQuery(e.target.value)} placeholder="Search, or ask a question"
                 aria-label="Search alerts and places, or ask a question"
                 onKeyDown={(e) => { if (e.key === "Enter" && question) { e.preventDefault(); onAsk(question); } }} />
        </label>
        {question && (
          <button className="ask-row" onClick={() => onAsk(question)}>
            <span className="ask-question"><b>Ask:</b> {question}</span>
            <span className="ask-note">{askNote}</span>
          </button>
        )}
      </div>
      {conditions && (
        <div className="conditions-line">
          {conditions.tempF != null && (
            <a className="weather" data-link="weather" href={conditions.weatherUrl || WEATHER_URL} target="_blank" rel="noopener" title="Spokane forecast: see the source">
              {skyIcon(conditions.skyCode, conditions.isDay) && <Icon name={skyIcon(conditions.skyCode, conditions.isDay)} size={16} />}
              <span className="src-text">{conditions.tempF}°{conditions.sky && <span className="sky-text"> · {conditions.sky}</span>}</span>
            </a>
          )}
          {conditions.aqi != null && (
            <a data-link="air_quality" href={conditions.aqiUrl || AQI_URL} target="_blank" rel="noopener" style={{ color: aqiColor(conditions.aqi) }}
               title={`Air quality index${conditions.aqiLabel ? `: ${conditions.aqiLabel}` : ""}. See the source`}>
              <Icon name="air" size={16} /><span className="src-text"><span className="sr-only">Air quality index </span>{conditions.aqi}</span>
            </a>
          )}
          <GasLink conditions={conditions} />
        </div>
      )}
      <button className="header-theme" onClick={() => onTheme(theme === "dark" ? "light" : "dark")}
              aria-label={theme === "dark" ? "Switch to light mode" : "Switch to dark mode"}
              title={theme === "dark" ? "Light mode" : "Dark mode"}>
        <Icon name={theme === "dark" ? "sun" : "moon"} size={19} />
      </button>
      <button className="header-settings narrow-only" onClick={onSettings} aria-label="Settings"><Icon name="settings" size={20} /></button>
    </header>
  );
}

// Where the weather and the AQI link when the PC's document has no link yet (weatherUrl, aqiUrl).
const WEATHER_URL = "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260";
const AQI_URL = "https://www.airnow.gov/?city=Spokane&state=WA&country=USA";

// Spokane's average gas and diesel prices, linking to the page they come from.
const money = (n) => `$${Number(n).toFixed(2)}`;
function GasLink({ conditions }) {
  if (conditions.gasRegular == null) return null;
  return (
    <a className="gas" data-link="gas_prices" href={conditions.gasUrl} target="_blank" rel="noopener" title="Spokane average prices: see the source">
      <span title="Gas (regular), Spokane average"><Icon name="gas" size={16} />
        <span className="src-text"><span className="sr-only">Gas </span>{money(conditions.gasRegular)}</span></span>
      {conditions.gasDiesel != null && (
        <span className="gas-diesel" title="Diesel, Spokane average"><Icon name="diesel" size={16} />
          <span className="src-text"><span className="sr-only">Diesel </span>{money(conditions.gasDiesel)}</span></span>
      )}
    </a>
  );
}

// ------------------------------------------------------------------- nav
// The Scores tab is hidden for now (Nov 6): alerts for some sports will come in the Now timeline
// instead. Set this to true to bring the tab back; nothing else needs changing.
const SHOW_SCORES = false;
const shown = ([key]) => SHOW_SCORES || key !== "scores";

// The filter list under the tabs: alert categories, or sports on the Scores view.
function Nav({ tab, onTab, nowCount, savedCount, filters }) {
  const tabs = [["now", "Now", nowCount], ["roads", "Roads", ""], ["events", "Events", ""], ["scores", "Scores", ""],
                ["saved", "Saved", savedCount], ["settings", "Settings", ""]].filter(shown);
  return (
    <nav className="side">
      <div className="tabs">
        {tabs.map(([key, label, count]) => (
          <button key={key} className={`tab ${tab === key ? "active" : ""}`} onClick={() => onTab(key)} aria-current={tab === key}>
            <Icon name={key} size={20} />
            <span className="grow">{label}</span>
            <span className="count">{count}</span>
          </button>
        ))}
      </div>
      {filters && (
        <div className="cats">
          <span className="label">{filters.title}</span>
          <div className="cat-list">
            {[{ key: "all", label: filters.allLabel, color: "#8A847A", count: filters.total }, ...filters.items].map((f) => {
              const editable = filters.selected === f.key && f.onEdit;   // e.g. Schools: tap again to pick schools
              return (
                <button key={f.key} className={`cat ${filters.selected === f.key ? "selected" : ""}`} title={editable ? f.editLabel : undefined}
                        onClick={() => (editable ? f.onEdit() : filters.onPick(f.key))}>
                  <i style={{ background: f.color }} /><span className="grow">{f.label}</span><span className="count">{f.count}</span>
                  {editable && <span className="cat-edit" aria-label={f.editLabel}><Icon name="settings" size={14} /></span>}
                </button>
              );
            })}
          </div>
        </div>
      )}
      <GetTheApp />
    </nav>
  );
}

// The phone apps, at the foot of the left column on wide screens.
// The store badges are the official ones from Apple's and Google's marketing pages, used as given.
const APPS = [
  { key: "ios", href: "https://apps.apple.com/app/id6822865139", badge: "/badge-app-store.svg", badgeAlt: "Download on the App Store" },
  { key: "android", href: "https://play.google.com/store/apps/details?id=com.tms.spokanenewsalerts",
    badge: "/badge-google-play.png", badgeAlt: "Get it on Google Play" },
];
function GetTheApp() {
  return (
    <div className="get-app">
      <span className="label">GET THE APP</span>
      {APPS.map((app) => (
        <a key={app.key} className={`app-badge ${app.key}`} href={app.href} target="_blank" rel="noopener noreferrer">
          <img src={app.badge} alt={app.badgeAlt} />
        </a>
      ))}
    </div>
  );
}

// -------------------------------------------------------------- timeline
function Row({ alert, selected, opened, onSelect, saved }) {
  const color = CATEGORIES[alert.category].color;
  return (
    <div className={`row ${selected ? "selected" : ""} ${selected && opened ? "opened" : ""}`} role="button" tabIndex={0} onClick={() => onSelect(alert)}
         onKeyDown={(e) => (e.key === "Enter" || e.key === " ") && (e.preventDefault(), onSelect(alert))}>
      <div className="rail">
        <div className="node" style={{ background: color }}><Icon name={entryIcon(alert)} size={23} /></div>
        <div className="line" />
      </div>
      <div className="text">
        <span className="meta" style={alert.breaking ? { color: BREAKING_COLOR } : undefined}>
          {metaText(alert)}
          {alert.nws && <NwsTag />}
          {saved && <span className="saved-mark" title="Saved" aria-label="Saved"><Icon name="saved" size={13} filled /></span>}
        </span>
        <span className={`headline ${alert.breaking ? "breaking" : ""}`}>{alert.headline}</span>
        {alert.summary && <span className="source preview">{alert.report || alert.flow || alert.lunch ? alert.summary.split("\n\n")[0] : alert.summary}</span>}
        {alert.forecast && <ForecastChips forecast={alert.forecast} />}
      </div>
    </div>
  );
}

// Shown while a list is loading: grey rows shaped like the timeline's (time, headline, preview).
function Skeleton() {
  return (
    <div className="timeline" role="status" aria-label="Loading">
      {[72, 88, 60, 80].map((w, i) => (
        <div className="row skeleton" key={i} aria-hidden="true">
          <div className="rail"><div className="node" /><div className="line" /></div>
          <div className="text">
            <span className="bar" style={{ width: 96 }} />
            <span className="bar tall" style={{ width: `${w}%` }} />
            <span className="bar preview" style={{ width: `${w + 10 > 95 ? 95 : w + 10}%` }} />
          </div>
        </div>
      ))}
    </div>
  );
}

function Timeline({ alerts, selectedId, opened, onSelect, saved = {} }) {
  return (
    <div className="timeline">
      {alerts.map((a) => <Row key={a.id} alert={a} selected={a.id === selectedId} opened={opened} onSelect={onSelect} saved={Boolean(saved[a.id])} />)}
    </div>
  );
}

const plural = (n) => `${n} ${n === 1 ? "ALERT" : "ALERTS"}`;

// ----------------------------------------------------------------- roads
const IMPACT_COLOR = { high: BREAKING_COLOR, medium: CATEGORIES.traffic.color, low: "var(--secondary)" };
const IMPACT_RANK = { high: 0, medium: 1, low: 2, "": 3 };

// Where road alerts come from: WSDOT (state highways) and the two cities (their own streets).
const ROAD_SOURCES = {
  WSDOT: { key: "wsdot", label: "State highways", short: "WSDOT", color: "#3E7A5A" },
  "City of Spokane": { key: "spokane", label: "City of Spokane", short: "CITY OF SPOKANE", color: "#2F5E8C" },
  "City of Spokane Valley": { key: "valley", label: "Spokane Valley", short: "SPOKANE VALLEY", color: "#8C5A2F" },
  "Spokane County": { key: "county", label: "Spokane County", short: "SPOKANE COUNTY", color: "#6B4F8C" },
};
const sourceOf = (a) => ROAD_SOURCES[a.source ?? "WSDOT"] ?? ROAD_SOURCES.WSDOT;
const shortDay = (iso) => new Date(iso.length === 10 ? `${iso}T12:00:00` : iso)
  .toLocaleDateString("en-US", { month: "short", day: "numeric", timeZone: "America/Los_Angeles" });

// The map (and Leaflet with it) is loaded only when the Roads view has something to pin.
const RoadMap = lazy(() => import("./RoadMap.jsx"));

// An alert's colored meta line and its source line, shared by the list and the map's pins.
function describeRoad(a) {
  const from = sourceOf(a);
  const dated = a.source === "City of Spokane" ? `Weekly notice of ${shortDay(a.updatedAt)}`
    : a.source === "City of Spokane Valley" ? `Posted ${shortDay(a.updatedAt)}` : `Updated ${shortDay(a.updatedAt)}`;
  return {
    from,
    color: IMPACT_COLOR[a.impact],
    meta: [a.impact && `${a.impact.toUpperCase()} IMPACT`, ...a.roads].filter(Boolean).join(" · "),
    source: [from.short, a.until && `UNTIL ${shortDay(a.until).toUpperCase()}`, a.updatedAt && dated.toUpperCase()].filter(Boolean).join(" · "),
  };
}
const impactColor = (impact) => IMPACT_COLOR[impact] ?? "var(--secondary)";

// Newest first; the more serious first on the same day.
const roadOrder = (a, b) => (Date.parse(b.updatedAt) || 0) - (Date.parse(a.updatedAt) || 0) || IMPACT_RANK[a.impact] - IMPACT_RANK[b.impact];

function roadFilters(roads) {
  const counts = {};
  for (const a of roads?.alerts ?? []) counts[sourceOf(a).key] = (counts[sourceOf(a).key] ?? 0) + 1;
  return Object.values(ROAD_SOURCES).map((s) => ({ key: s.key, label: s.label, color: s.color, count: counts[s.key] ?? 0 }));
}

function Roads({ roads, needle, source, selectedId, onSelect }) {
  const alerts = (roads?.alerts ?? [])
    .filter((a) => source === "all" || sourceOf(a).key === source)
    .filter((a) => !needle || `${a.title ?? ""} ${a.text} ${a.context ?? ""} ${a.roads.join(" ")}`.toLowerCase().includes(needle))
    .sort(roadOrder);
  const updated = roads?.updatedAt?.toDate?.() ?? (roads?.updatedAt ? new Date(roads.updatedAt) : null);
  const pinned = alerts.filter((a) => typeof a.lat === "number" && typeof a.lng === "number").length;
  return (
    <>
      <div className="subrule">
        <span>ROAD WORK & CLOSURES</span>
        <span>{roads ? `${alerts.length} ${alerts.length === 1 ? "ALERT" : "ALERTS"}${updated ? ` · ${clock(updated)}` : ""}` : ""}</span>
      </div>
      {!roads && <Skeleton />}
      {roads && alerts.length === 0 && <div className="empty">{needle ? "No road alerts match." : "No road work reported around Spokane."}</div>}
      {pinned > 0 && (
        <figure className="road-map-card">
          <Suspense fallback={<div className="road-map" />}>
            <RoadMap alerts={alerts} describe={describeRoad} impactColor={impactColor} onSelect={onSelect} />
          </Suspense>
          <figcaption className="meta">
            {pinned < alerts.length ? `CLICK A PIN OR A CLOSURE FOR DETAILS · ${alerts.length - pinned} NOT ON THE MAP` : "CLICK A PIN OR A CLOSURE FOR DETAILS"}
          </figcaption>
        </figure>
      )}
      <div className="roads">
        {alerts.map((a) => <RoadRow key={a.id} road={a} selected={a.id === selectedId} onSelect={onSelect} />)}
      </div>
    </>
  );
}

// One closure in a list (the Roads tab, and the answer to a question).
function RoadRow({ road: a, selected, onSelect }) {
  const { from, color, meta, source } = describeRoad(a);
  return (
    <div className={`road ${selected ? "selected" : ""}`} role="button" tabIndex={0} onClick={() => onSelect(a)}
         onKeyDown={(e) => (e.key === "Enter" || e.key === " ") && (e.preventDefault(), onSelect(a))}>
      <span className="meta" style={{ color }}>{meta}</span>
      {a.title && <span className="road-title">{a.title}</span>}
      <span className="road-text">{a.text}</span>
      {a.context && <span className="road-context">{a.context}</span>}
      <span className="source">
        <i className="dot" style={{ background: from.color }} />
        {source}
      </span>
    </div>
  );
}

// The side panel for one road closure: what the agency says, and where (a map with just its pin).
function RoadDetail({ road, onClose, onReport }) {
  const { from, color, meta, source } = describeRoad(road);
  const placed = typeof road.lat === "number" && typeof road.lng === "number";
  return (
    <article className="detail">
      <div className="detail-meta">
        <span className="meta" style={{ color }}>{meta}</span>
        <button className="close" onClick={onClose} aria-label="Close"><Icon name="close" size={20} /></button>
      </div>
      {road.title && <div className="where">{road.title}</div>}
      <h2>{road.text}</h2>
      {road.context && <p>{road.context}</p>}
      <span className="source"><i className="dot" style={{ background: from.color }} />{source}</span>
      {placed && (
        <figure className="road-map-card small">
          <Suspense fallback={<div className="road-map" />}>
            <RoadMap alerts={[road]} describe={describeRoad} impactColor={impactColor} zoom={16} />
          </Suspense>
        </figure>
      )}
      <div className="actions">
        {placed && <a className="btn outline" data-link="map" href={`https://www.google.com/maps/search/?api=1&query=${road.lat},${road.lng}`}
                      target="_blank" rel="noopener noreferrer">Open in Maps</a>}
        {road.url && <a className="btn quiet" data-link="road_notice" href={road.url} target="_blank" rel="noopener noreferrer">View notice</a>}
        <button className="btn quiet" onClick={() => onReport("road", road)}><Icon name="flag" size={16} />Report error</button>
      </div>
    </article>
  );
}

// ---------------------------------------------------------------- events
// Things to do (meta/events). Many listings give only the dates, not the times: those show no
// time here, and the event's own page has them.
const EVENT_DAYS_SHOWN = 14;   // the strip, and the list before "Show later events"
const stripDay = (day) => `${new Date(`${day}T12:00:00Z`).toLocaleDateString("en-US", { weekday: "short", timeZone: "UTC" })} ${Number(day.slice(8))}`;
const dayHeading = (day, today) => (day === today ? "TODAY" : day === shiftDay(today, 1) ? "TOMORROW" : longDate(day).toUpperCase());
const happensOn = (e, day) => e.startDay <= day && day <= e.endDay;
const eventMatches = (e, needle) => !needle || `${e.title} ${e.venue} ${e.description ?? ""}`.toLowerCase().includes(needle);
const plainAddress = (e) => (e.address && /\d/.test(e.address) ? e.address : "");   // a street address, not a listing's stray line

function eventWhen(e) {   // the list's meta line
  const label = eventKind(e).label.toUpperCase();
  if (e.allDay) return [e.endDay > e.startDay && `THROUGH ${shortDay(e.endDay).toUpperCase()}`, label].filter(Boolean).join(" · ");
  return `${clock(e.start)}${e.end ? `–${clock(e.end)}` : ""} · ${label}`;
}

function eventFilters(events, today) {
  const counts = {};
  for (const e of events?.events ?? []) if (e.endDay >= today) counts[e.kind] = (counts[e.kind] ?? 0) + 1;
  return Object.entries(EVENT_KINDS).map(([key, k]) => ({ key, label: k.label, color: k.color, count: counts[key] ?? 0 }));
}

// The calendar layout: a month of days, each with what is on, and the picked day's events beneath.
const WEEKDAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
const monthLabel = (month) => new Date(`${month}-01T12:00:00Z`).toLocaleDateString("en-US", { month: "long", year: "numeric", timeZone: "UTC" });
function shiftMonth(month, by) {
  const date = new Date(`${month}-01T12:00:00Z`);
  date.setUTCMonth(date.getUTCMonth() + by);
  return date.toISOString().slice(0, 7);
}
// On one day: what starts then with a time, then what starts then, then what is still running.
const onDay = (list, day) => {
  const rank = (e) => (e.startDay !== day ? 2 : e.allDay ? 1 : 0);
  return list.filter((e) => happensOn(e, day)).sort((a, b) => rank(a) - rank(b));
};

function EventMonth({ list, today, lastDay, month, onMonth, picked, onPick }) {
  const first = `${month}-01`;
  const lead = new Date(`${first}T12:00:00Z`).getUTCDay();
  const length = new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5)), 0)).getUTCDate();
  const days = Array.from({ length }, (_, n) => shiftDay(first, n));
  const tail = (7 - ((lead + length) % 7)) % 7;
  return (
    <>
      <div className="month-nav">
        <button onClick={() => onMonth(shiftMonth(month, -1))} disabled={month <= today.slice(0, 7)} aria-label="Earlier month">‹</button>
        <b aria-live="polite">{monthLabel(month)}</b>
        <button onClick={() => onMonth(shiftMonth(month, 1))} disabled={month >= lastDay.slice(0, 7)} aria-label="Later month">›</button>
      </div>
      <div className="cal" role="group" aria-label={monthLabel(month)}>
        {WEEKDAYS.map((w) => <span className="cal-head" key={w}>{w.toUpperCase()}</span>)}
        {Array.from({ length: lead }, (_, n) => <span className="cal-blank" key={`lead${n}`} />)}
        {days.map((d) => {
          const listed = d >= today && d <= lastDay;   // before today is over; after the last listing is not listed yet
          const on = listed ? onDay(list, d) : [];
          const kinds = [...new Set(on.map((e) => e.kind))];
          return (
            <button key={d} className={`cal-day ${d === today ? "today" : ""} ${d === picked ? "selected" : ""}`} disabled={!listed}
                    onClick={() => onPick(d)} aria-pressed={d === picked}
                    aria-label={`${longDate(d)}, ${on.length} ${on.length === 1 ? "event" : "events"}`}>
              <span className="num">{Number(d.slice(8))}</span>
              {on.slice(0, 2).map((e) => (
                <span className="cal-event" key={e.key}><i className="dot" style={{ background: eventKind(e).color }} />{e.title}</span>
              ))}
              {on.length > 2 && <span className="cal-more">+{on.length - 2} more</span>}
              {on.length > 0 && (
                <span className="cal-dots">
                  {kinds.slice(0, 4).map((k) => <i className="dot" key={k} style={{ background: EVENT_KINDS[k]?.color ?? EVENT_KINDS.community.color }} />)}
                  <b>{on.length}</b>
                </span>
              )}
            </button>
          );
        })}
        {Array.from({ length: tail }, (_, n) => <span className="cal-blank" key={`tail${n}`} />)}
      </div>
      {month === lastDay.slice(0, 7) && <p className="cal-note">Events are listed through {longDate(lastDay)}.</p>}
    </>
  );
}

function Events({ events, today, needle, kind, day: stripPick, onDay: onDayPick, layout, onLayout, selectedId, onSelect }) {
  const [later, setLater] = useState(false);
  const calendar = layout === "calendar";
  const day = calendar ? stripPick ?? today : stripPick;   // the calendar always has a day picked
  const [month, setMonth] = useState(() => (stripPick ?? today).slice(0, 7));
  const dayList = useRef(null), picking = useRef(false);
  useEffect(() => {   // a day picked on the calendar: bring its events up when they are below the screen
    if (!picking.current) return;
    picking.current = false;
    const el = dayList.current;
    if (el && el.getBoundingClientRect().top > window.innerHeight - 160) {
      el.scrollIntoView({ block: "center", behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
    }
  }, [stripPick]);
  const strip = Array.from({ length: EVENT_DAYS_SHOWN }, (_, n) => shiftDay(today, n));
  const upcoming = (events?.events ?? []).filter((e) => e.endDay >= today && (kind === "all" || e.kind === kind) && eventMatches(e, needle));
  const lastDay = (events?.events ?? []).reduce((last, e) => (e.startDay > last ? e.startDay : last), today);
  let groups;
  if (day) {
    groups = [[day, onDay(upcoming, day)]];
  } else {
    const byDay = {};
    for (const e of upcoming) (byDay[e.startDay < today ? today : e.startDay] ??= []).push(e);   // already running: under today
    groups = Object.entries(byDay).sort(([a], [b]) => a.localeCompare(b));
  }
  const lastShown = shiftDay(today, EVENT_DAYS_SHOWN - 1);
  const shown = day || later ? groups : groups.filter(([d]) => d <= lastShown);
  const hidden = groups.length - shown.length;
  const count = shown.reduce((n, [, list]) => n + list.length, 0);
  return (
    <>
      <div className="subrule">
        <span>THINGS TO DO{kind !== "all" ? ` · ${EVENT_KINDS[kind].label.toUpperCase()}` : ""}</span>
        <span>{events ? `${count} ${count === 1 ? "EVENT" : "EVENTS"}${events.updatedAt ? ` · ${clock(events.updatedAt)}` : ""}` : ""}</span>
      </div>
      <div className="events-bar">
        <div className="segmented small" role="radiogroup" aria-label="Layout">
          {[["list", "List"], ["calendar", "Calendar"]].map(([key, label]) => (
            <button key={key} role="radio" aria-checked={layout === key} className={layout === key ? "on" : ""} onClick={() => onLayout(key)}>{label}</button>
          ))}
        </div>
      </div>
      {calendar ? (
        events && (
          <>
            <EventMonth list={upcoming} today={today} lastDay={lastDay} month={month} onMonth={setMonth} picked={day}
                        onPick={(d) => { picking.current = d !== stripPick; onDayPick(d); }} />
            <div ref={dayList} />
          </>
        )
      ) : (
        <div className="day-strip" role="group" aria-label="Pick a day">
          <button className={!day ? "selected" : ""} onClick={() => onDayPick(null)}>All</button>
          {strip.map((d) => (
            <button key={d} className={day === d ? "selected" : ""} onClick={() => onDayPick(day === d ? null : d)} aria-pressed={day === d}>
              {d === today ? "Today" : stripDay(d)}
            </button>
          ))}
        </div>
      )}
      {!events && <Skeleton />}
      {events && count === 0 && (
        <div className="empty">{needle || kind !== "all" ? "No events match." : day ? "Nothing listed for this day." : "No events listed right now."}</div>
      )}
      {shown.filter(([, list]) => list.length > 0).map(([d, list]) => (
        <section key={d}>
          <div className="subrule day"><span>{dayHeading(d, today)}</span><span>{list.length} {list.length === 1 ? "EVENT" : "EVENTS"}</span></div>
          <div className="roads">
            {list.map((e) => <EventRow key={e.key} event={e} selected={e.key === selectedId} onSelect={onSelect} />)}
          </div>
        </section>
      ))}
      {hidden > 0 && (
        <div className="more"><button className="btn quiet" onClick={() => { setLater(true); track("show_later_events", { days: hidden }); }}>
          Show later events
        </button></div>
      )}
    </>
  );
}

// One event in a list (the Events tab, and the answer to a question).
function EventRow({ event: e, selected, onSelect }) {
  return (
    <div className={`road event ${selected ? "selected" : ""}`} role="button" tabIndex={0} onClick={() => onSelect(e)}
         onKeyDown={(ev) => (ev.key === "Enter" || ev.key === " ") && (ev.preventDefault(), onSelect(e))}>
      <span className="meta"><i className="dot" style={{ background: eventKind(e).color }} />{eventWhen(e)}</span>
      <span className="road-text">{e.title}</span>
      <span className="road-context">{[e.venue, e.price].filter(Boolean).join(" · ")}</span>
    </div>
  );
}

// "Add to calendar": a one-event calendar file the reader's calendar app opens.
function calendarFile(e) {
  const text = (s) => String(s).replace(/\\/g, "\\\\").replace(/;/g, "\\;").replace(/,/g, "\\,").replace(/\r?\n/g, "\\n");
  const stamp = (d) => d.toISOString().replace(/[-:]/g, "").replace(/\.\d{3}/, "");
  const date = (day) => day.replace(/-/g, "");
  const where = [e.venue, plainAddress(e)].filter(Boolean).join(", ");
  const lines = [
    "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Today in Spokane//Events//EN", "BEGIN:VEVENT",
    `UID:${e.key.replace("@", "-")}@spokane-news-alerts.web.app`, `DTSTAMP:${stamp(new Date())}`,
    ...(e.allDay ? [`DTSTART;VALUE=DATE:${date(e.startDay)}`, `DTEND;VALUE=DATE:${date(shiftDay(e.endDay, 1))}`]
      : [`DTSTART:${stamp(e.start)}`, ...(e.end ? [`DTEND:${stamp(e.end)}`] : [])]),
    `SUMMARY:${text(e.title)}`, ...(where ? [`LOCATION:${text(where)}`] : []),
    ...(e.description || e.url ? [`DESCRIPTION:${text([e.description, e.url].filter(Boolean).join("\n\n"))}`] : []),
    ...(e.url ? [`URL:${e.url}`] : []), "END:VEVENT", "END:VCALENDAR",
  ];
  return new Blob([lines.join("\r\n") + "\r\n"], { type: "text/calendar;charset=utf-8" });
}

function EventDetail({ event: e, onClose }) {
  const [copied, setCopied] = useState(false);
  const k = eventKind(e);
  const address = plainAddress(e);
  const placed = typeof e.lat === "number" && typeof e.lng === "number";
  const when = e.allDay
    ? (e.endDay > e.startDay ? `${longDate(e.startDay)} to ${longDate(e.endDay)}` : longDate(e.startDay))
    : `${longDate(e.startDay)} · ${clock(e.start)}${e.end ? ` to ${clock(e.end)}` : ""}`;
  const mapsQuery = placed ? `${e.lat},${e.lng}` : address ? `${e.venue} ${address}` : "";

  const share = async () => {
    const url = `${location.origin}/?event=${e.key}`;
    try {
      const shared = { content_type: "event", ...eventParams(e) };
      if (navigator.share) {
        await navigator.share({ title: e.title, text: e.title, url });
        return track("share", { method: "share_sheet", ...shared });
      }
      await navigator.clipboard.writeText(`${e.title} ${url}`);
      track("share", { method: "copy_link", ...shared });
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch { /* the visitor dismissed the share sheet */ }
  };
  const addToCalendar = () => {
    const link = document.createElement("a");
    link.href = URL.createObjectURL(calendarFile(e));
    link.download = `${e.title.replace(/[^\w]+/g, "-").replace(/^-|-$/g, "").slice(0, 60) || "event"}.ics`;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
    track("add_to_calendar", eventParams(e));
  };

  return (
    <article className="detail">
      <div className="detail-meta">
        <div className="node small" style={{ background: k.color }}><Icon name={k.icon} size={18} /></div>
        <span className="meta">{k.label.toUpperCase()}</span>
        <button className="close" onClick={onClose} aria-label="Close"><Icon name="close" size={20} /></button>
      </div>
      <h2>{e.title}</h2>
      <div className="event-facts">
        <div><span className="label">WHEN</span><span>{when}{e.allDay && e.url && <em> · times on the event page</em>}</span></div>
        {e.venue && <div><span className="label">WHERE</span><span>{e.venue}{address && <><br />{address}</>}</span></div>}
        {e.price && <div><span className="label">PRICE</span><span>{e.price}</span></div>}
      </div>
      {e.description && <p>{e.description}</p>}
      {placed && (
        <figure className="road-map-card small">
          <Suspense fallback={<div className="road-map" />}>
            <RoadMap alerts={[{ id: e.id, lat: e.lat, lng: e.lng, impact: "", roads: [], title: e.title, text: e.venue }]}
                     describe={() => ({ meta: k.label.toUpperCase(), color: k.color, source: e.venue })} impactColor={() => k.color} zoom={15} />
          </Suspense>
        </figure>
      )}
      <div className="actions">
        {e.url && <a className="btn outline" data-link="event_page" data-params={JSON.stringify(eventParams(e))} href={e.url}
                     target="_blank" rel="noopener noreferrer">Event page</a>}
        <button className="btn quiet" onClick={addToCalendar}><Icon name="events" size={16} />Add to calendar</button>
        <button className="btn quiet" onClick={share}>{copied ? "Link copied" : "Share"}</button>
        {mapsQuery && <a className="btn quiet" data-link="map" href={`https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(mapsQuery)}`}
                         target="_blank" rel="noopener noreferrer">Open in Maps</a>}
      </div>
    </article>
  );
}

// ---------------------------------------------------------------- scores
// The scoreboard lists games before they are played ("Rogers at Clarkston") and fills in the
// result when they are final ("West Valley 8, Clarkston 0", "Cheney def. Mead").
const isFinal = (game) => /\d+, .*\d+$/.test(game.result) || / def\. /.test(game.result);

function Game({ game }) {
  const hasLine = game.teams.length > 0 && game.columns.length > 1;   // period-by-period scores were printed
  return (
    <a className={`game ${isFinal(game) ? "" : "scheduled"}`} data-link="game" href={game.url} target="_blank" rel="noopener noreferrer">
      <div className="game-main">
        <span className="result">{game.result}</span>
        <span className="meta">{[game.time, game.venue].filter(Boolean).join(" · ").toUpperCase()}</span>
      </div>
      {hasLine && (
        <table className="linescore">
          <thead><tr><th />{game.columns.map((c, i) => <th key={i}>{c}</th>)}</tr></thead>
          <tbody>
            {game.teams.map((t) => (
              <tr key={t.name}><td>{t.name}</td>{t.cells.map((c, i) => <td key={i} className={i === t.cells.length - 1 ? "final" : ""}>{c}</td>)}</tr>
            ))}
          </tbody>
        </table>
      )}
    </a>
  );
}

// Sports get a steady colour from the design's palette, picked by name so it is the same every day.
const SPORT_COLORS = ["oklch(0.5 0.1 155)", "oklch(0.58 0.13 65)", "oklch(0.5 0.1 220)", "oklch(0.46 0.11 300)",
  "oklch(0.52 0.17 30)", "oklch(0.55 0.12 95)", "oklch(0.52 0.12 240)", "var(--cat-ink)"];
const sportColor = (name) => SPORT_COLORS[[...name].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7) % SPORT_COLORS.length];

/** [{ key, label, color, count }] for the sports in the loaded scoreboard days, most games first. */
function sportFilters(days, byDay, college, youth, schoolGames) {
  const counts = {};
  for (const day of days) for (const s of byDay[day]?.sections ?? []) counts[s.sport] = (counts[s.sport] ?? 0) + s.games.length;
  for (const g of college?.games ?? []) counts[g.sport] = (counts[g.sport] ?? 0) + 1;
  const youthGames = (youth?.divisions ?? []).reduce((n, d) => n + d.games.length, 0);
  if (youthGames) counts[YOUTH_SPORT] = youthGames;
  for (const g of schoolGames ?? []) if (g.sport) counts[g.sport] = (counts[g.sport] ?? 0) + 1;
  return Object.entries(counts).sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))
    .map(([sport, count]) => ({ key: sport, label: sport, color: sportColor(sport), count }));
}

// ---------------------------------------------------------------- college
function Side({ side, final }) {
  const lost = final && !side.winner;
  return (
    <div className={`side ${side.local ? "local" : ""} ${lost ? "lost" : ""}`}>
      <span className="team">{side.rank && <small>{side.rank}</small>}{side.name}</span>
      <span className="score">{side.score}</span>
    </div>
  );
}

function CollegeGame({ game }) {
  const final = game.state === "post";
  return (
    <div className={`college-game ${game.state}`}>
      <div className="sides">
        <Side side={game.away} final={final} />
        <Side side={game.home} final={final} />
      </div>
      <div className="college-meta">
        <span className={`status ${game.state}`}>{game.state === "in" && <i className="live-dot" />}{game.detail}</span>
        <span>{[game.sport, game.state !== "post" && game.tv, game.state === "pre" && game.venue].filter(Boolean).join(" · ")}</span>
      </div>
    </div>
  );
}

function College({ college, sport, needle }) {
  const games = (college?.games ?? [])
    .filter((g) => sport === "all" || g.sport === sport)
    .filter((g) => !needle || `${g.home.name} ${g.away.name} ${g.sport} ${g.venue}`.toLowerCase().includes(needle));
  if (!college || games.length === 0) return null;
  const groups = [
    ["LIVE NOW", games.filter((g) => g.state === "in")],
    ["UPCOMING", games.filter((g) => g.state === "pre")],
    ["RECENT RESULTS", games.filter((g) => g.state === "post").reverse()],
  ].filter(([, list]) => list.length);
  return (
    <section className="college">
      <div className="subrule"><span>LOCAL TEAMS · LIVE SCORES</span><span>{games.filter((g) => g.state === "in").length ? "LIVE" : ""}</span></div>
      {groups.map(([label, list]) => (
        <div className="sport" key={label}>
          <div className={`label ${label === "LIVE NOW" ? "live" : ""}`}>{label}</div>
          {list.map((g) => <CollegeGame key={g.id} game={g} />)}
        </div>
      ))}
    </section>
  );
}

// ------------------------------------------------------------ youth football
const YOUTH_SPORT = "Youth Football";

function Youth({ youth, sport, needle }) {
  const divisions = youth?.divisions ?? [];
  const [grade, setGrade] = useState(() => {
    try { return localStorage.getItem("sna.youthGrade") ?? ""; } catch { return ""; }
  });
  const pick = (name) => {
    setGrade(name);
    try { localStorage.setItem("sna.youthGrade", name); } catch { /* storage blocked */ }
  };
  if (!youth || divisions.length === 0 || (sport !== "all" && sport !== YOUTH_SPORT)) return null;
  const division = divisions.find((d) => d.name === grade) ?? divisions[0];
  const games = division.games.filter((g) => !needle || `${g.home.name} ${g.away.name} ${g.location}`.toLowerCase().includes(needle));
  const upcoming = games.filter((g) => g.state === "pre" && g.detail !== "Score not posted");
  const results = games.filter((g) => g.state === "post" || g.detail === "Score not posted").reverse();
  return (
    <section className="college youth">
      <div className="subrule"><span>YOUTH FOOTBALL · {youth.league}</span><span>{division.name.toUpperCase()}</span></div>
      <div className="grade-chips" role="tablist" aria-label="Grade">
        {divisions.map((d) => (
          <button key={d.name} role="tab" aria-selected={d.name === division.name} className={d.name === division.name ? "on" : ""}
                  onClick={() => pick(d.name)}>{d.name.replace(" Grade", "")}</button>
        ))}
      </div>
      {[["UPCOMING", upcoming], ["RESULTS", results]].filter(([, list]) => list.length).map(([label, list]) => (
        <div className="sport" key={label}>
          <div className="label">{label}</div>
          {list.map((g) => (
            <div className={`college-game ${g.state}`} key={g.id}>
              <div className="sides">
                <Side side={g.away} final={g.state === "post"} />
                <Side side={g.home} final={g.state === "post"} />
              </div>
              <div className="college-meta">
                <span className="status">{g.detail}</span>
                <span>{g.location}</span>
              </div>
            </div>
          ))}
        </div>
      ))}
      {division.standings.length > 0 && (
        <div className="sport">
          <div className="label">STANDINGS</div>
          <table className="standings">
            <thead><tr><th>Team</th><th>W</th><th>L</th>{division.standings.some((r) => r.t) && <th>T</th>}<th>PF</th><th>PA</th></tr></thead>
            <tbody>
              {division.standings.map((r) => (
                <tr key={r.team}><td>{r.team}</td><td>{r.w}</td><td>{r.l}</td>{division.standings.some((x) => x.t) && <td>{r.t}</td>}<td>{r.pf}</td><td>{r.pa}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function Scores({ days, today, byDay, needle, sport, college, youth, schoolGames, onPickSchools }) {
  const filtered = (data) => (data?.sections ?? [])
    .filter((s) => sport === "all" || s.sport === sport)
    .map((s) => ({ ...s, games: s.games.filter((g) => !needle || `${g.result} ${g.venue} ${s.sport} ${s.level}`.toLowerCase().includes(needle)) }))
    .filter((s) => s.games.length > 0);
  const count = (sections) => {
    const games = sections.flatMap((s) => s.games);
    const finals = games.filter(isFinal).length;
    return [finals && `${finals} FINAL`, games.length - finals && `${games.length - finals} UPCOMING`].filter(Boolean).join(" · ") || "0 GAMES";
  };
  return (
    <>
      <College college={college} sport={sport} needle={needle} />
      <Youth youth={youth} sport={sport} needle={needle} />
      <SchoolGames games={schoolGames} sport={sport} needle={needle} onPickSchools={onPickSchools} />
      <div className="subrule"><span>LOCAL SCOREBOARD · TODAY</span><span>{byDay[days[0]] ? count(filtered(byDay[days[0]])) : ""}</span></div>
      {days.map((day, index) => {
        const data = byDay[day];
        const sections = filtered(data);
        return (
          <section key={day}>
            {index > 0 && <div className="subrule day"><span>{day === shiftDay(today, -1) ? "YESTERDAY" : longDate(day).toUpperCase()}</span><span>{data ? count(sections) : ""}</span></div>}
            {!data && <Skeleton />}
            {data && sections.length === 0 && <div className="empty">{needle ? "No games match." : index === 0 ? "No scores posted yet today." : "No scores posted."}</div>}
            {sections.map((s) => (
              <div className="sport" key={s.level + s.sport}>
                <div className="label">{[s.level, s.sport].filter(Boolean).join(" · ").toUpperCase()}</div>
                {s.games.map((g) => <Game key={g.url + g.result} game={g} />)}
              </div>
            ))}
          </section>
        );
      })}
    </>
  );
}

// ---------------------------------------------------------------- detail
const MAPPED = new Set(["fire", "traffic"]);   // categories whose alerts show a map when placed
const COUNT_WORDS = ["", "", "two", "three"];
// The caption under a whole-street report's map.
function streetNote(paths) {
  const n = streetPlaces(paths).length;
  return n > 1
    ? `The exact spot wasn't given, and this street name is in ${COUNT_WORDS[n] ?? n} places, so each is circled.`
    : "The exact spot wasn't given, so the whole street is highlighted.";
}
function Detail({ alert, saved, onToggleSave, onClose, onReport }) {
  const [copied, setCopied] = useState(false);
  const color = CATEGORIES[alert.category].color;

  const share = async () => {
    const url = `${location.origin}/?day=${alert.day}&alert=${alert.id}`;
    try {
      const shared = { content_type: "story", item_id: alert.id, ...storyParams(alert) };
      if (navigator.share) {
        await navigator.share({ title: alert.headline, text: alert.headline, url });
        return track("share", { method: "share_sheet", ...shared });
      }
      await navigator.clipboard.writeText(`${alert.headline} ${url}`);
      track("share", { method: "copy_link", ...shared });
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch { /* the visitor dismissed the share sheet */ }
  };

  if (alert.forecast) {
    return <ForecastDetail alert={alert} saved={saved} onToggleSave={onToggleSave} onClose={onClose} onShare={share} copied={copied} />;
  }

  return (
    <article className="detail">
      <div className="detail-meta">
        <div className="node small" style={{ background: color }}><Icon name={entryIcon(alert)} size={18} /></div>
        <span className="meta" style={alert.breaking ? { color: BREAKING_COLOR } : undefined}>{metaText(alert)}{alert.nws && <NwsTag />}</span>
        <button className="close" onClick={onClose} aria-label="Close"><Icon name="close" size={20} /></button>
      </div>
      <h2>{alert.headline}</h2>
      {alert.where && <div className="where">{alert.where}</div>}
      <p style={alert.nws || alert.report || alert.flow || alert.lunch ? { whiteSpace: "pre-line" } : undefined}>{alert.summary}</p>
      {alert.nws && <div className="source-block"><span className="label">ISSUED BY</span><span className="name">National Weather Service</span></div>}
      {alert.flow && <div className="source-block"><span className="label">SOURCE</span><span className="name">WSDOT road sensors</span></div>}
      {alert.lunch && <div className="source-block"><span className="label">MENU FROM</span><span className="name">Spokane Public Schools</span></div>}
      {MAPPED.has(alert.category) && typeof alert.lat === "number" && typeof alert.lng === "number" && (
        <figure className="road-map-card small">
          <Suspense fallback={<div className="road-map" />}>
            <RoadMap alerts={[{ id: alert.id, lat: alert.lat, lng: alert.lng, impact: "", roads: [], title: alert.headline, text: alert.where }]}
                     describe={() => ({ meta: CATEGORIES[alert.category].label.toUpperCase(), color, source: alert.where })}
                     impactColor={() => color} zoom={16} />
          </Suspense>
        </figure>
      )}
      {MAPPED.has(alert.category) && typeof alert.lat !== "number" && alert.line?.length > 0 && (
        <figure className="road-map-card small">
          <Suspense fallback={<div className="road-map" />}>
            <RoadMap alerts={[]} describe={() => ({})} impactColor={() => color} lines={{ color, paths: alert.line }} />
          </Suspense>
          <figcaption className="map-note">{alert.flow ? "The slow stretch, from sensor to sensor." : streetNote(alert.line)}</figcaption>
        </figure>
      )}
      <div className="actions">
        {alert.lunch?.url && <a className="btn primary" data-link="school_menus" href={alert.lunch.url} target="_blank" rel="noopener noreferrer">All menus</a>}
        <button className="btn outline" onClick={() => onToggleSave(alert)} aria-pressed={saved}>
          <Icon name="saved" size={16} filled={saved} />{saved ? "Saved" : "Save"}
        </button>
        {/* School events: no Share (the link works only for readers who picked the school) and no
            Report error (the calendar is the school's own). Final scores: no Report error (ESPN's). */}
        {!alert.school && <button className="btn quiet" onClick={share}>{copied ? "Link copied" : "Share"}</button>}
        {!alert.school && !alert.score && !alert.lunch && !alert.id.startsWith("forecast-") && (
          <button className="btn quiet" onClick={() => onReport(alert.nws ? "nws" : alert.report ? "report" : "alert", alert)}>
            <Icon name="flag" size={16} />Report error
          </button>
        )}
      </div>
    </article>
  );
}

// ------------------------------------------------------------- forecast
// The 6 AM forecast (meta/forecast, forecast.py): its quick facts on the timeline row, and its own panel.
const chanceOf = (f) => `${(f.precipKind ?? "Rain").toUpperCase()} ${f.precipChance}%`;

function ForecastChips({ forecast: f }) {
  const chips = [f.low != null ? `${f.high}° / ${f.low}°` : `HIGH ${f.high}°`, f.precipChance >= 20 && chanceOf(f),
                 f.wind && `WIND ${f.wind.replace(/ mph$/, "").toUpperCase()}`].filter(Boolean);
  return <span className="fc-chips">{chips.map((c) => <span key={c}>{c}</span>)}</span>;
}

function ForecastDetail({ alert, saved, onToggleSave, onClose, onShare, copied }) {
  const f = alert.forecast;
  const facts = [
    [(f.precipKind ?? "Rain").toUpperCase(), f.precipChance >= 10 ? `${f.precipChance}% chance` : "None expected"],
    f.wind && ["WIND", f.wind],
    f.sunrise && ["SUNRISE", f.sunrise],
    f.sunset && ["SUNSET", f.sunset],
  ].filter(Boolean);
  return (
    <article className="detail forecast">
      <div className="detail-meta">
        <div className="node small" style={{ background: CATEGORIES.weather.color }}><Icon name={f.icon ?? "weather"} size={18} /></div>
        <span className="meta">{alert.metaLine}</span>
        <button className="close" onClick={onClose} aria-label="Close"><Icon name="close" size={20} /></button>
      </div>
      <h2>{f.short ?? alert.headline}</h2>
      <div className="fc-temps">
        <span className="fc-high">{f.high}°</span>
        {f.low != null && <span className="fc-low">{f.low}°</span>}
        <span className="label">{f.low != null ? "HIGH · LOW" : "HIGH"}</span>
      </div>
      {f.parts?.length > 0 && (
        <div className="fc-parts">
          {f.parts.map((p) => (
            <div className="fc-part" key={p.label}>
              <span className="label">{p.label.toUpperCase()}</span>
              <Icon name={p.icon} size={26} />
              <span className="fc-temp">{p.tempF}°</span>
              <span className="fc-chance">{p.precipChance >= 10 ? `${p.precipChance}%` : "–"}</span>
            </div>
          ))}
        </div>
      )}
      <p>{f.summary}</p>
      {f.tonight && <p><b>Tonight:</b> {f.tonight}</p>}
      <dl className="fc-facts">
        {facts.map(([label, value]) => <div key={label}><dt className="label">{label}</dt><dd>{value}</dd></div>)}
      </dl>
      <div className="source-block"><span className="label">FORECAST FROM</span><span className="name">{f.sender ?? "National Weather Service"}</span></div>
      <div className="actions">
        {f.url && <a className="btn primary" data-link="full_forecast" href={f.url} target="_blank" rel="noopener noreferrer">Full forecast</a>}
        <button className="btn outline" onClick={() => onToggleSave(alert)} aria-pressed={saved}>
          <Icon name="saved" size={16} filled={saved} />{saved ? "Saved" : "Save"}
        </button>
        <button className="btn quiet" onClick={onShare}>{copied ? "Link copied" : "Share"}</button>
      </div>
      <p className="fc-note">Posted every morning at 6:00 AM. Turn it off in Settings.</p>
    </article>
  );
}

function ConditionsCard({ conditions }) {
  if (!conditions || (conditions.tempF == null && conditions.aqi == null)) return null;
  return (
    <div className="conditions-card">
      <span className="label">CONDITIONS · SPOKANE</span>
      <div className="stats">
        {conditions.tempF != null && (
          <a className="stat-link" data-link="weather" href={conditions.weatherUrl || WEATHER_URL} target="_blank" rel="noopener">
            <span className="stat">{conditions.tempF}°</span><span className="note">{conditions.lowNote || conditions.sky}</span>
          </a>
        )}
        {conditions.aqi != null && (
          <a className="stat-link" data-link="air_quality" href={conditions.aqiUrl || AQI_URL} target="_blank" rel="noopener">
            <span className="stat" style={{ color: aqiColor(conditions.aqi) }}>{conditions.aqi}</span><span className="note">AQI · {conditions.aqiLabel}</span>
          </a>
        )}
        {conditions.gasRegular != null && (
          <a className="stat-link" data-link="gas_prices" href={conditions.gasUrl} target="_blank" rel="noopener">
            <span className="stat">{money(conditions.gasRegular)}</span>
            <span className="note">Gas{conditions.gasDiesel != null ? ` · Diesel ${money(conditions.gasDiesel)}` : ""}</span>
          </a>
        )}
      </div>
    </div>
  );
}

// ------------------------------------------------------------------ accounts
const AUTH_ERRORS = {
  "auth/invalid-credential": "That email and password don't match an account.",
  "auth/invalid-email": "That doesn't look like an email address.",
  "auth/user-not-found": "There's no account with that email.",
  "auth/wrong-password": "That email and password don't match an account.",
  "auth/email-already-in-use": "There's already an account with that email. Sign in instead.",
  "auth/weak-password": "Use a password of at least 6 characters.",
  "auth/too-many-requests": "Too many tries. Wait a minute and try again.",
  "auth/network-request-failed": "Couldn't reach the server. Check your connection.",
  "auth/popup-blocked": "Your browser blocked the sign-in window. Allow pop-ups and try again.",
  "auth/operation-not-allowed": "This way of signing in isn't turned on yet.",
  "auth/account-exists-with-different-credential": "There's already an account with that email. Sign in the way you did before.",
};

// "Report error": what is wrong with a story or road closure, and an optional note.
function ReportModal({ kind, item, user, onClose }) {
  const options = REPORT_REASONS[kind === "road" ? "road" : "alert"];
  const [reasons, setReasons] = useState([]);
  const [message, setMessage] = useState("");
  const [state, setState] = useState("");   // "" | "sending" | "sent" | "error"

  useEffect(() => {
    const onKey = (e) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  const pick = (key) => setReasons((r) => (r.includes(key) ? r.filter((k) => k !== key) : [...r, key]));
  const ready = (reasons.length > 0 || message.trim()) && state !== "sending";
  const submit = async (e) => {
    e.preventDefault();
    if (!ready) return;
    setState("sending");
    try {
      await sendErrorReport({ kind, item, reasons, message, user });
      track("report_error", { kind, reasons: reasons.join(","), item_id: item?.id, ...(item?.headline && storyParams(item)) });
      setState("sent");
    } catch {
      setState("error");
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby="report-title" onClick={(e) => e.stopPropagation()}>
        <button className="modal-close" onClick={onClose} aria-label="Close">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>
        </button>
        <div className="dateline">REPORT AN ERROR</div>
        {state === "sent" ? (
          <>
            <h2 id="report-title">Thanks</h2>
            <p className="modal-note">We'll take a look and fix it.</p>
            <button className="btn primary wide" onClick={onClose}>Done</button>
          </>
        ) : (
          <>
            <h2 id="report-title">What's wrong?</h2>
            <p className="modal-note report-about">{item.headline ?? item.text}</p>
            <form onSubmit={submit}>
              <div className="report-reasons" role="group" aria-label="What's wrong">
                {options.map(([key, label]) => (
                  <button type="button" key={key} className={reasons.includes(key) ? "on" : ""} aria-pressed={reasons.includes(key)}
                          onClick={() => pick(key)}>{label}</button>
                ))}
              </div>
              <label>
                <span>Anything else? (optional)</span>
                <textarea rows={4} maxLength={1000} value={message} onChange={(e) => setMessage(e.target.value)}
                          placeholder="What should it say?" />
              </label>
              {state === "error" && <p className="error" role="alert">Couldn't send the report. Please try again.</p>}
              <button className="btn primary wide" disabled={!ready}>{state === "sending" ? "Sending…" : "Send report"}</button>
            </form>
          </>
        )}
      </div>
    </div>
  );
}

// about: why it opened ("schools" from the school picker; anything else: saving stories).
function AuthModal({ onClose, about }) {
  const forSchools = about === "schools";
  const [mode, setMode] = useState("signin");   // signin | create | reset
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [note, setNote] = useState("");

  useEffect(() => {
    const onKey = (e) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  const run = async (action) => {
    setBusy(true);
    setError("");
    setNote("");
    try {
      await action();
    } catch (e) {
      if (e.code !== "auth/popup-closed-by-user" && e.code !== "auth/cancelled-popup-request") {
        setError(AUTH_ERRORS[e.code] ?? "Something went wrong. Please try again.");
      }
    } finally {
      setBusy(false);
    }
  };
  const submit = (e) => {
    e.preventDefault();
    if (mode === "reset") {
      run(async () => {
        await sendPasswordResetEmail(auth, email);
        setNote("If there's an account for that email, a link to reset the password is on its way.");
      });
    } else {
      run(async () => {
        if (mode !== "create") {
          await signInWithEmailAndPassword(auth, email, password);
          return track("login", { method: "password", reason: about || "save" });
        }
        const { user } = await createUserWithEmailAndPassword(auth, email, password);
        track("sign_up", { method: "password", reason: about || "save" });
        const names = { firstName: firstName.trim(), lastName: lastName.trim() };
        const displayName = `${names.firstName} ${names.lastName}`.trim();
        if (displayName) await updateProfile(user, { displayName }).catch(() => undefined);
        await registerClient(names);   // the profile gets the names (functions/index.js)
      });
    }
  };
  const switchTo = (next) => { setMode(next); setError(""); setNote(""); };
  const withApple = () => run(async () => {
    const result = await signInWithPopup(auth, appleProvider);
    const isNew = getAdditionalUserInfo(result)?.isNewUser;
    track(isNew ? "sign_up" : "login", { method: "apple", reason: about || "save" });
    // Apple gives the name once, on the first sign-in, and Firebase leaves it off the account.
    const given = getAdditionalUserInfo(result)?.profile?.name ?? {};
    const names = { firstName: (given.firstName ?? result._tokenResponse?.firstName ?? "").trim(),
                    lastName: (given.lastName ?? result._tokenResponse?.lastName ?? "").trim() };
    const displayName = `${names.firstName} ${names.lastName}`.trim();
    if (displayName && !result.user.displayName) await updateProfile(result.user, { displayName }).catch(() => undefined);
    if (displayName) await registerClient(names);   // the profile gets the names (functions/index.js)
  });

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby="auth-title" onClick={(e) => e.stopPropagation()}>
        <button className="modal-close" onClick={onClose} aria-label="Close">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>
        </button>
        <div className="dateline">{forSchools ? "YOUR SCHOOLS" : "SAVE STORIES"}</div>
        <h2 id="auth-title">{{ signin: "Sign in", create: "Create an account", reset: "Reset your password" }[mode]}</h2>
        <p className="modal-note">
          {mode === "reset" ? "Enter your email and we'll send you a link."
            : forSchools ? "Sign in to keep your schools and settings on all your devices." : "Sign in to save stories and read them later on any device."}
        </p>
        {mode !== "reset" && (
          <>
            <button className="btn apple wide" onClick={withApple} disabled={busy}>
              <svg width="16" height="16" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M16.37 12.6c-.02-2.3 1.88-3.4 1.96-3.46-1.07-1.56-2.73-1.77-3.32-1.8-1.41-.14-2.76.83-3.47.83-.72 0-1.82-.81-3-.79-1.54.02-2.96.9-3.76 2.27-1.6 2.78-.41 6.9 1.15 9.15.76 1.1 1.67 2.34 2.86 2.3 1.15-.05 1.58-.74 2.97-.74 1.38 0 1.77.74 2.98.72 1.23-.02 2.01-1.12 2.76-2.23.87-1.28 1.23-2.52 1.25-2.58-.03-.01-2.4-.92-2.42-3.67zM14.1 5.86c.63-.77 1.06-1.83.94-2.89-.91.04-2.01.61-2.67 1.37-.58.67-1.1 1.76-.96 2.8 1.02.08 2.05-.52 2.69-1.28z"/></svg>
              Continue with Apple
            </button>
            <button className="btn outline wide" onClick={() => run(async () => {
              const result = await signInWithPopup(auth, googleProvider);
              track(getAdditionalUserInfo(result)?.isNewUser ? "sign_up" : "login", { method: "google", reason: about || "save" });
            })} disabled={busy}>
              <svg width="16" height="16" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M21.6 12.2c0-.7-.1-1.4-.2-2H12v3.8h5.4a4.6 4.6 0 0 1-2 3v2.5h3.2c1.9-1.7 3-4.3 3-7.3zM12 22c2.7 0 5-.9 6.6-2.4l-3.2-2.5c-.9.6-2 1-3.4 1-2.6 0-4.8-1.8-5.6-4.1H3.1v2.6A10 10 0 0 0 12 22zM6.4 14c-.2-.6-.3-1.3-.3-2s.1-1.4.3-2V7.4H3.1a10 10 0 0 0 0 9.2L6.4 14zM12 5.9c1.5 0 2.8.5 3.8 1.5l2.9-2.9A10 10 0 0 0 3.1 7.4L6.4 10C7.2 7.7 9.4 5.9 12 5.9z"/></svg>
              Continue with Google
            </button>
            <div className="or"><span>OR</span></div>
          </>
        )}
        <form onSubmit={submit}>
          {mode === "create" && (
            <div className="name-row">
              <label>
                <span>First name</span>
                <input autoComplete="given-name" maxLength={60} value={firstName} onChange={(e) => setFirstName(e.target.value)} />
              </label>
              <label>
                <span>Last name</span>
                <input autoComplete="family-name" maxLength={60} value={lastName} onChange={(e) => setLastName(e.target.value)} />
              </label>
            </div>
          )}
          <label>
            <span>Email</span>
            <input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
          </label>
          {mode !== "reset" && (
            <label>
              <span>Password</span>
              <input type="password" autoComplete={mode === "create" ? "new-password" : "current-password"} minLength={6} required
                     value={password} onChange={(e) => setPassword(e.target.value)} />
            </label>
          )}
          {error && <p className="error" role="alert">{error}</p>}
          {note && <p className="ok" role="status">{note}</p>}
          <button className="btn primary wide" disabled={busy}>
            {{ signin: "Sign in", create: "Create account", reset: "Send reset link" }[mode]}
          </button>
        </form>
        <div className="modal-links">
          {mode === "signin" ? (
            <>
              <span>New here? <button className="linkish" onClick={() => switchTo("create")}>Create an account</button></span>
              <button className="linkish" onClick={() => switchTo("reset")}>Forgot password?</button>
            </>
          ) : (
            <span>{mode === "create" ? "Already have an account? " : ""}<button className="linkish" onClick={() => switchTo("signin")}>
              {mode === "create" ? "Sign in" : "Back to sign in"}</button></span>
          )}
        </div>
        <p className="modal-fine">How we handle your information: <a href="/privacy" target="_blank" rel="noopener">Privacy policy</a></p>
      </div>
    </div>
  );
}

// ----------------------------------------------------------------- schools
const shortSchool = (name) => name.replace(/ (Elementary|Middle|High) School$| Elementary$/, "");
const dayKey = (iso) => pacificDay(new Date(iso));
const timeOf = (e) => (e.allDay ? "ALL DAY" : clock(new Date(e.start)));

// The school picker, in its own window: opened from Settings, the Schools category and Scores.
// Schools are chips grouped by level; tapping one picks it or drops it (saved as you go).
function SchoolsModal({ list, picked, onChange, onClose, onSignIn }) {
  const [find, setFind] = useState("");
  useEffect(() => {
    const onKey = (e) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);
  const needle = find.trim().toLowerCase();
  const schools = (list?.schools ?? []).filter((s) => !needle || s.name.toLowerCase().includes(needle));
  const toggle = (id) => onChange(picked.includes(id) ? picked.filter((x) => x !== id) : [...picked, id]);
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal schools-modal" role="dialog" aria-modal="true" aria-labelledby="schools-title" onClick={(e) => e.stopPropagation()}>
        <button className="modal-close" onClick={onClose} aria-label="Close">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>
        </button>
        <div className="dateline">YOUR SCHOOLS</div>
        <h2 id="schools-title">Pick your schools</h2>
        <p className="modal-note">Their games, no-school days, dances and other events appear in your timeline at 6 AM on the day.</p>
        {onSignIn && (   /* signed out: picks stay on this device unless they sign in */
          <p className="modal-note schools-signin">
            <button type="button" className="linkish" onClick={onSignIn}>Sign in</button> to keep your schools on all your devices.
          </p>
        )}
        <input type="search" value={find} onChange={(e) => setFind(e.target.value)} placeholder="Find a school" aria-label="Find a school" />
        <div className="school-list">
          {!list && <Skeleton />}
          {list && schools.length === 0 && <p className="modal-note">No school matches “{find}”.</p>}
          {["High", "Middle", "Elementary", "Other"].map((level) => {
            const group = schools.filter((s) => s.level === level);
            if (!group.length) return null;
            return (
              <div key={level} className="school-group">
                <div className="picker-level">{level.toUpperCase()}</div>
                <div className="school-chips" role="group" aria-label={`${level} schools`}>
                  {group.map((s) => (
                    <button type="button" key={s.id} className={picked.includes(s.id) ? "on" : ""} aria-pressed={picked.includes(s.id)}
                            onClick={() => toggle(s.id)}>{shortSchool(s.name)}</button>
                  ))}
                </div>
              </div>
            );
          })}
        </div>
        <div className="schools-footer">
          <span className="meta">{picked.length ? `${picked.length} PICKED` : "NONE PICKED"}</span>
          <button className="btn primary" onClick={onClose}>Done</button>
        </div>
      </div>
    </div>
  );
}

function SchoolGames({ games, sport, needle, onPickSchools }) {
  if (!games) return null;
  const list = games.filter((g) => sport === "all" || g.sport === sport)
    .filter((g) => !needle || `${g.title} ${g.school} ${g.place}`.toLowerCase().includes(needle));
  return (
    <section className="college">
      <div className="subrule"><span>UPCOMING SCHOOL GAMES</span><span>{list.length ? `${list.length}` : ""}</span></div>
      {games.length === 0 ? (
        <div className="empty"><button className="linkish" onClick={onPickSchools}>Pick your schools</button> to see their games here.</div>
      ) : list.slice(0, 40).map((g) => (
        <div className="school-event game" key={`${g.school}-${g.id}`}>
          <span className="meta">{[longDate(dayKey(g.start)).split(",")[0].toUpperCase(), timeOf(g), shortSchool(g.school).toUpperCase(),
            (g.sport || "").toUpperCase()].filter(Boolean).join(" · ")}</span>
          <span className="road-text">{g.title}</span>
          {g.place && <span className="source">{g.place}</span>}
        </div>
      ))}
    </section>
  );
}

// ---------------------------------------------------------------- settings
// The schools whose calendars feed the timeline, and a button that opens the picker.
function SchoolSettings({ list, picked, onOpen, lunchOn, onLunch }) {
  const names = Object.fromEntries((list?.schools ?? []).map((s) => [String(s.id), s.name]));
  return (
    <section>
      <div className="subrule"><span>SCHOOLS</span><span>{picked.length ? `${picked.length} PICKED` : ""}</span></div>
      <p className="settings-note">Games, no-school days, dances and other events from Spokane Public Schools calendars appear
        in your timeline at 6 AM on the day.</p>
      {picked.length > 0 && <p className="picked-schools">{picked.map((id) => names[String(id)] ?? "School").join(" · ")}</p>}
      <div className="settings-actions">
        <button className="btn outline" onClick={onOpen}><Icon name="schools" size={16} />{picked.length ? "Change schools" : "Pick schools"}</button>
      </div>
      <div className="toggles">
        <Toggle label="School lunch" note={picked.length ? "Today's lunch for your schools, at 6:30 on school days" : "Pick your schools to see their lunch"}
                checked={lunchOn} onChange={onLunch} />
      </div>
    </section>
  );
}

function Toggle({ label, note, checked, onChange, color }) {
  return (
    <label className="toggle">
      {color && <i className="dot" style={{ background: color }} />}
      <span className="toggle-text"><span>{label}</span>{note && <small>{note}</small>}</span>
      <input type="checkbox" role="switch" checked={checked} onChange={(e) => onChange(e.target.checked)} />
      <span className="switch" aria-hidden="true" />
    </label>
  );
}

function Settings({ user, prefs, onPrefs, onSignIn, schoolList, onPickSchools }) {
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [message, setMessage] = useState("");
  const removeAccount = async () => {
    setMessage("");
    try {
      await deleteAccountData(user);
      await deleteUser(user);
      track("delete_account");
    } catch (e) {
      setMessage(e.code === "auth/requires-recent-login"
        ? "For your security, sign out, sign back in, and then delete the account."
        : "Couldn't delete the account. Please try again.");
    }
    setConfirmDelete(false);
  };
  const shown = Object.values(prefs.categories).filter(Boolean).length;
  return (
    <div className="settings">
      <section>
        <div className="subrule"><span>ACCOUNT</span></div>
        {DEMO ? (
          <p className="settings-note">Accounts are turned off in the demo.</p>
        ) : user ? (
          <>
            <p className="settings-note">Signed in as <b>{user.email}</b>. Your saved stories and these settings follow you to any device.</p>
            <div className="settings-actions">
              <button className="btn outline" onClick={() => { track("logout"); signOut(auth); }}>Sign out</button>
              {!confirmDelete ? (
                <button className="btn quiet danger" onClick={() => setConfirmDelete(true)}>Delete account</button>
              ) : (
                <span className="confirm">
                  Delete your account and saved stories?
                  <button className="btn danger-solid" onClick={removeAccount}>Delete</button>
                  <button className="btn quiet" onClick={() => setConfirmDelete(false)}>Cancel</button>
                </span>
              )}
            </div>
            {message && <p className="error">{message}</p>}
          </>
        ) : (
          <>
            <p className="settings-note">Sign in to save stories and keep these settings on all your devices. Reading the news never needs an account.</p>
            <div className="settings-actions">
              <button className="btn primary" onClick={onSignIn}>Sign in or create an account</button>
            </div>
          </>
        )}
      </section>

      <section>
        <div className="subrule"><span>ALERTS</span><span>{shown} OF {Object.keys(CATEGORIES).length} CATEGORIES</span></div>
        <p className="settings-note">Choose what appears in your feed.</p>
        <div className="toggles">
          {Object.entries(CATEGORIES).map(([key, c]) => (
            <Toggle key={key} label={c.label} color={c.color} checked={prefs.categories[key] !== false}
                    onChange={(on) => onPrefs({ categories: { [key]: on } })} />
          ))}
          <Toggle label="Morning forecast" note="The day's weather in Today, posted every morning at 6"
                  checked={prefs.forecast !== false && prefs.categories.weather !== false}
                  onChange={(on) => onPrefs(on ? { forecast: true, categories: { weather: true } } : { forecast: false })} />
        </div>
      </section>

      <SchoolSettings list={schoolList} picked={prefs.schools ?? []} onOpen={onPickSchools}
                      lunchOn={prefs.lunch !== "off"} onLunch={(on) => onPrefs({ lunch: on ? "on" : "off" })} />

      <section>
        <div className="subrule"><span>APPEARANCE</span></div>
        <p className="settings-note">Light, dark, or follow your device.</p>
        <div className="segmented" role="radiogroup" aria-label="Appearance">
          {THEMES.map(([key, label]) => (
            <button key={key} role="radio" aria-checked={(prefs.theme ?? "system") === key}
                    className={(prefs.theme ?? "system") === key ? "on" : ""} onClick={() => onPrefs({ theme: key })}>{label}</button>
          ))}
        </div>
      </section>

      <section>
        <div className="subrule"><span>ABOUT</span></div>
        <p className="settings-note">Short summaries of what is being reported around Spokane. Spot a mistake? Use Report error on the story.</p>
        <p className="settings-note"><a href="/privacy">Privacy policy</a></p>
        <p className="settings-note fine">Apple and the Apple logo are trademarks of Apple Inc. App Store is a service mark of Apple Inc.
          Google Play and the Google Play logo are trademarks of Google LLC.</p>
      </section>

      <section>
        <div className="subrule"><span>CONTACT US</span></div>
        <p className="settings-note">Questions, corrections or feedback? Email <a href="mailto:hello@towermountainstudios.com">hello@towermountainstudios.com</a>.</p>
        <p className="settings-note">Today in Spokane is made by Tower Mountain Studios. <a href="/contact">Contact page</a></p>
      </section>
    </div>
  );
}

// ------------------------------------------------------------------ feed
function trackSettings(patch) {
  const onOff = (v) => (typeof v === "boolean" ? (v ? "on" : "off") : String(v));
  for (const [key, value] of Object.entries(patch)) {
    if (key === "categories") {
      for (const [cat, on] of Object.entries(value)) track("change_setting", { setting: `category_${cat}`, value: onOff(on) });
    } else if (key === "schools") {
      track("change_setting", { setting: "schools", value: String(value.length) });
    } else {
      track("change_setting", { setting: key === "forecast" ? "morning_forecast" : key, value: onOff(value) });
    }
  }
}

// ------------------------------------------------------------------- ask
// A plain-sentence question from the search box. A model sorts it into a search (askModel.js: this
// browser's own model when it has one, Google's Gemini when it doesn't); the site then lists what
// it has itself. The model writes none of what is shown.

// Whether this browser has a model of its own, asked once; null until known.
function useDeviceModel() {
  const [device, setDevice] = useState(null);
  useEffect(() => {
    let live = true;
    deviceModel().then((state) => live && setDevice(state));
    return () => { live = false; };
  }, []);
  return device;
}

// Where a question will be read, said under the Ask row before it is asked.
const askNote = (device) => (device === "available"
  ? (usesCloud ? "Read in this browser. If it can’t be, Google’s Gemini reads it." : "Read in this browser.")
  : usesCloud ? "Read by Google’s Gemini. Only the question is sent."
  : "Looks for these words in events, alerts and roads.");

// Where it was read, said under the answer.
function readBy({ engine, device }) {
  const couldFetch = device === "downloadable" || device === "downloading";
  if (engine === "on_device") {
    return "Your question was read in this browser, by its on-device model. It did not leave your device. The listings are the site’s own: the model only sorts the question.";
  }
  if (engine === "cloud") {
    const why = device === "available" ? "This browser’s own model could not read this question, so Google’s Gemini read it."
      : `This browser has no on-device model${couldFetch ? " yet" : ""}, so Google’s Gemini read your question.`;
    return `${why} Only the question was sent, with nothing about you. The listings are the site’s own: the model only sorts the question.${
      couldFetch ? " This browser can fetch a model of its own and has been asked to: once it has one, questions are read here." : ""}`;
  }
  return "No model read your question in this browser, so the site looked for its words.";
}

function AskAnswer({ question, events, roads, alerts, today, now, saved, picked, opened, backLabel, onBack, onStory, onRoad, onEvent }) {
  const [read, setRead] = useState(null);   // { question, plan, engine, device } once the question has been read
  useEffect(() => {
    let live = true;
    readQuestion(question).then((reading) => live && setRead({ question, ...reading }));
    return () => { live = false; };
  }, [question]);
  const reading = read?.question === question ? read : null;
  const plan = reading?.plan;
  // The listings a question can be about are read as each tab would read them; until they arrive, placeholders.
  const loadingEvents = Boolean(plan?.topics.includes("events")) && !events;
  const loadingRoads = Boolean(plan?.topics.includes("roads")) && !roads;
  const found = plan ? askResults(plan, { events: events?.events ?? [], alerts, roads: [...(roads?.alerts ?? [])].sort(roadOrder), now }) : null;
  const counted = useRef("");
  useEffect(() => {
    if (!reading || loadingEvents || loadingRoads || counted.current === question) return;
    counted.current = question;
    track("ask", { engine: reading.engine, topics: plan.topics.join(","), when: plan.when, results: String(found.count), search_term: cleanSearch(question) });
  });
  const words = plan?.keywords.map((word) => `“${word}”`).join(", ");
  const firstDay = plan ? [today, planDays(plan, now)?.first ?? today].sort().pop() : today;
  return (
    <div className="ask">
      <button className="ask-back" onClick={onBack}>‹ {backLabel}</button>
      <div className="label">YOU ASKED</div>
      <h2 className="ask-title">{question}</h2>
      {!reading ? (
        <>
          <p className="ask-note-line" role="status">Reading your question…</p>
          <Skeleton />
        </>
      ) : (
        <>
          <div className="ask-looked">
            <div className="label">LOOKED FOR</div>
            <div className="ask-summary">{planSummary(plan, now)}</div>
          </div>
          {found.count === 0 && !loadingEvents && !loadingRoads && (
            <div className="empty">
              Nothing listed right now matches.
              <span className="ask-note-line">Try it another way, or search for one word: a road, a place or a name.</span>
            </div>
          )}
          {loadingEvents ? <Skeleton /> : found.events.length > 0 && (
            <>
              {found.eventsMissedWords && <p className="ask-note-line">No listing mentions {words}. These fit the rest of your question.</p>}
              {eventsByDay(found.events, firstDay).map(([day, list]) => (
                <section key={day}>
                  <div className="subrule day"><span>{dayHeading(day, today)}</span><span>{list.length} {list.length === 1 ? "EVENT" : "EVENTS"}</span></div>
                  <div className="roads">
                    {list.map((e) => <EventRow key={e.key} event={e} selected={picked?.type === "event" && picked.id === e.key} onSelect={onEvent} />)}
                  </div>
                </section>
              ))}
            </>
          )}
          {found.stories.length > 0 && (
            <section>
              <div className="subrule day"><span>ALERTS</span><span>{plural(found.stories.length)}</span></div>
              {found.storiesMissedWords && <p className="ask-note-line">No alert mentions {words}. These are the latest of that kind.</p>}
              <Timeline alerts={found.stories} selectedId={picked?.type === "story" ? picked.id : null} opened={opened} onSelect={onStory} saved={saved} />
            </section>
          )}
          {found.roads.length > 0 && (
            <section>
              <div className="subrule day"><span>ROAD CLOSURES</span><span>{found.roads.length} {found.roads.length === 1 ? "CLOSURE" : "CLOSURES"}</span></div>
              <div className="roads">
                {found.roads.map((road) => <RoadRow key={road.id} road={road} selected={picked?.type === "road" && picked.id === road.id} onSelect={onRoad} />)}
              </div>
            </section>
          )}
          <p className="ask-note-line ask-read-by">{readBy(reading)}</p>
        </>
      )}
    </div>
  );
}

function Feed() {
  const [today, setToday] = useState(() => pacificDay(new Date()));
  const [earlier, setEarlier] = useState(0);                     // extra days opened with "Show an earlier day"
  const [linked] = useState(() => new URLSearchParams(location.search));   // ?day=…&alert=… from a shared link
  const [tab, setTab] = useState(() => (linked.get("event") ? "events" : "now"));
  const [category, setCategory] = useState("all");
  const [sport, setSport] = useState("all");   // the Scores view's own filter
  const [roadSource, setRoadSource] = useState("all");   // the Roads view's own filter
  const [roadId, setRoadId] = useState(null);             // the closure open in the side panel
  const [eventKindKey, setEventKindKey] = useState("all");   // the Events view's own filter
  const [eventDay, setEventDay] = useState(null);            // a day picked on its strip or calendar
  const [eventLayout, setEventLayout] = useState(() => {     // a list, or a month calendar; remembered in this browser
    try { return localStorage.getItem("sna.eventsLayout") === "calendar" ? "calendar" : "list"; } catch { return "list"; }
  });
  const [eventId, setEventId] = useState(linked.get("event"));   // the event open in the side panel
  const [query, setQuery] = useState("");
  const [asked, setAsked] = useState(null);       // the question whose answer is on screen (Ask)
  const [askPick, setAskPick] = useState(null);   // what was opened from that answer: { type: "story" | "road" | "event", id }
  const device = useDeviceModel();
  const [selectedId, setSelectedId] = useState(linked.get("alert"));
  const [detailOpen, setDetailOpen] = useState(Boolean(linked.get("alert") || linked.get("event")));   // narrow screens: detail is a drawer
  const user = useAuth();
  const [saved, toggleSave, saveStory] = useSaved(user);
  const [prefs, savePrefs] = usePrefs(user);
  const updatePrefs = (patch) => { savePrefs(patch); trackSettings(patch); };
  const theme = useTheme(prefs.theme);
  const pickedSchools = prefs.schools ?? [];
  // The feed is filtered by category only (scanner reports, updates and urgent alerts are mixed in with the rest).
  const wanted = (a) => prefs.categories[a.category] !== false;
  // Saving needs an account: signed out, Save opens the sign-in window and saves once signed in.
  const [authOpen, setAuthOpen] = useState(false);
  const [reporting, setReporting] = useState(null);   // { kind, item } while the Report error window is open
  const [schoolsOpen, setSchoolsOpen] = useState(false);   // the school picker window
  const [pendingSave, setPendingSave] = useState(null);
  const needsAccount = !DEMO && !user;
  const onToggleSave = (alert) => {
    if (!needsAccount) {
      track(saved[alert.id] ? "unsave_story" : "save_story", storyParams(alert));
      return toggleSave(alert);
    }
    track("sign_in_prompt", { reason: "save", ...storyParams(alert) });
    setPendingSave(alert);
    setAuthOpen(true);
  };
  useEffect(() => {
    if (!user) return;
    setAuthOpen(false);
    if (pendingSave) {
      track("save_story", { ...storyParams(pendingSave), after_sign_in: "yes" });
      saveStory(pendingSave);
      setPendingSave(null);
    }
  }, [user, pendingSave, saveStory]);
  const closeAuth = useCallback(() => { setAuthOpen(false); setPendingSave(null); }, []);
  const [conditions, refreshConditions] = useConditions();
  // Scores are loaded the first time the Scores view is opened, not on every visit.
  const [scoresOpened, setScoresOpened] = useState(false);
  const scoreDays = useMemo(() => [today, shiftDay(today, -1)], [today]);
  const [scores, refreshScores] = useScores(scoreDays, scoresOpened);
  const college = useCollege(scoresOpened);
  const youth = useYouth(scoresOpened);
  // Likewise road alerts: read the first time the Roads view is opened.
  const [roadsOpened, setRoadsOpened] = useState(false);
  const [roads, refreshRoads] = useRoads(roadsOpened);
  // And events: read the first time the Events view is opened (or a shared event link).
  const [eventsOpened, setEventsOpened] = useState(Boolean(linked.get("event")));
  const [events, refreshEvents] = useEvents(eventsOpened);
  const [now, setNow] = useState(() => new Date());   // school events appear once their 6 AM has come
  const reports = useReports(true);   // scanner reports, shown in the timeline among the stories
  const nws = useNws();               // National Weather Service alerts, likewise
  const traffic = useTraffic();       // freeway slowdowns from WSDOT's road sensors, likewise
  const forecast = useForecast();     // the day's forecast, posted at 6 AM
  const lunch = useLunch();           // today's school lunch, posted at 6:30 on school days
  const finals = useFinals();         // final scores of the area's teams, as Sports entries
  const schoolList = useSchoolList(pickedSchools.length > 0 || tab === "settings" || scoresOpened || schoolsOpen || category === "schools");
  const bySchool = useSchoolEvents(pickedSchools);
  const schoolNames = useMemo(() => Object.fromEntries((schoolList?.schools ?? []).map((s) => [String(s.id), s.name])), [schoolList]);
  const schoolGames = useMemo(() => {
    if (!scoresOpened) return null;
    const names = Object.fromEntries((schoolList?.schools ?? []).map((s) => [String(s.id), s.name]));
    return pickedSchools.flatMap((id) => (bySchool[String(id)]?.events ?? []).filter((e) => e.kind === "game")
      .map((e) => ({ ...e, school: names[String(id)] ?? "" })))
      .filter((e) => pacificDay(new Date(e.start)) >= today).sort((a, b) => a.start.localeCompare(b.start));
  }, [scoresOpened, schoolList, bySchool, pickedSchools, today]);
  const closeAsk = () => { setAsked(null); setAskPick(null); setDetailOpen(false); };
  const ask = (question) => {
    setAsked(question);
    setAskPick(null);
    setDetailOpen(false);
    setQuery("");
    setEventsOpened(true);   // an answer can list events and road closures: read them as their tabs would
    setRoadsOpened(true);
    pageView("/ask", "Ask", { screen: "ask" });
  };
  const openTab = (key) => {
    setTab(key);
    setAsked(null);
    setAskPick(null);
    setDetailOpen(false);   // each tab has its own side panel (or none)
    tabView(key);
    if (key === "scores") setScoresOpened(true);
    if (key === "roads") setRoadsOpened(true);
    if (key === "events") setEventsOpened(true);
  };
  const pickCategory = (key) => {   // categories apply to alerts
    setCategory(key);
    track("filter", { view: tab === "saved" ? "saved" : "now", filter_value: key });
    if (tab !== "saved") setTab("now");
    if (key === "schools" && pickedSchools.length === 0) setSchoolsOpen(true);   // nothing to show until schools are picked
  };

  useEffect(() => {
    const tick = setInterval(() => { setToday(pacificDay(new Date())); setNow(new Date()); }, 60000);   // roll over at midnight
    return () => clearInterval(tick);
  }, []);

  const days = useMemo(() => {
    const list = Array.from({ length: 2 + earlier }, (_, n) => shiftDay(today, -n));   // today and yesterday by default
    const shared = linked.get("day");
    return /^\d{4}-\d{2}-\d{2}$/.test(shared ?? "") && !list.includes(shared) ? [...list, shared] : list;
  }, [today, earlier, linked]);
  const { byDay: storiesByDay, denied, refresh: refreshDays } = useDays(days);
  // Each day's stories with that day's scanner reports mixed in, newest first (a day stays
  // "loading" until its stories have arrived).
  const byDay = useMemo(() => {
    const extra = reportsByDay(reports);
    const weather = nwsByDay(nws);
    const slow = trafficByDay(traffic);
    const outlook = prefs.forecast === false ? {} : forecastByDay(forecast, today);
    const school = schoolsByDay(pickedSchools, bySchool, schoolNames, now);
    const meals = prefs.lunch === "off" ? {} : lunchByDay(lunch, lunchLevels(pickedSchools, schoolList));
    const scores = finalsByDay(finals);
    return Object.fromEntries(Object.entries(storiesByDay).map(([day, list]) =>
      [day, list && [...list, ...(extra[day] ?? []), ...(weather[day] ?? []), ...(slow[day] ?? []), ...(outlook[day] ?? []), ...(school[day] ?? []), ...(meals[day] ?? []), ...(scores[day] ?? [])]
        .sort((a, b) => b.time - a.time)]));
  }, [storiesByDay, reports, nws, traffic, forecast, prefs.forecast, lunch, prefs.lunch, schoolList, today, pickedSchools, bySchool, schoolNames, finals, now]);

  // Pull down at the top of the page to re-fetch everything on screen from the server.
  const [refreshNote, setRefreshNote] = useState("");
  const refreshAll = useCallback(async () => {
    track("refresh");
    try {
      await Promise.all([refreshDays(), refreshConditions(), refreshScores(), refreshRoads(), refreshEvents()]);
      setRefreshNote(`UPDATED ${clock(new Date())}`);
    } catch {
      setRefreshNote("COULDN'T REFRESH · CHECK YOUR CONNECTION");   // offline: what is on screen stays as it was
    }
    setTimeout(() => setRefreshNote(""), 2400);
  }, [refreshDays, refreshConditions, refreshScores, refreshRoads, refreshEvents]);
  const ptr = usePullToRefresh(refreshAll, { disabled: detailOpen });

  const loaded = days.flatMap((day) => (byDay[day] ?? []).filter(wanted));
  const pool = tab === "saved" ? Object.values(saved).sort((a, b) => b.time - a.time) : loaded;
  const needle = query.trim().toLowerCase();
  const matches = (a) =>
    (category === "all" || a.category === category) &&
    (!needle || `${a.headline} ${a.summary} ${a.sourceLine} ${a.where}`.toLowerCase().includes(needle));
  const counts = {};
  for (const a of pool) counts[a.category] = (counts[a.category] ?? 0) + 1;

  const todays = (byDay[today] ?? []).filter(wanted).filter(matches);
  const visible = tab === "saved" ? pool.filter(matches) : days.flatMap((day) => (byDay[day] ?? []).filter(wanted).filter(matches));
  const everything = [...loaded, ...Object.values(saved)];
  const selected = everything.find((a) => a.id === selectedId)
    ?? visible.find((a) => a.breaking && a.day === today) ?? visible[0];
  // The side panel: a story on Now and Saved, the picked closure on Roads, the picked event on Events,
  // nothing on the other tabs. Over an answer (Ask): whichever of the three was opened from it.
  const story = asked ? (askPick?.type === "story" ? everything.find((a) => a.id === askPick.id) ?? null : null) : selected;
  const showStory = asked ? Boolean(story) : (tab === "now" || tab === "saved") && Boolean(selected);
  const selectedRoad = (asked ? askPick?.type === "road" : tab === "roads") ? (roads?.alerts ?? []).find((a) => a.id === roadId) ?? null : null;
  const selectedEvent = (asked ? askPick?.type === "event" : tab === "events") ? findEvent(events?.events, eventId) : null;
  const panelOpen = detailOpen && (showStory || Boolean(selectedRoad) || Boolean(selectedEvent));
  const select = (alert) => {
    setSelectedId(alert.id);
    setDetailOpen(true);
    track("select_content", { content_type: "story", item_id: alert.id, ...storyParams(alert), opened_from: tab });
    storyView(alert, tab);
  };

  // Usage statistics: what the reader looks for, who they are in broad strokes, which links they follow.
  useEffect(() => watchOutboundLinks(), []);
  useEffect(() => {
    setReader({
      signed_in: user ? "yes" : "no", theme: prefs.theme ?? "system", morning_forecast: prefs.forecast === false ? "off" : "on",
      hidden_categories: String(Object.values(prefs.categories).filter((on) => on === false).length),
      schools_picked: String(pickedSchools.length),
      school_lunch: prefs.lunch === "off" ? "off" : lunchLevels(pickedSchools, schoolList).join(",") || "none",
    });
  }, [user, prefs, pickedSchools, schoolList]);
  useEffect(() => {
    const term = cleanSearch(query);
    if (!term) return undefined;
    const wait = setTimeout(() => track("search", { search_term: term, view: tab, results: String(visible.length) }), 1500);
    return () => clearTimeout(wait);
  }, [query, tab]);   // eslint-disable-line react-hooks/exhaustive-deps -- the count once typing stops
  // Closing a story: reading time counts for the tab again. (Not on the first render: the landing
  // page view is Google's own, with the address the reader came in on.)
  const landed = useRef(false);
  useEffect(() => {
    if (landed.current && !detailOpen) returnTo(asked ? "/ask" : `/${tab}`, asked ? "Ask" : TAB_TITLES[tab] ?? tab);
    landed.current = true;
  }, [detailOpen, tab, asked]);
  // A shared link (?alert=…): counted as a story view once the story has loaded.
  const sharedCounted = useRef(false);
  const sharedStory = linked.get("alert") ? everything.find((a) => a.id === linked.get("alert")) : null;
  useEffect(() => {
    if (!sharedStory || sharedCounted.current) return;
    sharedCounted.current = true;
    track("open_shared_link", storyParams(sharedStory));
    storyView(sharedStory, "shared_link");
  }, [sharedStory]);
  const sharedEvent = findEvent(events?.events, linked.get("event"));
  useEffect(() => {
    if (!sharedEvent || sharedCounted.current) return;
    sharedCounted.current = true;
    track("open_shared_link", { content_type: "event", ...eventParams(sharedEvent) });
    eventView(sharedEvent);
  }, [sharedEvent]);

  if (denied) {
    return (
      <div className="gate"><div className="gate-card">
        <h1>Not on the list yet</h1>
        <p>The alerts cannot be loaded right now. Please try again later.</p>
      </div></div>
    );
  }

  const firstToday = todays[todays.length - 1];
  const catLabel = category === "all" ? "" : ` · ${CATEGORIES[category].label.toUpperCase()}`;
  const todayLoading = byDay[today] === undefined;

  return (
    <div className="app">
      <div className={`ptr ${ptr.pull > 0 || ptr.refreshing ? "show" : ""} ${ptr.refreshing ? "spinning" : ""} ${ptr.pull >= ptr.threshold ? "ready" : ""}`}
           style={{ transform: `translate(-50%, ${Math.min(ptr.pull, ptr.threshold) - 52}px)` }} aria-hidden="true">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"
             strokeLinejoin="round" style={ptr.refreshing ? undefined : { transform: `rotate(${ptr.pull * 4}deg)` }}>
          <path d="M20 12a8 8 0 1 1-2.6-5.9M20 4v5h-5" />
        </svg>
      </div>
      {refreshNote && <div className="ptr-note" role="status">{refreshNote}</div>}
      <Header query={query} onQuery={setQuery} onAsk={ask} askNote={askNote(device)} conditions={conditions} onSettings={() => openTab("settings")}
              theme={theme} onTheme={(t) => updatePrefs({ theme: t })} />
      <div className="body">
        <Nav tab={tab} onTab={openTab} nowCount={loaded.length} savedCount={Object.keys(saved).length}
             filters={asked || tab === "settings" ? null : tab === "roads" ? {
               title: "SOURCES", allLabel: "All roads", selected: roadSource, onPick: (v) => { setRoadSource(v); track("filter", { view: "roads", filter_value: v }); },
               items: roadFilters(roads), total: roads?.alerts?.length ?? 0,
             } : tab === "events" ? {
               title: "KINDS", allLabel: "All events", selected: eventKindKey,
               onPick: (v) => { setEventKindKey(v); track("filter", { view: "events", filter_value: v }); },
               items: eventFilters(events, today), total: (events?.events ?? []).filter((e) => e.endDay >= today).length,
             } : tab === "scores" ? {
               title: "SPORTS", allLabel: "All sports", selected: sport, onPick: (v) => { setSport(v); track("filter", { view: "scores", filter_value: v }); },
               items: sportFilters(scoreDays, scores, college, youth, schoolGames),
               total: scoreDays.reduce((n, d) => n + (scores[d]?.sections ?? []).reduce((m, s) => m + s.games.length, 0), 0)
                 + (college?.games?.length ?? 0) + (youth?.divisions ?? []).reduce((n, d) => n + d.games.length, 0)
                 + (schoolGames?.length ?? 0),
             } : {
               title: "CATEGORIES", allLabel: "All alerts", selected: category, onPick: pickCategory, total: pool.length,
               items: Object.entries(CATEGORIES).filter(([key]) => tab === "saved" || prefs.categories[key] !== false)
                 .map(([key, c]) => ({ key, label: c.label, color: c.color, count: counts[key] ?? 0,
                   ...(key === "schools" && { onEdit: () => setSchoolsOpen(true), editLabel: "Pick your schools" }) })),
             }} />

        <main>
          <div className="masthead">
            <div className="dateline">{longDate(today).toUpperCase()}</div>
            <h1>{asked ? "Ask" : { saved: "Saved", scores: "Scores", roads: "Roads", events: "Events", settings: "Settings" }[tab] ?? "Today in Spokane"}</h1>
          </div>

          {asked ? (
            <AskAnswer question={asked} events={events} roads={roads} alerts={loaded} today={today} now={now} saved={saved}
                       picked={askPick} opened={detailOpen} backLabel={`Back to ${TAB_TITLES[tab] ?? "Now"}`} onBack={closeAsk}
                       onStory={(alert) => {
                         setSelectedId(alert.id); setAskPick({ type: "story", id: alert.id }); setDetailOpen(true);
                         track("select_content", { content_type: "story", item_id: alert.id, ...storyParams(alert), opened_from: "ask" });
                         storyView(alert, "ask");
                       }}
                       onRoad={(road) => { setRoadId(road.id); setAskPick({ type: "road", id: road.id }); setDetailOpen(true); roadView(road); }}
                       onEvent={(e) => {
                         setEventId(e.key); setAskPick({ type: "event", id: e.key }); setDetailOpen(true);
                         track("select_content", { content_type: "event", item_id: e.id, ...eventParams(e), opened_from: "ask" });
                         eventView(e);
                       }} />
          ) : tab === "settings" ? (
            <Settings user={user} prefs={prefs} onPrefs={updatePrefs} onSignIn={() => setAuthOpen(true)} schoolList={schoolList}
                      onPickSchools={() => setSchoolsOpen(true)} />
          ) : tab === "roads" ? (
            <Roads roads={roads} needle={needle} source={roadSource} selectedId={selectedRoad?.id}
                   onSelect={(a) => { setRoadId(a.id); setDetailOpen(true); roadView(a); }} />
          ) : tab === "events" ? (
            <Events events={events} today={today} needle={needle} kind={eventKindKey} day={eventDay}
                    onDay={(d) => { setEventDay(d); track("filter", { view: "events", filter_value: d ?? "all_days" }); }}
                    layout={eventLayout}
                    onLayout={(layout) => {
                      setEventLayout(layout);
                      try { localStorage.setItem("sna.eventsLayout", layout); } catch { /* storage blocked */ }
                      if (layout === "list" && eventDay > shiftDay(today, EVENT_DAYS_SHOWN - 1)) setEventDay(null);   // a day the strip does not have
                      track("events_layout", { layout });
                    }}
                    selectedId={selectedEvent?.key}
                    onSelect={(e) => {
                      setEventId(e.key); setDetailOpen(true);
                      track("select_content", { content_type: "event", item_id: e.id, ...eventParams(e) });
                      eventView(e);
                    }} />
          ) : tab === "scores" ? (
            <Scores days={scoreDays} today={today} byDay={scores} needle={needle} sport={sport} college={college} youth={youth}
                    schoolGames={schoolGames} onPickSchools={() => setSchoolsOpen(true)} />
          ) : tab === "saved" ? (
            <>
              <div className="subrule"><span>SAVED{catLabel}</span><span>{plural(visible.length)}</span></div>
              <Timeline alerts={visible} selectedId={selected?.id} opened={detailOpen} onSelect={select} saved={saved} />
              {needsAccount ? (
                <div className="empty signin-prompt">
                  <p>Sign in to save stories and read them later on any device.</p>
                  <button className="btn primary" onClick={() => setAuthOpen(true)}>Sign in or create an account</button>
                </div>
              ) : visible.length === 0 && (
                <div className="empty">{needle || category !== "all" ? "Nothing saved in this category yet." : "Nothing saved yet. Tap Save on a story to keep it here."}</div>
              )}
            </>
          ) : (
            <>
              <div className="subrule">
                <span>TIMELINE{catLabel}</span>
                <span>{plural(todays.length)}{firstToday ? ` SINCE ${hourLabel(firstToday.time)}` : " TODAY"}</span>
              </div>
              {todayLoading ? <Skeleton /> : <Timeline alerts={todays} selectedId={selected?.id} opened={detailOpen} onSelect={select} saved={saved} />}
              {category === "schools" && !needle && (
                <div className="empty school-prompt">
                  <p>{pickedSchools.length === 0 ? "Pick your schools to see their games, no-school days and events here."
                    : todays.length === 0 ? "No school events today. Each one shows up at 6 AM on its day." : ""}</p>
                  <button className="btn outline" onClick={() => setSchoolsOpen(true)}>
                    <Icon name="schools" size={16} />{pickedSchools.length ? "Change schools" : "Pick schools"}
                  </button>
                </div>
              )}
              {!todayLoading && todays.length === 0 && category !== "schools" && (
                <div className="empty">{needle || category !== "all" ? "No alerts match." : "No alerts yet today."}</div>
              )}

              {days.filter((day) => day !== today).map((day) => {
                const list = byDay[day]?.filter(wanted).filter(matches);
                return (
                  <section key={day}>
                    <div className="subrule day">
                      <span>{day === shiftDay(today, -1) ? "YESTERDAY" : longDate(day).toUpperCase()}</span>
                      <span>{list ? plural(list.length) : ""}</span>
                    </div>
                    {list ? <Timeline alerts={list} selectedId={selected?.id} opened={detailOpen} onSelect={select} saved={saved} /> : <Skeleton />}
                  </section>
                );
              })}
              <div className="more"><button className="btn quiet" onClick={() => { setEarlier(earlier + 1); track("show_earlier_day", { days_back: earlier + 2 }); }}>Show an earlier day</button></div>
            </>
          )}
          <div className="narrow-only"><ConditionsCard conditions={conditions} /></div>
        </main>

        <div className={`scrim ${panelOpen ? "open" : ""}`} onClick={() => setDetailOpen(false)} />
        <aside className={panelOpen ? "open" : ""}>
          {showStory && (
            <Detail alert={story} saved={Boolean(saved[story.id])} onToggleSave={onToggleSave} onClose={() => setDetailOpen(false)}
                    onReport={(kind, item) => setReporting({ kind, item })} />
          )}
          {selectedRoad && <RoadDetail road={selectedRoad} onClose={() => { setDetailOpen(false); setRoadId(null); }}
                                                onReport={(kind, item) => setReporting({ kind, item })} />}
          {selectedEvent && <EventDetail event={selectedEvent} onClose={() => { setDetailOpen(false); setEventId(null); }} />}
        </aside>
      </div>

      <div className="bottom-tabs">
        {[["now", "Now"], ["roads", "Roads"], ["events", "Events"], ["scores", "Scores"], ["saved", "Saved"]].filter(shown).map(([key, label]) => (
          <button key={key} className={tab === key ? "active" : ""} onClick={() => openTab(key)}>
            <Icon name={key} size={22} /><span>{label}</span>
          </button>
        ))}
      </div>
      {authOpen && <AuthModal onClose={closeAuth} about={authOpen} />}
      {reporting && <ReportModal {...reporting} user={user} onClose={() => setReporting(null)} />}
      {schoolsOpen && <SchoolsModal list={schoolList} picked={pickedSchools} onChange={(ids) => updatePrefs({ schools: ids })}
                                    onClose={() => setSchoolsOpen(false)}
                                    onSignIn={needsAccount ? () => { setSchoolsOpen(false); setAuthOpen("schools"); } : undefined} />}
    </div>
  );
}

// ------------------------------------------------------------------- app
// The site is public: no sign-in. Who can read is set in firestore.rules.
export default function App() {
  return <Feed />;
}
