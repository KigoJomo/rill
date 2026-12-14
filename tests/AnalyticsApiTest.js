const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const crypto = require("node:crypto");
const site = require("../site/api/analytics/site");
const appActive = require("../site/api/analytics/app-active");
const dashboard = require("../site/api/analytics-dashboard");
const download = require("../site/api/download");

const keys = new Map();
const counters = new Map();
const hashes = new Map();
const expiries = new Map();
const originalFetch = global.fetch;
const today = new Intl.DateTimeFormat("en-CA", {
  timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit"
}).format(new Date());

const signer = crypto.generateKeyPairSync("rsa", { modulusLength: 2048 });
function sessionToken(claims = {}, key = signer.privateKey) {
  const now = Math.floor(Date.now() / 1000);
  const enc = v => Buffer.from(JSON.stringify(v)).toString("base64url");
  const body = `${enc({ alg: "RS256", typ: "JWT", kid: "test" })}.${enc({ sub: "user_owner", azp: "https://rill.kigo.ke", metadata: { role: "dis_guy" }, iat: now, nbf: now, exp: now + 60, ...claims })}`;
  return `${body}.${crypto.sign("RSA-SHA256", Buffer.from(body), key).toString("base64url")}`;
}
const auth = claims => ({ authorization: `Bearer ${sessionToken(claims)}` });

function response() {
  return {
    headers: {}, statusCode: 200, body: "",
    setHeader(name, value) { this.headers[name.toLowerCase()] = value; },
    end(body = "") { this.body = body; }
  };
}

async function invoke(handler, req) {
  const res = response();
  await handler(req, res);
  return res;
}

before(() => {
  process.env.KV_REST_API_URL = "https://redis.test";
  process.env.KV_REST_API_TOKEN = "test-only";
  process.env.CLERK_JWT_KEY = signer.publicKey.export({ type: "spki", format: "pem" });
  global.fetch = async (url, options = {}) => {
    const parts = new URL(url).pathname.split("/").slice(1).map(decodeURIComponent);
    const [command, ...args] = parts;
    if (command === "EVAL" && args[0].includes("HINCRBY")) {
      const [, , key, field, expiry] = args;
      if (!hashes.has(key)) hashes.set(key, new Map());
      const h = hashes.get(key); h.set(field, (h.get(field) || 0) + 1); expiries.set(key, Number(expiry));
      return { ok: true, json: async () => ({ result: h.get(field) }) };
    }
    if (command === "EVAL" && args[0].includes("'INCR'")) {
      const [, , key, expiry] = args;
      counters.set(key, (counters.get(key) || 0) + 1); expiries.set(key, Number(expiry));
      return { ok: true, json: async () => ({ result: counters.get(key) }) };
    }
    if (command === "EVAL") {
      const numberOfKeys = Number(args[1]);
      const keyArgs = args.slice(2, 2 + numberOfKeys);
      const values = args.slice(2 + numberOfKeys);
      const add = (key, member) => {
        if (!keys.has(key)) keys.set(key, new Set());
        const set = keys.get(key); const wasNew = !set.has(member); set.add(member);
        return wasNew ? 1 : 0;
      };
      const expiry = Number(values[values.length - 1]);
      for (const key of keyArgs) expiries.set(key, expiry);
      const result = numberOfKeys === 1 ? add(keyArgs[0], values[0]) : [add(keyArgs[0], values[0]), add(keyArgs[1], values[1])];
      return { ok: true, json: async () => ({ result }) };
    }
    if (command === "pipeline") {
      const result = JSON.parse(options.body).map(([cmd, key]) => {
        if (cmd === "SCARD") return { result: (keys.get(key) || new Set()).size };
        if (cmd === "GET") return { result: counters.has(key) ? String(counters.get(key)) : null };
        if (cmd === "HGETALL") return { result: [...(hashes.get(key) || new Map())].flatMap(([f, n]) => [f, String(n)]) };
        throw new Error(`Unexpected pipeline command: ${cmd}`);
      });
      return { ok: true, json: async () => result };
    }
    if (command === "SCARD") return { ok: true, json: async () => ({ result: (keys.get(args[0]) || new Set()).size }) };
    throw new Error(`Unexpected Redis command: ${command}`);
  };
  const redisFetch = global.fetch;
  global.fetch = async (url, options) => {
    if (String(url).startsWith("https://redis.test/")) return redisFetch(url, options);
    return { ok: false, status: 302, headers: { get: name => name === "location" ? "https://github.com/KigoJomo/rill/releases/tag/v0.13.1" : null } };
  };
});

