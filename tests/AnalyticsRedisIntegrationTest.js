// Runs the production analytics store against disposable Redis through a tiny
// local Upstash REST-compatible bridge. No network credentials or real data.
const { test } = require("node:test");
const assert = require("node:assert/strict");
const net = require("node:net");
const http = require("node:http");
const { addSiteEvent, addUnique, count, expiresAtNairobiDay, increment, readMany, setDaily, tally, touch } = require("../site/api/_analytics-store");

function parseResp(buffer, offset = 0) {
  if (offset >= buffer.length) return null;
  const type = buffer[offset];
  const lineEnd = buffer.indexOf("\r\n", offset);
  if (lineEnd < 0) return null;
  const line = buffer.toString("utf8", offset + 1, lineEnd);
  const next = lineEnd + 2;
  if (type === 43) return { value: line, next }; // + simple string
  if (type === 45) throw new Error(`Redis error: ${line}`); // - error
  if (type === 58) return { value: Number(line), next }; // : integer
  if (type === 36) { // $ bulk string
    const size = Number(line);
    if (size === -1) return { value: null, next };
    if (buffer.length < next + size + 2) return null;
    return { value: buffer.toString("utf8", next, next + size), next: next + size + 2 };
  }
  if (type === 42) { // * array
    const size = Number(line);
    const values = [];
    let cursor = next;
    for (let i = 0; i < size; i++) {
      const item = parseResp(buffer, cursor);
      if (!item) return null;
      values.push(item.value);
      cursor = item.next;
    }
    return { value: values, next: cursor };
  }
  throw new Error(`Unsupported Redis response byte: ${type}`);
}

function redisCommand(...parts) {
  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host: process.env.REDIS_HOST || "127.0.0.1", port: Number(process.env.REDIS_PORT || 6379) });
    let buffer = Buffer.alloc(0);
    socket.once("error", reject);
    socket.once("connect", () => {
      const chunks = [`*${parts.length}\r\n`];
      for (const part of parts) {
        const value = Buffer.from(String(part));
        chunks.push(`$${value.length}\r\n`, value, "\r\n");
      }
      socket.write(Buffer.concat(chunks.map(chunk => Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk))));
    });
    socket.on("data", data => {
      buffer = Buffer.concat([buffer, data]);
      try {
        const result = parseResp(buffer);
        if (result) { socket.end(); resolve(result.value); }
      } catch (error) { socket.destroy(); reject(error); }
    });
  });
}

test("analytics store Lua deduplicates real events and assigns Nairobi retention", async t => {
  const token = "disposable-ci-only";
  const bridge = http.createServer(async (req, res) => {
    if (req.headers.authorization !== `Bearer ${token}`) {
      res.writeHead(401).end(JSON.stringify({ error: "unauthorized" }));
      return;
    }
    try {
      if (req.method === "POST" && new URL(req.url, "http://127.0.0.1").pathname === "/pipeline") {
        let body = ""; for await (const chunk of req) body += chunk;
        const results = [];
        for (const command of JSON.parse(body)) results.push({ result: await redisCommand(...command) });
        res.writeHead(200, { "Content-Type": "application/json" }).end(JSON.stringify(results));
        return;
      }
      const args = new URL(req.url, "http://127.0.0.1").pathname.split("/").slice(1).map(decodeURIComponent);
      const result = await redisCommand(...args);
      res.writeHead(200, { "Content-Type": "application/json" }).end(JSON.stringify({ result }));
    } catch (error) {
      res.writeHead(500, { "Content-Type": "application/json" }).end(JSON.stringify({ error: error.message }));
    }
  });
  await new Promise(resolve => bridge.listen(0, "127.0.0.1", resolve));
  t.after(() => new Promise(resolve => bridge.close(resolve)));

  const address = bridge.address();
  process.env.KV_REST_API_URL = `http://127.0.0.1:${address.port}`;
  process.env.KV_REST_API_TOKEN = token;
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Africa/Nairobi", year: "numeric", month: "2-digit", day: "2-digit"
  }).formatToParts(new Date());
  const dateParts = Object.fromEntries(parts.map(part => [part.type, part.value]));
  const day = `${dateParts.year}-${dateParts.month}-${dateParts.day}`;
  const suffix = `${process.pid}-${Date.now()}`;
  const uniqueKind = `ci-unique-${suffix}`;
  const siteKind = `ci-site-${suffix}`;
  const eventKey = `rill:analytics:v1:{${day}}:${siteKind}-events`;
  const visitorKey = `rill:analytics:v1:{${day}}:${siteKind}-visitors`;
  const uniqueKey = `rill:analytics:v1:{${day}}:${uniqueKind}`;
  const counterKind = `ci-counter-${suffix}`, tallyKind = `ci-tally-${suffix}`;
  const counterKey = `rill:analytics:v1:{${day}}:${counterKind}`, tallyKey = `rill:analytics:v1:{${day}}:${tallyKind}`;
  const valueKind = `ci-value-${suffix}`, valueKey = `rill:analytics:v1:{${day}}:${valueKind}`;
  const lastSource = `ci-${suffix}`, lastKey = `rill:analytics:v1:last:${lastSource}`;

  try {
    assert.equal(await addUnique(uniqueKind, day, "same-id"), true);
    assert.equal(await addUnique(uniqueKind, day, "same-id"), false);
    assert.equal(await count(uniqueKind, day), 1);

    assert.deepEqual(await addSiteEvent(siteKind, day, "event-1", "visitor-1"), { eventAdded: true, visitorAdded: true });
    assert.deepEqual(await addSiteEvent(siteKind, day, "event-1", "visitor-1"), { eventAdded: false, visitorAdded: false });
    assert.deepEqual(await addSiteEvent(siteKind, day, "event-2", "visitor-1"), { eventAdded: true, visitorAdded: false });
    assert.equal(await count(`${siteKind}-events`, day), 2);
    assert.equal(await count(`${siteKind}-visitors`, day), 1);

    assert.equal(await increment(counterKind, day), 1);
    assert.equal(await increment(counterKind, day), 2);
    assert.equal(await tally(tallyKind, day, "whatsapp"), 1);
    assert.equal(await tally(tallyKind, day, "whatsapp"), 2);
    assert.equal(await tally(tallyKind, day, "direct"), 1);
    assert.deepEqual(await readMany([["set", `${siteKind}-visitors`, day], ["counter", counterKind, day], ["counter", `ci-missing-${suffix}`, day], ["tally", tallyKind, day]]),
      [1, 2, 0, { whatsapp: 2, direct: 1 }]);

    assert.equal(await increment(counterKind, day, 5), 7);
    await setDaily(valueKind, day, 412);
    await setDaily(valueKind, day, 415); // later snapshot replaces the earlier one
    await touch(lastSource);
    const [snapshot, missing, last] = await readMany([["value", valueKind, day], ["value", `ci-missing-${suffix}`, day], ["last", lastSource]]);
    assert.equal(Number(snapshot), 415);
    assert.equal(missing, null);
    assert.ok(Math.abs(Number(last) - Date.now()) < 60000);

    const expectedExpiry = expiresAtNairobiDay(day);
    for (const key of [eventKey, visitorKey, uniqueKey, counterKey, tallyKey, valueKey]) {
      const expiry = await redisCommand("EXPIRETIME", key);
      assert.equal(expiry, expectedExpiry, `${key} should expire at the store's exact Nairobi retention timestamp`);
    }
  } finally {
    await redisCommand("DEL", eventKey, visitorKey, uniqueKey, counterKey, tallyKey, valueKey, lastKey);
  }
});
