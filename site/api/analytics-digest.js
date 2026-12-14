// GET /api/analytics-digest — a compact summary for Athe's daily message and spike alerts.
// Machine-to-machine: `Authorization: Bearer $RILL_DIGEST_KEY`. Without the key set, it is off.
const crypto = require("node:crypto");
const { configured, readMany, shiftDay, todayNairobi } = require("./_analytics-store");
const { releases } = require("./_github");

const FIELDS = [
  ["visitors", "set", "site-visit-visitors"],
  ["siteDownloads", "set", "download-click-visitors"],
  ["sharedLinkDownloads", "counter", "download-direct"],
  ["activeInstalls", "set", "app-active"]
];

function keyMatches(req) {
  const key = process.env.RILL_DIGEST_KEY || "";
  const got = String((req.headers || {}).authorization || "").replace(/^Bearer /, "");
  if (key.length < 24 || got.length !== key.length) return false;
  return crypto.timingSafeEqual(Buffer.from(got), Buffer.from(key));
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  if (!keyMatches(req)) { res.statusCode = 401; return res.end(JSON.stringify({ error: "unauthorized" })); }
  if (!configured()) { res.statusCode = 503; return res.end(JSON.stringify({ error: "storage_not_configured" })); }
  const today = todayNairobi();
  const days = Array.from({ length: 8 }, (_, i) => shiftDay(today, -7 + i)); // 7 full days + today
  let values, gh;
  try {
    [values, gh] = await Promise.all([
      readMany(days.flatMap(day => FIELDS.map(([, op, kind]) => [op, kind, day])).concat(days.map(day => ["tally", "site-sources", day]))),
      releases()
    ]);
  } catch (_) {
    res.statusCode = 503; return res.end(JSON.stringify({ error: "storage_unavailable" }));
  }
  const rows = days.map((day, i) => {
    const row = { day };
    FIELDS.forEach(([name], j) => { row[name] = values[i * FIELDS.length + j]; });
    row.sources = values[days.length * FIELDS.length + i];
    return row;
  });
  const week = rows.slice(0, 7), now = rows[7], yesterday = rows[6];
  const avg = name => Math.round(week.reduce((s, r) => s + r[name], 0) / 7 * 10) / 10;
  const top = Object.entries(yesterday.sources || {}).sort((a, b) => b[1] - a[1])[0];
  // A spike: today's visitors so far are at least 3x the recent daily average, and at least 20.
  const spike = now.visitors >= Math.max(20, 3 * avg("visitors"));
  const strip = ({ sources, ...r }) => r;
  res.statusCode = 200;
  res.end(JSON.stringify({
    today: strip(now),
    yesterday: { ...strip(yesterday), topSource: top ? { name: top[0], visitors: top[1] } : null },
    weekAverage: Object.fromEntries(FIELDS.map(([name]) => [name, avg(name)])),
    spike: spike ? { visitorsToday: now.visitors, weeklyAverage: avg("visitors") } : null,
    apkDownloadsAllTime: gh ? gh.total : null,
    dashboard: "https://rill.kigo.ke/dashboard"
  }));
};