after(() => { global.fetch = originalFetch; });
beforeEach(() => { keys.clear(); expiries.clear(); counters.clear(); hashes.clear(); });

test("app foreground event retries deduplicate to one daily active install", async () => {
  const req = { method: "POST", body: { day: today, visitor: "a".repeat(32) } };
  assert.equal((await invoke(appActive, req)).statusCode, 204);
  assert.equal((await invoke(appActive, req)).statusCode, 204);
  const expectedExpiry = Math.floor(Date.parse(`${today}T00:00:00+03:00`) / 1000) + 400 * 24 * 60 * 60;
  assert.equal(expiries.get(`rill:analytics:v1:{${today}}:app-active`), expectedExpiry);
  const res = await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } });
  assert.equal(res.statusCode, 200);
  assert.equal(JSON.parse(res.body).days[0].appActiveInstalls, 1);
});

test("dashboard requires a valid Clerk session", async () => {
  const days = { days: "7" };
  assert.equal((await invoke(dashboard, { method: "GET", headers: {}, query: days })).statusCode, 401);
  assert.equal((await invoke(dashboard, { method: "GET", headers: { authorization: "Bearer dashboard-test" }, query: days })).statusCode, 401);
  assert.equal((await invoke(dashboard, { method: "GET", headers: auth({ exp: Math.floor(Date.now() / 1000) - 60 }), query: days })).statusCode, 401);
  assert.equal((await invoke(dashboard, { method: "GET", headers: auth({ azp: "https://evil.example" }), query: days })).statusCode, 401);
  const stranger = crypto.generateKeyPairSync("rsa", { modulusLength: 2048 }).privateKey;
  assert.equal((await invoke(dashboard, { method: "GET", headers: { authorization: `Bearer ${sessionToken({}, stranger)}` }, query: days })).statusCode, 401);
});

test("signed-in users without kigo.ke's admin role are refused", async () => {
  assert.equal((await invoke(dashboard, { method: "GET", headers: auth({ sub: "user_someone", metadata: {} }), query: { days: "7" } })).statusCode, 403);
  assert.equal((await invoke(dashboard, { method: "GET", headers: auth({ metadata: { role: "other_hooman" } }), query: { days: "7" } })).statusCode, 403);
  assert.equal((await invoke(dashboard, { method: "GET", headers: auth({ metadata: undefined, public_metadata: { role: "dis_guy" } }), query: { days: "7" } })).statusCode, 200);
});

test("traffic sources are tallied once per visitor per day", async () => {
  const visit = { day: today, visitor: "a".repeat(32), eventId: "1".repeat(32), event: "visit", source: "whatsapp" };
  await invoke(site, { method: "POST", body: visit });
  await invoke(site, { method: "POST", body: { ...visit, eventId: "2".repeat(32), source: "google.com" } }); // same visitor, later page
  await invoke(site, { method: "POST", body: { ...visit, visitor: "b".repeat(32), eventId: "3".repeat(32), source: undefined } });
  assert.equal((await invoke(site, { method: "POST", body: { ...visit, eventId: "4".repeat(32), source: "<script>" } })).statusCode, 400);
  const body = JSON.parse((await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "7" } })).body);
  assert.deepEqual(body.sources, [{ name: "whatsapp", visitors: 1 }, { name: "direct", visitors: 1 }]);
});

test("shared /download links and the second domain are counted", async () => {
  assert.equal((await invoke(download, browserDownloadRequest({}, "/download"))).statusCode, 302);
  assert.equal((await invoke(download, browserDownloadRequest({}, "/download"))).statusCode, 302);
  assert.equal((await invoke(download, browserDownloadRequest({ host: "rill.aqutte.co.ke" }))).statusCode, 302);
  assert.equal((await invoke(download, browserDownloadRequest({ host: "evil.example" }, "/download"))).statusCode, 302);
  assert.equal((await invoke(download, browserDownloadRequest({ "user-agent": "curl/8" }, "/download"))).statusCode, 302);
  const row = JSON.parse((await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } })).body).days[0];
  assert.equal(row.directDownloads, 2);
  assert.equal(row.downloadRedirects, 1);
});

