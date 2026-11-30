// Sample content for `vite --mode demo` (layout work without signing in). Not real news.
import { pacificAt, pacificDay, shiftDay } from "./data.js";

const today = pacificDay(new Date());
const at = (day, h, m) => new Date(`${day}T${String(h).padStart(2, "0")}:${String(m).padStart(2, "0")}:00-07:00`);

const SAMPLE = {
  [today]: [
    { id: 1, category: "fire", urgency: 5, h: 9, m: 35,
      headline: "Brush fire near Indian Canyon prompts Level 2 evacuation notice for homes along W Dorian Rd and S Rimrock Dr as crews and two helicopters work the 40-acre blaze",
      alert: "Residents along W Dorian Rd and S Rimrock Dr should be ready to leave. Crews and two helicopters are working the 40-acre fire, and a shelter is open at Sunset Elementary.", where: "Indian Canyon, Spokane" },
    { id: 2, category: "crash", urgency: 3, h: 9, m: 23,
      headline: "I-90 eastbound blocked at Division after a multi-car crash; drivers should use Trent Ave or 2nd Ave until at least 11 AM",
      alert: "All eastbound lanes are closed at the Division Street interchange. Trent Ave and 2nd Ave are the suggested alternate routes until at least 11 AM.", where: "I-90 at Division Street, Spokane", lat: 47.65219, lng: -117.41131 },
    { id: 3, category: "crime", urgency: 3, h: 8, m: 59, kind: "update",
      headline: "Jury finds defendant guilty on two counts in Spokane County kidnapping trial",
      alert: "Update: A jury found the defendant guilty on two counts after seven days of testimony. Sentencing is set for next month.", where: "Spokane County Courthouse" },
    { id: 4, category: "government", urgency: 2, h: 8, m: 41,
      headline: "Council votes Monday on downtown parking rate changes that would raise meter prices and extend enforcement hours to 8 PM",
      alert: "The proposal would raise downtown meter prices and extend paid parking hours to 8 PM. Public comment is open at Monday's 6 PM meeting.", where: "Spokane City Hall" },
    { id: 5, category: "weather_event", urgency: 2, h: 8, m: 10,
      headline: "First hard freeze of the season possible Saturday night, with lows in the mid-20s across Spokane and Spokane Valley",
      alert: "Lows in the mid-20s are possible Saturday night. Cover sensitive plants and disconnect outdoor hoses.", where: "Spokane and Spokane Valley" },
    { id: 6, category: "community", urgency: 1, h: 7, m: 30,
      headline: "Volunteers plant hundreds of trees along the Spokane River in weekend restoration push",
      alert: "Hundreds of volunteers planted trees and shrubs along the Spokane River this weekend to restore habitat damaged by last summer's fire.", where: "Spokane River" },
    { id: 7, category: "sports", urgency: 2, h: 10, m: 40,
      headline: "Eastern Washington names a new head football coach after a national search",
      alert: "Eastern Washington University named its new head football coach after a six-week national search. He is set to be introduced at a news conference Friday.", where: "Cheney" },
  ],
  [shiftDay(today, -1)]: [
    { id: 11, category: "road_closure", urgency: 3, h: 18, m: 5,
      headline: "North Pines Road closes Wednesday between Mirabeau Parkway and Trent Avenue for paving",
      alert: "North Pines Road in Spokane Valley will be fully closed this Wednesday for paving and a new school access point. It is due to reopen before October 19.", where: "North Pines Road, Spokane Valley" },
    { id: 12, category: "health", urgency: 2, h: 17, m: 12,
      headline: "Health officials report early rise in flu cases across the Inland Northwest",
      alert: "Health officials reported an early rise in flu cases this month and urged residents to get vaccinated before the holidays.", where: "Spokane County" },
  ],
};

export function alertsFor(day) {
  return (SAMPLE[day] ?? []).map(({ h, m, ...alert }) => ({ kind: "new", ...alert, reportedAt: at(day, h, m) }));
}

const game = (result, time, venue, columns = [], teams = []) => ({ result, time, venue, url: "https://www.spokesman.com/scoreboard/", columns, teams });
const line = (name, side, ...cells) => ({ name, side, cells: cells.map(String) });

