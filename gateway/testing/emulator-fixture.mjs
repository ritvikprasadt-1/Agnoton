import { createServer } from "node:http";
import { Readable } from "node:stream";
import worker from "../worker.mjs";
import { memoryBudget } from "./memory-budget.mjs";

const primary = createServer((request, response) => {
  request.resume();
  response.writeHead(503).end();
});
const backup = createServer((request, response) => {
  request.resume();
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
};

const gateway = createServer(async (request, response) => {
  try {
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
    if (result.body) Readable.fromWeb(result.body).pipe(response);
    else response.end();
  } catch {
    response.writeHead(500).end();
  }
});

await bind(gateway, 8788);
console.log("Emulator fixture ready");