test("dashboard returns the period and the one before it", async () => {
  const yesterday = new Date(`${today}T00:00:00.000Z`); yesterday.setUTCDate(yesterday.getUTCDate() - 1);
  await invoke(appActive, { method: "POST", body: { day: today, visitor: "a".repeat(32) } });
  await invoke(appActive, { method: "POST", body: { day: yesterday.toISOString().slice(0, 10), visitor: "b".repeat(32) } });
  const body = JSON.parse((await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } })).body);
  assert.equal(body.days.length, 1);
  assert.equal(body.days[0].appActiveInstalls, 1);
  assert.equal(body.previous.days, 1);
  assert.equal(body.previous.appActiveInstalls, 1);
  const month = JSON.parse((await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "90" } })).body);
  assert.equal(month.days.length, 90);
  assert.equal(month.days[89].day, today);
  assert.equal((await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "5" } })).statusCode, 400);
});

test("site visit and click totals deduplicate retries and report daily unique IDs", async () => {
  const first = { day: today, visitor: "a".repeat(32), eventId: "1".repeat(32), event: "visit" };
  assert.equal((await invoke(site, { method: "POST", body: first })).statusCode, 204);
  assert.equal((await invoke(site, { method: "POST", body: first })).statusCode, 204);
  assert.equal((await invoke(site, { method: "POST", body: { ...first, visitor: "b".repeat(32), eventId: "2".repeat(32) } })).statusCode, 204);
  const res = await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } });
  const row = JSON.parse(res.body).days[0];
  assert.equal(row.visits, 2);
  assert.equal(row.uniqueVisitors, 2);
  const click = { day: today, visitor: "a".repeat(32), eventId: "3".repeat(32), event: "download_click" };
  await invoke(site, { method: "POST", body: click });
  await invoke(site, { method: "POST", body: { ...click, eventId: "4".repeat(32) } });
  const afterClicks = await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } });
  const clickRow = JSON.parse(afterClicks.body).days[0];
  assert.equal(clickRow.downloadClicks, 2);
  assert.equal(clickRow.uniqueDownloaders, 1);
});

test("invalid and future dates are rejected", async () => {
  const future = new Date(`${today}T00:00:00.000Z`); future.setUTCDate(future.getUTCDate() + 1);
  const old = new Date(`${today}T00:00:00.000Z`); old.setUTCDate(old.getUTCDate() - 400);
  const recentOld = new Date(`${today}T00:00:00.000Z`); recentOld.setUTCDate(recentOld.getUTCDate() - 399);
  const validId = "a".repeat(32);
  assert.equal((await invoke(appActive, { method: "POST", body: { day: "2026-02-30", visitor: validId } })).statusCode, 400);
  assert.equal((await invoke(appActive, { method: "POST", body: { day: future.toISOString().slice(0, 10), visitor: validId } })).statusCode, 400);
  assert.equal((await invoke(appActive, { method: "POST", body: { day: old.toISOString().slice(0, 10), visitor: validId } })).statusCode, 400);
  const lateDay = recentOld.toISOString().slice(0, 10);
  assert.equal((await invoke(appActive, { method: "POST", body: { day: lateDay, visitor: validId } })).statusCode, 204);
  const expectedExpiry = Math.floor(Date.parse(`${lateDay}T00:00:00+03:00`) / 1000) + 400 * 24 * 60 * 60;
  assert.equal(expiries.get(`rill:analytics:v1:{${lateDay}}:app-active`), expectedExpiry);
});

function browserDownloadRequest(overrides = {}, url = "/download?rill_redirect=" + "b".repeat(32)) {
  return {
    method: "GET", url,
    headers: {
      host: "rill.kigo.ke", accept: "text/html,application/xhtml+xml",
      "user-agent": "Mozilla/5.0 Chrome/124.0.0.0 Safari/537.36",
      "sec-fetch-mode": "navigate", "sec-fetch-dest": "document", ...overrides
    }
  };
}

