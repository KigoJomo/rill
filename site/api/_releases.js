const releases = "https://github.com/KigoJomo/rill-releases/releases";
const validVersion = version => /^\d{1,8}\.\d{1,8}\.\d{1,8}$/.test(version);

async function latestVersion() {
  const r = await fetch(releases + "/latest", {
    method: "HEAD", redirect: "manual", signal: AbortSignal.timeout(6000)
  });
  const version = (r.headers.get("location") || "").split("/releases/tag/v").pop();
  if (r.status !== 302 || !validVersion(version)) throw new Error("Invalid release redirect");
  return version;
}

function asset(version, suffix) {
  return `${releases}/download/v${version}/rill-${version}.${suffix}`;
}

module.exports = { latestVersion, validVersion, asset, releases };
