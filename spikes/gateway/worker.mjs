const INPUT_BYTES = 32 * 1024;
const FIRST_TOKEN_BYTES = 64 * 1024;
const FIRST_TOKEN_MS = 2_000;

function provider(env, prefix) {
  const url = new URL(env[prefix + "_URL"]);
  const local = url.protocol === "http:" && ["127.0.0.1", "localhost"].includes(url.hostname);
  if (url.protocol !== "https:" && !local) throw new Error("Provider URL must use HTTPS");
  const key = env[prefix + "_KEY"];
  const model = env[prefix + "_MODEL"];
  if (!key || !model) throw new Error("Provider configuration is incomplete");
  return { url, key, model, name: prefix.toLowerCase() };
}

export async function readCompletion(request) {
  const reader = request.body?.getReader();
  if (!reader) return null;

  let bytes = 0;
  let text = "";
  const decoder = new TextDecoder();
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      bytes += value.byteLength;
      if (bytes > INPUT_BYTES) return null;
      text += decoder.decode(value, { stream: true });
    }
    const { messages, model } = JSON.parse(text + decoder.decode());
    if (!Array.isArray(messages) || messages.length === 0 || messages.length > 32) return null;
    if (!messages.every(message => ["user", "assistant"].includes(message?.role) &&
      typeof message.content === "string" && message.content.trim())) return null;
    return { model, messages: messages.map(({ role, content }) => ({ role, content })) };
  } catch {
    return null;
  } finally {
    void reader.cancel().catch(() => {});
  }
}

function hasContent(event) {
  const payload = event
    .split(/\r\n|\r|\n/)
    .filter(line => line.startsWith("data:"))
    .map(line => line.slice(5).trimStart())
    .join("\n");
  if (!payload) return false;
  if (payload === "[DONE]") throw new Error("Upstream ended before its first token");
  const chunk = JSON.parse(payload);
  if (chunk.error) throw new Error("Upstream returned a streaming error");
  return chunk.choices?.some(choice =>
    typeof choice.delta?.content === "string" && choice.delta.content.length > 0);
}

async function openProvider(upstream, messages, signal, maxTokens) {
  const response = await fetch(upstream.url, {
    method: "POST",
    redirect: "manual",
    headers: {
      authorization: "Bearer " + upstream.key,
      "content-type": "application/json",
    },
    body: JSON.stringify({ model: upstream.model, messages, stream: true, max_tokens: maxTokens }),
    signal,
  });

  if (!response.ok || !response.body || !/^text\/event-stream(?:\s*;|$)/i.test(response.headers.get("content-type") ?? "")) {
    void response.body?.cancel().catch(() => {});
    return {
      retryable: response.ok || response.status === 408 || response.status === 429 || response.status >= 500,
    };
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  const chunks = [];
  let pending = "";
  let bytes = 0;
  while (bytes < FIRST_TOKEN_BYTES) {
    const { value, done } = await reader.read();
    if (done) break;
    bytes += value.byteLength;
    if (bytes > FIRST_TOKEN_BYTES) break;
    chunks.push(value);
    pending += decoder.decode(value, { stream: true });

    const boundary = /\r\n\r\n|\n\n|\r\r/;
    for (let match; (match = boundary.exec(pending));) {
      const event = pending.slice(0, match.index);
      pending = pending.slice(match.index + match[0].length);
      if (hasContent(event)) return { reader, chunks };
    }
  }
  throw new Error("Upstream did not return a completion token within the initial byte budget");
}

async function waitForFirstToken(upstream, messages, controller, maxTokens) {
  let timer;
  try {
    return await Promise.race([
      new Promise((_, reject) => {
        timer = setTimeout(() => reject(new Error("First token timeout")), FIRST_TOKEN_MS);
      }),
      openProvider(upstream, messages, controller.signal, maxTokens),
    ]);
  } finally {
    clearTimeout(timer);
  }
}

function relay({ reader, chunks }, signalController) {
  let index = 0;
  return new ReadableStream({
    async pull(output) {
      if (index < chunks.length) {
        output.enqueue(chunks[index++]);
        return;
      }
      try {
        const { done, value } = await reader.read();
        if (done) output.close();
        else output.enqueue(value);
      } catch (error) {
        signalController.abort();
        output.error(error);
      }
    },
    cancel() {
      signalController.abort();
      return reader.cancel().catch(() => {});
    },
  });
}

export async function proxyCompletion(messages, env, maxTokens = 128) {
  let upstreams;
  try {
    upstreams = [provider(env, "PRIMARY"), provider(env, "BACKUP")];
  } catch {
    return Response.json({ error: "Configure both upstream providers" }, { status: 503 });
  }

  for (const upstream of upstreams) {
    const controller = new AbortController();
    try {
      const result = await waitForFirstToken(upstream, messages, controller, maxTokens);
      if (result.reader) {
        return new Response(relay(result, controller), {
          headers: {
            "content-type": "text/event-stream; charset=utf-8",
            "cache-control": "no-store",
            "x-agnoton-provider": upstream.name,
          },
        });
      }
      if (!result.retryable) {
        controller.abort();
        break;
      }
    } catch {
      // The client has received no bytes, so the backup can start a fresh completion.
    }
    controller.abort();
  }

  return Response.json({ error: "Completion unavailable" }, { status: 502 });
}

export default {
  async fetch(request, env) {
    if (new URL(request.url).pathname !== "/v1/chat") return new Response(null, { status: 404 });
    if (request.method !== "POST") return new Response(null, { status: 405, headers: { allow: "POST" } });
    if (!env.TEST_TOKEN || request.headers.get("authorization") !== "Bearer " + env.TEST_TOKEN) {
      return Response.json({ error: "Unauthorized" }, { status: 401 });
    }

    const completion = await readCompletion(request);
    if (!completion) return Response.json({ error: "Invalid messages" }, { status: 400 });
    return proxyCompletion(completion.messages, env);
  },
};
