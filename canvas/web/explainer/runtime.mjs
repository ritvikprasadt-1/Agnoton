import { appendLine, BOARD, createDocument, frame, parseDocument } from "./dsl.mjs";
import { exampleLines, library } from "./catalog.mjs";
import { COLOR, el, movePendulum, paint } from "./primitives.mjs";
import { gif } from "./vendor.mjs";
import { localPlan, planLines, STUDIO_LESSONS } from "./director.mjs";
import { openViewport } from "./viewport.mjs";
import { openEditor, shapeAttributes } from "./vector-editor.mjs";
import { BOARD_SECTION_LIMIT, BOARD_SNAPSHOT_LIMIT, decodeBoard, sectionScenes, validMark } from "./board-document.mjs";

const get = id => document.getElementById(id);
const board = get("board"), content = get("content"), annotationLayer = get("annotations");
const chooser = get("library"), caption = get("caption"), hint = get("hint"), seek = get("seek");
const controls = Object.fromEntries(["prev", "next", "play", "rate", "draw", "sketch", "undo", "share"].map(id => [id, get(id)]));
const stage = board.parentElement;
const threeLayer = get("threeLayer"), vectorLayer = get("vectors"), inkLayer = get("inkLayer");
if (new URLSearchParams(location.search).get("theme") === "light") document.documentElement.dataset.theme = "light";
const queries = new URLSearchParams(location.search);
const boardMode = queries.get("book") === "1";
const showExamples = !boardMode || queries.get("examples") === "1";
get("starterPrompts").hidden = !showExamples;
const articles = new Map((showExamples ? [...STUDIO_LESSONS, ...library] : []).map(item => [item.id, item]));
document.documentElement.toggleAttribute("data-book", boardMode);
get("livePage").hidden = boardMode;
get("readingControls").hidden = boardMode;
get("boardEmpty").hidden = !boardMode;
if (!boardMode) {
  get("libraryButton").parentElement.hidden = false;
  get("featured").hidden = false;
  get("boardActions").open = true;
}
const reduceMotion = queries.get("motion") === "reduce" || matchMedia("(prefers-reduced-motion: reduce)").matches;
const labels = new Map();
let book = createDocument(), index = 0, elapsed = 0, last = 0, ticking = false, rate = 1;
let activeSpeech = null, activeCamera = null, drawings = new Map(), sketch = false, drawing = false, busy = false;
let pending = [], plotted = new Map(), exportSequence = 0;
let view = { x: 0, y: 0, zoom: 1 };
let track, streamId = 0, localId = "", lastSavedSecond = -1;
let viewport, modelInstance, generation = 0, editor, editorPromise, brush = "", activeVector;
let vectors = new Map(), vectorUndo = new Map(), edits = [];
let artwork = new Map(), imageRequest, imageSequence = 0, restoring = true;
let sections = [], incoming = null;

function post(type, value = {}) {
  if (!window.Agnoton) return false;
  window.Agnoton.postMessage(JSON.stringify({ type, ...value }));
  return true;
}

function status(message) { hint.textContent = message; }
function scene() { return book.scenes[index]; }

for (const item of articles.values()) {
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
  get("lessonTitle").textContent = title;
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
  if (node.kind === "illustration") {
    get("imageProvider").hidden = false;
    const saved = artwork.get(scene()?.id);
    if (saved) placeImage(group, node, saved);
  }
  const item = { model: node, group, orbiter: group.querySelector("[data-orbiter]"), arm: group.querySelector("[data-pendulum]") };
  plotted.set(node.id, item);
  pending.push(work);
  if (node.kind === "model3d") pending.push(showModel(node.data.model));
}

function disposeViewport() {
  generation++;
  viewport?.dispose();
  viewport = null; modelInstance = null;
  threeLayer.hidden = true;
  stage.removeAttribute("data-has-viewport");
  get("viewActions").hidden = true;
  get("modelExport").hidden = true;
  get("modelHint").hidden = true;
}

