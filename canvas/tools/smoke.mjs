import assert from "node:assert/strict";
import { chromium } from "playwright-core";
import { createServer } from "node:http";
import { createReadStream } from "node:fs";
import { mkdir, stat, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { allPrimitives } from "./fixtures.mjs";
import { library } from "../web/explainer/catalog.mjs";

const source = fileURLToPath(new URL("../web/explainer/", import.meta.url));
const bundled = fileURLToPath(new URL("../generated/explainer/", import.meta.url));
const evidence = resolve(process.argv[2] ?? "generated/evidence");
const mime = { mjs: "text/javascript", html: "text/html; charset=utf-8", css: "text/css", woff2: "font/woff2" };
const server = createServer(async (request, response) => {
  const asset = new URL(request.url, "http://localhost").pathname.slice(1);
  if (!/^[A-Za-z0-9./_-]+$/.test(asset) || asset.split("/").includes("..")) return response.writeHead(404).end();
  for (const root of [source, bundled]) {
    const file = resolve(root, asset);
    if (await stat(file).then(item => item.isFile(), () => false)) {
      response.setHeader("content-type", mime[asset.split(".").at(-1)] ?? "application/octet-stream");
      return createReadStream(file).pipe(response);
    }
  }
  response.writeHead(404).end();
});
await mkdir(evidence, { recursive: true });
await new Promise(resolve => server.listen(0, "127.0.0.1", resolve));
const url = "http://127.0.0.1:" + server.address().port;
const executablePath = process.env.CANVAS_CHROMIUM;
let browser;
try {
  browser = await chromium.launch({ executablePath, args: ["--no-sandbox", "--enable-unsafe-swiftshader"] });
  const page = await browser.newPage({ viewport: { width: 412, height: 880 }, isMobile: true, hasTouch: true });
  const errors = [], failed = [], outbound = [], consoleErrors = [];
  page.on("pageerror", error => errors.push(String(error)));
  page.on("console", message => { if (message.type() === "error") consoleErrors.push(message.text()); });
  page.on("requestfailed", request => failed.push(request.url()));
  page.on("request", request => { if (!request.url().startsWith(url) && !request.url().startsWith("blob:" + url)) outbound.push(request.url()); });
  await page.addInitScript(() => {
    window.events = [];
    window.Agnoton = { postMessage: raw => window.events.push(JSON.parse(raw)) };
  });
  await page.goto(url + "/index.html");
  const host = object => page.evaluate(object => window.CanvasHost.request(JSON.stringify(object)), object);
  const event = (type, format) => page.waitForFunction(([type, format]) =>
    window.events.some(item => item.type === type && (!format || item.format === format)), [type, format]);
  await event("ready");
  const timing = await page.evaluate(() => performance.now());
  await page.locator("#threeLayer canvas").waitFor({ timeout: 15000 });
  await page.screenshot({ path: evidence + "/pulsar-3d.png", fullPage: true });
  await page.locator("#libraryButton").click();
  await page.locator("#librarySearch").fill("satellites");
  await page.locator('[data-library-id="orbit"]').click();
  await page.locator("#content > g").waitFor();
  assert.ok(await page.locator("#content > g").evaluate(node => node.getBBox().width > 0));
  await page.screenshot({ path: evidence + "/gravity.png", fullPage: true });

  for (const item of library) {
    await page.locator("#library").selectOption(item.id, { force: true });
    for (const [index, [title, narration, kind]] of item.chapters.entries()) {
      await page.evaluate(() => window.CanvasHost.settled());
      assert.equal(await page.locator("#chapter").textContent(), title);
      assert.equal(await page.locator("#caption").textContent(), narration);
      assert.equal(await page.locator("#position").textContent(), (index + 1) + " / 3");
      assert.equal(await page.locator("#sources button").textContent(), item.source.label);
      const node = page.locator('[data-id="subject"]');
      assert.ok(await node.locator("*").count() > 0, title);
      if (kind === "math") {
        const formula = node.locator(".katex math");
        await formula.waitFor();
        assert.ok(await formula.evaluate(math => math.getBoundingClientRect().width > 0), title);
      }
      if (title === "The final balance") assert.equal(await node.locator("[data-computation]").textContent(), "Result: 115.7625");
      if (title === "Find the match") assert.equal(await node.locator("[data-computation]").textContent(), "x = 4");
      if (kind === "flowchart") assert.equal(await node.locator('svg[aria-roledescription="flowchart-v2"]').count(), 1, title);
      if (kind === "plot") assert.ok(await node.locator("path").count() >= 3, title);
      if (index < 2) await page.locator("#next").click();
    }
  }
  await host({ type: "begin", topic: "All primitives" });
  const primitives = allPrimitives();
  for (const line of primitives.slice(0, 2)) await host({ type: "line", line });
  assert.equal(await page.locator("#content > g").count(), 1, "paint before the stream ends");
  for (const line of primitives.slice(2)) await host({ type: "line", line });
  await page.evaluate(() => window.CanvasHost.settled());
  assert.equal(await page.locator("#content > g").count(), 42);
  assert.equal(await page.locator("#content > g:empty").count(), 0);
  assert.equal(await page.locator("#content [data-flow-connectors] path").count(), 4);
  await page.screenshot({ path: evidence + "/primitives.png", fullPage: true });

  await page.locator("#library").selectOption(library[0].id, { force: true });
  await page.locator("[data-id='subject']").press("Enter");
  await event("ask");
  await page.locator("#play").click();
  await event("speak");
  await host({ type: "range", start: 0, end: 5 });
  assert.ok(await page.locator("#caption mark").textContent());
  await page.locator("#play").click();
  await event("pause");
  await page.locator("#drawingControls > summary").click();
  await page.locator("#quiz").click();
  assert.match(await page.locator("#question").textContent(), /gravity bends the path/);
  await page.locator("#reveal").click();
  assert.equal(await page.locator("#question").textContent(), library[0].chapters[0][1]);
  await page.locator("#questionDialog button[value=close]").click();
  await page.locator("#note").click();
  await page.locator("#noteValue").fill("An orbit note");
  await page.locator("#noteDialog button[value=add]").click();
  await page.locator("#annotations text").waitFor();
  assert.equal(await page.locator("#annotations").textContent(), "An orbit note");
  await page.locator("#undo").click();
  assert.equal(await page.locator("#annotations").textContent(), "");
  const stage = await page.locator("#board").boundingBox();
  await page.locator("#draw").click();
  await page.mouse.move(stage.x + 30, stage.y + 30);
  await page.mouse.down();
  await page.mouse.move(stage.x + 120, stage.y + 80, { steps: 8 });
  await page.mouse.up();
  assert.equal(await page.locator("#vectors polyline").count(), 1);
  await page.locator("#undo").click();
  await page.locator("#draw").click();
  await page.locator("#rectTool").click();
  await page.mouse.move(stage.x + 40, stage.y + 32);
  await page.mouse.down();
  await page.mouse.move(stage.x + 90, stage.y + 68, { steps: 5 });
  await page.mouse.up();
  const box = page.locator("#vectors rect");
  const oldX = await box.getAttribute("x");
  await page.locator("#selectTool").click();
  await page.mouse.move(stage.x + 60, stage.y + 46);
  await page.mouse.down();
  await page.mouse.move(stage.x + 82, stage.y + 48, { steps: 5 });
  await page.mouse.up();
  assert.notEqual(await box.getAttribute("x"), oldX);
  await page.locator("#undo").click();
  assert.equal(await box.getAttribute("x"), oldX);
  await page.locator("#undo").click();
  await page.locator("#selectTool").click();

  for (const [format, signature] of [["PNG", "89504e47"], ["SVG", "3c737667"], ["PDF", "89504e47"], ["GIF", "47494638"]]) {
    await page.selectOption("#format", format);
    await page.locator("#share").click();
    const result = await (await event("export", format)).jsonValue();
    assert.equal(result, true);
    const payload = await page.evaluate(format => window.events.find(e => e.type === "export" && e.format === format).data, format);
    assert.equal(Buffer.from(payload, "base64").subarray(0, 4).toString("hex"), signature, format);
  }
  await page.selectOption("#format", "MP4");
  await page.locator("#share").click();
  await event("videoEnd");
  assert.equal(await page.evaluate(() => window.events.filter(e => e.type === "videoFrame").length), 24);
  await page.locator("#drawingControls > summary").click();

  await host({ type: "topic", topic: "What is a pulsar animated?", sharePublic: false });
  await page.locator("#threeLayer canvas").waitFor({ timeout: 15000 });
  const initialAngle = await page.locator("#threeLayer canvas").getAttribute("data-angle");
  await page.locator("#play").click();
  await page.waitForFunction(angle => document.querySelector("#threeLayer canvas")?.dataset.angle !== angle, initialAngle);
  await page.locator("#play").click();
  await page.locator("#rotateRight").click();
  await page.locator("#drawingControls > summary").click();
  await page.locator("#modelExport").click();
  await event("export", "GLB");
  const glb = await page.evaluate(() => window.events.find(e => e.format === "GLB").data);
  const buffer = Buffer.from(glb, "base64");
  assert.equal(buffer.toString("ascii", 0, 4), "glTF");
  assert.equal(buffer.readUInt32LE(8), buffer.length);
  await host({ type: "restore", lesson: "pulsar", chapter: 1, elapsed: 5400 });
  assert.equal(await page.locator("#chapter").textContent(), "Why Earth sees a pulse");
  assert.equal(await page.locator("#seek").inputValue(), "5400");
  await host({ type: "topic", topic: "How do black holes form?" });
  await page.locator("#threeLayer canvas").waitFor({ timeout: 15000 });
  await page.screenshot({ path: evidence + "/stellar-cutaway.png", fullPage: true });
  await host({ type: "topic", topic: "plot 1/x from -4 to 4" });
  await page.locator("#content [data-curve]").waitFor();
  const curve = await page.locator("#content [data-curve]").getAttribute("d");
  assert.ok((curve.match(/M/g) ?? []).length >= 2, curve);
  await page.screenshot({ path: evidence + "/function.png", fullPage: true });
  await page.locator("#library").selectOption(library[0].id, { force: true });

  await host({ type: "profile" });
  await event("profile");
  const profile = await page.evaluate(() => window.events.find(e => e.type === "profile"));
  assert.ok(profile.frames > 0 && Number.isFinite(Number(profile.p95)), JSON.stringify(profile));
  assert.deepEqual(errors, []);
  assert.deepEqual(consoleErrors, []);
  assert.deepEqual(failed, []);
  assert.deepEqual(outbound, []);
  // Exercise the production canvas at a compact phone width.
  await page.setViewportSize({ width: 320, height: 640 });
  await page.goto(url + "/index.html?book=1&theme=light");
  await event("ready");
  assert.ok(await page.locator("#boardEmpty").isVisible());
  assert.equal(await page.locator("#library option").count(), 0);
  await host({ type: "topic", topic: "Animate a 2.4 metre pendulum at 19 degrees" });
  const arm = page.locator("#content [data-pendulum]");
  const initial = await arm.getAttribute("transform");
  await page.locator("#play").click();
  await page.waitForFunction(value => document.querySelector("#content [data-pendulum]").getAttribute("transform") !== value, initial);
  await page.locator("#play").click();
  await page.screenshot({ path: evidence + "/new-pendulum.png" });
  await host({ type: "topic", topic: "Plot 1/x from -4 to 4" });
  assert.equal(await page.locator("#story article").count(), 3);
  assert.equal(await page.locator("#chapter").textContent(), "y = 1/x");
  await page.locator("#boardActions > summary").click();
  await page.locator("#toc").click();
  const panel = await page.locator("#chapterDialog").boundingBox();
  assert.ok(panel && panel.width <= 320 && panel.height > 100 && panel.y + panel.height <= 640, JSON.stringify(panel));
  await page.getByRole("button", { name: "A swing losing energy", exact: true }).click();
  await page.locator("#boardActions > summary").click();
  await page.locator("#drawingControls > summary").click();
  await page.locator("#note").click();
  await page.locator("#noteValue").fill("Pendulum note survives");
  await page.locator("#noteDialog button[value=add]").click();
  await page.waitForFunction(() => window.events.some(item =>
    item.type === "boardChanged" && item.snapshot.includes("Pendulum note survives")));
  const saved = await page.evaluate(() => window.events.findLast(item => item.type === "boardChanged").snapshot);
  await page.reload();
  await event("ready");
  await host({ type: "restoreBoard", snapshot: saved, page: 0, elapsed: 3500 });
  assert.equal(await page.locator("#story article").count(), 3);
  assert.equal(await page.locator("#annotations text").textContent(), "Pendulum note survives");
  assert.equal(await page.locator("#seek").inputValue(), "3500");
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth), 320);
  await page.screenshot({ path: evidence + "/restored-board.png", fullPage: true });
  assert.deepEqual(errors, []);
  assert.deepEqual(consoleErrors, []);
  assert.deepEqual(failed, []);
  assert.deepEqual(outbound, []);
  const report = { chromium: browser.version(), viewport: "412x880", scenes: 60, prompts: 20, primitives: 42,
    firstReadyMs: Math.round(timing), profile, consoleErrors, exports: "PNG, SVG, PDF input, GIF and 24 MP4 source frames" };
  await writeFile(evidence + "/chromium-profile.json", JSON.stringify(report, null, 2) + "\n");
  console.log(report);
} finally {
  await browser?.close();
  server.close();
}