export function scoresFor(day) {
  if (day !== today) return { sections: [], count: 0 };
  return {
    date: day, count: 5, source: { name: "The Spokesman-Review", url: "https://www.spokesman.com/scoreboard/" },
    sections: [
      { level: "High School", sport: "Girls Soccer", games: [
        game("Northside 3, Riverton 1", "4 p.m.", "at Riverton", ["1", "2", "F"], [line("Northside", "away", 1, 2, 3), line("Riverton", "home", 0, 1, 1)]),
        game("Lakeview 2, Pine Ridge 0", "6:30 p.m.", "at Lakeview", ["F"], [line("Pine Ridge", "away", 0), line("Lakeview", "home", 2)]),
      ] },
      { level: "High School", sport: "Volleyball", games: [game("Eastside def. St. Mark's", "7 p.m.", "at Eastside"), game("Hillcrest def. Valley View", "7 p.m.", "")] },
      { level: "College", sport: "Volleyball", games: [game("State 3, Tech 1", "6 p.m.", "at State", ["1", "2", "3", "4", "F"], [line("Tech", "away", 20, 25, 18, 22, 1), line("State", "home", 25, 23, 25, 25, 3)])] },
    ],
  };
}

const side = (name, score, local = false, winner = false, rank = null) => ({ name, score, local, winner, rank });
const inHours = (hours) => new Date(Date.now() + hours * 3600000).toISOString();
export const college = {
  updatedAt: new Date(),
  games: [
    { id: "c1", sport: "Women's Basketball", start: inHours(-1), state: "in", detail: "3rd 4:12", tv: "ESPN+", venue: "", home: side("Gonzaga", "51", true, false, 18), away: side("Portland", "44") },
    { id: "c2", sport: "College Football", start: inHours(-70), state: "post", detail: "Final", tv: "", venue: "", home: side("Washington St", "27", true, true), away: side("Oregon St", "24") },
    { id: "c3", sport: "College Football", start: inHours(50), state: "pre", detail: "Sat Oct 17, 4:00 PM", tv: "ESPN+", venue: "Roos Field, Cheney", home: side("E Washington", "", true), away: side("Montana St", "", false, false, 6) },
  ],
};

// Final scores (meta/finals), as college.py words them.
export const finals = {
  updatedAt: new Date(),
  finals: [
    { id: "f1", sport: "Men's Basketball", ended: inHours(-0.4), headline: "No. 8 Gonzaga beats Portland 88-62",
      summary: "Final at McCarthey Athletic Center, Spokane." },
    { id: "f2", sport: "Pro Soccer", ended: inHours(-13), headline: "Spokane Velocity FC and Union Omaha tie 1-1",
      summary: "Final at ONE Spokane Stadium, Spokane." },
    { id: "f3", sport: "College Football", ended: inHours(-16), headline: "Idaho loses to Montana 31-24 in overtime",
      summary: "Final in overtime at Washington-Grizzly Stadium, Missoula." },
  ],
};

const yside = (name, score = "", winner = false) => ({ name, score, winner });
export const youth = {
  league: "INYFC",
  updatedAt: new Date(),
  divisions: [
    { name: "4th Grade", games: [
      { id: "y1", division: "4th Grade", start: inHours(-100), state: "post", detail: "Final", location: "Valley Christian School", away: yside("Wildcats", "6"), home: yside("Falcons", "18", true) },
      { id: "y2", division: "4th Grade", start: inHours(70), state: "pre", detail: "Sat Oct 17, 9:00 AM", location: "Union Stadium", away: yside("G-Men"), home: yside("Wildcats") },
    ], standings: [{ team: "Wildcats", w: 4, l: 2, t: 0, pf: 137, pa: 66 }, { team: "Falcons", w: 4, l: 2, t: 0, pf: 136, pa: 54 }] },
    { name: "5th Grade", games: [], standings: [{ team: "Panthers", w: 5, l: 1, t: 0, pf: 150, pa: 40 }] },
  ],
};