async function showModel(model) {
  if (modelInstance === model) return;
  disposeViewport();
  modelInstance = model;
  const current = generation;
  const holder = document.createElement("div");
  holder.style.cssText = "width:100%;height:100%";
  threeLayer.replaceChildren(holder);
  try {
    const result = await openViewport(holder, model);
    if (current !== generation) { result.dispose(); return; }
    viewport = result;
    threeLayer.hidden = false;
    stage.setAttribute("data-has-viewport", "");
    get("viewActions").hidden = false;
    get("modelExport").hidden = false;
    get("modelHint").hidden = false;
    get("modelHint").textContent = model.type === "pulsar"
      ? "Drag to orbit · Pinch to zoom · Rotation shown in slow motion"
      : "Drag to orbit · Pinch to zoom";
    appliedFrame(elapsed);
  } catch {
    if (current !== generation) return;
    get("modelHint").hidden = false;
    get("modelHint").textContent = "3D is unavailable on this device. Showing the 2D preview.";
  }
}

function checkpoint(force = false) {
  if (restoring || (!boardMode && !localId) || !scene() || incoming) return;
  const second = Math.floor(elapsed / (boardMode ? 5000 : 1000));
  if (!force && second === lastSavedSecond) return;
  lastSavedSecond = second;
  post("checkpoint", { lesson: localId, chapter: index, elapsed: Math.round(elapsed) });
}

function saveBoard() {
  if (!boardMode || restoring || incoming || !sections.length) return;
  const notes = [...drawings].map(([id, items]) => [id, items.map(node => ({
    text: node.textContent, x: Number(node.getAttribute("x")), y: Number(node.getAttribute("y")),
  }))]);
  const images = [...artwork].map(([id, image]) => [id, { mime: image.mime, base64: image.base64 }]);
  const snapshot = JSON.stringify({ version: 1, sections, notes, marks: [...vectors], images });
  if (snapshot.length > BOARD_SNAPSHOT_LIMIT) {
    status("This board is full. Start another board to keep saving your work.");
    return;
  }
  post("boardChanged", { title: sections[0].title, snapshot });
  checkpoint(true);
}

function drawPageList() {
  if (!boardMode) return;
  get("boardEmpty").hidden = Boolean(book.scenes.length);
  get("readingControls").hidden = !book.scenes.length;
  const livePage = get("livePage");
  livePage.hidden = !book.scenes.length;
  const nodes = book.scenes.map((item, i) => {
    if (i === index) return livePage;
    const article = document.createElement("article");
    article.className = "board-page";
    const heading = document.createElement("h2"); heading.textContent = item.title;
    const stage = document.createElement("div"); stage.className = "stage";
    const picture = el("svg", { viewBox: "0 0 960 540", "aria-hidden": "true" });
    for (const model of item.nodes.values()) {
      const group = el("g", { transform: `translate(${model.x} ${model.y}) rotate(${model.rotation ?? 0} ${model.w / 2} ${model.h / 2})` });
      void Promise.resolve(paint(group, model, false)).catch(() => {});
      if (model.kind === "illustration" && artwork.has(item.id)) placeImage(group, model, artwork.get(item.id));
      picture.append(group);
    }
    for (const note of drawings.get(item.id) ?? []) picture.append(note.cloneNode(true));
    for (const mark of vectors.get(item.id) ?? []) picture.append(el(...shapeAttributes(mark)));
    stage.append(picture);
    const text = document.createElement("p");
    text.textContent = item.narration.map(part => part.text).join(" ");
    const open = document.createElement("button"); open.textContent = "Open chapter";
    open.setAttribute("aria-label", "Open " + item.title);
    open.onclick = () => show(i);
    article.append(heading, stage, text, open);
    return article;
  });
  // Keep the active viewport mounted across additions so WebGL and narration keep their state.
  const story = get("story");
  for (const node of [...story.children]) if (node !== livePage) node.remove();
  if (!livePage.isConnected || livePage.parentElement !== story) story.append(livePage);
  nodes.slice(0, index).forEach(node => story.insertBefore(node, livePage));
  nodes.slice(index + 1).forEach(node => story.append(node));
}

