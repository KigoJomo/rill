const PREFIX = "rill:analytics:v1:";
const RETENTION_SECONDS = 400 * 24 * 60 * 60;
const REQUEST_TIMEOUT_MS = 1200;
const ADD_ONE_SCRIPT = "local n=redis.call('SADD',KEYS[1],ARGV[1]); redis.call('EXPIREAT',KEYS[1],ARGV[2]); return n";
const ADD_SITE_SCRIPT = "local e=redis.call('SADD',KEYS[1],ARGV[1]); redis.call('EXPIREAT',KEYS[1],ARGV[3]); local v=redis.call('SADD',KEYS[2],ARGV[2]); redis.call('EXPIREAT',KEYS[2],ARGV[3]); return {e,v}";

function keyFor(kind, day) {
  // The shared Redis hash tag keeps the two-key site EVAL on one cluster slot.
  return `${PREFIX}{${day}}:${kind}`;
}

function store() {
  const base = process.env.KV_REST_API_URL || process.env.UPSTASH_REDIS_REST_URL;
  const token = process.env.KV_REST_API_TOKEN || process.env.UPSTASH_REDIS_REST_TOKEN;
  if (!base || !token) throw new Error("analytics storage is not configured");
  return { base: base.replace(/\/+$/, ""), token };
}

async function command(...parts) {
  const { base, token } = store();
  const path = parts.map(x => encodeURIComponent(String(x))).join("/");
  const response = await fetch(`${base}/${path}`, {
    headers: { Authorization: `Bearer ${token}` },
    cache: "no-store",
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS)
  });
  if (!response.ok) throw new Error("analytics storage request failed");
  const result = await response.json();
  if (result.error) throw new Error("analytics storage command failed");
  return result.result;
}

function dayKey(date) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return false;
  const parsed = new Date(`${date}T00:00:00.000Z`);
  return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0, 10) === date;
}

function todayNairobi() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit"
  }).formatToParts(new Date());
  const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
  return `${values.year}-${values.month}-${values.day}`;
}

function validEventDay(day) {
  if (typeof day !== "string" || !dayKey(day) || day > todayNairobi()) return false;
  const oldest = new Date(`${todayNairobi()}T00:00:00.000Z`);
  oldest.setUTCDate(oldest.getUTCDate() - 399);
  return day >= oldest.toISOString().slice(0, 10);
}

function expiresAtNairobiDay(day) {
  return Math.floor(Date.parse(`${day}T00:00:00+03:00`) / 1000) + RETENTION_SECONDS;
}

async function addUnique(kind, day, id) {
  const key = keyFor(kind, day);
  const added = await command("EVAL", ADD_ONE_SCRIPT, 1, key, id, expiresAtNairobiDay(day));
  return added === 1;
}

async function addSiteEvent(kind, day, eventId, visitor) {
  const expiry = expiresAtNairobiDay(day);
  const results = await command("EVAL", ADD_SITE_SCRIPT, 2,
    keyFor(`${kind}-events`, day), keyFor(`${kind}-visitors`, day),
    eventId, visitor, expiry);
  return { eventAdded: results[0] === 1, visitorAdded: results[1] === 1 };
}

async function count(kind, day) {
  return Number(await command("SCARD", keyFor(kind, day))) || 0;
}

// Many SCARDs in one round trip (Upstash REST pipeline). Returns numbers in order.
async function countMany(pairs) {
  if (!pairs.length) return [];
  const { base, token } = store();
  const response = await fetch(`${base}/pipeline`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify(pairs.map(([kind, day]) => ["SCARD", keyFor(kind, day)])),
    cache: "no-store",
    signal: AbortSignal.timeout(4000)
  });
  if (!response.ok) throw new Error("analytics storage request failed");
  const results = await response.json();
  if (!Array.isArray(results) || results.some(r => r && r.error)) throw new Error("analytics storage command failed");
  return results.map(r => Number(r && r.result) || 0);
}

function configured() {
  return Boolean((process.env.KV_REST_API_URL || process.env.UPSTASH_REDIS_REST_URL) && (process.env.KV_REST_API_TOKEN || process.env.UPSTASH_REDIS_REST_TOKEN));
}

module.exports = { addSiteEvent, addUnique, configured, count, countMany, expiresAtNairobiDay, todayNairobi, validEventDay };
