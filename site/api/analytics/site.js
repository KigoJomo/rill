const { addSiteEvent, validEventDay } = require("../_analytics-store");

const HEX32 = /^[a-f0-9]{32}$/;
module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Access-Control-Allow-Origin", "https://rill.kigo.ke");
  res.setHeader("Vary", "Origin");
  if (req.method === "OPTIONS") {
    res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type");
    res.statusCode = 204; return res.end();
  }
  if (req.method !== "POST") { res.statusCode = 405; return res.end(); }
  try {
    const { day, visitor, eventId, event } = req.body || {};
    if (!validEventDay(day) || !HEX32.test(visitor || "") || !HEX32.test(eventId || "") || !["visit", "download_click"].includes(event)) {
      res.statusCode = 400; return res.end();
    }
    const kind = event === "visit" ? "site-visit" : "download-click";
    await addSiteEvent(kind, day, eventId, visitor);
    res.statusCode = 204; res.end();
  } catch (_) { res.statusCode = 503; res.end(); }
};
