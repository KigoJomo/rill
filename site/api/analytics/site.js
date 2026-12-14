const { SITE_HOSTS, SOURCE, addSiteEvent, tally, validEventDay } = require("../_analytics-store");

const HEX32 = /^[a-f0-9]{32}$/;
const ORIGINS = SITE_HOSTS.map(host => `https://${host}`);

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
    const { day, visitor, eventId, event, source } = req.body || {};
    if (!validEventDay(day) || !HEX32.test(visitor || "") || !HEX32.test(eventId || "") || !["visit", "download_click"].includes(event)) {
      res.statusCode = 400; return res.end();
    }
    if (source !== undefined && (typeof source !== "string" || !SOURCE.test(source))) { res.statusCode = 400; return res.end(); }
    const kind = event === "visit" ? "site-visit" : "download-click";
    const { visitorAdded } = await addSiteEvent(kind, day, eventId, visitor);
    // Where a visitor came from, once per visitor per day (their first visit).
    if (event === "visit" && visitorAdded) await tally("site-sources", day, source || "direct");
    res.statusCode = 204; res.end();
  } catch (_) { res.statusCode = 503; res.end(); }
};
