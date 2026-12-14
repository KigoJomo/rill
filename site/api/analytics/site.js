const { SITE_HOSTS, SOURCE, addSiteEvent, tally, touch, validEventDay } = require("../_analytics-store");

const HEX32 = /^[a-f0-9]{32}$/;
const ORIGINS = SITE_HOSTS.map(host => `https://${host}`);
const DEVICES = ["android", "ios", "desktop", "other"];
const PLACEMENT = /^[a-z]{1,20}$/;

// Vercel adds the visitor's country (ISO code) at the edge; the IP itself is never read or stored.
function country(req) {
  const code = String((req.headers || {})["x-vercel-ip-country"] || "").toUpperCase();
  return /^[A-Z]{2}$/.test(code) ? code : "unknown";
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const origin = (req.headers || {}).origin;
  res.setHeader("Access-Control-Allow-Origin", ORIGINS.includes(origin) ? origin : ORIGINS[0]);
  res.setHeader("Vary", "Origin");
  if (req.method === "OPTIONS") {
    res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type");
    res.statusCode = 204; return res.end();
  }
  if (req.method !== "POST") { res.statusCode = 405; return res.end(); }
  try {
    const { day, visitor, eventId, event, source, device, placement } = req.body || {};
    if (!validEventDay(day) || !HEX32.test(visitor || "") || !HEX32.test(eventId || "") || !["visit", "download_click"].includes(event)) {
      res.statusCode = 400; return res.end();
    }
    if (source !== undefined && (typeof source !== "string" || !SOURCE.test(source))) { res.statusCode = 400; return res.end(); }
    if (device !== undefined && !DEVICES.includes(device)) { res.statusCode = 400; return res.end(); }
    if (placement !== undefined && (typeof placement !== "string" || !PLACEMENT.test(placement))) { res.statusCode = 400; return res.end(); }
    const kind = event === "visit" ? "site-visit" : "download-click";
    const { eventAdded, visitorAdded } = await addSiteEvent(kind, day, eventId, visitor);
    const writes = [touch("site")];
    // Per visitor per day (their first visit): where they came from, their phone type and country.
    if (event === "visit" && visitorAdded) {
      writes.push(tally("site-sources", day, source || "direct"), tally("site-devices", day, device || "other"), tally("site-countries", day, country(req)));
    }
    // Per tap: which download button was used. Retries share an event ID and count once.
    if (event === "download_click" && eventAdded) writes.push(tally("download-placements", day, placement || "other"));
    await Promise.all(writes);
    res.statusCode = 204; res.end();
  } catch (_) { res.statusCode = 503; res.end(); }
};