function addBoardSection(title, lines) {
  if (sections.length >= BOARD_SECTION_LIMIT) throw new Error("Board is full");
  const document = parseDocument(lines);
  const page = book.scenes.length;
  book.scenes.push(...sectionScenes(document, sections.length));
  sections.push({ title: title.slice(0, 160), lines });
  show(page);
  saveBoard();
}

function restoreBoard(message) {
  const saved = decodeBoard(message.snapshot);
  pause();
  restoring = true;
  sections = saved.sections.map(({ title, lines }) => ({ title, lines }));
  book = createDocument();
  book.scenes = saved.sections.flatMap((section, i) => sectionScenes(section.document, i));
  if (!book.scenes.length) { restoring = false; return; }
  for (const item of book.scenes) {
    const entries = Array.isArray(saved.marks) ? saved.marks.find(entry => entry?.[0] === item.id)?.[1] : [];
    if (Array.isArray(entries)) vectors.set(item.id, entries.filter(validMark).slice(0, 70).map(({ color, ...mark }) => mark));
    const notes = Array.isArray(saved.notes) ? saved.notes.find(entry => entry?.[0] === item.id)?.[1] : [];
    if (Array.isArray(notes)) drawings.set(item.id, notes.slice(0, 90).filter(note =>
      typeof note?.text === "string" && Number.isFinite(note.x) && Number.isFinite(note.y)).map(note =>
      el("text", { x: note.x, y: note.y, fill: COLOR.gold, "font-size": 25, "text-anchor": "middle" }, note.text.slice(0, 100))));
    const image = Array.isArray(saved.images) ? saved.images.find(entry => entry?.[0] === item.id)?.[1] : null;
    if (validImage(image)) artwork.set(item.id, image);
  }
  show(Math.min(book.scenes.length - 1, Math.max(0, message.page | 0)));
  elapsed = Math.max(0, Math.min(scene().durationMs, Number(message.elapsed) || 0));
  seek.value = String(elapsed);
  activeSpeech = null; syncCaption(elapsed); appliedFrame(elapsed);
  restoring = false;
}

