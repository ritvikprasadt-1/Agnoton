import { proxyCompletion, readCompletion } from "../spikes/gateway/worker.mjs";

import { lookupPublicTopic, readSceneRequest, validateSceneStream } from "./scene.mjs";
import { imageProvider, generateImage } from "./illustration.mjs";
import { scenePrompt } from "./prompts/scene-v1.mjs";

export { SceneCache } from "./scene.mjs";

const encoder = new TextEncoder();
const decoder = new TextDecoder();
const SESSION_TTL = 7 * 24 * 60 * 60;
const DAILY_ENERGY = 20;
const DAILY_IP_LIMIT = 80;
const DAILY_ISSUE_LIMIT = 20;
const DAILY_GLOBAL_LIMIT = 200;

function json(body, status = 200) {
  return Response.json(body, { status, headers: { "cache-control": "no-store" } });
}

function base64(bytes) {
  return btoa(String.fromCharCode(...bytes)).replaceAll("+", "-").replaceAll("/", "_").replace(/=+$/, "");
}

function fromBase64(text) {
  return Uint8Array.from(atob(text.replaceAll("-", "+").replaceAll("_", "/")), value => value.charCodeAt(0));
}

async function signingKey(secret) {
  return crypto.subtle.importKey("raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
}

async function tokenFor(key, now) {
  const expiresAt = now + SESSION_TTL;
  const payload = base64(encoder.encode(JSON.stringify({ id: crypto.randomUUID(), exp: expiresAt })));
  const signature = await crypto.subtle.sign("HMAC", key, encoder.encode(payload));
  return { token: payload + "." + base64(new Uint8Array(signature)), expiresAt };
}

async function deviceFromToken(key, header, now) {
  const packed = header?.match(/^Bearer ([A-Za-z0-9_-]{1,320})\.([A-Za-z0-9_-]{43})$/);
  if (!packed) return null;
  const [, body, signature] = packed;
  try {
    const valid = await crypto.subtle.verify("HMAC", key, fromBase64(signature), encoder.encode(body));
    if (!valid) return null;
    const claims = JSON.parse(decoder.decode(fromBase64(body)));
    if (!/^[0-9a-f-]{36}$/.test(claims.id) || !Number.isSafeInteger(claims.exp) || claims.exp <= now) return null;
    return claims.id;
  } catch {
    return null;
  }
}

function micros(value) {
  if (typeof value !== "string" || !/^\d{1,10}$/.test(value)) return null;
  return Number(value);
}

function providersReady(env, prefix = "") {
  return ["PRIMARY", "BACKUP"].every(provider =>
    ["URL", "KEY", "MODEL"].every(property => Boolean(env[prefix + provider + "_" + property])));
}

function config(env) {
  const dailySpend = micros(env.DAILY_SPEND_MICROS);
  const perReply = micros(env.MAX_REPLY_SPEND_MICROS);
  const sceneReply = micros(env.SCENE_MAX_REPLY_SPEND_MICROS);
  const allowPaid = env.ALLOW_PAID === "true";
  return {
    available: providersReady(env) && typeof env.DEVICE_SIGNING_KEY === "string" && env.DEVICE_SIGNING_KEY.length >= 32 &&
      Boolean(env.BUDGET) && dailySpend !== null && perReply !== null && perReply <= dailySpend && (allowPaid || perReply === 0),
    dailySpend,
    sceneCost: sceneReply !== null && sceneReply <= dailySpend && (allowPaid || sceneReply === 0) ? sceneReply : null,
    perReply,
    smart: providersReady(env, "SMART_"),
  };
}

function upstreams(env, smart) {
  if (!smart) return env;
  return Object.fromEntries(
    ["PRIMARY", "BACKUP"].flatMap(p => ["URL", "KEY", "MODEL"].map(k => [p + "_" + k, env["SMART_" + p + "_" + k]])),
  );
}

async function reserve(env, key, request, now, fields) {
  const day = new Date(now * 1000).toISOString().slice(0, 10);
  const client = request.headers.get("cf-connecting-ip") ?? "unknown";
  const hash = base64(new Uint8Array(await crypto.subtle.sign("HMAC", key, encoder.encode(day + "|" + client))));
  const budget = env.BUDGET.get(env.BUDGET.idFromName(day));
  const response = await budget.fetch("https://budget.internal/reserve", {
    method: "POST",
    body: JSON.stringify({ ip: hash, ...fields }),
  });
  if (!response.ok) throw new Error("Budget state unavailable");
  return response.json();
}

async function issue(request, env, key, now) {
  const allowance = await reserve(env, key, request, now, { kind: "session" });
  if (!allowance.ok) return json({ error: "Session limit reached for today." }, 429);
  return json(await tokenFor(key, now));
}

async function complete(request, env, key, now, settings) {
  const device = await deviceFromToken(key, request.headers.get("authorization"), now);
  if (!device) return json({ error: "A current device session is required." }, 401);
  const input = await readCompletion(request);
  if (!input) return json({ error: "Invalid messages." }, 400);

  const allowance = await reserve(env, key, request, now, {
    kind: "chat",
    device,
    cap: settings.dailySpend,
    cost: settings.perReply,
  });
  if (!allowance.ok) return json({ error: "Daily energy is used up." }, 429);

  const smart = input.model === "agnoton-smart" && settings.smart;
  const response = await proxyCompletion(input.messages, upstreams(env, smart));
  const headers = new Headers(response.headers);
  headers.set("cache-control", "no-store");
  headers.set("x-agnoton-tier", smart ? "smart" : "fast");
  headers.set("x-agnoton-energy-remaining", String(allowance.remaining));
  return new Response(response.body, { status: response.status, headers });
}

async function explain(request, env, key, now, settings) {
  const device = await deviceFromToken(key, request.headers.get("authorization"), now);
  if (!device) return json({ error: "A current device session is required." }, 401);
  if (settings.sceneCost === null) return json({ error: "Cloud explainers are still being configured." }, 503);
  const input = await readSceneRequest(request);
  if (!input) return json({ error: "Invalid explainer topic." }, 400);

  // The base reservation limits even requests for already generated public topics.
  const access = await reserve(env, key, request, now, { kind: "chat", device, cap: settings.dailySpend, cost: 0 });
  if (!access.ok) return json({ error: "Daily energy is used up." }, 429);
  const article = input.sharePublic ? await lookupPublicTopic(input.topic) : null;
  const cache = article && env.SCENES ? env.SCENES.get(env.SCENES.idFromName("v1:en:" + article.id)) : null;
  const cacheUrl = "https://scene.internal/content";
  const headers = {
    "content-type": "application/x-ndjson; charset=utf-8", "cache-control": "no-store",
    "x-agnoton-energy-remaining": String(access.remaining),
  };
  if (cache) {
    const cached = await cache.fetch(cacheUrl);
    if (cached.ok) return new Response(cached.body, { headers: { ...headers, "x-agnoton-scene-cache": "hit" } });
  }

  if (settings.sceneCost > 0) {
    const budget = await reserve(env, key, request, now, { kind: "scene-spend", cap: settings.dailySpend, cost: settings.sceneCost });
    if (!budget.ok) return json({ error: "The daily cloud spend limit is reached." }, 429);
  }

  const messages = [
    { role: "system", content: scenePrompt },
    { role: "user", content: JSON.stringify({
      topic: article?.title ?? input.topic, evidence: article?.evidence ?? null, ...(input.context ? { context: input.context } : {}),
    }) },
  ];
  const relay = await proxyCompletion(messages, upstreams(env, settings.smart), 3600);
  if (!relay.ok) return relay;
  const save = cache ? body => cache.fetch(cacheUrl, { method: "PUT", body }) : null;
  return new Response(validateSceneStream(relay.body, article, save), {
    headers: { ...headers, "x-agnoton-provider": relay.headers.get("x-agnoton-provider"), "x-agnoton-scene-cache": "miss" },
  });
}

async function illustrate(request, env, key, now, settings) {
  const device = await deviceFromToken(key, request.headers.get("authorization"), now);
  if (!device) return json({ error: "A current device session is required." }, 401);
  const url = imageProvider(env);
  const cost = micros(env.IMAGE_MAX_REPLY_SPEND_MICROS);
  if (!url || cost === null || cost > settings.dailySpend || (cost > 0 && env.ALLOW_PAID !== "true")) {
    return json({ error: "The image provider is unavailable." }, 503);
  }
  const input = await readSceneRequest(request);
  if (!input || input.sharePublic) return json({ error: "Invalid illustration request." }, 400);
  const reserved = await reserve(env, key, request, now, { kind: "image", device, cap: settings.dailySpend, cost });
  if (!reserved.ok) return json({ error: "Daily energy is used up." }, 429);
  const image = await generateImage(env, url, input.topic);
  return image ? json(image) : json({ error: "The image provider did not return a supported image." }, 502);
}

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname;
    const settings = config(env);
    if (path === "/v1/config" && request.method === "GET") {
      return json({ available: settings.available, dailyEnergy: DAILY_ENERGY, smart: settings.smart, scenes: settings.available && settings.sceneCost !== null });
    }
    if (!["/v1/session", "/v1/chat", "/v1/scene", "/v1/illustration"].includes(path)) return json({ error: "Route unavailable." }, 404);
    if (request.method !== "POST") return new Response(null, { status: 405, headers: { allow: "POST" } });
    if (!settings.available) return json({ error: "Gateway setup is pending." }, 503);

    try {
      const key = await signingKey(env.DEVICE_SIGNING_KEY);
      const now = Math.floor(Date.now() / 1000);
      if (path === "/v1/session") return await issue(request, env, key, now);
      if (path === "/v1/scene") return await explain(request, env, key, now, settings);
      if (path === "/v1/illustration") return await illustrate(request, env, key, now, settings);
      return await complete(request, env, key, now, settings);
    } catch {
      return json({ error: "Gateway temporarily unavailable." }, 503);
    }
  },
};

