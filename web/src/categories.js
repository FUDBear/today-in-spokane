// Site categories, in the design's visual system (one colour and one 24px stroke icon each).

export const ICONS = {
  flag: "M5 21V4M5 4h11l-2 4 2 4H5",
  sun: "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4",
  moon: "M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z",
  // A flame with two tips and a small inner flame (Fire stories, and fire-weather alerts on the Weather colour).
  fire: "M12 21c-3.6 0-6.5-2.8-6.5-6.4 0-3.4 2.2-5.3 3.6-7.2.4 1.9 1.3 3 2.6 3.4-.3-3.1.7-5.6 2.8-7.8.5 3 2.1 4.6 3.4 6.4 1 1.4 1.6 3 1.6 5.2 0 3.6-2.9 6.4-6.5 6.4zM12 21c-1.6 0-2.8-1.3-2.8-2.9 0-1.9 1.4-3.1 2.8-4.6 1.4 1.5 2.8 2.7 2.8 4.6 0 1.6-1.2 2.9-2.8 2.9z",
  traffic: "M5 16v-3.5L7 7h10l2 5.5V16M4 16h16M6 16v2.5M18 16v2.5M8.5 12.5h.01M15.5 12.5h.01",
  weather: "M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9M9.5 4.5 12 6l2.5-1.5M9.5 19.5 12 18l2.5 1.5",
  crime: "M12 3.5 5 6v5.5c0 4.2 2.8 7.4 7 9 4.2-1.6 7-4.8 7-9V6zM9.2 12l2 2 3.6-4",
  government: "M4 20h16M5 10h14M12 4l7.5 4h-15zM7.5 10v8M12 10v8M16.5 10v8",
  community: "M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM3.5 19a5.5 5.5 0 0 1 11 0M16 11a2.6 2.6 0 1 0 0-5.2M17.3 14.4a4.6 4.6 0 0 1 3.2 4.6",
  scores: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3v18M5.6 5.6c3 3 3 9.8 0 12.8M18.4 5.6c-3 3-3 9.8 0 12.8",
  roads: "M12 3.5 7.2 19h9.6zM9 13.2h6M10.4 8.6h3.2M4.5 19.5h15",
  now: "M4 5h16M4 10h16M4 15h10M4 20h7",
  saved: "M6 3.5h12v17l-6-4-6 4z",
  // A schoolhouse with a flag on its bell tower and a round gable window.
  lunch: "M5 3v6a3 3 0 0 0 6 0V3M8 3v18M19 21V3c-2.2 1-3.5 3.5-3.5 7v4H19",   // fork and knife: school lunch
  schools: "M3 11.5 12 6l9 5.5M5 10.3V20h14v-9.7M2.5 20h19M10 20v-4.5h4V20M12 6V2.5h3.5v2H12M12 9.3a1.3 1.3 0 1 0 0 2.6 1.3 1.3 0 0 0 0-2.6z",
  // A trophy cup with two handles on a stem and base.
  sports: "M7 4h10v5a5 5 0 0 1-10 0zM7 5.5H4.5V7a4 4 0 0 0 3.2 3.9M17 5.5h2.5V7a4 4 0 0 1-3.2 3.9M12 14v3M9 20.5h6M9.5 17h5l.5 3.5h-6z",
  // One per sport, on the Sports (or Schools) colour; design: https://claude.ai/artifact/55DeXmYAAdJgabsWNmSKy2
  sportFootball: "M4.8 19.2C4 13.5 6 8.6 9.9 6.4c2.8-1.6 6.1-2 9.3-1.6.4 3.2 0 6.5-1.6 9.3-2.2 3.9-7.1 5.9-12.8 5.1zM9.5 14.5l5-5M9.6 12.6l1.8 1.8M11.1 11.1l1.8 1.8M12.6 9.6l1.8 1.8",
  sportBasketball: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3v18M5.6 5.6c3 3 3 9.8 0 12.8M18.4 5.6c-3 3-3 9.8 0 12.8",
  sportVolleyball: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 12c-1.4-3-1.2-6 .6-8.9M12 12c3.3-.2 6 1.1 8 3.6M12 12c-1.9 2.7-4.7 4.2-8.3 4.4M8.3 4c-1 3.3-.7 6.4.9 9.4M20.5 10.4c-3.2-1.5-6.4-1.7-9.6-.5M7.6 19.9c2.3-2.4 3.4-5.3 3.5-8.6",
  sportBaseball: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM6.2 5.4c2 1.8 3.2 4.1 3.2 6.6s-1.2 4.8-3.2 6.6M17.8 5.4c-2 1.8-3.2 4.1-3.2 6.6s1.2 4.8 3.2 6.6M8 8.1l1.5-.5M8.8 10.7h1.4M8.8 13.3h1.4M8 15.9l1.5.5M16 8.1l-1.5-.5M15.2 10.7h-1.4M15.2 13.3h-1.4M16 15.9l-1.5.5",
  sportSoftball: "M20 4c-.7-.7-1.8-.6-2.5.1l-8.1 8.3-1.5 1.3 1.9 1.9 1.3-1.5 8.3-8.1c.7-.7.8-1.8.1-2.5zM7.9 13.8l-3.6 3.6M3.5 16.6l2.4 2.4M16.5 14a2.75 2.75 0 1 0 0 5.5 2.75 2.75 0 0 0 0-5.5z",
  sportSoccer: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 8.2l3.6 2.6-1.4 4.2H9.8l-1.4-4.2zM12 8.2V3.6M15.6 10.8l4.2-1.4M14.2 15l2.6 3.6M9.8 15l-2.6 3.6M8.4 10.8l-4.2-1.4",
  sportHockey: "M6.5 3l7.3 14.3c.3.7 1 1.2 1.8 1.2H21M3 17.6c0-1 1.6-1.8 3.5-1.8s3.5.8 3.5 1.8-1.6 1.8-3.5 1.8S3 18.6 3 17.6zM3 17.6v1.5c0 1 1.6 1.8 3.5 1.8s3.5-.8 3.5-1.8v-1.5",
  sportWrestling: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 8.6a3.4 3.4 0 1 0 0 6.8 3.4 3.4 0 0 0 0-6.8zM10.8 11v2M13.2 11v2",
  sportSwimming: "M16.5 6a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM3.5 13l5.2-3.8 3.6 2.6 2.4-1.7M2.5 17c1.5 0 1.5-1 3-1s1.5 1 3 1 1.5-1 3-1 1.5 1 3 1 1.5-1 3-1 1.5 1 3 1M2.5 20.5c1.5 0 1.5-1 3-1s1.5 1 3 1 1.5-1 3-1 1.5 1 3 1 1.5-1 3-1 1.5 1 3 1",
  sportTrack: "M8 6h8a6 6 0 0 1 0 12H8A6 6 0 0 1 8 6zM8 9.5h8a2.5 2.5 0 0 1 0 5H8a2.5 2.5 0 0 1 0-5zM12 6v3.5",
  sportCrossCountry: "M3 16.5h17.2c.5 0 .8-.4.8-.8 0-1.6-1.2-3-2.8-3.3l-4.7-.9-2.3-3.4c-.3-.4-.8-.6-1.3-.4L7.2 8.5 5.9 6.6c-.3-.4-.9-.5-1.3-.2L3.4 7.3c-.3.2-.4.6-.4 1zM3 20h18M9.6 10.6l1.6-1.1M11.2 12.4l1.6-1.1",
  sportTennis: "M14.5 4a5.5 5.5 0 1 0 0 11 5.5 5.5 0 0 0 0-11zM10.6 13.4 4 20M10.9 7.6l5.5 5.5M12.6 5.4l5.9 5.9M6 3.5a1.8 1.8 0 1 0 0 3.6 1.8 1.8 0 0 0 0-3.6z",
  sportGolf: "M9 18.5V3.5l8 3.3-8 3.3M4.5 19.5c0-1.2 3.4-2.2 7.5-2.2s7.5 1 7.5 2.2-3.4 2.2-7.5 2.2-7.5-1-7.5-2.2zM16 12.5a1.6 1.6 0 1 0 0 3.2 1.6 1.6 0 0 0 0-3.2z",
  sportGymnastics: "M4 2.5h16M8 2.5v9M16 2.5v9M8 11.5a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM16 11.5a3 3 0 1 0 0 6 3 3 0 0 0 0-6z",
  sportBowling: "M8.5 3c-1.2 0-2 1-2 2.3 0 1 .6 1.6.6 2.6 0 1-1.6 2.8-1.6 6 0 2.8 1 5.3 1.5 6.6h3c.5-1.3 1.5-3.8 1.5-6.6 0-3.2-1.6-5-1.6-6 0-1 .6-1.6.6-2.6 0-1.3-.8-2.3-2-2.3zM7.1 8.2h2.8M17 12a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM16 14.5h.01M18 14.5h.01M17 16.3h.01",
  sportCheer: "M3.5 10v4h3l9 4.5v-13l-9 4.5zM6.5 14l1.5 5.5h2.5L9.4 15M18.5 9.5a3 3 0 0 1 0 5",
  reports: "M4.9 19.1a10 10 0 0 1 0-14.2M7.8 16.2a6 6 0 0 1 0-8.4M16.2 7.8a6 6 0 0 1 0 8.4M19.1 4.9a10 10 0 0 1 0 14.2M12 12h.01",
  settings: "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
  search: "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4",
  // The header's conditions line: the sky now (skyIcon below), air quality and fuel prices.
  skyClear: "M12 7.5a4.5 4.5 0 1 0 0 9 4.5 4.5 0 0 0 0-9zM12 2.5v1.8M12 19.7v1.8M2.5 12h1.8M19.7 12h1.8M5.3 5.3l1.3 1.3M17.4 17.4l1.3 1.3M5.3 18.7l1.3-1.3M17.4 6.6l1.3-1.3",
  skyClearNight: "M19.5 14.6A7.8 7.8 0 1 1 9.4 4.5a6.2 6.2 0 0 0 10.1 10.1zM17.5 3v3.4M15.8 4.7h3.4",
  skyPartly: "M12.3 9.9A3.6 3.6 0 1 0 7 12.9M8.6 2.4v1.4M2.3 8.7h1.4M4.1 4.2l1 1M13.1 4.2l-1 1M4.1 13.2l1-1M10 20.5h8.2a3.2 3.2 0 0 0 .3-6.4 4.6 4.6 0 0 0-8.8-.9 3.7 3.7 0 0 0 .3 7.3z",
  skyPartlyNight: "M11.7 9.6A4.7 4.7 0 1 1 5.6 3.5a3.7 3.7 0 0 0 6.1 6.1zM10 20.5h8.2a3.2 3.2 0 0 0 .3-6.4 4.6 4.6 0 0 0-8.8-.9 3.7 3.7 0 0 0 .3 7.3z",
  skyCloudy: "M7 18.5h10.5a3.5 3.5 0 0 0 .4-7 5.6 5.6 0 0 0-10.7-1.3A4.2 4.2 0 0 0 7 18.5z",
  skyFog: "M6 5.5h12M3.5 9.5h17M5 13.5h11.5M19.5 13.5h1M6.5 17.5h13M3.5 17.5h.5M8 21.5h8",
  skyDrizzle: "M7 14h10.5a3.5 3.5 0 0 0 .4-7 5.6 5.6 0 0 0-10.7-1.3A4.2 4.2 0 0 0 7 14zM8.5 17.5h.01M12 18.5h.01M15.5 17.5h.01M10 21h.01M14 21h.01",
  skyRain: "M7 14h10.5a3.5 3.5 0 0 0 .4-7 5.6 5.6 0 0 0-10.7-1.3A4.2 4.2 0 0 0 7 14zM9 17l-1.2 3.5M13 17l-1.2 3.5M17 17l-1.2 3.5",
  skySleet: "M7 14h10.5a3.5 3.5 0 0 0 .4-7 5.6 5.6 0 0 0-10.7-1.3A4.2 4.2 0 0 0 7 14zM9 17l-1.2 3.5M16.5 17l-1.2 3.5M12.5 18h.01M11.5 21.5h.01",
  skySnow: "M7 14h10.5a3.5 3.5 0 0 0 .4-7 5.6 5.6 0 0 0-10.7-1.3A4.2 4.2 0 0 0 7 14zM8.5 16.6v2.8M7.1 18h2.8M15.5 16.6v2.8M14.1 18h2.8M12 19.6v2.8M10.6 21h2.8",
  skyStorm: "M7 14h10.5a3.5 3.5 0 0 0 .4-7 5.6 5.6 0 0 0-10.7-1.3A4.2 4.2 0 0 0 7 14zM13 15.5l-2.6 3.6h3.2L11.2 22.5",
  // A lightning bolt, for downed power lines.
  lightning: "M13 2 3 14h9l-1 8 10-12h-9l1-8z",
  // A speedometer with its needle down low: freeway slowdowns (traffic_flow.py), on the Traffic colour.
  congestion: "M3.5 16a8.5 8.5 0 0 1 17 0M12 16 7.2 12.6M12 7.5v1.6M17.3 9.7l-1.1 1.1M19.4 14.1h-1.5M12 16h.01",
  // Weather alerts (nwsIcon below) that the sky icons don't cover: a thermometer for cold, a house in
  // flood water, rising smoke for smoke and air quality, and a funnel for tornadoes.
  thermometer: "M14 14.8V5a2 2 0 0 0-4 0v9.8a4 4 0 1 0 4 0zM12 18v-6",
  flood: "M6.5 12V8.2L12 4.5l5.5 3.7V12M2.5 15.5c1.6 0 1.6-1.2 3.2-1.2s1.6 1.2 3.2 1.2 1.6-1.2 3.2-1.2 1.6 1.2 3.2 1.2 1.6-1.2 3.2-1.2 1.6 1.2 3.2 1.2M2.5 19.5c1.6 0 1.6-1.2 3.2-1.2s1.6 1.2 3.2 1.2 1.6-1.2 3.2-1.2 1.6 1.2 3.2 1.2 1.6-1.2 3.2-1.2 1.6 1.2 3.2 1.2",
  smoke: "M7 21c-1.8-1.6-1.8-3.4 0-5s1.8-3.4 0-5-1.8-3.4 0-5M12 21c-1.8-1.6-1.8-3.4 0-5s1.8-3.4 0-5-1.8-3.4 0-5M17 21c-1.8-1.6-1.8-3.4 0-5s1.8-3.4 0-5-1.8-3.4 0-5",
  tornado: "M21 4H3M18 8H6M19 12H9M16 16h-6M11 20H9",
  // Wind lines, for air quality.
  air: "M3 8.5h9.5a3 3 0 1 0-3-3M3 12.5h14a3.5 3.5 0 1 1-3.5 3.5M3 16.5h4a2.5 2.5 0 1 1-2.5 2.5",
  // A gas pump, and a gas can (jerry can) for diesel.
  gas: "M4.5 20.5V5a1.8 1.8 0 0 1 1.8-1.8h5.9A1.8 1.8 0 0 1 14 5v15.5M3 20.5h12.5M7 6.8h4.5v3.7H7zM14 10.5h1.6a1.4 1.4 0 0 1 1.4 1.4v4.3a1.5 1.5 0 0 0 3 0V8.6l-2.6-2.6",
  diesel: "M8 5h7l4 4v10.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19.5V8a3 3 0 0 1 3-3zM10 5V2.8h4V5M17 7l2.6-2.6M9 11.5l6 5.5M15 11.5l-6 5.5",
  close: "M6 6l12 12M18 6 6 18",
};

