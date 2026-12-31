// Browser installs share the Android updater's release resolver.
const { latestVersion, asset, releases } = require("./_releases");
const play = require("../play.json");
const { SITE_HOSTS, addUnique, increment, validEventDay } = require("./_analytics-store");

function shouldCountBrowserRedirect(req) {
  const headers = req.headers || {};
  const host = String(headers.host || "").split(":")[0].toLowerCase();
  const url = new URL(req.url || "/download", "https://rill.kigo.ke");
  const referrer = String(headers.referer || "");
  const ua = String(headers["user-agent"] || "").toLowerCase();
  const accept = String(headers.accept || "").toLowerCase();
  const purpose = `${headers.purpose || ""} ${headers["sec-purpose"] || ""}`.toLowerCase();
  const mode = String(headers["sec-fetch-mode"] || "").toLowerCase();
  const dest = String(headers["sec-fetch-dest"] || "").toLowerCase();
  if (req.method !== "GET" || !SITE_HOSTS.includes(host) || url.searchParams.get("rill_analytics") === "off") return false;
  try {
    const source = new URL(referrer);
    if (SITE_HOSTS.includes(source.hostname) && source.searchParams.get("rill_analytics") === "off") return false;
  } catch (_) {}
  if (!ua || /bot|crawler|spider|preview|prefetch|curl|wget|python|java\//.test(ua)) return false;
  if (/prefetch|prerender/.test(purpose) || (mode && mode !== "navigate") || (dest && dest !== "document")) return false;
  if (!accept.includes("text/html")) return false;
  return true;
}

module.exports = async (req, res) => {
  // The one-use redirect ID is an opaque random dedupe value; never send it as a referrer to GitHub.
  res.setHeader("Referrer-Policy", "no-referrer");
  // Count separately from the site-side button click. Tracking is best-effort:
  // missing storage must never break the release redirect.
  if (shouldCountBrowserRedirect(req)) {
    try {
      const redirectId = new URL(req.url || "/download", "https://rill.kigo.ke").searchParams.get("rill_redirect") || "";
      const day = new Intl.DateTimeFormat("en-CA", {
        timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit"
      }).format(new Date());
      if (!validEventDay(day)) throw new Error("bad day");
      // Site buttons carry a one-use ID; anything else is a shared link, QR code or bookmark.
      if (/^[a-f0-9]{32}$/.test(redirectId)) await addUnique("download-redirects", day, redirectId);
      else if (!redirectId) await increment("download-direct", day);
    } catch (_) {}
  }
  // Once Rill is on Google Play, everyone goes there except phones without it, which ask for the file.
  if (play.live && new URL(req.url || "/download", "https://rill.kigo.ke").searchParams.get("file") !== "apk") {
    res.setHeader("Cache-Control", "public, s-maxage=300");
    res.setHeader("Location", "https://play.google.com/store/apps/details?id=ke.kigo.rill");
    res.statusCode = 302;
    return res.end();
  }
  try {
    const version = await latestVersion();
    res.setHeader("Cache-Control", "public, s-maxage=300, stale-while-revalidate=3600");
    res.setHeader("Location", asset(version, "apk"));
    res.statusCode = 302;
  } catch (_) {
    // Fall back to the release page rather than a dead link.
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("Location", releases + "/latest");
    res.statusCode = 302;
  }
  res.end();
};
