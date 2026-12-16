// Rill's GitHub releases with APK download counts (which include the app's own
// auto-updates). Cached per function instance; best-effort.
const repoApi = repo => `https://api.github.com/repos/KigoJomo/${repo}/releases?per_page=100`;
const TTL_MS = 10 * 60 * 1000;
let cache = null;

async function releases() {
  if (cache && Date.now() - cache.at < TTL_MS) return cache.value;
  try {
    const headers = { Accept: "application/vnd.github+json", "User-Agent": "rill-dashboard" };
    if (process.env.GITHUB_TOKEN) headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
    // Keep the original release dates and count both copies during migration.
    async function read(repo) {
      const r = await fetch(repoApi(repo), { headers, signal: AbortSignal.timeout(3000) });
      if (repo === "rill" && r.status === 404) return [];
      if (!r.ok) throw new Error("github unavailable");
      return r.json();
    }
    const [current, legacy] = await Promise.all([read("rill-releases"), read("rill")]);
    const byTag = new Map();
    for (const rel of [...current, ...legacy]) {
      if (!rel.published_at || rel.draft || rel.prerelease) continue;
      const tag = rel.tag_name;
      const item = byTag.get(tag) || { tag, published: rel.published_at, apk: 0 };
      if (rel.published_at < item.published) item.published = rel.published_at;
      for (const asset of rel.assets || []) if (asset.name.endsWith(".apk")) item.apk += asset.download_count;
      byTag.set(tag, item);
    }
    const list = [...byTag.values()].sort((a, b) => b.tag.localeCompare(a.tag, "en", { numeric: true }));
    const value = { total: list.reduce((s, r) => s + r.apk, 0), releases: list };
    cache = { at: Date.now(), value };
    return value;
  } catch (_) {
    return cache ? cache.value : null;
  }
}

module.exports = { releases };