// The Events tab: its own icon (a calendar page) and one per kind of event.
Object.assign(ICONS, {
  events: "M4 6.5h16v13.5H4zM4 10.5h16M8 3.5v5M16 3.5v5M8 14h.01M12 14h.01M16 14h.01M8 17h.01M12 17h.01",
  music: "M9 18V5.5l11-2V16M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM9 9.5l11-2",
  arts: "M12 3a9 9 0 0 0 0 18c1.1 0 1.8-.8 1.8-1.7 0-.5-.2-.9-.5-1.2-.3-.3-.5-.7-.5-1.2 0-.9.8-1.7 1.7-1.7H16a5 5 0 0 0 5-5c0-3.9-4-7.2-9-7.2zM7.5 12h.01M9 7.8h.01M14 7h.01M17.2 10.5h.01",
  family: "M12 3a5 5 0 0 0-5 5c0 3.5 2.8 6 5 7 2.2-1 5-3.5 5-7a5 5 0 0 0-5-5zM11 17h2l-1-2zM12 17c0 2 1.5 2.5 1.5 4",   // a balloon
});

export const EVENT_KINDS = {
  music: { label: "Music", color: "oklch(0.46 0.11 300)", icon: "music" },
  sports: { label: "Sports", color: "oklch(0.42 0.11 265)", icon: "sports" },
  arts: { label: "Arts & theater", color: "oklch(0.52 0.15 350)", icon: "arts" },
  family: { label: "Family", color: "oklch(0.58 0.13 65)", icon: "family" },
  food: { label: "Food & drink", color: "oklch(0.52 0.17 30)", icon: "lunch" },
  community: { label: "Community", color: "oklch(0.5 0.1 155)", icon: "community" },
};
export const eventKind = (e) => EVENT_KINDS[e.kind] ?? EVENT_KINDS.community;