export const nws = {
  updatedAt: new Date(),
  alerts: [
    { id: "nws-demo-1", event: "Wind Advisory", severity: "Moderate", urgency: "Expected", sent: inHours(-1.5), onset: inHours(-1),
      ends: inHours(6), area: "Spokane Area; Washington Palouse",
      description: "Southwest winds 20 to 30 mph with gusts up to 50 mph. Gusty winds could blow around unsecured objects. Tree limbs could be blown down and a few power outages may result.",
      instruction: "Use extra caution when driving, especially if operating a high profile vehicle. Secure outdoor objects.",
      sender: "NWS Spokane WA" },
    { id: "nws-demo-2", event: "Dense Fog Advisory", severity: "Minor", urgency: "Expected", sent: inHours(-3.2), onset: inHours(-3.2),
      ends: inHours(-0.5), area: "Spokane Area; Coeur d'Alene Area",
      description: "Visibility one quarter mile or less in dense fog.", instruction: "If driving, slow down, use your headlights, and leave plenty of distance ahead of you.",
      sender: "NWS Spokane WA" },
    { id: "nws-demo-3", event: "Winter Storm Watch", severity: "Severe", urgency: "Future", sent: inHours(-4.5), onset: inHours(20),
      ends: inHours(44), area: "Spokane Area; Northeast Mountains",
      description: "Heavy snow possible. Total snow accumulations of 6 to 10 inches.", instruction: "Be prepared for reduced visibilities at times.",
      sender: "NWS Spokane WA" },
    { id: "nws-demo-4", event: "Air Quality Alert", severity: "Unknown", urgency: "Unknown", sent: inHours(-6), onset: inHours(-6),
      ends: inHours(18), area: "Spokane County",
      description: "Smoke from wildfires has caused air quality to reach unhealthy levels.", instruction: "",
      sender: "NWS Spokane WA" },
  ],
};

const sixAm = new Date();
sixAm.setHours(6, 0, 0, 0);

const sixThirty = new Date(sixAm.getTime() + 30 * 60000);
export const lunch = {
  day: today, postedAt: sixThirty, url: "https://www.spokaneschools.org/page/menus",
  levels: {
    elementary: { featured: ["Chicken and Waffles"], alternate: ["Parfait Choice Lunch", "Cheddar Crackers"], everyday: false,
                  also: ["Fresh Green Peppers", "Fresh Cauliflower", "Assorted Fresh Fruit", "Chilled Pears", "Whole Apple", "Raisins"] },
    middle: { featured: ["Cheesy Beef Nachos", "Soft Taco", "Bean and Cheese Burrito"], everyday: true,
              alternate: ["Pizza Cheese", "Pizza Pepperoni", "Pizza Veggie"], also: ["Garden Salad", "Assorted Fresh Fruit"] },
    high: { featured: ["Buffalo Chicken", "Mac and Cheese with Garlic Bread"], everyday: true,
            alternate: ["Large Hamburger on a Bun", "Cheeseburger", "Veggie Burger", "Potato Wedges"],
            also: ["Pizza Cheese, Pipeline (9-12)", "Chicken Caesar Wrap", "Grab n'Go Turkey Sand"] },
  },
};

export const forecast = {
  day: today, postedAt: sixAm, headline: "Rain likely; high 47°", short: "Rain likely",
  summary: "Rain likely, mainly after 2pm. Cloudy, with a high near 47. South wind 5 to 10 mph. Chance of precipitation is 70%. New precipitation amounts between a tenth and quarter of an inch possible.",
  tonightShort: "Rain likely, then mostly cloudy, low 33°",
  tonight: "Rain likely before 11pm. Mostly cloudy, with a low around 33. South wind around 6 mph. Chance of precipitation is 80%.",
  high: 47, low: 33, icon: "skyRain", precipKind: "Rain", precipChance: 70, wind: "S 5–10 mph", sunrise: "6:53 AM", sunset: "4:16 PM",
  parts: [
    { label: "Morning", tempF: 36, precipChance: 10, icon: "skyCloudy" },
    { label: "Afternoon", tempF: 46, precipChance: 70, icon: "skyRain" },
    { label: "Evening", tempF: 41, precipChance: 80, icon: "skyRain" },
    { label: "Overnight", tempF: 34, precipChance: 40, icon: "skyCloudy" },
  ],
  url: "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260", sender: "National Weather Service",
};

