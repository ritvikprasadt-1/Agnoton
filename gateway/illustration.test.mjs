import assert from "node:assert/strict";
import { test } from "node:test";
import worker from "./worker.mjs";
import { memoryBudget } from "./testing/memory-budget.mjs";

const raster = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aCq0AAAAASUVORK5CYII=";

test("image generation requires signed consent and reserves provider budget", async t => {
  const env = {
    DEVICE_SIGNING_KEY: "illustration-test-signing-fixture-12345678",
    BUDGET: memoryBudget(), DAILY_SPEND_MICROS: "5", MAX_REPLY_SPEND_MICROS: "0", ALLOW_PAID: "true",
    PRIMARY_URL: "https://primary.invalid", PRIMARY_KEY: "fixture", PRIMARY_MODEL: "fixture",
    BACKUP_URL: "https://backup.invalid", BACKUP_KEY: "fixture", BACKUP_MODEL: "fixture",
    IMAGE_PROVIDER_URL: "https://image.invalid/v1/images/generations", IMAGE_PROVIDER_KEY: "fixture",
    IMAGE_PROVIDER_MODEL: "image-fixture", IMAGE_MAX_REPLY_SPEND_MICROS: "5",
  };
  const original = globalThis.fetch;
  t.after(() => { globalThis.fetch = original; });
  let calls = 0;
  globalThis.fetch = async (url, options) => {
    assert.equal(url.hostname, "image.invalid");
    assert.match(JSON.parse(options.body).prompt, /nebula/);
    calls++;
    return Response.json({ data: [{ b64_json: raster }] });
  };
  const request = (path, body, token) => worker.fetch(new Request("https://gateway.invalid/v1/" + path, {
    method: "POST", body: JSON.stringify(body), headers: token ? { authorization: "Bearer " + token } : {},
  }), env);
  assert.equal((await request("illustration", { topic:"nebula", sharePublic:false })).status, 401);
  const { token } = await (await request("session", {})).json();
  assert.equal((await request("illustration", { topic:"nebula", sharePublic:true }, token)).status, 400);
  const image = await request("illustration", { topic:"nebula", sharePublic:false }, token);
  assert.deepEqual(await image.json(), { mime:"image/png", base64:raster });
  assert.equal((await request("illustration", { topic:"nebula", sharePublic:false }, token)).status, 429);
  assert.equal(calls, 1);
});
