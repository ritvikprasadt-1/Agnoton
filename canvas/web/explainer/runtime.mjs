import { appendLine, BOARD, createDocument, frame, parseDocument } from "./dsl.mjs";
import { exampleLines, library } from "./catalog.mjs";
import { COLOR, el, paint } from "./primitives.mjs";
import { gif } from "./vendor.mjs";

const get = id => document.getElementById(id);
const board = get("board"), content = get("content"), annotationLayer = get("annotations");
const chooser = get("library"), caption = get("caption"), hint = get("hint"), seek = get("seek");
const controls = Object.fromEntries(["prev", "next", "play", "rate", "draw", "sketch", "undo", "share"].map(id => [id, get(id)]));
const articles = new Map(library.map(item => [item.id, item]));
const queries = new URLSearchParams(location.search);
const reduceMotion = queries.get("motion") === "reduce" || matchMedia("(prefers-reduced-motion: reduce)").matches;
const labels = new Map();
let book = createDocument(), index = 0, elapsed = 0, last = 0, ticking = false, rate = 1;
let activeSpeech = null, activeCamera = null, drawings = new Map(), sketch = false, drawing = false, busy = false;
let pending = [], plotted = new Map(), exportSequence = 0;
let view = { x: 0, y: 0, zoom: 1 };
let track, streamId = 0;

function post(type, value = {}) {
  if (!window.Agnoton) return false;
  window.Agnoton.postMessage(JSON.stringify({ type, ...value }));
  return true;
}

function status(message) { hint.textContent = message; }
function scene() { return book.scenes[index]; }

for (const item of library) {
  const option = document.createElement("option");
  option.value = item.id;
  option.textContent = item.title;
  chooser.append(option);
}

function customOption(title) {
  const old = chooser.querySelector('option[value="custom"]');
  if (old) old.remove();
  const option = document.createElement("option");
  option.value = "custom";
  option.textContent = title;
  chooser.prepend(option);
  chooser.value = "custom";
}

function selectSource(scene) {
  get("sources").replaceChildren(...scene.sources.map(source => {
    const button = document.createElement("button");
    button.textContent = source.label;
    button.onclick = () => {
      if (!post("source", { url: source.url })) window.open(source.url, "_blank", "noopener,noreferrer");
    };
    return button;
  }));
}

function addNode(node) {
  const old = plotted.get(node.id);
  if (old?.model === node) return;
  const group = old?.group ?? el("g", { "data-id": node.id, role: "button", tabindex: 0 });
  group.replaceChildren();
  const description = node.label || (node.data?.formula ?? node.data?.labels?.join(", ") ?? node.kind);
  labels.set(node.id, description);
  group.setAttribute("aria-label", description);
  if (!old) content.append(group);
  const work = paint(group, node, sketch);
  const item = { model: node, group, orbiter: group.querySelector("[data-orbiter]") };
  plotted.set(node.id, item);
  pending.push(work);
}

function appliedFrame(time) {
  const current = scene();
  if (!current) return null;
  const position = frame(current, reduceMotion ? current.durationMs : time);
  const focusedId = ticking ? frameSpeech(time)?.highlight : undefined;
  for (const { model, group, orbiter } of plotted.values()) {
    const values = position.values.get(model.id) || {};
    const x = values.x ?? model.x, y = values.y ?? model.y, angle = values.rotation ?? model.rotation ?? 0;
    const opacity = values.opacity ?? model.opacity ?? 1;
    const transform = "translate(" + x + " " + y + ") rotate(" + angle + " " + model.w / 2 + " " + model.h / 2 + ")";
    if (group.getAttribute("transform") !== transform) group.setAttribute("transform", transform);
    if (group.getAttribute("opacity") !== String(opacity)) group.setAttribute("opacity", opacity);
    if (orbiter && !reduceMotion) orbiter.setAttribute("transform", "rotate(" + (time / 80) + " " + orbiter.dataset.orbiter + ")");
    const highlighted = focusedId === model.id;
    if (group.dataset.highlight !== String(highlighted)) group.dataset.highlight = highlighted;
  }
  if (position.camera && position.camera !== activeCamera) {
    activeCamera = position.camera;
    view = { x: position.camera.x, y: position.camera.y, zoom: position.camera.zoom };
    updateView();
  }
  return position;
}

