import { appendLine, createDocument, LIMITS } from "../canvas/web/explainer/dsl.mjs";

const MAX_BYTES = 96_000;
const TTL_MS = 7 * 24 * 60 * 60 * 1000;
const SSE_BOUNDARY = /\r\n\r\n|\n\n|\r\r/;

export async function readSceneRequest(request) {
  const reader = request.body?.getReader();
  if (!reader) return null;
  const decoder = new TextDecoder("utf-8", { fatal: true });
  let received = 0;
  let body = "";
  try {
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      received += value.byteLength;
      if (received > 2048) return null;
      body += decoder.decode(value, { stream: true });
    }
    const input = JSON.parse(body + decoder.decode());
    const topic = input?.topic?.trim();
    if (!topic || topic.length > 160 || typeof input.sharePublic !== "boolean") return null;
    const context = input.context ?? "";
    if (typeof context !== "string" || context.length > 160 || (context && input.sharePublic)) return null;
    return { topic, sharePublic: input.sharePublic, ...(context ? { context } : {}) };
  } catch {
    return null;
  } finally {
    void reader.cancel().catch(() => {});
  }
}

export async function lookupPublicTopic(topic) {
  const query = new URL("https://en.wikipedia.org/w/api.php");
  for (const [key, value] of Object.entries({
    action: "query", titles: topic, redirects: "1", prop: "extracts|info", inprop: "url",
    exintro: "1", explaintext: "1", exchars: "600", format: "json", formatversion: "2",
  })) query.searchParams.set(key, value);
  try {
    const response = await fetch(query, {
      headers: { "User-Agent": "Agnoton/0.2 (https://github.com/ritvikprasadt-1/Agnoton)" },
      redirect: "error",
      signal: AbortSignal.timeout(1300),
    });
    if (!response.ok) return null;
    const article = (await response.json())?.query?.pages?.[0];
    if (article?.ns !== 0 || !article.extract || !Number.isSafeInteger(article.pageid)) return null;
    const url = new URL(article.fullurl);
    if (url.origin !== "https://en.wikipedia.org" || !url.pathname.startsWith("/wiki/") || url.href.length > 256) return null;
    return { id: article.pageid, title: article.title, evidence: article.extract.slice(0, 600),
      source: { label: "Wikipedia · " + article.title.slice(0, 85), url: url.href } };
  } catch {
    return null;
  }
}

function completionDelta(event) {
  const payload = event.split(/\r\n|\r|\n/).filter(line => line.startsWith("data:")).map(line => line.slice(5).trimStart()).join("\n");
  if (!payload || payload === "[DONE]") return "";
  const parsed = JSON.parse(payload);
  if (parsed.error) throw new Error("Provider failed during generation");
  return parsed.choices?.[0]?.delta?.content ?? "";
}

export function validateSceneStream(upstream, article, save) {
  const reader = upstream.getReader();
  const encoder = new TextEncoder();
  const decoder = new TextDecoder("utf-8", { fatal: true });
  const model = createDocument();
  const lines = [];
  let pending = "";
  let events = "";
  let received = 0;
  let output = 0;
  let finish = false;
  const stop = setTimeout(() => { void reader.cancel().catch(() => {}); }, 30_000);
  function accept(line, controller) {
    if (!line.trim()) return;
    if (line.length > LIMITS.line || finish) throw new Error("Invalid line in explainer");
    const operation = JSON.parse(line);
    if (operation?.op === "scene") {
      delete operation.sources;
      if (article) operation.sources = [article.source];
    }
    const canonical = JSON.stringify(operation);
    appendLine(model, canonical);
    const chunk = encoder.encode(canonical + "\n");
    output += chunk.byteLength;
    if (output > MAX_BYTES) throw new Error("Explainer exceeds output budget");
    lines.push(canonical);
    finish = model.closed;
    if (!finish) controller.enqueue(chunk);
  }
  function consume(event, controller) {
    pending += completionDelta(event);
    let boundary;
    while ((boundary = pending.indexOf("\n")) >= 0) {
      accept(pending.slice(0, boundary), controller);
      pending = pending.slice(boundary + 1);
    }
    if (pending.length > LIMITS.line) throw new Error("Explainer line exceeds budget");
  }
  return new ReadableStream({
    async pull(controller) {
      try {
        const before = output;
        do {
          const { done, value } = await reader.read();
          if (done) {
            clearTimeout(stop);
            events += decoder.decode();
            if (events.trim()) consume(events, controller);
            accept(pending, controller);
            if (!model.closed || model.scenes.length < 3 || model.scenes.some(scene => !scene.narration.length)) {
              throw new Error("Explainer is incomplete");
            }
            if (save) await save(lines.join("\n") + "\n").catch(() => {});
            controller.enqueue(encoder.encode(lines.at(-1) + "\n"));
            controller.close();
            return;
          }
          received += value.byteLength;
          if (received > 512_000) throw new Error("Provider response exceeds budget");
          events += decoder.decode(value, { stream: true });
          for (let split; (split = SSE_BOUNDARY.exec(events));) {
            consume(events.slice(0, split.index), controller);
            events = events.slice(split.index + split[0].length);
          }
        } while (output === before || finish);
      } catch (error) {
        clearTimeout(stop);
        void reader.cancel().catch(() => {});
        controller.error(error);
      }
    },
    cancel() {
      clearTimeout(stop);
      return reader.cancel().catch(() => {});
    },
  });
}

export class SceneCache {
  constructor(state) {
    this.storage = state.storage;
  }

  async fetch(request) {
    if (request.method === "GET") {
      const expires = await this.storage.get("expires");
      if (!expires || expires <= Date.now()) return new Response(null, { status: 404 });
      return new Response(await this.storage.get("scene"));
    }
    if (request.method !== "PUT") return new Response(null, { status: 405 });
    const scene = await request.text();
    if (new TextEncoder().encode(scene).byteLength > MAX_BYTES) return new Response(null, { status: 413 });
    const expires = Date.now() + TTL_MS;
    await this.storage.put({ scene, expires });
    await this.storage.setAlarm(expires);
    return new Response(null, { status: 204 });
  }

  async alarm() {
    if ((await this.storage.get("expires")) <= Date.now()) await this.storage.deleteAll();
  }
}
