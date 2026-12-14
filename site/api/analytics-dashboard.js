// GET /api/analytics-dashboard?days=7 — daily counts for the private dashboard.
// Auth: a Clerk session token for a user listed in RILL_DASHBOARD_USERS.
const { configured, countMany, todayNairobi, validEventDay } = require("./_analytics-store");
const { verifySession, allowedUsers } = require("./_clerk-auth");

const RANGES = [1, 7, 30, 90];
const FIELDS = [
  ["visits", "site-visit-events"],
  ["uniqueVisitors", "site-visit-visitors"],
  ["downloadClicks", "download-click-events"],
  ["uniqueDownloaders", "download-click-visitors"],
  ["downloadRedirects", "download-redirects"],
  ["appActiveInstalls", "app-active"]
];

function send(res, status, body) {
  res.statusCode = status;
  res.end(JSON.stringify(body));
}

function daysBack(today, from, count) {
  const out = [];
  for (let offset = from + count - 1; offset >= from; offset--) {
    const date = new Date(`${today}T00:00:00.000Z`);
    date.setUTCDate(date.getUTCDate() - offset);
    const day = date.toISOString().slice(0, 10);
    if (validEventDay(day)) out.push(day);
  }
  return out;
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  if (req.method !== "GET") return send(res, 405, { error: "method_not_allowed" });

  const claims = await verifySession(req);
  if (!claims) return send(res, 401, { error: "unauthorized" });
  if (!allowedUsers().includes(claims.sub)) return send(res, 403, { error: "not_allowed", userId: claims.sub });

  const range = Number(req.query && req.query.days);
  if (!RANGES.includes(range)) return send(res, 400, { error: "days_must_be_1_7_30_or_90" });
  if (!configured()) return send(res, 503, { error: "storage_not_configured" });

  const today = todayNairobi();
  const current = daysBack(today, 0, range);
  const previous = daysBack(today, range, range);
  const all = current.concat(previous);
  let values;
  try {
    values = await countMany(all.flatMap(day => FIELDS.map(([, kind]) => [kind, day])));
  } catch (_) {
    return send(res, 503, { error: "storage_unavailable" });
  }
  const rows = all.map((day, i) => {
    const row = { day };
    FIELDS.forEach(([name], j) => { row[name] = values[i * FIELDS.length + j]; });
    return row;
  });
  const totals = list => Object.fromEntries(FIELDS.map(([name]) => [name, list.reduce((sum, r) => sum + r[name], 0)]));
  const previousRows = rows.slice(current.length);
  send(res, 200, {
    timezone: "Africa/Nairobi",
    today,
    range,
    days: rows.slice(0, current.length),
    previous: { days: previousRows.length, ...totals(previousRows) }
  });
};