function frameSpeech(time) {
  return scene()?.narration.find(segment => time >= segment.at && time < segment.at + segment.durationMs);
}

function syncCaption(time, speak = false) {
  const segment = frameSpeech(time);
  if (segment === activeSpeech) return;
  activeSpeech = segment;
  const visible = segment ?? scene()?.narration.findLast(item => item.at <= time);
  caption.textContent = visible?.text ?? "";
  if (speak && segment) post("speak", { text: segment.text, rate });
  else if (speak) post("pause");
}

function updateView() {
  board.setAttribute("viewBox", [view.x, view.y, BOARD.width / view.zoom, BOARD.height / view.zoom].join(" "));
}

function renderScene() {
  const current = scene();
  if (!current) return;
  plotted = new Map(); labels.clear(); pending = [];
  content.replaceChildren(); annotationLayer.replaceChildren();
  for (const node of current.nodes.values()) addNode(node);
  for (const item of drawings.get(current.id) ?? []) annotationLayer.append(item);
  get("chapter").textContent = current.title;
  get("position").textContent = (index + 1) + " / " + book.scenes.length;
  seek.max = current.durationMs;
  controls.prev.disabled = index === 0;
  controls.next.disabled = index + 1 >= book.scenes.length;
  selectSource(current);
  view = { x: 0, y: 0, zoom: 1 };
  activeSpeech = null; activeCamera = null;
  syncCaption(elapsed);
  appliedFrame(elapsed);
  updateView();
}

function pause() {
  if (ticking) post("pause");
  ticking = false; last = 0;
  controls.play.textContent = "Play";
}

function show(number, keepPlaying = false) {
  if (!book.scenes[number]) return;
  pause();
  index = number; elapsed = 0; seek.value = "0";
  renderScene();
  if (keepPlaying) play();
}

function play() {
  if (!scene() || ticking || busy) return;
  if (elapsed >= scene().durationMs) elapsed = 0;
  ticking = true; last = 0; activeSpeech = null;
  controls.play.textContent = "Pause";
  syncCaption(elapsed, true);
  requestAnimationFrame(tick);
}

function tick(now) {
  if (!ticking) return;
  elapsed = Math.min(scene().durationMs, elapsed + (last ? Math.min(now - last, 100) * rate : 0));
  last = now; seek.value = String(elapsed);
  appliedFrame(elapsed);
  syncCaption(elapsed, true);
  if (elapsed < scene().durationMs) requestAnimationFrame(tick);
  else if (index + 1 < book.scenes.length) show(index + 1, true);
  else { pause(); appliedFrame(elapsed); }
}

function selectExample(item, notify = true) {
  book = parseDocument(exampleLines(item)); drawings = new Map(); status("");
  chooser.value = item.id;
  show(0);
  if (notify) post("localSelected");
}

function append(line) {
  try {
    const operation = appendLine(book, line);
    if (operation.op === "scene" && book.scenes.length === 1) show(0);
    else if (scene() === book.current && (operation.op === "add" || operation.op === "update")) {
      addNode(scene().nodes.get(operation.id));
      appliedFrame(elapsed);
    } else if (operation.op === "narrate" && scene() === book.current) syncCaption(elapsed);
    if (scene()) {
      controls.next.disabled = index + 1 >= book.scenes.length;
      get("position").textContent = (index + 1) + " / " + book.scenes.length;
    }
    if (operation.op === "end") { status(""); post("validScene", { id: streamId }); }
    return true;
  } catch {
    status("This explainer contained an invalid scene operation.");
    return false;
  }
}

function ask(id) {
  const label = labels.get(id);
  if (label) post("ask", { question: "Go deeper on " + label.slice(0, 100) + " in " + scene().title + "." });
}

