// Verifies a Clerk session token (RS256 JWT) without any npm dependency.
// The dashboard sends `Authorization: Bearer <Clerk.session.getToken()>`.
// Keys come from CLERK_JWT_KEY (PEM, networkless) or the instance's JWKS,
// whose address is encoded in the publishable key.
const crypto = require("node:crypto");

// kigo.ke's production Clerk instance; rill.kigo.ke shares it as a subdomain.
const DEFAULT_PUBLISHABLE_KEY = "pk_live_Y2xlcmsua2lnby5rZSQ";
const AUTHORIZED_PARTIES = ["https://rill.kigo.ke"];
const CLOCK_SKEW_SECONDS = 5;
const JWKS_TTL_MS = 60 * 60 * 1000;

let jwksCache = null;

function frontendApi() {
  const key = process.env.CLERK_PUBLISHABLE_KEY || DEFAULT_PUBLISHABLE_KEY;
  const encoded = key.split("_").slice(2).join("_");
  const host = Buffer.from(encoded, "base64").toString("utf8").replace(/\$$/, "");
  if (!/^[a-z0-9.-]+$/i.test(host)) throw new Error("bad publishable key");
  return `https://${host}`;
}

function b64urlJson(part) {
  return JSON.parse(Buffer.from(part, "base64url").toString("utf8"));
}

async function publicKeyFor(kid) {
  if (process.env.CLERK_JWT_KEY) return crypto.createPublicKey(process.env.CLERK_JWT_KEY.replace(/\\n/g, "\n"));
  const fresh = jwksCache && Date.now() - jwksCache.at < JWKS_TTL_MS;
  if (!fresh || !jwksCache.keys.some(k => k.kid === kid)) {
    const r = await fetch(`${frontendApi()}/.well-known/jwks.json`, { signal: AbortSignal.timeout(3000) });
    if (!r.ok) throw new Error("jwks unavailable");
    jwksCache = { at: Date.now(), keys: (await r.json()).keys || [] };
  }
  const jwk = jwksCache.keys.find(k => k.kid === kid);
  if (!jwk) throw new Error("unknown signing key");
  return crypto.createPublicKey({ key: jwk, format: "jwk" });
}

// Returns the verified claims, or null for any missing, malformed or invalid token.
async function verifySession(req) {
  const header = String((req.headers || {}).authorization || "");
  const token = header.startsWith("Bearer ") ? header.slice(7).trim() : "";
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  try {
    const head = b64urlJson(parts[0]);
    if (head.alg !== "RS256") return null;
    const key = await publicKeyFor(head.kid);
    const ok = crypto.verify("RSA-SHA256", Buffer.from(`${parts[0]}.${parts[1]}`), key, Buffer.from(parts[2], "base64url"));
    if (!ok) return null;
    const claims = b64urlJson(parts[1]);
    const now = Math.floor(Date.now() / 1000);
    if (typeof claims.exp !== "number" || claims.exp + CLOCK_SKEW_SECONDS < now) return null;
    if (typeof claims.nbf === "number" && claims.nbf - CLOCK_SKEW_SECONDS > now) return null;
    if (!process.env.CLERK_JWT_KEY && claims.iss !== frontendApi()) return null;
    if (claims.azp && !authorizedParties().includes(claims.azp)) return null;
    if (typeof claims.sub !== "string" || !claims.sub) return null;
    return claims;
  } catch (_) {
    return null;
  }
}

function authorizedParties() {
  const extra = (process.env.RILL_DASHBOARD_ORIGINS || "").split(",").map(s => s.trim()).filter(Boolean);
  return AUTHORIZED_PARTIES.concat(extra);
}

// Same rule as kigo.ke's own /dash: the instance puts the user's public
// metadata in the session token, and the site admin's role is "dis_guy".
// Anyone else who signs in with GitHub is refused.
const ADMIN_ROLE = "dis_guy";
function isAdmin(claims) {
  const c = claims || {};
  const role = c.role ?? c.metadata?.role ?? c.publicMetadata?.role ?? c.public_metadata?.role;
  return role === ADMIN_ROLE;
}

module.exports = { verifySession, isAdmin, frontendApi };