function appliedFrame(time) {
  const current = scene();
  if (!current) return null;
  const position = frame(current, reduceMotion ? current.durationMs : time);
  if (viewport) {
    viewport.at(reduceMotion ? 0 : time);
    const pulse = viewport.canvas.dataset.pulse;
    const badge = pulse === "true" ? "Pulse detected" : pulse === "false" ? "Earth observer" : "3D model";
    if (get("viewBadge").textContent !== badge) get("viewBadge").textContent = badge;
  }
  const focusedId = ticking ? frameSpeech(time)?.highlight : undefined;
  for (const { model, group, orbiter, arm } of plotted.values()) {
    const values = position.values.get(model.id) || {};
    const x = values.x ?? model.x, y = values.y ?? model.y, angle = values.rotation ?? model.rotation ?? 0;
    const opacity = values.opacity ?? model.opacity ?? 1;
    const transform = "translate(" + x + " " + y + ") rotate(" + angle + " " + model.w / 2 + " " + model.h / 2 + ")";
    if (group.getAttribute("transform") !== transform) group.setAttribute("transform", transform);
    if (group.getAttribute("opacity") !== String(opacity)) group.setAttribute("opacity", opacity);
    if (orbiter && !reduceMotion) orbiter.setAttribute("transform", "rotate(" + (time / 80) + " " + orbiter.dataset.orbiter + ")");
    if (arm) movePendulum(arm, model, reduceMotion ? 0 : time);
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
  editor?.view(view);
}

function renderScene() {
  const current = scene();
  if (!current) return;
  disposeViewport();
  get("imageProvider").hidden = true;
  plotted = new Map(); labels.clear(); pending = [];
  setBrush("");
  content.replaceChildren(); annotationLayer.replaceChildren();
  for (const node of current.nodes.values()) addNode(node);
  for (const item of drawings.get(current.id) ?? []) annotationLayer.append(item);
  redrawVectors();
  get("chapter").textContent = current.title;
  get("featured").textContent = localId === "pulsar" ? (index === 0 ? "See a pulse" : "Replay pulsar") : "Pulsar in 3D";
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
  controls.play.setAttribute("aria-label", "Play narration");
}

function show(number, keepPlaying = false) {
  if (!book.scenes[number]) return;
  pause();
  index = number; elapsed = 0; seek.value = "0";
  renderScene();
  drawPageList();
  if (boardMode) window.scrollTo(0, Math.max(0, get("livePage").offsetTop - 64));
  lastSavedSecond = -1;
  checkpoint();
  if (keepPlaying) play();
}

function play() {
  if (!scene() || ticking || busy) return;
  if (elapsed >= scene().durationMs) elapsed = 0;
  ticking = true; last = 0; activeSpeech = null;
  controls.play.textContent = "Pause";
  controls.play.setAttribute("aria-label", "Pause narration");
  syncCaption(elapsed, true);
  requestAnimationFrame(tick);
}

function tick(now) {
  if (!ticking) return;
  elapsed = Math.min(scene().durationMs, elapsed + (last ? Math.min(now - last, 100) * rate : 0));
  last = now; seek.value = String(elapsed);
  appliedFrame(elapsed);
  syncCaption(elapsed, true);
  checkpoint();
  if (elapsed < scene().durationMs) requestAnimationFrame(tick);
  else if (index + 1 < book.scenes.length) show(index + 1, true);
  else { pause(); appliedFrame(elapsed); }
}

function selectExample(item, notify = true) {
  const lines = item.lines ?? (item.scenes ? planLines(item) : exampleLines(item));
  if (boardMode) {
    addBoardSection(item.title, lines);
    if (notify) post("localSelected");
    return;
  }
  book = parseDocument(lines);
  drawings = new Map(); vectors = new Map(); vectorUndo = new Map(); edits = []; artwork = new Map(); imageRequest = null; status("");
  localId = articles.has(item.id) ? item.id : "";
  if (localId) {
    chooser.value = item.id;
    get("lessonTitle").textContent = item.title;
  } else customOption(item.title);
  show(0);
  if (notify) post("localSelected");
}

function append(line) {
  if (boardMode) return appendBoardLine(line);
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

function appendBoardLine(line) {
  if (!incoming) return false;
  try {
    const operation = appendLine(incoming.document, line);
    incoming.lines.push(line);
    if (operation.op === "scene") {
      const isFirst = incoming.document.scenes.length === 1;
      book.scenes.push(sectionScenes(incoming.document, sections.length).at(-1));
      if (isFirst) show(book.scenes.length - 1);
      else drawPageList();
    } else if (scene()?.id === "page-" + sections.length + "-" + incoming.document.current.id) {
      if (operation.op === "add" || operation.op === "update") {
        addNode(scene().nodes.get(operation.id));
        appliedFrame(elapsed);
      } else if (operation.op === "narrate") syncCaption(elapsed);
    }
    controls.next.disabled = index + 1 >= book.scenes.length;
    get("position").textContent = (index + 1) + " / " + book.scenes.length;
    if (operation.op === "end") {
      sections.push({ title: incoming.title, lines: incoming.lines });
      incoming = null;
      post("validScene", { id: streamId });
      status(""); drawPageList(); saveBoard();
    }
    return true;
  } catch {
    discardIncoming();
    status("This explainer contained an invalid scene operation.");
    return false;
  }
}

function discardIncoming() {
  if (!incoming) return;
  const { previous } = incoming;
  book.scenes.length = incoming.start;
  incoming = null;
  if (book.scenes.length) show(Math.min(previous, book.scenes.length - 1));
  else {
    pause(); disposeViewport(); caption.textContent = ""; drawPageList();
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

function redrawVectors() {
  const items = vectors.get(scene()?.id) ?? [];
  vectorLayer.replaceChildren(...items.map(item => {
    const [tag, attributes] = shapeAttributes(item);
    return el(tag, attributes);
  }));
  if (brush) editor?.draw(items, activeVector?.index);
}

function setBrush(next) {
  brush = next;
  const buttons = { draw: "pen", rectTool: "rect", ellipseTool: "ellipse", selectTool: "move" };
  for (const [id, tool] of Object.entries(buttons)) get(id).ariaPressed = String(tool === brush);
  stage.toggleAttribute("data-editing", Boolean(brush));
  if (brush && !editorPromise) {
    editorPromise = openEditor(inkLayer).then(result => {
      editor = result;
      editor.view(view);
      redrawVectors();
    }).catch(() => { editorPromise = null; setBrush(""); status("The vector tools are unavailable."); });
  }
  redrawVectors();
}

function revise() {
  const id = scene().id;
  const items = vectors.get(id) ?? [];
  const undo = vectorUndo.get(id) ?? [];
  undo.push(structuredClone(items));
  if (undo.length > 24) undo.shift();
  vectorUndo.set(id, undo);
  edits.push(id);
  if (edits.length > 60) edits.shift();
  vectors.set(id, items);
  return items;
}

function beginVector(event, point) {
  if (brush === "move") {
    const index = editor?.hit(event);
    if (index === undefined) return;
    const item = revise()[index];
    activeVector = { item, index, start: point, x: item.x, y: item.y };
  } else {
    if ((vectors.get(scene().id)?.length ?? 0) >= 70) return;
    const items = revise();
    const item = brush === "pen" ? { kind: brush, x: 0, y: 0, points: [point.x, point.y, point.x + 1, point.y] } :
      { kind: brush, x: point.x, y: point.y, w: 4, h: 4 };
    items.push(item);
    activeVector = { item, start: point, index: items.length - 1 };
  }
  redrawVectors();
}

function extendVector(point) {
  const { item, start, x, y } = activeVector;
  if (brush === "move") {
    item.x = x + point.x - start.x; item.y = y + point.y - start.y;
  } else if (brush === "pen") {
    if (item.points.length <= 480) item.points.push(point.x, point.y);
  } else {
    item.x = Math.min(start.x, point.x); item.y = Math.min(start.y, point.y);
    item.w = Math.max(4, Math.abs(point.x - start.x)); item.h = Math.max(4, Math.abs(point.y - start.y));
  }
  redrawVectors();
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
  if (pointers.size > 1) { track = null; pinch = null; activeVector = null; return; }
  track = { point, x: event.clientX, y: event.clientY, moved: false, target: event.target.closest("[data-id]")?.dataset.id };
  if (brush) beginVector(event, point);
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
  if (activeVector) extendVector(point);
  else if (!brush) {
    view.x += track.point.x - point.x;
    view.y += track.point.y - point.y;
    updateView();
  }
  track.x = event.clientX; track.y = event.clientY;
});

function release(event) {
  if (track && !track.moved && !brush && event.type === "pointerup" && track.target) ask(track.target);
  const edited = Boolean(activeVector);
  track = null; pinch = null; activeVector = null; pointers.delete(event.pointerId);
  redrawVectors();
  if (edited) saveBoard();
}
board.addEventListener("pointerup", release);
board.addEventListener("pointercancel", release);
board.addEventListener("wheel", event => { event.preventDefault(); scaleAt(coords(event), Math.exp(-event.deltaY / 360)); }, { passive: false });
board.addEventListener("keydown", event => {
  const id = event.target.closest("[data-id]")?.dataset.id;
  if (id && ["Enter", " "].includes(event.key)) { event.preventDefault(); ask(id); }
});

function svgText(time = elapsed, rasterOverlay = false) {
  appliedFrame(time);
  const copy = board.cloneNode(true);
  copy.setAttribute("viewBox", "0 0 960 540"); copy.setAttribute("width", BOARD.width); copy.setAttribute("height", BOARD.height);
  const bg = el("rect", { width: BOARD.width, height: BOARD.height, fill: "#15182e" });
  if (rasterOverlay && viewport && !brush) copy.querySelectorAll("[data-model]").forEach(node => node.remove());
  else copy.prepend(bg);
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
    const ctx = bitmap.getContext("2d");
    if (viewport && !brush) {
      ctx.fillStyle = "#15182e"; ctx.fillRect(0, 0, w, h);
      ctx.drawImage(viewport.canvas, 0, 0, w, h);
    }
    ctx.drawImage(image, 0, 0, w, h);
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
    const image = await raster(svgText(i * 1000 / fps, true), w, h);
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
    if (kind === "GLB") {
      if (!viewport) throw new Error("No 3D model");
      encoded = encodeBytes(new Uint8Array(await viewport.export()));
    } else if (kind === "SVG") encoded = encodeBytes(new TextEncoder().encode(svgText()));
    else if (kind === "GIF" || kind === "MP4") encoded = await exportMedia(kind);
    else encoded = (await raster(svgText(elapsed, true))).toDataURL("image/png").split(",")[1];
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
controls.play.onclick = () => { if (ticking) { pause(); appliedFrame(elapsed); checkpoint(true); } else play(); };
get("replay").onclick = () => { if (!busy) { show(index); play(); } };
controls.rate.onclick = () => {
  rate = rate === 1 ? .75 : 1; controls.rate.textContent = rate === 1 ? "1×" : "0.75×"; controls.rate.ariaPressed = rate !== 1;
  if (ticking) { post("pause"); activeSpeech = null; syncCaption(elapsed, true); }
};
seek.onchange = () => checkpoint(true);
seek.oninput = () => { if (!busy) { pause(); elapsed = Number(seek.value); syncCaption(elapsed); appliedFrame(elapsed); } };
get("fit").onclick = () => { viewport?.reset(); view = { x: 0, y: 0, zoom: 1 }; updateView(); };
get("resetView").onclick = () => get("fit").click();
get("zoomIn").onclick = () => scaleAt({ x: view.x + BOARD.width / 2 / view.zoom, y: view.y + BOARD.height / 2 / view.zoom }, 1.3);
get("zoomOut").onclick = () => scaleAt({ x: view.x + BOARD.width / 2 / view.zoom, y: view.y + BOARD.height / 2 / view.zoom }, 1 / 1.3);
for (const [id, tool] of Object.entries({ draw: "pen", rectTool: "rect", ellipseTool: "ellipse", selectTool: "move" })) {
  get(id).onclick = () => {
    if (!scene() || busy) return;
    setBrush(brush === tool ? "" : tool);
    if (boardMode) get("boardActions").open = false;
  };
}
get("rotateLeft").onclick = () => viewport?.rotate(.28);
get("rotateRight").onclick = () => viewport?.rotate(-.28);
get("modelExport").onclick = () => { void exportScene("GLB"); };
get("imageProvider").onclick = () => {
  const model = [...plotted.values()].find(item => item.model.kind === "illustration")?.model;
  if (!model || !scene()) return;
  imageRequest = { id: "art-" + (++imageSequence), scene: scene().id, node: model.id };
  if (!post("illustrate", { brief: model.label ?? "Original abstract scientific illustration", id: imageRequest.id })) {
    status("An image provider is available through the Android gateway.");
  }
};

function placeImage(group, model, image) {
  group.querySelector("[data-illustration]")?.remove();
  group.append(el("image", { width: model.w, height: model.h, preserveAspectRatio: "xMidYMid slice",
    href: "data:" + image.mime + ";base64," + image.base64, "data-illustration": "" }));
}

function validImage(message) {
  return message && ["image/png", "image/jpeg"].includes(message.mime) &&
    typeof message.base64 === "string" && message.base64.length <= 640000 && /^[A-Za-z0-9+/]+={0,2}$/.test(message.base64);
}

function applyIllustration(message) {
  if (!imageRequest || imageRequest.id !== message.id || !validImage(message)) return;
  artwork.set(imageRequest.scene, message);
  const item = plotted.get(imageRequest.node);
  if (scene()?.id === imageRequest.scene && item) placeImage(item.group, item.model, message);
  imageRequest = null;
  saveBoard();
}
controls.sketch.onclick = () => { sketch = !sketch; controls.sketch.ariaPressed = sketch; renderScene(); };
controls.undo.onclick = () => {
  if (!scene()) return;
  const id = scene().id, latest = edits.lastIndexOf(id);
  const undo = vectorUndo.get(id);
  if (latest >= 0 && undo?.length) {
    edits.splice(latest, 1); vectors.set(id, undo.pop()); redrawVectors();
  } else drawings.get(id)?.pop()?.remove();
  saveBoard();
};
get("note").onclick = () => { if (scene()) get("noteDialog").showModal(); };
get("noteDialog").addEventListener("close", () => {
  const text = get("noteValue").value.trim();
  if (get("noteDialog").returnValue !== "add" || !text) return;
  const point = { x: view.x + BOARD.width / 2 / view.zoom, y: view.y + BOARD.height * .83 / view.zoom };
  addAnnotation(el("text", { ...point, fill: COLOR.gold, "font-size": 25, "text-anchor": "middle" }, text));
  get("noteValue").value = "";
  saveBoard();
});
get("deep").onclick = () => { if (scene()) post("ask", { question: "Go deeper on " + scene().title + "." }); };
get("quiz").onclick = () => {
  if (!scene()) return;
  get("question").textContent = "How would you explain " + scene().title.toLowerCase() + " in your own words?";
  get("questionDialog").showModal();
};
get("reveal").onclick = () => { get("question").textContent = scene()?.narration.map(segment => segment.text).join(" ") ?? ""; };
controls.share.onclick = () => { void exportScene(get("format").value); };

function renderLibrary() {
  const query = get("librarySearch").value.trim().toLowerCase();
  const results = [...articles.values()].filter(item => item.title.toLowerCase().includes(query));
  get("libraryEntries").replaceChildren(...results.map(item => {
    const button = document.createElement("button");
    button.dataset.libraryId = item.id;
    button.textContent = item.title;
    button.classList.toggle("active", chooser.value === item.id);
    button.onclick = () => {
      if (busy) return;
      get("libraryDialog").close();
      if (boardMode) post("example", { topic: item.id });
      else selectExample(item);
    };
    return button;
  }));
  if (!results.length) get("libraryEntries").textContent = "No lessons match your search.";
}
get("libraryButton").onclick = () => { renderLibrary(); get("libraryDialog").showModal(); };
get("librarySearch").oninput = renderLibrary;
get("featured").onclick = () => {
  if (busy) return;
  if (localId === "pulsar") show(index === 0 ? 1 : 0);
  else selectExample(STUDIO_LESSONS[0]);
};
function openChapters(transcript) {
  get("chapterDialogTitle").textContent = transcript ? "Transcript" : "Chapters";
  get("chapterEntries").replaceChildren(...book.scenes.map((entry, i) => {
    const button = document.createElement("button");
    const title = document.createElement("strong"); title.textContent = entry.title;
    button.append(title);
    if (transcript) {
      const words = document.createElement("small"); words.textContent = entry.narration.map(piece => piece.text).join(" ");
      button.append(words);
    }
    button.classList.toggle("active", i === index);
    button.onclick = () => { if (!busy) { get("chapterDialog").close(); show(i); } };
    return button;
  }));
  get("chapterDialog").showModal();
}
get("chapters").onclick = () => openChapters(false);
get("toc").onclick = () => { if (boardMode) get("boardActions").open = false; openChapters(false); };
get("transcript").onclick = () => openChapters(true);

function openTopic(topic, sharePublic) {
  if (boardMode && sections.length >= BOARD_SECTION_LIMIT) {
    status("This board is full. Open the sidebar to start another.");
    return;
  }
  const clean = value => value.toLowerCase().replace(/^explain\s+/u, "").replace(/[?!.\s]+$/u, "").trim();
  const target = clean(topic);
  const match = [...articles.values()].find(item => [item.id, item.prompt, item.title].some(label => label && clean(label) === target));
  try {
    const plan = match ?? localPlan(topic);
    if (plan && (showExamples || !STUDIO_LESSONS.includes(plan))) {
      discardIncoming();
      status("");
      selectExample(plan);
    } else post("generate", { topic, sharePublic, context: boardMode ? scene()?.title : undefined });
  } catch { status("Check the equation, range, or visual description."); }
}

for (const button of get("starterPrompts").querySelectorAll("[data-topic]")) {
  button.onclick = () => post("ask", { question: button.dataset.topic });
}

window.CanvasHost = {
  request(raw) {
    const message = JSON.parse(raw);
    if (message.type === "topic") {
      openTopic(message.topic, message.sharePublic === true);
    } else if (message.type === "library" && showExamples) {
      get("libraryButton").click();
    } else if (message.type === "pause") {
      pause(); checkpoint(true);
    } else if (message.type === "restoreBoard" && boardMode) {
      try { restoreBoard(message); } catch { status("This saved board could not be opened."); }
    } else if (message.type === "plan") {
      try { selectExample(message.plan); } catch { status("This visual plan could not be validated."); }
    } else if (message.type === "restore") {
      const lesson = articles.get(message.lesson);
      if (!lesson || !Number.isInteger(message.chapter)) return;
      if (chooser.value !== lesson.id) selectExample(lesson, false);
      if (!book.scenes[message.chapter]) return;
      show(message.chapter);
      elapsed = Math.max(0, Math.min(scene().durationMs, Number(message.elapsed) || 0));
      seek.value = String(elapsed);
      activeSpeech = null; syncCaption(elapsed); appliedFrame(elapsed); checkpoint();
    } else if (message.type === "begin") {
      if (boardMode) {
        discardIncoming();
        if (sections.length >= BOARD_SECTION_LIMIT) return;
        pause();
        incoming = { title: message.topic, previous: index, start: book.scenes.length, document: createDocument(), lines: [] };
        streamId = message.id ?? 0;
        status("Building a visual for this board…");
        return;
      }
      pause(); disposeViewport(); setBrush(""); index = 0; elapsed = 0; book = createDocument(); drawings = new Map();
      vectors = new Map(); vectorUndo = new Map(); edits = []; artwork = new Map(); imageRequest = null; localId = ""; vectorLayer.replaceChildren();
      streamId = message.id ?? 0;
      plotted.clear(); labels.clear();
      content.replaceChildren(); annotationLayer.replaceChildren();
      get("chapter").textContent = message.topic; caption.textContent = ""; get("position").textContent = "";
      customOption(message.topic); status("Building the first scene…");
    } else if (message.type === "line") {
      if (!append(message.line)) post("invalidScene", { id: streamId });
    } else if (message.type === "illustrationResult") {
      applyIllustration(message);
    } else if (message.type === "status") {
      if (message.failed) discardIncoming();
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

if (!boardMode) selectExample(STUDIO_LESSONS[0], false);
restoring = false;
post("ready");