// Freeway slowdowns from WSDOT's road sensors (meta/traffic): one still going, one cleared.
export const traffic = {
  updatedAt: new Date(),
  events: [
    { id: "flow-090-eb-demo", text: "Stop-and-go traffic on I-90 eastbound from Monroe Street to Division Street",
      road: "I-90", direction: "eastbound", from: "Monroe Street", to: "Division Street", level: "stop_and_go", worst: "stop_and_go",
      stations: 4, lat: null, lng: null, line: ["wbzaHzevkUW_n@K_\\C{a@"], started: inHours(-0.6), ended: "" },
    { id: "flow-090-wb-demo", text: "Heavy traffic on I-90 westbound near Argonne Road",
      road: "I-90", direction: "westbound", from: "Argonne Road", to: "Argonne Road", level: "heavy", worst: "heavy",
      stations: 1, lat: 47.67366, lng: -117.282, line: [], started: inHours(-5.5), ended: inHours(-5.1) },
  ],
};

export const reports = {
  updatedAt: new Date(),
  reports: [
    { id: "scanner-1", ts: inHours(-0.4), type: "traffic_collision", text: "Crash reported at South Lincoln Street and West 2nd Avenue, Spokane area", lat: 47.65354, lng: -117.42769,
      details: "Near Riverside · Heard on fire and Spokane Police dispatch · 3 radio calls, last at 10:41 AM · Expect slowdowns and emergency vehicles" },
    { id: "scanner-2", ts: inHours(-2), type: "hazmat", text: "Gas leak or hazmat call reported at East Hangman Valley Road and East Casper Drive, Spokane area",
      details: "Heard on fire dispatch · Stay clear and follow crews' directions" },
    { id: "scanner-3", ts: inHours(-5), type: "fire_response", text: "Fire crews responding to a fire call on South Hunter Road, Spokane area",
      details: "Heard on fire dispatch · Expect fire trucks in the area", line: ["sg_aHdq_nU~Af@vQa@tCh@bJmA"] },
    { id: "scanner-4", ts: inHours(-6), type: "hazmat", text: "Gas leak or hazmat call reported on North Cherry Street, Spokane area",
      details: "Heard on fire dispatch · Stay clear and follow crews' directions",   // a name found in two places
      line: ["c__bHbcqjUgCo@yDhAeG{E", "w`abHj~pjU~IW", "kq_bH`}pjUcC_AsCp@wHDc@Z", "}`rbHtnjkUhLN", "ssqbHdojkUN?"] },
    { id: "scanner-5", ts: inHours(-1.2), type: "lines_down", text: "Power lines down reported on West 20th Avenue, Spokane area",
      details: "Heard on fire dispatch · Stay far away from any downed lines" },
  ],
};

export const schoolList = { schools: [
  { id: 18766, name: "Peperzak Middle School", level: "Middle" }, { id: 18772, name: "Ferris High School", level: "High" },
  { id: 18727, name: "Bemiss Elementary School", level: "Elementary" },
] };
const sch = (day, h, m = 0) => new Date(pacificAt(day, h).getTime() + m * 60000).toISOString();   // real Pacific time
export const schoolEvents = {
  18766: { events: [
    { id: "1", title: "Softball Game v Chase @ Peperzak", start: inHours(26), end: inHours(28), allDay: false, place: "2620 E 63rd Ave, Spokane", kind: "game", sport: "Softball" },
    { id: "2", title: "Teacher Work Day- NO SCHOOL", start: inHours(50), end: inHours(58), allDay: true, place: "", kind: "schedule", sport: "" },
    { id: "3", title: "Cross Country Practice", start: inHours(27), end: inHours(28), allDay: false, place: "", kind: "practice", sport: "Cross Country" },
    // Today's and yesterday's go into the Now timeline at 6 AM (schoolsByDay in data.js).
    { id: "4", title: "Fall Fest Dance", start: sch(today, 19, 0), end: sch(today, 21, 0), allDay: false, place: "Peperzak Gym", kind: "event", sport: "" },
    { id: "5", title: "Picture Retake Day", start: sch(shiftDay(today, -1), 8, 30), end: sch(shiftDay(today, -1), 11, 0), allDay: false, place: "", kind: "event", sport: "" },
  ] },
  18772: { events: [
    { id: "1", title: "Volleyball Game v Mead @ Ferris", start: sch(today, 16, 30), end: sch(today, 18, 30), allDay: false, place: "Ferris High School Gym", kind: "game", sport: "Volleyball" },
    { id: "2", title: "Fall Break - NO SCHOOL", start: sch(shiftDay(today, -1), 0, 0), end: sch(shiftDay(today, 2), 0, 0), allDay: true, place: "", kind: "schedule", sport: "" },
  ] },
};

