// GET /api/analytics-dashboard?days=30  or  ?from=YYYY-MM-DD&to=YYYY-MM-DD
// Everything the private dashboard shows. Auth: a Clerk session from kigo.ke's
// instance carrying the admin role.
const { configured, dayKey, readMany, setDaily, shiftDay, todayNairobi, validEventDay } = require("./_analytics-store");
const { verifySession, isAdmin } = require("./_clerk-auth");
const { releases } = require("./_github");

// First full day of counting (PR #20 went live on 14 Dec 2026).
const TRACKING_START = "2026-12-14";
const RANGES = [1, 7, 30, 90];
const MAX_SPAN = 366;
const FIELDS = [
  ["visits", "set", "site-visit-events"],
  ["uniqueVisitors", "set", "site-visit-visitors"],
  ["downloadClicks", "set", "download-click-events"],
  ["uniqueDownloaders", "set", "download-click-visitors"],
  ["downloadRedirects", "set", "download-redirects"],
  ["directDownloads", "counter", "download-direct"],
  ["appActiveInstalls", "set", "app-active"]
];
// Per day, current period only.
const DETAILS = [
  ["textsRead", "counter", "app-texts-read"],
  ["textsUnrecognised", "counter", "app-texts-unrecognised"],
  ["versions", "tally", "app-versions"],
  ["ages", "tally", "app-ages"],
  ["sources", "tally", "site-sources"],
  ["devices", "tally", "site-devices"],
  ["countries", "tally", "site-countries"],
  ["placements", "tally", "download-placements"]
];

function send(res, status, body) {
  res.statusCode = status;
  res.end(JSON.stringify(body));
}

function span(from, to) {
  const out = [];
  for (let d = from; d <= to; d = shiftDay(d, 1)) out.push(d);
  return out;
}

// Returns { from, to } or an error string.
function parseRange(query, today) {
  if (query.from || query.to) {
    const { from, to } = query;
    if (!dayKey(from || "") || !dayKey(to || "")) return "from_and_to_must_be_dates";
    if (from > to) return "from_after_to";
    if (to > today) return "to_in_future";
    if (!validEventDay(from)) return "from_too_old";
    if (span(from, to).length > MAX_SPAN) return "range_too_long";
    return { from, to };
  }
  const days = Number(query.days);
  if (!RANGES.includes(days)) return "days_must_be_1_7_30_or_90";
  return { from: shiftDay(today, -(days - 1)), to: today };
}

