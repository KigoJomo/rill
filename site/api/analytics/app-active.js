const { addUnique, increment, tally, touch, validEventDay } = require("../_analytics-store");

const VERSION = /^\d{1,3}\.\d{1,3}\.\d{1,3}$/;
const AGES = ["day", "week", "month", "quarter", "older"];
const count = n => Number.isInteger(n) && n >= 0 && n <= 10000;

// One event per reporting install per Nairobi day. Optional fields (app 0.13.3+): version,
// a coarse install-age bucket, and counts of payment texts read / not recognised.
module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") { res.statusCode = 405; return res.end(); }
  try {
    const { day, visitor, version, installAge, texts } = req.body || {};
    if (!validEventDay(day) || !/^[a-f0-9]{32}$/.test(visitor || "")) { res.statusCode = 400; return res.end(); }
    if (version !== undefined && (typeof version !== "string" || !VERSION.test(version))) { res.statusCode = 400; return res.end(); }
    if (installAge !== undefined && !AGES.includes(installAge)) { res.statusCode = 400; return res.end(); }
    if (texts !== undefined && (typeof texts !== "object" || texts === null || !count(texts.read) || !count(texts.unrecognised))) {
      res.statusCode = 400; return res.end();
    }
    const added = await addUnique("app-active", day, visitor);
    const writes = [touch("app")];
    // Retries carry the same ID, so details count only with the first delivery.
    if (added) {
      if (version) writes.push(tally("app-versions", day, version));
      if (installAge) writes.push(tally("app-ages", day, installAge));
      if (texts && texts.read) writes.push(increment("app-texts-read", day, texts.read));
      if (texts && texts.unrecognised) writes.push(increment("app-texts-unrecognised", day, texts.unrecognised));
    }
    await Promise.all(writes);
    res.statusCode = 204; res.end();
  } catch (_) { res.statusCode = 503; res.end(); }
};
