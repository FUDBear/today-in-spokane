// Usage statistics for Google Analytics (the property is shared with the iOS app). Reports are
// built from these, so names and parameters are listed in docs/analytics.md: change both together.
//
// Each tab, story and road closure counts as its own "page" (page_view with a page_title and a
// made-up path such as /story/traffic/<id>), so Google's Pages and screens report lists the most
// read stories with their views, readers and reading time without any setup. Everything else is
// an event carrying the story it happened on.
//
// Only the deployed site sends anything; `npm run dev` and the demo print events to the console.
import { initializeAnalytics, isSupported, logEvent, setDefaultEventParameters, setUserProperties } from "firebase/analytics";
import { app } from "./firebase.js";

const LIVE = import.meta.env.PROD && import.meta.env.VITE_DEMO !== "1";

// The landing page view is sent by Google's own code, with the real address (so links with
// campaign tags and the referring site still count) and the page's own title. No page_title in
// the config: a config value would override setPage's title on every later event.
const analytics = LIVE
  ? isSupported().then((ok) => (ok ? initializeAnalytics(app) : null)).catch(() => null)
  : Promise.resolve(null);

const send = (fn) => analytics.then((a) => a && fn(a)).catch(() => undefined);
const debug = (...args) => { if (!LIVE) console.debug("[analytics]", ...args); };

// Analytics keeps at most 100 characters of a value.
const clip = (v) => (typeof v === "string" ? v.slice(0, 100) : v);
const clean = (params = {}) => Object.fromEntries(Object.entries(params)
  .filter(([, v]) => v !== undefined && v !== null && v !== "").map(([k, v]) => [k, clip(v)]));

export function track(name, params) {
  const p = clean(params);
  debug(name, p);
  send((a) => logEvent(a, name, p));
}

/** What kind of entry a timeline item is, for reports ("which kinds get read"). */
export function storyType(alert) {
  if (alert.forecast) return "forecast";
  if (alert.nws) return "weather_alert";
  if (alert.report) return "scanner";
  if (alert.flow) return "traffic_flow";
  if (alert.lunch) return "school_lunch";
  if (alert.school) return "school";
  if (alert.score) return "final_score";
  return "story";
}

/** The parameters every story event carries. */
export const storyParams = (alert) => ({
  story_id: alert.id,
  story_headline: alert.headline,
  story_category: alert.category,
  story_type: storyType(alert),
  story_day: alert.day,
  breaking: alert.breaking ? "yes" : "no",
  update: alert.isUpdate ? "yes" : "no",
});

// The page the reader is on. Events and reading time count toward it until the next one.
function setPage(path, title) {
  const page = { page_location: `${location.origin}${path}`, page_title: clip(title) };
  send(() => setDefaultEventParameters(page));
  return page;
}

/** A virtual page view: a tab, a story or a road closure. */
export function pageView(path, title, params) {
  const page = setPage(path, title);
  const p = clean({ ...page, page_path: path, ...params });
  debug("page_view", p);
  send((a) => logEvent(a, "page_view", p));
}

/** Back on a tab after closing a story: reading time counts for the tab again, with no new view. */
export const returnTo = setPage;

export const TAB_TITLES = { now: "Now", roads: "Roads", events: "Events", scores: "Scores", saved: "Saved", settings: "Settings" };
export const tabView = (tab) => pageView(`/${tab}`, TAB_TITLES[tab] ?? tab, { screen: tab });
// The 6 AM forecast is one page every day ("Morning forecast"), not a new headline each morning.
export const storyView = (alert, openedFrom) => alert.forecast
  ? pageView("/forecast", "Morning forecast", { ...storyParams(alert), opened_from: openedFrom })
  : pageView(`/story/${alert.category}/${alert.id}`, alert.headline, { ...storyParams(alert), opened_from: openedFrom });
export const roadView = (road) =>
  pageView(`/roads/${road.id}`, road.title || road.text || "Road closure", { road_id: road.id, road_impact: road.impact });
/** An event from the Events tab (the same parameters as the apps', docs/analytics.md). */
export const eventParams = (event) => ({
  event_id: event.id, event_title: clip(event.title), event_kind: event.kind, event_day: event.startDay, event_source: event.source,
});
export const eventView = (event) => pageView(`/events/${event.id}`, event.title, eventParams(event));

/** Who the reader is, in broad strokes: lets reports compare signed-in readers, theme, and so on. */
export function setReader(props) {
  const p = clean(props);
  debug("user_properties", p);
  send((a) => setUserProperties(a, p));
}

// Search words are sent once the reader stops typing. Anything that looks like an email address
// or a phone or house number is left out: those can identify a person.
export function cleanSearch(query) {
  const term = query.trim().toLowerCase().replace(/\s+/g, " ");
  if (term.length < 3 || /@|\d{4,}/.test(term)) return null;
  return term.slice(0, 60);
}

// Links that leave the site, counted from one place: the link's data-link says what it is.
// The story or tab it was on comes along with the page (setPage above).
export function watchOutboundLinks() {
  const onClick = (e) => {
    if (e.type === "auxclick" && e.button !== 1) return;
    const a = e.target.closest?.("a[href]");
    if (!a || a.origin === location.origin) return;
    let extra = {};   // a link can carry its own parameters (an event's page: the event's)
    try { extra = JSON.parse(a.dataset.params || "{}"); } catch { /* none */ }
    track("outbound_click", { link_kind: a.dataset.link || "other", link_domain: a.hostname.replace(/^www\./, ""), link_url: a.href, ...extra });
  };
  document.addEventListener("click", onClick, true);
  document.addEventListener("auxclick", onClick, true);   // middle-click: opened in a new tab
  return () => { document.removeEventListener("click", onClick, true); document.removeEventListener("auxclick", onClick, true); };
}