function coords(event) {
  const transform = board.getScreenCTM();
  if (!transform) return { x: 0, y: 0 };
  return new DOMPoint(event.clientX, event.clientY).matrixTransform(transform.inverse());
}

function addAnnotation(item) {
  const current = drawings.get(scene().id) ?? [];
  if (current.length >= 90) return false;
  current.push(item); drawings.set(scene().id, current); annotationLayer.append(item);
  return true;
}

const pointers = new Map();
let pinch = null;
function scaleAt(point, factor) {
  const chosen = Math.min(12, Math.max(.15, view.zoom * factor));
  const fix = view.zoom / chosen;
  view.x = point.x - (point.x - view.x) * fix;
  view.y = point.y - (point.y - view.y) * fix;
  view.zoom = chosen;
  updateView();
}

board.addEventListener("pointerdown", event => {
  if (!scene() || busy) return;
  const point = coords(event);
  pointers.set(event.pointerId, { clientX: event.clientX, clientY: event.clientY });
  board.setPointerCapture(event.pointerId);
  if (pointers.size > 1) { track = null; pinch = null; return; }
  track = { point, x: event.clientX, y: event.clientY, moved: false, target: event.target.closest("[data-id]")?.dataset.id };
  if (drawing) {
    const ink = el("path", { d: "M" + point.x + "," + point.y, fill: "none", stroke: COLOR.gold,
      "stroke-width": 5, "stroke-linecap": "round", "stroke-linejoin": "round" });
    if (addAnnotation(ink)) { track.ink = ink; track.points = 1; }
  }
});

board.addEventListener("pointermove", event => {
  if (!pointers.has(event.pointerId)) return;
  pointers.set(event.pointerId, { clientX: event.clientX, clientY: event.clientY });
  if (pointers.size === 2) {
    const [a, b] = pointers.values();
    const span = Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY);
    if (pinch && span > 8) scaleAt(coords({ clientX: (a.clientX + b.clientX) / 2, clientY: (a.clientY + b.clientY) / 2 }), span / pinch);
    pinch = span;
    return;
  }
  if (!track) return;
  const movement = Math.hypot(event.clientX - track.x, event.clientY - track.y);
  if (movement < 2) return;
  track.moved = true;
  const point = coords(event);
  if (track.ink && track.points++ <= 350) {
    track.ink.setAttribute("d", track.ink.getAttribute("d") + " L" + point.x.toFixed(1) + "," + point.y.toFixed(1));
  } else if (!drawing) {
    view.x += track.point.x - point.x;
    view.y += track.point.y - point.y;
    updateView();
  }
  track.x = event.clientX; track.y = event.clientY;
});

function release(event) {
  if (track && !track.moved && !drawing && event.type === "pointerup" && track.target) ask(track.target);
  track = null; pinch = null; pointers.delete(event.pointerId);
}
board.addEventListener("pointerup", release);
board.addEventListener("pointercancel", release);
board.addEventListener("wheel", event => { event.preventDefault(); scaleAt(coords(event), Math.exp(-event.deltaY / 360)); }, { passive: false });
board.addEventListener("keydown", event => {
  const id = event.target.closest("[data-id]")?.dataset.id;
  if (id && ["Enter", " "].includes(event.key)) { event.preventDefault(); ask(id); }
});

function svgText(time = elapsed) {
  appliedFrame(time);
  const copy = board.cloneNode(true);
  copy.setAttribute("viewBox", "0 0 960 540"); copy.setAttribute("width", BOARD.width); copy.setAttribute("height", BOARD.height);
  const bg = el("rect", { width: BOARD.width, height: BOARD.height, fill: "#081410" });
  copy.prepend(bg);
  copy.querySelectorAll("foreignObject").forEach(node => node.remove());
  copy.querySelectorAll("[data-math-fallback]").forEach(node => node.removeAttribute("visibility"));
  return new XMLSerializer().serializeToString(copy);
}