export const CATEGORIES = {
  fire: { label: "Fire", color: "oklch(0.52 0.17 30)" },
  traffic: { label: "Traffic", color: "oklch(0.58 0.13 65)" },
  weather: { label: "Weather", color: "oklch(0.5 0.1 220)" },
  crime: { label: "Crime & courts", color: "oklch(0.46 0.11 300)" },
  government: { label: "Government", color: "var(--cat-ink)" },
  community: { label: "Community", color: "oklch(0.5 0.1 155)" },
  schools: { label: "Schools", color: "oklch(0.52 0.15 350)" },   // the picked schools' calendars (Settings)
  sports: { label: "Sports", color: "oklch(0.42 0.11 265)" },     // sports news and final scores (meta/finals)
};

// Scanner report types (scanner_alerts.py) -> the category they are filed under.
const FROM_REPORT = {
  structure_fire: "fire", fire_response: "fire", smoke_investigation: "fire", brush_fire: "fire", vehicle_fire: "fire",
  hazmat: "fire", water_rescue: "fire",
  traffic_collision: "traffic", pedestrian_struck: "traffic", road_blocked: "traffic",
  lines_down: "weather", police_activity: "crime",
};

export const reportCategory = (type) => FROM_REPORT[type] ?? "community";

// Scanner report types with an icon of their own (the rest use their category's).
const REPORT_ICONS = { lines_down: "lightning" };

