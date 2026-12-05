import { createServer } from "node:http";
import { Readable } from "node:stream";
import { exampleLines, library } from "../../canvas/web/explainer/catalog.mjs";
import worker from "../worker.mjs";
import { memoryBudget } from "./memory-budget.mjs";

const primary = createServer((request, response) => {
  request.resume();
  response.writeHead(503).end();
});
const backup = createServer(async (request, response) => {
  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  const { max_tokens } = JSON.parse(Buffer.concat(chunks));
  if (max_tokens > 128) {
    const lines = exampleLines(library[0]);
    const event = chunk => "data: " + JSON.stringify({ choices: [{ delta: { content: chunk.join("\n") + "\n" } }] }) + "\n\n";
    response.writeHead(200, { "content-type": "text/event-stream" });
    response.write(event(lines.slice(0, 2)));
    setTimeout(() => response.end(event(lines.slice(2)) + "data: [DONE]\n\n"), 350);
    return;
  }
  response.writeHead(200, { "content-type": "text/event-stream" });
  response.write('data: {"choices":[{"delta":{"content":"The backup "}}]}\n\n');
  setTimeout(() => {
    response.end('data: {"choices":[{"delta":{"content":"is streaming."}}]}\n\ndata: [DONE]\n\n');
  }, 250);
});

function bind(server, port) {
  return new Promise(resolve => server.listen(port, "127.0.0.1", resolve));
}

await Promise.all([bind(primary, 0), bind(backup, 0)]);

const env = {
  BUDGET: memoryBudget(),
  DEVICE_SIGNING_KEY: "android-fixture-key-only-used-in-ci",
  PRIMARY_URL: "http://127.0.0.1:" + primary.address().port,
  PRIMARY_KEY: "fixture-primary",
  PRIMARY_MODEL: "fixture-primary",
  BACKUP_URL: "http://127.0.0.1:" + backup.address().port,
  BACKUP_KEY: "fixture-backup",
  BACKUP_MODEL: "fixture-backup",
  DAILY_SPEND_MICROS: "0",
  MAX_REPLY_SPEND_MICROS: "0",
  SCENE_MAX_REPLY_SPEND_MICROS: "0",
};

const gateway = createServer(async (request, response) => {
  try {
    if (request.method === "GET" && request.url.startsWith("/research/")) {
      const path = new URL(request.url, "http://127.0.0.1").pathname;
      const data = path.endsWith("/search/page")
        ? { pages: [{ title: "Elon Musk", key: "Elon_Musk", description: "Industrialist" }] }
        : { title: "Elon Musk", extract: "Elon Musk leads Tesla and SpaceX." };
      console.log("GET", path, 200);
      response.writeHead(200, { "content-type": "application/json" }).end(JSON.stringify(data));
      return;
    }
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const result = await worker.fetch(
      new Request("http://127.0.0.1:8788" + request.url, {
        method: request.method,
        headers: request.headers,
        body: request.method === "POST" ? Buffer.concat(chunks) : undefined,
      }),
      env,
    );
    console.log(request.method, request.url, result.status, result.headers.get("x-agnoton-provider") ?? "");
    response.writeHead(result.status, Object.fromEntries(result.headers));
    if (result.body) Readable.fromWeb(result.body).on("error", () => response.destroy()).pipe(response);
    else response.end();
  } catch {
    response.writeHead(500).end();
  }
});

await bind(gateway, 8788);
console.log("Emulator fixture ready");
