const MAX_IMAGE = 640_000;

export function imageProvider(env) {
  if (!env.IMAGE_PROVIDER_KEY || !env.IMAGE_PROVIDER_MODEL) return null;
  try {
    const url = new URL(env.IMAGE_PROVIDER_URL);
    return url.protocol === "https:" && !url.username && !url.password ? url : null;
  } catch { return null; }
}

export async function generateImage(env, url, brief) {
  const response = await fetch(url, {
    method: "POST", redirect: "error", signal: AbortSignal.timeout(24_000),
    headers: { authorization: "Bearer " + env.IMAGE_PROVIDER_KEY, "content-type": "application/json" },
    body: JSON.stringify({ model: env.IMAGE_PROVIDER_MODEL, n: 1, size: env.IMAGE_PROVIDER_SIZE ?? "512x512",
      prompt: "Original educational editorial illustration. Colourful, clear silhouette, no text or logos. " + brief }),
  });
  if (!response.ok || !response.body) return null;
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let content = "", length = 0;
  try {
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      length += value.byteLength;
      if (length > MAX_IMAGE + 8192) return null;
      content += decoder.decode(value, { stream: true });
    }
    const base64 = JSON.parse(content + decoder.decode())?.data?.[0]?.b64_json;
    if (typeof base64 !== "string" || base64.length > MAX_IMAGE || !/^[A-Za-z0-9+/]+={0,2}$/.test(base64)) return null;
    const mime = base64.startsWith("iVBORw0KGgo") ? "image/png" :
      base64.startsWith("/9j/") ? "image/jpeg" : null;
    return mime ? { mime, base64 } : null;
  } finally {
    void reader.cancel().catch(() => {});
  }
}
