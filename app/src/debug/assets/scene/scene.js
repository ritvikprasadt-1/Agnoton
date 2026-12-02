const svg = document.querySelector("svg");
const measurement = document.getElementById("measurement");
const buttons = [...document.querySelectorAll("[data-scene]")];
const elements = new Map();
const svgNamespace = "http://www.w3.org/2000/svg";
const allowedTags = new Set(["circle", "line", "text"]);
const numericAttributes = new Set(["cx", "cy", "r", "x", "y", "x1", "y1", "x2", "y2", "stroke-width"]);
const colorAttributes = new Set(["fill", "stroke"]);
const animations = [];
const reduceMotion = matchMedia("(prefers-reduced-motion: reduce)").matches;
const sampleMs = 4000;
let frameRequest;

function makeElement({ id, tag, attrs, text }) {
  if (!allowedTags.has(tag) || elements.has(id)) throw new Error("Invalid element");
  const element = document.createElementNS(svgNamespace, tag);
  for (const [key, value] of Object.entries(attrs)) {
    const isNumeric = numericAttributes.has(key) && Number.isFinite(value);
    const isColor = colorAttributes.has(key) && /^(none|#[0-9a-f]{6})$/i.test(value);
    if (!isNumeric && !isColor) throw new Error("Invalid SVG attribute");
    element.setAttribute(key, value);
  }
  if (tag === "text" && typeof text === "string") element.textContent = text.slice(0, 100);
  elements.set(id, element);
  svg.appendChild(element);
}

function recordAnimation({ id, kind, from, to, duration, cx, cy, y }) {
  const element = elements.get(id);
  if (!element || ![from, to, duration].every(Number.isFinite) || duration <= 0) {
    throw new Error("Invalid animation");
  }
  switch (kind) {
    case "rotate":
      if (![cx, cy].every(Number.isFinite)) throw new Error("Invalid center");
      animations.push({ duration, transform: t => "rotate(" + (from + t * (to - from)) + " " + cx + " " + cy + ")", element });
      break;
    case "translateX":
      animations.push({ duration, transform: t => "translate(" + (from + t * (to - from)) + " 0)", element });
      break;
    case "translate":
      if (!Number.isFinite(y)) throw new Error("Invalid translation");
      animations.push({ duration, transform: t => "translate(" + (from + t * (to - from)) + " " + t * y + ")", element });
      break;
    default:
      throw new Error("Invalid animation kind");
  }
}

function loadScene(scene) {
  cancelAnimationFrame(frameRequest);
  svg.replaceChildren();
  elements.clear();
  animations.length = 0;

  for (const line of scene.split("\n")) {
    const op = JSON.parse(line);
    if (!/^[a-z]+$/.test(op.id)) throw new Error("Invalid id");
    if (op.op === "add") makeElement(op);
    else if (op.op === "animate") recordAnimation(op);
    else throw new Error("Invalid scene operation");
  }

  if (reduceMotion) {
    measurement.textContent = "Reduce Motion is active";
    return;
  }

  const intervals = [];
  let start;
  let last;
  measurement.textContent = "Measuring frame time";
  delete measurement.dataset.fps;

  function frame(now) {
    start ??= now;
    const elapsed = now - start;
    for (const { duration, transform, element } of animations) {
      element.setAttribute("transform", transform((elapsed % duration) / duration));
    }
    if (elapsed <= sampleMs && last !== undefined) intervals.push(now - last);
    if (elapsed > sampleMs && !measurement.dataset.fps && intervals.length > 0) {
      const sorted = intervals.slice().sort((left, right) => left - right);
      const averageMs = intervals.reduce((sum, interval) => sum + interval, 0) / intervals.length;
      const fps = (1000 / averageMs).toFixed(1);
      const p95 = sorted[Math.ceil(sorted.length * 0.95) - 1].toFixed(1);
      measurement.dataset.fps = fps;
      measurement.textContent = fps + " fps · p95 " + p95 + " ms · " + intervals.length + " samples";
    }
    last = now;
    frameRequest = requestAnimationFrame(frame);
  }

  frameRequest = requestAnimationFrame(frame);
}

function choose(button) {
  for (const item of buttons) item.setAttribute("aria-pressed", item === button);
  svg.setAttribute("aria-label", button.textContent);
  loadScene(scenes[button.dataset.scene]);
}

for (const button of buttons) button.addEventListener("click", () => choose(button));
choose(buttons[0]);
