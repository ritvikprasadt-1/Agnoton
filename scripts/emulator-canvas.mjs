import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { writeFile } from "node:fs/promises";
import { setTimeout as sleep } from "node:timers/promises";

const [app, evidence] = process.argv.slice(2);
async function until(check, description, timeoutMs = 15_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const value = await check();
    if (value) return value;
    await sleep(200);
  }
  throw new Error("Timed out: " + description);
}
const devtools = await until(async () => {
  try {
    const response = await fetch("http://127.0.0.1:9223/json/list", { signal: AbortSignal.timeout(1000) });
    return (await response.json()).find(tab => tab.url.includes("/assets/explainer/index.html"));
  } catch { return null; }
}, "canvas WebView");
const socket = new WebSocket(devtools.webSocketDebuggerUrl);
await new Promise((resolve, reject) => {
  socket.addEventListener("open", resolve, { once: true });
  socket.addEventListener("error", reject, { once: true });
});

const evaluate = expression => new Promise((resolve, reject) => {
  const id = ++sequence;
  const timer = setTimeout(() => {
    socket.removeEventListener("message", reply);
    reject(new Error("WebView evaluation timed out"));
  }, 5000);
  function reply(event) {
    const message = JSON.parse(event.data);
    if (message.id !== id) return;
    clearTimeout(timer);
    socket.removeEventListener("message", reply);
    if (message.error || message.result.exceptionDetails) reject(new Error(JSON.stringify(message.error ?? message.result.exceptionDetails)));
    else resolve(message.result.result.value);
  }
  socket.addEventListener("message", reply);
  socket.send(JSON.stringify({ id, method: "Runtime.evaluate", params: { expression, returnByValue: true } }));
});
let sequence = 0;
const host = event => evaluate("CanvasHost.request(" + JSON.stringify(JSON.stringify(event)) + ")");
const adb = (...args) => execFileSync("adb", args, { timeout: 10_000 });
const shareDirectory = "cache/canvas-exports";
const resumedActivity = () => adb("shell", "dumpsys", "activity", "activities").toString()
  .split("\n").find(line => line.includes("topResumedActivity")) ?? "";
const chooserVisible = () => /ChooserActivity|ResolverActivity/.test(resumedActivity());
async function closeChooser() {
  // The chooser can report itself resumed before Android accepts back input.
  for (let attempt = 0; attempt < 3 && chooserVisible(); attempt++) {
    await sleep(700);
    if (chooserVisible()) adb("shell", "input", "keyevent", "4");
    await sleep(750);
  }
  await until(() => resumedActivity().includes(app + "/com.agnoton.app.MainActivity"), "Agnoton resumed after sharing");
  await until(() => evaluate("document.visibilityState === 'visible' && !document.querySelector('#share').disabled"),
    "visible canvas after sharing");
}
try {
  await until(() => evaluate("!!window.CanvasHost"), "Canvas runtime");
  assert.equal(await evaluate("new URLSearchParams(location.search).get('motion')"), "default");
  assert.equal(await evaluate("matchMedia('(prefers-reduced-motion: reduce)').matches"), false,
    "the WebView must allow motion for the pulsar animation check");
  await until(() => evaluate("document.querySelector('#chapter')?.textContent === 'A lighthouse in space'"), "offline pulsar lesson");
  const angleExpression = "document.querySelector('[data-has-viewport] #threeLayer canvas')?.dataset.angle";
  const renderer = await until(() => evaluate(`(() => {
    const angle = ${angleExpression};
    if (angle !== undefined) return { angle };
    const hint = document.querySelector('#modelHint');
    if (!hint.hidden && hint.textContent.startsWith('3D is unavailable')) return { fallback: true };
    return null;
  })()`), "active 3D viewport or WebGL fallback", 25_000);
  if (!renderer.fallback) {
    await evaluate("document.querySelector('#play').click()");
    await until(() => evaluate(`(() => {
      const angle = ${angleExpression};
      return angle !== undefined && angle !== ${JSON.stringify(renderer.angle)};
    })()`), "3D model animation");
    console.log("Android WebView rendered an animated Three.js pulsar.");
  } else {
    console.log("Android WebView displayed the bundled 2D fallback for the pulsar.");
  }
  await writeFile(evidence + "/studio-pulsar.png", adb("exec-out", "screencap", "-p"));
  await host({ type: "topic", topic: "How satellites stay in orbit" });
  await until(() => evaluate("document.querySelector('#chapter')?.textContent === 'Gravity bends the path'"), "offline orbit lesson");
  await writeFile(evidence + "/play-canvas.png", adb("exec-out", "screencap", "-p"));
  assert.ok(await evaluate("document.querySelector('#content > g') !== null"));
  await evaluate("document.querySelector('#next').click()");
  assert.equal(await evaluate("document.querySelector('#position').textContent"), "2 / 3");
  await evaluate("document.querySelector('#prev').click()");


  await host({ type: "profile" });
  const profile = await until(async () => {
    const value = await evaluate("document.querySelector('#hint').textContent");
    return value.startsWith("Renderer ") ? value : null;
  }, "frame profile");
  await writeFile(evidence + "/android-canvas-profile.txt", profile + "\n");
  console.log(profile);

  await host({ type: "topic", topic: "Gateway fixture explainer", sharePublic: false });
  await until(() => evaluate("document.querySelector('#library').value === 'custom' && document.querySelector('#position').textContent === '1 / 3'"), "streamed scene");
  const final = await evaluate("document.querySelector('#chapter').textContent");
  assert.equal(final, "Gravity bends the path");
  console.log("Gateway fixture rendered three validated scenes through the backup provider.");

  for (const [format, signature] of [["SVG", "<svg"], ["PNG", "PNG"], ["PDF", "%PDF"], ["GIF", "GIF8"], ["MP4", "ftyp"]]) {
    await evaluate(`document.querySelector('#format').value = "${format}"; document.querySelector('#share').click()`);
    const filename = await until(() => {
      try {
        const outputs = adb("shell", "run-as", app, "ls", shareDirectory).toString().trim().split(/\s+/);
        return outputs.find(file => file.endsWith("." + format.toLowerCase()));
      } catch { return null; }
    }, format + " written on Android", ["GIF", "MP4"].includes(format) ? 40_000 : 15_000);
    await until(chooserVisible, format + " share sheet after the file is written");
    const file = await until(() => {
      const bytes = adb("exec-out", "run-as", app, "cat", shareDirectory + "/" + filename);
      return bytes.length > 50 && bytes.subarray(0, 18).includes(Buffer.from(signature)) ? bytes : null;
    }, format + " file signature");
    if (format === "MP4") {
      assert.ok(file.includes(Buffer.from("moov")), "MP4 is missing its finalized movie metadata");
    }
    await writeFile(evidence + "/canvas-export." + format.toLowerCase(), file);
    await closeChooser();
    console.log(format + " shared (" + file.length + " bytes)");
  }
} finally {
  socket.close();
}
