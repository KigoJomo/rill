// Android clients use this address across hosting changes. Pin all assets to
// the version returned by the initial check, even if a release lands mid-update.
const { latestVersion, validVersion, asset } = require("./_releases");

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "text/plain; charset=utf-8");
  const query = new URL(req.url, "https://rill.kigo.ke").searchParams;
  if (!query.has("version") && !query.has("file")) {
    try {
      const version = await latestVersion();
      res.setHeader("Cache-Control", "public, s-maxage=60");
      return res.end(version);
    } catch {
      res.statusCode = 503;
      return res.end("Update check unavailable");
    }
  }
  const version = query.get("version"), file = query.get("file");
  if (!validVersion(version) || !["apk", "apk.sha256", "notes.txt"].includes(file)) {
    res.statusCode = 400;
    return res.end("Invalid update request");
  }
  res.statusCode = 302;
  res.setHeader("Location", asset(version, file));
  res.end();
};