export const BREAKING_COLOR = CATEGORIES.fire.color;

// A sport's name as the data has it ("Men's Basketball", "Slowpitch Softball", "Flag Football")
// -> its icon; the first word found wins. Anything else keeps its category's icon (Sports: the trophy).
const SPORT_ICONS = [
  ["softball", "sportSoftball"], ["football", "sportFootball"], ["basketball", "sportBasketball"],
  ["volleyball", "sportVolleyball"], ["baseball", "sportBaseball"], ["soccer", "sportSoccer"], ["hockey", "sportHockey"],
  ["wrestling", "sportWrestling"], ["swim", "sportSwimming"], ["cross country", "sportCrossCountry"],
  ["track", "sportTrack"], ["tennis", "sportTennis"], ["golf", "sportGolf"], ["gymnastics", "sportGymnastics"],
  ["bowling", "sportBowling"], ["cheer", "sportCheer"],
];
export const sportIcon = (sport) => {
  const name = (sport ?? "").toLowerCase();
  return name ? SPORT_ICONS.find(([word]) => name.includes(word))?.[1] ?? null : null;
};

// A National Weather Service alert's event ("Dense Fog Advisory") -> its icon; the first word found
// wins, so the order matters ("freezing fog" is fog, "wind chill" is cold). Anything else keeps the
// Weather icon (Special Weather Statement, Hazardous Weather Outlook).
const NWS_ICONS = [
  ["tornado", "tornado"], ["thunderstorm", "skyStorm"], ["flood", "flood"], ["hydrologic", "flood"],
  ["fog", "skyFog"], ["smoke", "smoke"], ["air quality", "smoke"], ["air stagnation", "smoke"], ["ashfall", "smoke"],
  ["red flag", "fire"], ["fire weather", "fire"], ["fire warning", "fire"],
  ["ice storm", "skySleet"], ["freezing", "skySleet"], ["sleet", "skySleet"],
  ["blizzard", "skySnow"], ["winter", "skySnow"], ["snow", "skySnow"], ["avalanche", "skySnow"],
  ["wind chill", "thermometer"], ["cold", "thermometer"], ["freeze", "thermometer"], ["frost", "thermometer"],
  ["heat", "skyClear"], ["wind", "air"], ["dust", "air"], ["rain", "skyRain"],
];
export const nwsIcon = (event) => {
  const name = (event ?? "").toLowerCase();
  return NWS_ICONS.find(([word]) => name.includes(word))?.[1] ?? null;
};

