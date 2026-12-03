import { test } from "node:test";
import assert from "node:assert/strict";
import worker, { SceneCache } from "./worker.mjs";
import { validateSceneStream } from "./scene.mjs";
import { memoryBudget } from "./testing/memory-budget.mjs";
import { exampleLines, library } from "../canvas/web/explainer/catalog.mjs";

const sample = exampleLines(library[0]);
const nativeFetch = globalThis.fetch;
const sse = content => "data: " + JSON.stringify({ choices: [{ delta: { content } }] }) + "\r\n\r\n";

function tokens(lines) {
  const body = lines.join("\n") + "\n";
  const bytes = Buffer.from(sse(body.slice(0, 17)) + sse(body.slice(17, 149)) + sse(body.slice(149)) + "data: [DONE]\r\n\r\n");
  return new ReadableStream({
    start(out) {
      for (let i = 0; i < bytes.length; i += 23) out.enqueue(bytes.subarray(i, i + 23));
      out.close();
    },
  });
}

function stores() {
  const objects = new Map();
  return {
    objects,
    idFromName: name => name,
    get(name) {
      if (!objects.has(name)) {
        const data = new Map();
        const scene = new SceneCache({ storage: {
          get: key => data.get(key),
          put: values => { for (const [key, value] of Object.entries(values)) data.set(key, value); },
          setAlarm: () => {},
          deleteAll: () => data.clear(),
        } });
        objects.set(name, { data, scene, fetch: (url, options) => scene.fetch(new Request(url, options)) });
      }
      return objects.get(name);
    },
  };
}

function request(path, body, token) {
  const headers = token ? { authorization: "Bearer " + token } : {};
  return new Request("https://agnoton.example/v1/" + path, { method: "POST", headers, body: JSON.stringify(body) });
}

test("lines paint progressively across UTF-8 and SSE boundaries; only complete books are cacheable", async () => {
  let saved;
  const article = { source: { label: "Test evidence", url: "https://en.wikipedia.org/wiki/Gravity" } };
  const stream = validateSceneStream(tokens(sample), article, async body => { saved = body; });
  const reader = stream.getReader();
  const first = new TextDecoder().decode((await reader.read()).value);
  assert.match(first, /Gravity bends the path/);
  assert.match(first, /Test evidence/);
  assert.equal(saved, undefined);
  for (;;) if ((await reader.read()).done) break;
  assert.match(saved, /"op":"end"\}\n$/);
  assert.equal(saved.split("\n").length, sample.length + 1);
  saved = undefined;
  for (const lines of [sample.slice(0, -1), [...sample.slice(0, 2), '{"op":"script"}'], [...sample.slice(0, 4), '{"op":"end"}']]) {
    await assert.rejects(new Response(validateSceneStream(tokens(lines), article, async body => { saved = body; })).text());
    assert.equal(saved, undefined);
  }
});

test("scene route authenticates, caps spend, rejects model links and shares only public articles", async t => {
  const primary = "https://primary.example/chat", backup = "https://backup.example/chat";
  const cache = stores();
  const env = {
    DEVICE_SIGNING_KEY: "test-scene-signing-value-with-32-characters",
    PRIMARY_URL: primary, PRIMARY_KEY: "fixture", PRIMARY_MODEL: "fixture",
    BACKUP_URL: backup, BACKUP_KEY: "fixture", BACKUP_MODEL: "fixture",
    DAILY_SPEND_MICROS: "14", MAX_REPLY_SPEND_MICROS: "0", SCENE_MAX_REPLY_SPEND_MICROS: "7",
    ALLOW_PAID: "true", SCENES: cache, BUDGET: memoryBudget(),
  };
  let publicLookups = 0, calls = 0;
  globalThis.fetch = async (url, options) => {
    if (url.origin === "https://en.wikipedia.org") {
      publicLookups++;
      return Response.json({ query: { pages: [{
        ns: 0, title: "Gravity", pageid: 12764, extract: "Mass attracts mass.", fullurl: "https://en.wikipedia.org/wiki/Gravity",
      }] } });
    }
    if (url.href === primary) return new Response(null, { status: 503 });
    if (url.href === backup) {
      calls++;
      const sent = JSON.parse(options.body);
      assert.equal(sent.max_tokens, 3600);
      assert.equal(sent.messages[0].role, "system");
      const changed = sample.map(line => {
        const op = JSON.parse(line);
        if (op.op === "scene") op.sources = [{ label: "invented", url: "https://unverified.example/" }];
        return JSON.stringify(op);
      });
      return new Response(tokens(changed), { headers: { "content-type": "text/event-stream" } });
    }
    return nativeFetch(url, options);
  };
  t.after(() => { globalThis.fetch = nativeFetch; });

  const publicInput = { topic: "Gravity", sharePublic: true };
  assert.equal((await worker.fetch(request("scene", publicInput), env)).status, 401);
  const { token } = await (await worker.fetch(request("session", {}), env)).json();
  const ask = input => worker.fetch(request("scene", input, token), env);
  const generated = await ask(publicInput);
  assert.equal(generated.headers.get("x-agnoton-provider"), "backup");
  assert.equal(generated.headers.get("x-agnoton-scene-cache"), "miss");
  const grounded = await generated.text();
  assert.doesNotMatch(grounded, /unverified/);
  assert.match(grounded, /Wikipedia/);
  const hit = await ask(publicInput);
  assert.equal(hit.headers.get("x-agnoton-scene-cache"), "hit");
  assert.equal(await hit.text(), grounded);
  assert.equal(calls, 1);

  const privateInput = { topic: "Information for a private course", sharePublic: false };
  const privateReply = await ask(privateInput);
  assert.equal(privateReply.status, 200);
  assert.doesNotMatch(await privateReply.text(), /Wikipedia|unverified/);
  assert.equal((await ask(privateInput)).status, 429);
  assert.equal(calls, 2);
  assert.equal(publicLookups, 2);
  assert.equal(cache.objects.size, 1);
  const object = cache.objects.values().next().value;
  object.data.set("expires", 0);
  assert.equal((await object.fetch("https://scene.internal/content")).status, 404);
  await object.scene.alarm();
  assert.equal(object.data.size, 0);
});
