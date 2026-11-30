import { useEffect, useRef } from "react";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { decodeLine, streetPlaces } from "./streetLine.js";

// The map at the top of the Roads view: a pin for each alert with a location (WSDOT's, for now;
// the cities' and County's notices have none). Loaded only when the Roads view is opened.
// Tiles are OpenStreetMap's: no key or account, credited in the corner as their policy asks.

const RANK = { high: 0, medium: 1, low: 2 };
const SPOKANE = [47.6588, -117.426];

const escape = (text) => String(text ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

// Alerts at the same spot share a pin (WSDOT often files a closure and its roadwork at one milepost).
function pins(alerts) {
  const byPlace = new Map();
  for (const a of alerts) {
    if (typeof a.lat !== "number" || typeof a.lng !== "number") continue;
    const key = `${a.lat},${a.lng}`;
    byPlace.set(key, [...(byPlace.get(key) ?? []), a]);
  }
  return [...byPlace.values()].map((here) => ({
    lat: here[0].lat, lng: here[0].lng, alerts: here,
    impact: here.map((a) => a.impact).sort((x, y) => (RANK[x] ?? 3) - (RANK[y] ?? 3))[0] ?? "",
  }));
}

function popup(pin, describe) {
  const maps = `https://www.google.com/maps/search/?api=1&query=${pin.lat},${pin.lng}`;
  const notice = pin.alerts.find((a) => a.url)?.url;
  return `<div class="pin-popup">${pin.alerts.map((a) => {
    const { meta, color, source } = describe(a);
    return `<div class="pin-alert"><span class="meta" style="color:${color}">${escape(meta)}</span>`
      + `<span class="pin-text">${escape(a.title || a.text)}</span><span class="meta">${escape(source)}</span></div>`;
  }).join("")}<div class="pin-links"><a href="${maps}" target="_blank" rel="noopener noreferrer">Open in Maps</a>`
    + `${notice ? `<a href="${escape(notice)}" target="_blank" rel="noopener noreferrer">Notice</a>` : ""}</div></div>`;
}

// `zoom`: how close a single pin is shown (the detail panels use street level).
// `lines`: { color, paths: [encoded polyline...] } for a street to highlight (no pin; the map fits it).
export default function RoadMap({ alerts, describe, impactColor, onSelect, zoom = 13, lines = null }) {
  const box = useRef(null);
  const map = useRef(null);
  const layer = useRef(null);

  useEffect(() => {
    map.current = L.map(box.current, {
      center: SPOKANE, zoom: 10, scrollWheelZoom: false,   // the page scrolls past the map; +/- or drag to explore
      dragging: !L.Browser.mobile,                         // on phones, one finger scrolls the page
    });
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 18, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
    }).addTo(map.current);
    layer.current = L.layerGroup().addTo(map.current);
    return () => map.current.remove();
  }, []);

  const shown = pins(alerts);
  const key = shown.map((p) => `${p.lat},${p.lng},${p.alerts.length}`).join(";") + (lines?.paths ?? []).join("|");
  useEffect(() => {
    layer.current.clearLayers();
    // The most serious pins are added last so they're drawn on top.
    for (const pin of [...shown].sort((a, b) => (RANK[b.impact] ?? 3) - (RANK[a.impact] ?? 3))) {
      const icon = L.divIcon({
        className: "road-pin", iconSize: [26, 26], iconAnchor: [13, 13], popupAnchor: [0, -14],
        html: `<span style="background:${impactColor(pin.impact)}">${pin.alerts.length > 1 ? pin.alerts.length : "!"}</span>`,
      });
      L.marker([pin.lat, pin.lng], { icon, keyboard: true, title: pin.alerts[0].roads?.[0] ?? "Road alert" })
        .bindPopup(popup(pin, describe), { maxWidth: 300, minWidth: 220 })
        .on("click", () => onSelect?.(pin.alerts[0]))   // also opens the closure in the side panel
        .addTo(layer.current);
    }
    if (lines?.paths?.length) {
      const drawn = lines.paths.map(decodeLine);
      // A wide soft band under a solid line, so the street stands out from the map's own roads.
      L.polyline(drawn, { color: lines.color, weight: 12, opacity: 0.25, lineCap: "round", interactive: false }).addTo(layer.current);
      L.polyline(drawn, { color: lines.color, weight: 5, opacity: 0.95, lineCap: "round", interactive: false }).addTo(layer.current);
      // Same name in more than one place: the map zooms out to show them all and each street is only
      // a few pixels long, so circle each place too.
      const places = streetPlaces(lines.paths);
      if (places.length > 1) {
        for (const place of places) {
          L.circleMarker(L.latLngBounds(place.flat()).getCenter(), {
            radius: 16, color: lines.color, weight: 2.5, opacity: 0.95, fillColor: lines.color, fillOpacity: 0.18, interactive: false,
          }).addTo(layer.current);
        }
      }
      map.current.fitBounds(L.latLngBounds(drawn.flat()), { padding: places.length > 1 ? [40, 40] : [24, 24], maxZoom: 16 });
      return;
    }
    if (shown.length === 1) map.current.setView([shown[0].lat, shown[0].lng], zoom);
    else if (shown.length > 1) map.current.fitBounds(shown.map((p) => [p.lat, p.lng]), { padding: [36, 36], maxZoom: 13 });
  }, [key]);   // eslint-disable-line react-hooks/exhaustive-deps -- `key` stands for the pins

  return <div className="road-map" ref={box} role="region" aria-label="Map of road alerts" />;
}