async function raster(svg, w = BOARD.width, h = BOARD.height) {
  const url = URL.createObjectURL(new Blob([svg], { type: "image/svg+xml;charset=utf-8" }));
  try {
    const image = new Image();
    image.src = url;
    await image.decode();
    const bitmap = document.createElement("canvas");
    bitmap.width = w; bitmap.height = h;
    bitmap.getContext("2d").drawImage(image, 0, 0, w, h);
    return bitmap;
  } finally {
    URL.revokeObjectURL(url);
  }
}

function encodeBytes(bytes) {
  let packed = "";
  for (let i = 0; i < bytes.length; i += 16384) packed += String.fromCharCode(...bytes.subarray(i, i + 16384));
  return btoa(packed);
}

async function exportMedia(kind) {
  const { GIFEncoder, quantize, applyPalette } = kind === "GIF" ? await gif() : {};
  const encoder = GIFEncoder?.();
  const fps = 10, w = 480, h = 272, count = 24;
  const id = ++exportSequence;
  if (kind === "MP4" && !post("videoStart", { id, fps, width: w, height: h, count })) {
    throw new Error("MP4 is available from Android.");
  }
  for (let i = 0; i < count; i++) {
    const image = await raster(svgText(i * 1000 / fps), w, h);
    if (encoder) {
      const { data } = image.getContext("2d").getImageData(0, 0, w, h);
      const palette = quantize(data, 64);
      encoder.writeFrame(applyPalette(data, palette), w, h, { palette, delay: 1000 / fps });
    } else {
      post("videoFrame", { id, data: image.toDataURL("image/png").split(",")[1] });
    }
  }
  if (encoder) { encoder.finish(); return encodeBytes(encoder.bytes()); }
  post("videoEnd", { id });
  return null;
}

async function exportScene(kind) {
  if (busy || !scene()) return;
  pause(); busy = true; controls.share.disabled = true; status("Preparing " + kind + "…");
  try {
    await Promise.allSettled(pending);
    let encoded;
    if (kind === "SVG") encoded = encodeBytes(new TextEncoder().encode(svgText()));
    else if (kind === "GIF" || kind === "MP4") encoded = await exportMedia(kind);
    else encoded = (await raster(svgText())).toDataURL("image/png").split(",")[1];
    if (encoded && !post("export", { format: kind, data: encoded, title: scene().title })) {
      const link = document.createElement("a");
      link.download = "agnoton-scene." + kind.toLowerCase();
      link.href = "data:application/octet-stream;base64," + encoded;
      link.click();
    }
    status(kind === "MP4" ? "Encoding video…" : "");
  } catch {
    post("videoCancel");
    status("Unable to export this scene.");
  } finally {
    busy = false; controls.share.disabled = false;
    appliedFrame(elapsed);
  }
}

function profile() {
  const samples = [];
  let first = 0, previous = 0;
  function sample(now) {
    if (!first) first = now;
    if (previous) samples.push(now - previous);
    previous = now;
    appliedFrame(now - first);
    if (now - first < 3000) requestAnimationFrame(sample);
    else {
      const sorted = samples.slice().sort((a, b) => a - b);
      const p95 = sorted[Math.ceil(sorted.length * .95) - 1];
      const fps = 1000 * samples.length / (now - first);
      post("profile", { fps: fps.toFixed(1), p95: p95.toFixed(1), frames: samples.length });
      status("Renderer " + fps.toFixed(1) + " fps · p95 " + p95.toFixed(1) + " ms");
      appliedFrame(elapsed);
    }
  }
  pause(); requestAnimationFrame(sample);
}

