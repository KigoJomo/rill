// Daily (vercel.json crons): store GitHub's cumulative APK download total for
// today, so the dashboard can show APK downloads per day. Idempotent: it only
// overwrites today's snapshot, so a stray call does no harm.
const { configured, setDaily, todayNairobi } = require("./_analytics-store");
const { releases } = require("./_github");

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const secret = process.env.CRON_SECRET;
  if (secret && (req.headers || {}).authorization !== `Bearer ${secret}`) { res.statusCode = 401; return res.end(); }
  if (!configured()) { res.statusCode = 503; return res.end(); }
  const gh = await releases();
  if (!gh) { res.statusCode = 502; return res.end(); }
  await setDaily("github-apk-total", todayNairobi(), gh.total);
  res.statusCode = 204; res.end();
};
