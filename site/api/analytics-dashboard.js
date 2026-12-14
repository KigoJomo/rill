// GET /api/analytics-dashboard?days=30 — numbers for the private dashboard.
// Auth: a Clerk session token from kigo.ke's instance carrying the admin role.
const { configured, readMany, todayNairobi, validEventDay } = require("./_analytics-store");
const { verifySession, isAdmin } = require("./_clerk-auth");

const RANGES = [1, 7, 30, 90];
const FIELDS = [
  ["visits", "set", "site-visit-events"],
  ["uniqueVisitors", "set", "site-visit-visitors"],
  ["downloadClicks", "set", "download-click-events"],
  ["uniqueDownloaders", "set", "download-click-visitors"],
  ["downloadRedirects", "set", "download-redirects"],
  ["directDownloads", "counter", "download-direct"],
  ["appActiveInstalls", "set", "app-active"]
];
const REPO_API = "https://api.github.com/repos/KigoJomo/rill/releases?per_page=100";
const GITHUB_TTL_MS = 10 * 60 * 1000;
let githubCache = null;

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

// All-time APK downloads from GitHub, which include the app's own auto-updates.
// Best-effort: the dashboard hides this card when GitHub can't be reached.
async function githubDownloads() {
  if (githubCache && Date.now() - githubCache.at < GITHUB_TTL_MS) return githubCache.value;
  try {
    const headers = { Accept: "application/vnd.github+json", "User-Agent": "rill-dashboard" };
    if (process.env.GITHUB_TOKEN) headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
    const r = await fetch(REPO_API, { headers, signal: AbortSignal.timeout(3000) });
    if (!r.ok) throw new Error("github unavailable");
    const releases = (await r.json()).map(rel => ({
      tag: rel.tag_name,
      published: rel.published_at,
      apk: (rel.assets || []).filter(a => /\.apk$/.test(a.name)).reduce((s, a) => s + a.download_count, 0)
    })).filter(rel => rel.published);
    const value = { total: releases.reduce((s, r) => s + r.apk, 0), releases: releases.slice(0, 6) };
    githubCache = { at: Date.now(), value };
    return value;
  } catch (_) {
    return githubCache ? githubCache.value : null;
  }
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  if (req.method !== "GET") return send(res, 405, { error: "method_not_allowed" });

  const claims = await verifySession(req);
  if (!claims) return send(res, 401, { error: "unauthorized" });
  if (!isAdmin(claims)) return send(res, 403, { error: "not_admin" });

  const range = Number(req.query && req.query.days);
  if (!RANGES.includes(range)) return send(res, 400, { error: "days_must_be_1_7_30_or_90" });
  if (!configured()) return send(res, 503, { error: "storage_not_configured" });

  const today = todayNairobi();
  const current = daysBack(today, 0, range);
  const all = current.concat(daysBack(today, range, range));
  const reads = all.flatMap(day => FIELDS.map(([, op, kind]) => [op, kind, day]))
    .concat(current.map(day => ["tally", "site-sources", day]));
  let values, github;
  try {
    [values, github] = await Promise.all([readMany(reads), githubDownloads()]);
  } catch (_) {
    return send(res, 503, { error: "storage_unavailable" });
  }
  const rows = all.map((day, i) => {
    const row = { day };
    FIELDS.forEach(([name], j) => { row[name] = values[i * FIELDS.length + j]; });
    return row;
  });
  const sources = {};
  for (const tally of values.slice(all.length * FIELDS.length)) {
    for (const [name, n] of Object.entries(tally)) sources[name] = (sources[name] || 0) + n;
  }
  const totals = list => Object.fromEntries(FIELDS.map(([name]) => [name, list.reduce((sum, r) => sum + r[name], 0)]));
  const previousRows = rows.slice(current.length);
  send(res, 200, {
    timezone: "Africa/Nairobi",
    today,
    range,
    days: rows.slice(0, current.length),
    previous: { days: previousRows.length, ...totals(previousRows) },
    sources: Object.entries(sources).sort((a, b) => b[1] - a[1]).map(([name, visitors]) => ({ name, visitors })),
    github
  });
};
