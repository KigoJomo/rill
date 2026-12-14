// Rill's GitHub releases with APK download counts (which include the app's own
// auto-updates). Cached per function instance; best-effort.
const REPO_API = "https://api.github.com/repos/KigoJomo/rill/releases?per_page=100";
const TTL_MS = 10 * 60 * 1000;
let cache = null;

async function releases() {
  if (cache && Date.now() - cache.at < TTL_MS) return cache.value;
  try {
    const headers = { Accept: "application/vnd.github+json", "User-Agent": "rill-dashboard" };
    if (process.env.GITHUB_TOKEN) headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
    const r = await fetch(REPO_API, { headers, signal: AbortSignal.timeout(3000) });
    if (!r.ok) throw new Error("github unavailable");
    const list = (await r.json())
      .filter(rel => rel.published_at && !rel.draft)
      .map(rel => ({
        tag: rel.tag_name,
        published: rel.published_at,
        apk: (rel.assets || []).filter(a => /\.apk$/.test(a.name)).reduce((s, a) => s + a.download_count, 0)
      }));
    const value = { total: list.reduce((s, r) => s + r.apk, 0), releases: list };
    cache = { at: Date.now(), value };
    return value;
  } catch (_) {
    return cache ? cache.value : null;
  }
}

module.exports = { releases };
