import assert from "node:assert/strict";
import { createServer } from "node:http";
import { after, before, beforeEach, test } from "node:test";
import worker from "./worker.mjs";

const HEAD = 'data: {"choices":[{"delta":{"role":"assistant"}}]}\r\n\r\n';
const FIRST = 'data: {"choices":[{"delta":{"content":"hello"}}]}\r\n\r\n';
const SECOND = 'data: {"choices":[{"delta":{"content":" there"}}]}\r\n\r\n';
const END = "data: [DONE]\r\n\r\n";

let primary;
let backup;
let primaryMode;
let primaryCalls;
let backupCalls;
let lastMessage;

function startFixture(name) {
  const server = createServer(async (req, res) => {
    const parts = [];
    for await (const part of req) parts.push(part);
    const body = Buffer.concat(parts).toString("utf8");
    lastMessage = body ? JSON.parse(body) : null;
    if (req.headers.authorization !== "Bearer fixture-" + name) {
      res.writeHead(401).end();
      return;
    }

    if (name === "primary") primaryCalls++;
    else backupCalls++;
    const mode = name === "primary" ? primaryMode : "normal";
    if (mode === "redirect" && req.url !== "/redirected") {
      res.writeHead(302, { location: "/redirected" }).end();
      return;
    }
    if (mode === "rate-limit" || mode === "invalid" || mode === "unavailable") {
      const status = { "rate-limit": 429, invalid: 400, unavailable: 503 }[mode];
      res.writeHead(status, status === 429 ? { "Retry-After": "30" } : {}).end();
      return;
    }

    res.writeHead(200, { "content-type": "text/event-stream" });
    res.write(HEAD);
    if (mode === "no-token") {
      res.end(END);
      return;
    }
    if (mode === "stall") return;
    res.write(FIRST.slice(0, 27));
    res.write(FIRST.slice(27));
    if (mode === "interrupt") {
      setTimeout(() => res.destroy(), 25);
      return;
    }
    setTimeout(() => res.end(SECOND + END), 30);
  });
  return new Promise(resolve => server.listen(0, "127.0.0.1", () => resolve(server)));
}

function request(body, token = "fixture-client") {
  return new Request("http://worker/v1/chat", {
    method: "POST",
    headers: { authorization: "Bearer " + token, "content-type": "application/json" },
    body: body ?? JSON.stringify({ messages: [{ role: "user", content: "Say hello" }], model: "ignored" }),
  });
}

function environment() {
  return {
    TEST_TOKEN: "fixture-client",
    PRIMARY_URL: "http://127.0.0.1:" + primary.address().port,
    PRIMARY_MODEL: "fixture-model-primary",
    PRIMARY_KEY: "fixture-primary",
    BACKUP_URL: "http://127.0.0.1:" + backup.address().port,
    BACKUP_MODEL: "fixture-model-backup",
    BACKUP_KEY: "fixture-backup",
  };
}

before(async () => {
  [primary, backup] = await Promise.all([startFixture("primary"), startFixture("backup")]);
});

beforeEach(() => {
  primaryCalls = 0;
  backupCalls = 0;
  primaryMode = "normal";
});

after(() => {
  for (const upstream of [primary, backup]) {
    upstream.closeAllConnections();
    upstream.close();
  }
});

test("streams the primary response and sends only the configured model and messages", async () => {
  const response = await worker.fetch(request(), environment());
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("x-agnoton-provider"), "primary");
  assert.equal(await response.text(), HEAD + FIRST + SECOND + END);
  assert.equal(primaryCalls, 1);
  assert.equal(backupCalls, 0);
  assert.deepEqual(lastMessage, {
    model: "fixture-model-primary",
    messages: [{ role: "user", content: "Say hello" }],
    stream: true,
    max_tokens: 128,
  });
});

for (const mode of ["rate-limit", "unavailable", "no-token"]) {
  test("fails over before sending a token when primary mode is " + mode, async () => {
    primaryMode = mode;
    const response = await worker.fetch(request(), environment());
    assert.equal(response.headers.get("x-agnoton-provider"), "backup");
    assert.equal(await response.text(), HEAD + FIRST + SECOND + END);
    assert.equal(primaryCalls, 1);
    assert.equal(backupCalls, 1);
  });
}

test("metadata alone does not prevent the first-token deadline from firing", async () => {
  primaryMode = "stall";
  const started = performance.now();
  const response = await worker.fetch(request(), environment());
  const firstTokenMs = Math.round(performance.now() - started);
  console.log("First backup token after primary stall in " + firstTokenMs + " ms");
  assert.ok(firstTokenMs >= 1_900 && firstTokenMs < 4_000);
  assert.equal(response.headers.get("x-agnoton-provider"), "backup");
  await response.text();
});

test("does not retry an invalid upstream request", async () => {
  primaryMode = "invalid";
  const response = await worker.fetch(request(), environment());
  assert.equal(response.status, 502);
  assert.equal(backupCalls, 0);
});

test("rejects upstream redirects without following them", async () => {
  primaryMode = "redirect";
  const response = await worker.fetch(request(), environment());
  assert.equal(response.status, 502);
  assert.equal(primaryCalls, 1);
  assert.equal(backupCalls, 0);
});

test("does not mix providers when streaming is interrupted after the first token", async () => {
  primaryMode = "interrupt";
  const response = await worker.fetch(request(), environment());
  assert.equal(response.headers.get("x-agnoton-provider"), "primary");
  await assert.rejects(response.text());
  assert.equal(backupCalls, 0);
});

test("returns a bounded error when neither upstream can complete", async () => {
  primaryMode = "unavailable";
  const env = { ...environment(), BACKUP_KEY: "fixture-wrong-key" };
  const response = await worker.fetch(request(), env);
  assert.equal(response.status, 502);
  assert.deepEqual(await response.json(), { error: "Completion unavailable" });
});

test("rejects invalid credentials, roles and oversized bodies without an upstream call", async () => {
  const env = environment();
  assert.equal((await worker.fetch(request(undefined, "incorrect"), env)).status, 401);
  assert.equal((await worker.fetch(request('{"messages":[{"role":"system","content":"test"}]}'), env)).status, 400);
  assert.equal((await worker.fetch(request(JSON.stringify({ messages: [{ role: "user", content: "a".repeat(40_000) }] })), env)).status, 400);
  assert.equal(primaryCalls, 0);
  assert.equal(backupCalls, 0);
});