chooser.addEventListener("change", () => { if (articles.has(chooser.value) && !busy) selectExample(articles.get(chooser.value)); });
controls.prev.onclick = () => { if (!busy) show(index - 1); };
controls.next.onclick = () => { if (!busy) show(index + 1); };
controls.play.onclick = () => { if (ticking) { pause(); appliedFrame(elapsed); } else play(); };
get("replay").onclick = () => { if (!busy) { show(index); play(); } };
controls.rate.onclick = () => {
  rate = rate === 1 ? .75 : 1; controls.rate.textContent = rate === 1 ? "1×" : "0.75×"; controls.rate.ariaPressed = rate !== 1;
  if (ticking) { post("pause"); activeSpeech = null; syncCaption(elapsed, true); }
};
seek.oninput = () => { if (!busy) { pause(); elapsed = Number(seek.value); syncCaption(elapsed); appliedFrame(elapsed); } };
get("fit").onclick = () => { view = { x: 0, y: 0, zoom: 1 }; updateView(); };
get("zoomIn").onclick = () => scaleAt({ x: view.x + BOARD.width / 2 / view.zoom, y: view.y + BOARD.height / 2 / view.zoom }, 1.3);
get("zoomOut").onclick = () => scaleAt({ x: view.x + BOARD.width / 2 / view.zoom, y: view.y + BOARD.height / 2 / view.zoom }, 1 / 1.3);
controls.draw.onclick = () => { drawing = !drawing; controls.draw.ariaPressed = drawing; status(drawing ? "Draw on the canvas with your finger." : ""); };
controls.sketch.onclick = () => { sketch = !sketch; controls.sketch.ariaPressed = sketch; renderScene(); };
controls.undo.onclick = () => { if (scene()) drawings.get(scene().id)?.pop()?.remove(); };
get("note").onclick = () => { if (scene()) get("noteDialog").showModal(); };
get("noteDialog").addEventListener("close", () => {
  const text = get("noteValue").value.trim();
  if (get("noteDialog").returnValue !== "add" || !text) return;
  const point = { x: view.x + BOARD.width / 2 / view.zoom, y: view.y + BOARD.height * .83 / view.zoom };
  addAnnotation(el("text", { ...point, fill: COLOR.gold, "font-size": 25, "text-anchor": "middle" }, text));
  get("noteValue").value = "";
});
get("deep").onclick = () => { if (scene()) post("ask", { question: "Go deeper on " + scene().title + "." }); };
get("quiz").onclick = () => {
  if (!scene()) return;
  get("question").textContent = "How would you explain " + scene().title.toLowerCase() + " in your own words?";
  get("questionDialog").showModal();
};
get("reveal").onclick = () => { get("question").textContent = scene()?.narration.map(segment => segment.text).join(" ") ?? ""; };
controls.share.onclick = () => { void exportScene(get("format").value); };

window.CanvasHost = {
  request(raw) {
    const message = JSON.parse(raw);
    if (message.type === "topic") {
      const clean = value => value.toLowerCase().replace(/^explain\s+/u, "").replace(/[?!.\s]+$/u, "").trim();
      const target = clean(message.topic);
      const match = library.find(item => [item.id, item.prompt, item.title].some(label => clean(label) === target));
      if (match) selectExample(match);
      else post("generate", { topic: message.topic, sharePublic: message.sharePublic === true });
    } else if (message.type === "begin") {
      pause(); index = 0; elapsed = 0; book = createDocument(); drawings = new Map();
      streamId = message.id ?? 0;
      plotted.clear(); labels.clear();
      content.replaceChildren(); annotationLayer.replaceChildren();
      get("chapter").textContent = message.topic; caption.textContent = ""; get("position").textContent = "";
      customOption(message.topic); status("Building the first scene…");
    } else if (message.type === "line") {
      if (!append(message.line)) post("invalidScene", { id: streamId });
    } else if (message.type === "status") {
      status(message.text);
    } else if (message.type === "range" && ticking && activeSpeech) {
      const text = activeSpeech.text;
      if (message.start >= 0 && message.end >= message.start && message.end <= text.length) {
        const mark = document.createElement("mark");
        mark.textContent = text.slice(message.start, message.end);
        caption.replaceChildren(text.slice(0, message.start), mark, text.slice(message.end));
      }
    } else if (message.type === "profile") profile();
  },
  snapshot: () => svgText(),
  settled: () => Promise.allSettled(pending),
};
if (queries.get("profile") === "1") {
  const button = document.createElement("button");
  button.textContent = "Profile renderer"; button.onclick = profile;
  get("sources").after(button);
}

selectExample(library[0], false);
post("ready");
