const { count, validEventDay } = require("./_analytics-store");

function authorized(req) {
  const token = process.env.RILL_ANALYTICS_TOKEN;
  return Boolean(token && req.headers.authorization === `Bearer ${token}`);
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  if (!authorized(req)) { res.statusCode = 401; return res.end(JSON.stringify({ error: "unauthorized" })); }
  if (req.method !== "GET") { res.statusCode = 405; return res.end(JSON.stringify({ error: "method_not_allowed" })); }
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
  const days = Number(req.query && req.query.days);
  if (![1, 7, 30].includes(days)) { res.statusCode = 400; return res.end(JSON.stringify({ error: "days_must_be_1_7_or_30" })); }
  const rows = [];
  for (let offset = days - 1; offset >= 0; offset--) {
    const date = new Date(`${today}T00:00:00.000Z`);
    date.setUTCDate(date.getUTCDate() - offset);
    const day = date.toISOString().slice(0, 10);
    if (!validEventDay(day)) continue;
    const [visits, uniqueVisitors, downloadClicks, uniqueDownloaders, downloadRedirects, appActiveInstalls] = await Promise.all([
      count("site-visit-events", day),
      count("site-visit-visitors", day),
      count("download-click-events", day),
      count("download-click-visitors", day),
      count("download-redirects", day),
      count("app-active", day)
    ]);
    rows.push({ day, visits, uniqueVisitors, downloadClicks, uniqueDownloaders, downloadRedirects, appActiveInstalls });
  }
  res.statusCode = 200; res.end(JSON.stringify({ timezone: "Africa/Nairobi", days: rows }));
};