export class BudgetGate {
  constructor(state) {
    this.storage = state.storage;
  }

  async fetch(request) {
    const reservation = await request.json();
    if (reservation.kind === "session") {
      return json(await this.storage.transaction(async tx => {
        const key = "issue:" + reservation.ip;
        const count = (await tx.get(key)) ?? 0;
        if (count >= DAILY_ISSUE_LIMIT) return { ok: false };
        await tx.put(key, count + 1);
        return { ok: true };
      }));
    }

    const { device, ip, cap, cost } = reservation;
    if (reservation.kind === "scene-spend") {
      return json(await this.storage.transaction(async tx => {
        const spent = (await tx.get("spend")) ?? 0;
        if (spent + cost > cap) return { ok: false };
        await tx.put("spend", spent + cost);
        return { ok: true };
      }));
    }
    const deviceKey = "device:" + device;
    const ipKey = "ip:" + ip;
    const keys = ["total", "spend", deviceKey, ipKey];
    return json(await this.storage.transaction(async tx => {
      const values = await tx.get(keys);
      const count = values.get("total") ?? 0;
      const spent = values.get("spend") ?? 0;
      const deviceCount = values.get(deviceKey) ?? 0;
      const ipCount = values.get(ipKey) ?? 0;
      if (count >= DAILY_GLOBAL_LIMIT || deviceCount >= DAILY_ENERGY || ipCount >= DAILY_IP_LIMIT || spent + cost > cap) {
        return { ok: false };
      }
      await tx.put({ total: count + 1, spend: spent + cost, [deviceKey]: deviceCount + 1, [ipKey]: ipCount + 1 });
      return { ok: true, remaining: DAILY_ENERGY - deviceCount - 1 };
    }));
  }
}