export const roads = {
  updatedAt: new Date(),
  alerts: [
    { id: "3", impact: "high", roads: ["I-90"], text: "All lanes of westbound I-90 are closed at Sunset Hill after a crash. Use the Geiger Boulevard exit.", url: "https://wsdot.wa.gov/", lat: 47.5923, lng: -117.56012, updatedAt: new Date().toISOString() },
    { id: "1", impact: "medium", roads: ["SR 27"], text: "Roadwork on SR 27 at milepost 87.46 between Mirabeau Pkwy and Pinecroft, near Trent Elementary, from October 12 until further notice.", url: "https://wsdot.wa.gov/", lat: 47.68619, lng: -117.23967, updatedAt: new Date(Date.now() - 2 * 86400000).toISOString() },
    { id: "c1", source: "City of Spokane", title: "Washington Street From 8th To 3rd Avenues", impact: "high", roads: [], text: "Washington Street is closed between 8th and 3rd Avenues.", context: "Drivers traveling north on Grand Boulevard will be detoured at 7th Avenue to Division Street.", url: "https://my.spokanecity.org/streets/notices/", until: "", updatedAt: new Date(Date.now() - 86400000).toISOString() },
    { id: "c2", source: "City of Spokane", title: "", impact: "medium", roads: [], text: "Northbound lane closure on Howard Street between Mallon and Boone Avenues.", context: "TDS Metrocom will be working at the following locations from 8/18/26 to 10/16/26.", url: "https://my.spokanecity.org/streets/notices/", until: new Date(Date.now() + 2 * 86400000).toISOString().slice(0, 10), updatedAt: new Date(Date.now() - 86400000).toISOString() },
    { id: "v1", source: "City of Spokane Valley", title: "Portion of Pines Road Fully Closed October 14-19", impact: "high", roads: [], text: "North Pines Road will be fully closed between Mirabeau Parkway and East Trent Avenue.", context: "", url: "https://www.spokanevalleywa.gov/", until: "", updatedAt: new Date(Date.now() - 3 * 86400000).toISOString() },
    { id: "2", impact: "low", roads: ["US 395"], text: "Intermittent lane closures on US 395 in both directions from Whitworth Dr to the Little Spokane River for utility work.", url: "https://wsdot.wa.gov/", lat: 47.77069, lng: -117.40394, updatedAt: new Date(Date.now() - 6 * 86400000).toISOString() },
  ],
};

export const conditions = { tempF: 54, sky: "Partly cloudy", skyCode: 2, isDay: true, lowNote: "Low 31° Saturday night", aqi: 112, aqiLabel: "Unhealthy for sensitive groups",
  weatherUrl: "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260", aqiUrl: "https://www.airnow.gov/?city=Spokane&state=WA&country=USA",
  gasRegular: 4.85, gasDiesel: 7.18, gasUrl: "https://gasprices.aaa.com/?state=WA" };

