// A whole-street scanner report's line (no exact spot given): the PC sends the street's shape as
// Google encoded polylines (street_lines.py). Kept apart from RoadMap.jsx so the story text can
// use it without loading the map library.

// Google's encoded polyline format (precision 5).
export function decodeLine(text) {
  const points = [];
  let i = 0, lat = 0, lng = 0;
  while (i < text.length) {
    for (const axis of [0, 1]) {
      let shift = 0, value = 0, byte;
      do { byte = text.charCodeAt(i++) - 63; value |= (byte & 0x1f) << shift; shift += 5; } while (byte >= 0x20);
      const delta = value & 1 ? ~(value >> 1) : value >> 1;
      if (axis === 0) lat += delta; else lng += delta;
    }
    points.push([lat / 1e5, lng / 1e5]);
  }
  return points;
}

// A street's pieces grouped into separate places (as street_lines.places() does on the PC): pieces
// within 5 km are one street (gaps in the map data included); same-named streets across the county are separate places.
const kmApart = (a, b) => Math.hypot((b[1] - a[1]) * 75.0, (b[0] - a[0]) * 110.54);   // km per degree near Spokane
export function streetPlaces(paths) {
  const places = [];
  for (const piece of paths.map(decodeLine)) {
    const near = places.filter((pl) => pl.some((other) => piece.some((p) => other.some((q) => kmApart(p, q) <= 5))));
    for (const pl of near) places.splice(places.indexOf(pl), 1);
    places.push([piece, ...near.flat()]);
  }
  return places;   // [[piece, ...], ...]; a piece is [[lat, lng], ...]
}