test("real browser /download redirects have a separate daily count", async () => {
  const request = browserDownloadRequest();
  const res = await invoke(download, request);
  assert.equal(res.statusCode, 302);
  assert.equal(res.headers["referrer-policy"], "no-referrer");
  assert.equal(res.headers.location, "https://github.com/KigoJomo/rill/releases/download/v0.13.1/rill-0.13.1.apk");
  assert.equal((await invoke(download, request)).statusCode, 302); // network retry keeps the same click ID
  assert.equal((await invoke(download, browserDownloadRequest({}, "/download?rill_redirect=" + "c".repeat(32)))).statusCode, 302);
  const stats = await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } });
  assert.equal(JSON.parse(stats.body).days[0].downloadRedirects, 2);
});

test("bots, prefetches and QA opt-outs are redirected but not counted", async () => {
  const requests = [
    browserDownloadRequest({ "user-agent": "Googlebot/2.1", "sec-fetch-mode": undefined, "sec-fetch-dest": undefined }),
    browserDownloadRequest({ purpose: "prefetch" }),
    browserDownloadRequest({ "sec-purpose": "prefetch" }),
    browserDownloadRequest({}),
    browserDownloadRequest({ referer: "https://rill.kigo.ke/?rill_analytics=off" })
  ];
  requests[3].url = "/download?rill_analytics=off";
  for (const req of requests) assert.equal((await invoke(download, req)).statusCode, 302);
  const stats = await invoke(dashboard, { method: "GET", headers: auth(), query: { days: "1" } });
  assert.equal(JSON.parse(stats.body).days[0].downloadRedirects, 0);
});

test("trusted modified and middle-click download activations are counted once each", async () => {
  const handlers = new Map(); const sent = []; let random = 0;
  const link = { href: "https://rill.kigo.ke/download" };
  const source = fs.readFileSync(require.resolve("../site/analytics.js"), "utf8");
  const context = {
    location: { hostname: "rill.kigo.ke", origin: "https://rill.kigo.ke", search: "", href: "https://rill.kigo.ke/" },
    navigator: { webdriver: false, userAgent: "Mozilla/5.0 Chrome/124.0.0.0 Safari/537.36" },
    document: {
      visibilityState: "visible",
      addEventListener(name, handler) { handlers.set(name, handler); },
      querySelectorAll() { return []; }
    },
    localStorage: { value: null, getItem() { return this.value; }, setItem(_key, value) { this.value = value; } },
    crypto: { getRandomValues(bytes) { for (let i = 0; i < bytes.length; i++) bytes[i] = ++random; return bytes; } },
    fetch: async (_url, options) => { sent.push(JSON.parse(options.body)); return { ok: true }; },
    setTimeout, URL, URLSearchParams, Uint8Array, Intl, Date
  };
  vm.runInNewContext(source, context);
  const target = { closest: () => link };
  handlers.get("click")({ type: "click", target, isTrusted: true, defaultPrevented: false, button: 0, ctrlKey: true, timeStamp: 10 });
  handlers.get("auxclick")({ type: "auxclick", target, isTrusted: true, defaultPrevented: false, button: 1, timeStamp: 20 });
  await new Promise(resolve => setTimeout(resolve, 0));
  const clicks = sent.filter(event => event.event === "download_click");
  assert.equal(clicks.length, 2);
  assert.notEqual(clicks[0].eventId, clicks[1].eventId);
  const redirects = new URL(link.href).searchParams.get("rill_redirect");
  assert.match(redirects, /^[a-f0-9]{32}$/);
});

