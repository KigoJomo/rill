// GET /download: send the browser straight to the latest signed APK.
// The version comes from the github.com/.../releases/latest redirect, the same way
// the app's updater finds it, so this never touches the rate-limited GitHub API.
// Asset names follow ./release: rill-<version>.apk under tag v<version>.
const REPO = "https://github.com/KigoJomo/rill";

module.exports = async (req, res) => {
  try {
    const r = await fetch(REPO + "/releases/latest", { method: "HEAD", redirect: "manual" });
    const tag = (r.headers.get("location") || "").match(/\/releases\/tag\/(v([\w.-]+))$/);
    if (!tag) throw new Error("no release tag in redirect");
    res.setHeader("Cache-Control", "public, s-maxage=300, stale-while-revalidate=3600");
    res.setHeader("Location", `${REPO}/releases/download/${tag[1]}/rill-${tag[2]}.apk`);
    res.statusCode = 302;
  } catch (_) {
    // Fall back to the release page rather than a dead link.
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("Location", REPO + "/releases/latest");
    res.statusCode = 302;
  }
  res.end();
};