const merge = list => {
  const out = {};
  for (const tally of list) for (const [k, n] of Object.entries(tally || {})) out[k] = (out[k] || 0) + n;
  return out;
};
const nairobiDay = iso => new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(iso));
const ranked = (tally, key) => Object.entries(tally).sort((a, b) => b[1] - a[1]).map(([name, n]) => ({ name, [key]: n }));

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "private, no-store");
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  if (req.method !== "GET") return send(res, 405, { error: "method_not_allowed" });

  const claims = await verifySession(req);
  if (!claims) return send(res, 401, { error: "unauthorized" });
  if (!isAdmin(claims)) return send(res, 403, { error: "not_admin" });

  const today = todayNairobi();
  const range = parseRange(req.query || {}, today);
  if (typeof range === "string") return send(res, 400, { error: range });
  if (!configured()) return send(res, 503, { error: "storage_not_configured" });

  const current = span(range.from, range.to);
  const prevTo = shiftDay(range.from, -1);
  const previous = span(shiftDay(range.from, -current.length), prevTo).filter(validEventDay);
  const snapDays = [shiftDay(range.from, -1)].concat(current).filter(validEventDay);

  const reads = [];
  const at = {};
  const add = (name, list) => { at[name] = reads.length; reads.push(...list); };
  add("current", current.flatMap(day => FIELDS.map(([, op, kind]) => [op, kind, day])));
  add("details", current.flatMap(day => DETAILS.map(([, op, kind]) => [op, kind, day])));
  add("previous", previous.flatMap(day => FIELDS.map(([, op, kind]) => [op, kind, day])));
  add("snaps", snapDays.map(day => ["value", "github-apk-total", day]));
  add("health", [["last", "site"], ["last", "app"]]);

  let values, gh;
  try {
    [values, gh] = await Promise.all([readMany(reads), releases()]);
  } catch (_) {
    return send(res, 503, { error: "storage_unavailable" });
  }
  // Keep today's GitHub total fresh between the daily cron runs (best-effort).
  if (gh && range.to === today) setDaily("github-apk-total", today, gh.total).catch(() => {});

  const snap = {};
  snapDays.forEach((day, i) => { snap[day] = values[at.snaps + i]; });
  if (gh && range.to === today) snap[today] = gh.total;

  const rows = current.map((day, i) => {
    const row = { day };
    FIELDS.forEach(([name], j) => { row[name] = values[at.current + i * FIELDS.length + j]; });
    DETAILS.forEach(([name], j) => { row[name] = values[at.details + i * DETAILS.length + j]; });
    const before = snap[shiftDay(day, -1)], now = snap[day];
    row.apkDownloads = Number.isFinite(before) && Number.isFinite(now) ? Math.max(0, now - before) : null;
    row.newInstalls = (row.ages && row.ages.day) || 0;
    // Phones on Rill before 0.13.3 ping without a version.
    row.versionsUnknown = Math.max(0, row.appActiveInstalls - Object.values(row.versions || {}).reduce((s, n) => s + n, 0));
    return row;
  });
  const prevRows = previous.map((day, i) => {
    const row = { day };
    FIELDS.forEach(([name], j) => { row[name] = values[at.previous + i * FIELDS.length + j]; });
    return row;
  });
  const totals = list => Object.fromEntries(FIELDS.map(([name]) => [name, list.reduce((s, r) => s + r[name], 0)]));

  // Latest version breakdown: from the most recent day any opted-in phone was open.
  const latestVersions = [...rows].reverse().find(r => r.appActiveInstalls > 0);
  const latestRelease = gh && gh.releases[0];

  send(res, 200, {
    timezone: "Africa/Nairobi",
    today,
    trackingStart: TRACKING_START,
    from: range.from,
    to: range.to,
    days: rows.map(({ sources, devices, countries, placements, versions, ages, ...row }) => ({ ...row, versions })),
    previous: {
      from: previous[0] || null,
      to: prevTo,
      days: prevRows.length,
      // Only a fair comparison when tracking covered the whole earlier period.
      comparable: prevRows.length === current.length && previous[0] >= TRACKING_START,
      ...totals(prevRows)
    },
    sources: ranked(merge(rows.map(r => r.sources)), "visitors"),
    devices: ranked(merge(rows.map(r => r.devices)), "visitors"),
    countries: ranked(merge(rows.map(r => r.countries)), "visitors"),
    placements: ranked(merge(rows.map(r => r.placements)), "taps"),
    app: {
      versions: latestVersions ? {
        day: latestVersions.day,
        active: latestVersions.appActiveInstalls,
        unknown: latestVersions.versionsUnknown,
        list: ranked(latestVersions.versions, "installs")
      } : null,
      ages: merge(rows.map(r => r.ages)),
      textsRead: rows.reduce((s, r) => s + r.textsRead, 0),
      textsUnrecognised: rows.reduce((s, r) => s + r.textsUnrecognised, 0)
    },
    github: gh && {
      total: gh.total,
      // Downloads of the newest APK ≈ installs that auto-updated to it plus new downloads since it shipped.
      latest: latestRelease ? { tag: latestRelease.tag, published: latestRelease.published, day: nairobiDay(latestRelease.published), apk: latestRelease.apk } : null,
      releases: gh.releases.slice(0, 8),
      inRange: gh.releases.map(r => ({ ...r, day: nairobiDay(r.published) })).filter(r => r.day >= range.from && r.day <= range.to)
    },
    health: { lastSite: values[at.health], lastApp: values[at.health + 1], now: Date.now() }
  });
};