function runSiteScript({ hostname = "rill.kigo.ke", search = "", referrer = "", visibilityState = "visible" } = {}) {
  const handlers = new Map(); const sent = []; let random = 0;
  const document = {
    visibilityState, referrer,
    addEventListener(name, handler) { handlers.set(name, handler); },
    removeEventListener(name) { handlers.delete(name); },
    querySelectorAll() { return []; }
  };
  vm.runInNewContext(fs.readFileSync(require.resolve("../site/analytics.js"), "utf8"), {
    location: { hostname, origin: `https://${hostname}`, search, href: `https://${hostname}/${search}` },
    navigator: { webdriver: false, userAgent: "Mozilla/5.0 Chrome/124.0.0.0 Safari/537.36" },
    document,
    localStorage: { value: null, getItem() { return this.value; }, setItem(_key, value) { this.value = value; } },
    crypto: { getRandomValues(bytes) { for (let i = 0; i < bytes.length; i++) bytes[i] = ++random; return bytes; } },
    fetch: async (_url, options) => { sent.push(JSON.parse(options.body)); return { ok: true }; },
    setTimeout, URL, URLSearchParams, Uint8Array, Intl, Date
  });
  return { sent, handlers, document };
}

test("site visits carry their traffic source", async () => {
  const cases = [
    [{ referrer: "https://www.google.com/search?q=rill" }, "google.com"],
    [{ referrer: "https://rill.kigo.ke/privacy" }, "direct"],
    [{ search: "?utm_source=WhatsApp" }, "whatsapp"],
    [{ hostname: "rill.aqutte.co.ke", referrer: "android-app://com.whatsapp/" }, "com.whatsapp"],
    [{}, "direct"]
  ];
  for (const [options, expected] of cases) {
    const { sent } = runSiteScript(options);
    await new Promise(resolve => setTimeout(resolve, 0));
    assert.equal(sent[0].source, expected, JSON.stringify(options));
  }
});

test("a page opened in a background tab counts once it is viewed", async () => {
  const { sent, handlers, document } = runSiteScript({ visibilityState: "hidden" });
  await new Promise(resolve => setTimeout(resolve, 0));
  assert.equal(sent.length, 0);
  document.visibilityState = "visible";
  handlers.get("visibilitychange")();
  await new Promise(resolve => setTimeout(resolve, 0));
  assert.equal(sent.filter(e => e.event === "visit").length, 1);
  assert.equal(handlers.has("visibilitychange"), false);
});

test("automated QA pages mark their download redirects as opted out", () => {
  const handlers = new Map(); const link = { href: "https://preview.vercel.app/download" };
  const context = {
    location: { hostname: "preview.vercel.app", origin: "https://preview.vercel.app", search: "", href: "https://preview.vercel.app/" },
    navigator: { webdriver: true, userAgent: "Mozilla/5.0 Chrome/124.0.0.0 Safari/537.36" },
    document: { visibilityState: "visible", addEventListener(name, handler) { handlers.set(name, handler); }, querySelectorAll() { return [link]; } },
    localStorage: { getItem() { return null; }, setItem() {} },
    crypto: { getRandomValues(bytes) { return bytes; } }, fetch() { throw new Error("QA analytics must be skipped"); },
    URL, URLSearchParams, Uint8Array, Intl, Date
  };
  vm.runInNewContext(fs.readFileSync(require.resolve("../site/analytics.js"), "utf8"), context);
  assert.equal(new URL(link.href).searchParams.get("rill_analytics"), "off");
});

test("redirect succeeds when analytics storage is unavailable", async () => {
  delete process.env.KV_REST_API_URL;
  const res = await invoke(download, browserDownloadRequest());
  process.env.KV_REST_API_URL = "https://redis.test";
  assert.equal(res.statusCode, 302);
  assert.equal(res.headers.location, "https://github.com/KigoJomo/rill/releases/download/v0.13.1/rill-0.13.1.apk");
});

test("redirect does not wait indefinitely for analytics storage", async () => {
  const normalFetch = global.fetch;
  global.fetch = (url, options) => {
    if (!String(url).startsWith("https://redis.test/")) return normalFetch(url, options);
    assert.ok(options.signal);
    return new Promise((_resolve, reject) => options.signal.addEventListener("abort", () => reject(options.signal.reason), { once: true }));
  };
  const started = Date.now();
  const keepAlive = setTimeout(() => {}, 2000);
  try {
    const res = await invoke(download, browserDownloadRequest());
    assert.ok(Date.now() - started < 2500);
    assert.equal(res.statusCode, 302);
    assert.equal(res.headers.location, "https://github.com/KigoJomo/rill/releases/download/v0.13.1/rill-0.13.1.apk");
  } finally { clearTimeout(keepAlive); global.fetch = normalFetch; }
});
