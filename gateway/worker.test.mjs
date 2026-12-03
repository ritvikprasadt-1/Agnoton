import { after, before, test } from "node:test";
import assert from "node:assert/strict";
import { createServer } from "node:http";
import worker from "./worker.mjs";
import { memoryBudget } from "./testing/memory-budget.mjs";

let providers;
let primaryStatus;


function fixture(name) {
  const server = createServer(async (request, response) => {
    for await (const _ of request) { /* Drain the fixture request. */ }
    if (name === "primary" && primaryStatus !== 200) return response.writeHead(primaryStatus).end();
    response.writeHead(200, { "content-type": "text/event-stream" });
    response.write("data: " + JSON.stringify({ choices: [{ delta: { content: name } }] }) + "\n\n");
    response.end("data: [DONE]\n\n");
  });
  return new Promise(resolve => server.listen(0, "127.0.0.1", () => resolve(server)));
}

before(async () => { providers = await Promise.all([fixture("primary"), fixture("backup")]); });
after(() => {
  for (const server of providers) {
    server.closeAllConnections();
    server.close();
  }
});

function environment(options = {}) {
  return {
    DEVICE_SIGNING_KEY: "fixture-signing-value-with-32-characters",
    PRIMARY_URL: "http://127.0.0.1:" + providers[0].address().port,
    PRIMARY_MODEL: "fixture-primary",
    PRIMARY_KEY: "fixture-primary",
    BACKUP_URL: "http://127.0.0.1:" + providers[1].address().port,
    BACKUP_MODEL: "fixture-backup",
    BACKUP_KEY: "fixture-backup",
    DAILY_SPEND_MICROS: "0",
    MAX_REPLY_SPEND_MICROS: "0",
    BUDGET: memoryBudget(),
    ...options,
  };
}

function post(path, body, token, ip = "203.0.113.10") {
  const headers = { "content-type": "application/json", "cf-connecting-ip": ip };
  if (token) headers.authorization = "Bearer " + token;
  return new Request("https://gateway.example/v1/" + path, { method: "POST", headers, body: JSON.stringify(body) });
}

const input = { messages: [{ role: "user", content: "Hello" }], model: "agnoton-fast" };

async function session(env, ip) {
  const response = await worker.fetch(post("session", {}, undefined, ip), env);
  assert.equal(response.status, 200);
  return (await response.json()).token;
}

test("provides configuration without exposing keys and fails closed without spend settings", async () => {
  const request = new Request("https://gateway.example/v1/config");
  const env = environment();
  const ready = await (await worker.fetch(request, env)).json();
  assert.deepEqual(ready, { available: true, dailyEnergy: 20, smart: false, scenes: false });
  delete env.MAX_REPLY_SPEND_MICROS;
  assert.equal((await worker.fetch(post("session", {}), env)).status, 503);
});

test("issues a signed session and streams via the backup after a retryable primary response", async () => {
  primaryStatus = 503;
  const env = environment();
  const token = await session(env);
  const tampered = (token.startsWith("e") ? "f" : "e") + token.slice(1);
  assert.equal((await worker.fetch(post("chat", input, tampered), env)).status, 401);
  const response = await worker.fetch(post("chat", { ...input, model: "agnoton-smart" }, token), env);
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("x-agnoton-provider"), "backup");
  assert.equal(response.headers.get("x-agnoton-tier"), "fast");
  assert.equal(response.headers.get("x-agnoton-energy-remaining"), "19");
  assert.match(await response.text(), /"content":"backup"[\s\S]+\[DONE\]/);
});

test("rejects session floods from one IP", async () => {
  const env = environment();
  const statuses = await Promise.all(Array.from({ length: 22 }, async () =>
    (await worker.fetch(post("session", {}), env)).status));
  assert.equal(statuses.filter(code => code === 200).length, 20);
  assert.equal(statuses.filter(code => code === 429).length, 2);
});

test("reserves worst-case spend before concurrent requests across two devices", async () => {
  primaryStatus = 200;
  const env = environment({ ALLOW_PAID: "true", DAILY_SPEND_MICROS: "10", MAX_REPLY_SPEND_MICROS: "4" });
  const one = await session(env);
  const two = await session(env, "203.0.113.11");
  const responses = await Promise.all([one, two, one, two].map(token => worker.fetch(post("chat", input, token), env)));
  assert.equal(responses.filter(response => response.status === 200).length, 2);
  assert.equal(responses.filter(response => response.status === 429).length, 2);
  await Promise.all(responses.map(response => response.text()));
});

test("enforces individual device energy and IP limits", async () => {
  primaryStatus = 200;
  const env = environment();
  const tokens = await Promise.all(Array.from({ length: 5 }, () => session(env)));
  for (const token of tokens.slice(0, 4)) {
    const responses = await Promise.all(Array.from({ length: 20 }, () => worker.fetch(post("chat", input, token), env)));
    assert.ok(responses.every(response => response.status === 200));
    await Promise.all(responses.map(response => response.text()));
    assert.equal((await worker.fetch(post("chat", input, token), env)).status, 429);
  }
  assert.equal((await worker.fetch(post("chat", input, tokens.at(-1)), env)).status, 429);
  const other = await worker.fetch(post("chat", input, tokens.at(-1), "203.0.113.11"), env);
  assert.equal(other.status, 200);
  await other.text();
});