// Things to do (meta/events): times in Spokane time; an all-day event starts at midnight, and its end is its last day.
const day = (n) => shiftDay(today, n);
const ev = (n, h, m = 0) => new Date(pacificAt(day(n), h).getTime() + m * 60000);
export const events = {
  updatedAt: new Date(Date.now() - 2 * 3600000),
  events: [
    { id: "event-demo-01", title: "Handel's Messiah", start: ev(-1, 0), end: ev(1, 0), allDay: true, venue: "Cathedral of St. John the Evangelist",
      address: "127 E 12th Ave", kind: "music", source: "Visit Spokane", url: "https://www.visitspokane.com/events/",
      description: "The Spokane Symphony and Chorale perform Handel's Messiah in the cathedral, a holiday tradition for more than 40 years." },
    { id: "event-demo-02", title: "Gonzaga vs. Eastern Oregon", start: ev(0, 19), allDay: false, venue: "McCarthey Athletic Center",
      address: "801 N Cincinnati St", kind: "sports", source: "Gonzaga Athletics", url: "https://gozags.com/", lat: 47.66724, lng: -117.39811 },
    { id: "event-demo-03", title: "Nikki Glaser", start: ev(0, 19, 30), end: ev(0, 21, 30), allDay: false, venue: "First Interstate Center for the Arts",
      address: "334 W Spokane Falls Blvd", kind: "arts", source: "Downtown Spokane Partnership", url: "https://downtownspokane.org/",
      price: "$45 – $85", description: "Stand-up comedy from Nikki Glaser on her new tour.", lat: 47.66232, lng: -117.42222 },
    { id: "event-demo-04", title: "Ice Skating Lessons", start: ev(1, 10), allDay: false, venue: "Numerica Skate Ribbon",
      address: "720 W Spokane Falls Blvd", kind: "family", source: "Riverfront Spokane", url: "https://my.spokanecity.org/riverfrontspokane/",
      price: "$12", description: "Learn the basics of ice skating on the Ribbon. Skates included." },
    { id: "event-demo-05", title: "Custer's Christmas Arts & Crafts Show", start: ev(0, 0), end: ev(2, 0), allDay: true,
      venue: "Spokane Fair & Expo Center", address: "404 N Havana St", kind: "arts", source: "Spokane County",
      url: "https://www.spokanecounty.gov/", description: "Holiday gifts from more than 300 local makers." },
    { id: "event-demo-06", title: "Spokane Chiefs vs. Victoria Royals", start: ev(1, 19, 5), allDay: false, venue: "Numerica Veterans Arena",
      address: "720 W Mallon Ave", kind: "sports", source: "Visit Spokane", url: "https://www.visitspokane.com/events/" },
    { id: "event-demo-07", title: "Winter Wine & Food Walk", start: ev(2, 17), end: ev(2, 20), allDay: false, venue: "Downtown Spokane",
      kind: "food", source: "Downtown Spokane Partnership", url: "https://downtownspokane.org/", price: "$35" },
    { id: "event-demo-08", title: "Tree Lighting at Riverfront Park", start: ev(3, 17, 30), allDay: false, venue: "Riverfront Park",
      address: "507 N Howard St", kind: "community", source: "Riverfront Spokane", url: "https://my.spokanecity.org/riverfrontspokane/", price: "Free",
      lat: 47.66117, lng: -117.41983 },
    { id: "event-demo-09", title: "Spokane Jazz Orchestra: Holiday Swing", start: ev(5, 19, 30), allDay: false, venue: "Bing Crosby Theater",
      address: "901 W Sprague Ave", kind: "music", source: "Visit Spokane", url: "https://www.visitspokane.com/events/" },
    { id: "event-demo-10", title: "Eagle Watching Cruises", start: ev(0, 0), end: ev(6, 0), allDay: true, venue: "Lake Coeur d'Alene Cruises",
      kind: "community", source: "Visit Spokane", url: "https://www.visitspokane.com/events/" },
    { id: "event-demo-11", title: "The Nutcracker", start: ev(18, 19), allDay: false, venue: "INB Performing Arts Center",
      address: "334 W Spokane Falls Blvd", kind: "arts", source: "Visit Spokane", url: "https://www.visitspokane.com/events/" },
    { id: "event-demo-12", title: "New Year's Eve Fireworks", start: ev(40, 0), allDay: true, venue: "Riverfront Park",
      kind: "family", source: "Riverfront Spokane", url: "https://my.spokanecity.org/riverfrontspokane/", description: "Fireworks over the river at midnight." },
  ],
};