/** The icon on an entry's circle: the forecast's sky, a slowdown's speedometer, a weather alert's own, a scanner report's own,
 * a game's sport, else its category's. */
export const entryIcon = (alert) =>
  alert.forecast?.icon ?? (alert.flow ? "congestion" : null) ?? (alert.lunch ? "lunch" : null) ?? (alert.nws ? nwsIcon(alert.nwsEvent) : null) ?? REPORT_ICONS[alert.reportType] ?? sportIcon(alert.sport) ?? alert.category;

// The pipeline's story categories -> the site's.
const FROM_PIPELINE = {
  fire: "fire",
  crash: "traffic", road_closure: "traffic",
  weather_event: "weather",
  crime: "crime", courts: "crime", missing_person: "crime",
  government: "government",
  sports: "sports",
  education: "community", health: "community", business: "community", community: "community", other: "community",
};

export const siteCategory = (pipelineCategory) => FROM_PIPELINE[pipelineCategory] ?? "community";

// The sky now (WMO weather code from meta/conditions.skyCode, and isDay) -> its icon in ICONS.
// null when the PC has not sent a code.
export function skyIcon(code, isDay = true) {
  if (code == null) return null;
  if (code <= 1) return isDay ? "skyClear" : "skyClearNight";          // clear, mainly clear
  if (code === 2) return isDay ? "skyPartly" : "skyPartlyNight";       // partly cloudy
  if (code === 3) return "skyCloudy";                                   // overcast
  if (code === 45 || code === 48) return "skyFog";
  if (code === 56 || code === 57 || code === 66 || code === 67) return "skySleet";   // freezing drizzle and rain
  if (code >= 51 && code <= 55) return "skyDrizzle";
  if ((code >= 61 && code <= 65) || (code >= 80 && code <= 82)) return "skyRain";   // rain and showers
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) return "skySnow";
  if (code >= 95) return "skyStorm";
  return "skyCloudy";
}

// US AQI bands -> colour (the number is tinted by how bad the air is).
export function aqiColor(aqi) {
  if (aqi <= 50) return "oklch(0.5 0.1 155)";
  if (aqi <= 100) return "oklch(0.55 0.12 95)";
  if (aqi <= 150) return "oklch(0.55 0.13 65)";
  if (aqi <= 200) return "oklch(0.52 0.17 30)";
  if (aqi <= 300) return "oklch(0.45 0.14 320)";
  return "oklch(0.38 0.12 20)";
}
