import { axisTicks, plotSamples } from "./plot.mjs";
import { safeDiagram, illustrate } from "./visual-art.mjs";
import { arithmetic, math, strokes } from "./vendor.mjs";
import { pendulumAngle } from "./pendulum.mjs";

export const SVG_NS = "http://www.w3.org/2000/svg";
export const COLOR = { accent: "#8df5cf", text: "#f4f4ff", muted: "#bbc1e2", panel: "#191f37", grid: "#43506d", gold: "#ffca9e" };

export function el(tag, props = {}, content) {
  const element = document.createElementNS(SVG_NS, tag);
  for (const [name, value] of Object.entries(props)) element.setAttribute(name, value);
  if (content !== undefined) element.textContent = content;
  return element;
}

function label(text, x, y, size = 30, props = {}) {
  return el("text", { x, y, fill: COLOR.text, "font-size": size, "text-anchor": "middle", "dominant-baseline": "middle", ...props }, text);
}

function path(d, color, props = {}) {
  return el("path", { d, fill: "none", stroke: color, "stroke-width": 4, "stroke-linecap": "round", "stroke-linejoin": "round", ...props });
}

function poly(points, ink, props) {
  return path("M " + points.map(point => point.join(",")).join(" L ") + " Z", ink, props);
}

function rect(w, h, ink, corner = 18) {
  return el("rect", { x: 3, y: 3, width: w - 6, height: h - 6, rx: corner, fill: COLOR.panel, stroke: ink, "stroke-width": 3 });
}

function circle(cx, cy, r, fill, props = {}) {
  return el("circle", { cx, cy, r, fill, ...props });
}

function writeLines(group, text, w, h, mono = false) {
  const lines = String(text || "").split("\n").slice(0, 6).flatMap(line => line.match(/.{1,38}(?:\s|$)|.{1,38}/gu) || [""]);
  const fontSize = Math.max(12, Math.min(31, w / 24, h / (lines.length + 2)));
  lines.slice(0, 8).forEach((line, i, visible) => {
    group.append(label(line.trim(), w / 2, h / 2 + (i - (visible.length - 1) / 2) * fontSize * 1.3, fontSize,
      mono ? { "font-family": "monospace" } : {}));
  });
}

const shapes = {
  rect: (w, h, ink) => rect(w, h, ink),
  pill: (w, h, ink) => rect(w, h, ink, h / 2),
  circle: (w, h, ink) => circle(w / 2, h / 2, Math.min(w, h) / 2 - 4, COLOR.panel, { stroke: ink, "stroke-width": 4 }),
  ellipse: (w, h, ink) => el("ellipse", { cx: w / 2, cy: h / 2, rx: w / 2 - 4, ry: h / 2 - 4,
    fill: COLOR.panel, stroke: ink, "stroke-width": 4 }),
  diamond: (w, h, ink) => poly([[w / 2, 4], [w - 4, h / 2], [w / 2, h - 4], [4, h / 2]], ink, { fill: COLOR.panel }),
  triangle: (w, h, ink) => poly([[w / 2, 4], [w - 4, h - 4], [4, h - 4]], ink, { fill: COLOR.panel }),
  hexagon: (w, h, ink) => poly([[w * .25, 4], [w * .75, 4], [w - 4, h / 2], [w * .75, h - 4], [w * .25, h - 4], [4, h / 2]], ink, { fill: COLOR.panel }),
  star: (w, h, ink) => poly(Array.from({ length: 10 }, (_, i) => {
    const angle = -Math.PI / 2 + i * Math.PI / 5, radius = i % 2 === 0 ? .47 : .2;
    return [w / 2 + Math.cos(angle) * w * radius, h / 2 + Math.sin(angle) * h * radius];
  }), ink, { fill: COLOR.panel }),
  cloud: (w, h, ink) => path("M" + .18*w + " " + .74*h + " Q0 " + .7*h + "  " + .12*w + " " + .5*h +
    " Q" + .17*w + " " + .42*h + " " + .3*w + " " + .46*h + " Q" + .39*w + " " + .08*h + " " + .61*w +
    " " + .31*h + " Q" + .72*w + " " + .22*h + " " + .79*w + " " + .49*h + " Q" + .97*w + " " + .4*h +
    " " + .92*w + " " + .65*h + " Q" + .91*w + " " + .77*h + " " + .72*w + " " + .74*h + " Z", ink, { fill: COLOR.panel }),
};

function arrow(w, h, ink, dashed = false) {
  const y = h / 2, head = Math.min(h * .25, w * .16);
  const group = el("g");
  group.append(path("M4 " + y + " H" + (w - 5), ink, dashed ? { "stroke-dasharray": "12 10" } : {}),
    path("M " + (w - head - 6) + " " + (y - head * .5) + " L" + (w - 5) + " " + y + " L" +
      (w - head - 6) + " " + (y + head * .5), ink));
  return group;
}

function sampledCurve(w, h, amplitude, count) {
  return Array.from({ length: 65 }, (_, i) =>
    (i * w / 64).toFixed(1) + "," + (h / 2 + Math.sin(i * Math.PI * count / 32) * amplitude).toFixed(1))
    .join(" L ");
}

function orbit(group, w, h, ink, atom = false, names = []) {
  const x = w / 2, y = h / 2, r = Math.min(x, y) * .81;
  for (const factor of [.73, 1, 1.1]) {
    const main = factor === 1;
    group.append(circle(x, y, r * factor, "none", {
      stroke: main ? ink : COLOR.grid,
      "stroke-width": main ? 3 : 2,
      "stroke-dasharray": main ? "8 12" : "none",
      opacity: main ? .56 : .9,
    }));
  }
  if (atom) {
    for (const angle of [0, 60, 120]) group.append(el("ellipse", {
      cx: x, cy: y, rx: r, ry: r * .39, fill: "none", stroke: ink, "stroke-width": 3, transform: "rotate(" + angle + " " + x + " " + y + ")",
    }));
  }
  group.append(circle(x, y, r * .36, "#205339", { stroke: ink, "stroke-width": 4 }),
    circle(x, y, r * .27, "none", { stroke: ink, "stroke-width": 2, opacity: .4 }));
  const position = el("g", { "data-orbiter": x + " " + y });
  const sx = x + r * .73, sy = y - r * Math.sqrt(1 - .73 * .73);
  position.append(circle(sx, sy, r * .14, COLOR.gold, { opacity: .17 }),
    circle(sx, sy, r * .07, COLOR.gold));
  group.append(position);
  if (names[0]) group.append(label(names[0], x, y, Math.max(9, w * .037)));
  if (names[1]) {
    group.append(path("M" + (x + r * .96) + " " + y + " h" + r * .5, COLOR.muted, { "stroke-width": 2 }),
      label(names[1], x + r * 1.57, y, Math.max(9, w * .04), { "text-anchor": "start" }));
  }
}

function pictogram(group, kind, w, h, ink) {
  const paths = {
    person: "M33 88 Q33 53 50 53 Q67 53 67 88 M39 30 A11 11 0 1 0 61 30 A11 11 0 1 0 39 30",
    flag: "M27 87 V13 Q50 5 73 18 V49 Q50 36 27 45",
    clock: "M50 11 A39 39 0 1 0 50 89 A39 39 0 1 0 50 11 M50 25 V50 L68 61",
    book: "M50 23 Q32 12 12 20 V75 Q30 70 50 84 Q70 70 88 75 V20 Q68 12 50 23 V83",
    battery: "M12 50 H40 M40 25 V75 M56 36 V64 M56 50 H88 M32 19 H22 M27 14 V24 M63 20 H74",
    resistor: "M8 50 H24 L31 32 L43 68 L55 32 L67 68 L76 50 H92",
    capacitor: "M8 50 H42 M42 24 V76 M58 24 V76 M58 50 H92",
    switch: "M8 50 H28 M28 50 L64 28 M68 50 H92 M29 50 A3 3 0 1 0 35 50 M62 50 A3 3 0 1 0 68 50",
    magnet: "M25 30 V61 Q25 82 50 82 Q75 82 75 61 V30 M35 30 V60 Q35 72 50 72 Q65 72 65 60 V30 M24 47 H36 M64 47 H76",
    ray: "M12 76 L85 24 M76 24 H85 V33 M20 25 L34 39 M49 15 L53 29 M77 63 L85 76",
    pin: "M50 86 Q18 53 22 38 Q24 17 50 15 Q76 17 78 38 Q82 53 50 86 M39 42 A11 11 0 1 0 61 42 A11 11 0 1 0 39 42",
    globe: "M50 11 A39 39 0 1 0 50 89 A39 39 0 1 0 50 11 M11 50 H89 M50 11 Q18 50 50 89 Q82 50 50 11 M19 31 Q50 46 81 31 M19 69 Q50 54 81 69",
    molecule: "M30 33 L50 56 L74 30 M50 56 L63 81 M20 28 A10 10 0 1 0 40 28 A10 10 0 1 0 20 28 M64 23 A10 10 0 1 0 84 23 A10 10 0 1 0 64 23 M40 59 A10 10 0 1 0 60 59 A10 10 0 1 0 40 59 M55 80 A8 8 0 1 0 71 80 A8 8 0 1 0 55 80",
  };
  const size = Math.min(w, h);
  const item = path(paths[kind], ink, { transform: "translate(" + (w - size) / 2 + " " + (h - size) / 2 + ") scale(" + size / 100 + ")" });
  group.append(item);
}

function cards(group, w, h, items, ink, type) {
  const cols = type === "timeline" ? items.length : Math.ceil(Math.sqrt(items.length));
  const rows = Math.ceil(items.length / cols);
  const stepX = w / cols, stepY = h / rows;
  if (type === "timeline") group.append(path("M30 " + h / 2 + " H" + (w - 30), ink));
  items.forEach((value, i) => {
    const x = (i % cols + .5) * stepX, y = (Math.floor(i / cols) + .5) * stepY;
    if (type === "timeline") {
      group.append(circle(x, y, 10, ink), label(value, x, y + 40, Math.min(26, stepX / 7)));
    } else {
      const tile = rect(stepX * .83, stepY * .7, COLOR.grid);
      tile.setAttribute("x", x - stepX * .415);
      tile.setAttribute("y", y - stepY * .35);
      group.append(tile, label(value, x, y, Math.min(29, stepX / 6)));
    }
  });
}

function graph(group, w, h, values, ink, bars = false, names = []) {
  const pad = Math.min(w / 8, h / 7, 34);
  const lo = Math.min(...values, 0);
  const hi = Math.max(...values, lo + 1);
  const step = (w - pad * 2) / Math.max(1, values.length - (bars ? 0 : 1));
  const y = value => h - pad - (value - lo) / (hi - lo) * (h - pad * 2);
  group.append(path("M" + pad + " " + pad + " V" + (h - pad) + " H" + (w - pad), COLOR.grid));
  if (bars) {
    values.forEach((value, i) => {
      const x = pad + (i + .5) * step;
      group.append(el("rect", { x: x - step * .28, y: Math.min(y(value), y(0)), width: step * .56,
        height: Math.max(1, Math.abs(y(value) - y(0))), fill: ink, opacity: .78, rx: 4 }));
      if (values.length < 9) group.append(label(String(value), x, Math.max(17, y(value) - 16), 19));
      if (names[i]) group.append(label(names[i], x, h - pad / 2, Math.min(20, step / 8)));
    });
  } else {
    const points = values.map((value, i) => (pad + i * step) + "," + y(value));
    group.append(path("M" + points.join(" L "), ink));
    if (values.length < 9) points.forEach((point, i) => {
      const [x, cy] = point.split(",").map(Number);
      group.append(circle(x, cy, 6, ink), label(String(values[i]), x, Math.max(18, cy - 21), 18));
    });
  }
}

function pie(group, w, h, values, names, ink) {
  const r = Math.min(w, h) * .35, cx = w / 2, cy = h * .45;
  const total = values.reduce((a, b) => a + b, 0);
  let start = -Math.PI / 2;
  values.forEach((value, i) => {
    const angle = 2 * Math.PI * value / total, end = start + angle;
    const arc = [start, end - 1e-6].map(a => (cx + Math.cos(a) * r) + "," + (cy + Math.sin(a) * r));
    group.append(path("M" + cx + "," + cy + " L" + arc[0] + " A " + r + " " + r + " 0 " +
      (angle > Math.PI ? "1" : "0") + " 1 " + arc[1] + " Z", COLOR.panel, { fill: i % 2 ? COLOR.gold : ink, opacity: 1 - (i % 4) * .14 }));
    start = end;
  });
  if (names.length) writeLines(group,
    names.map((name, i) => name + " " + Math.round(values[i] / total * 100) + "%").join("   /   "),
    w, h * .2, false);
  if (names.length) Array.from(group.querySelectorAll("text")).forEach(t => t.setAttribute("transform", "translate(0 " + h * .85 + ")"));
}

const approvedFunctions = new Set(["sin","cos","tan","sqrt","abs","exp","log"]);
async function compileExpression(formula, allowVariable) {
  if (!/^[0-9a-z+*/^(). \t-]+$/.test(formula) || formula.length > 180) throw new Error("Unsupported expression");
  const { parse } = await arithmetic();
  const ast = parse(formula);
  let nodes = 0;
  ast.traverse((node, property, parent) => {
    nodes++;
    if (nodes > 65) throw new Error("Plot expression too large");
    if (node.isConstantNode && typeof node.value === "number" && Number.isFinite(node.value)) return;
    if (node.isSymbolNode && (["pi", "e"].includes(node.name) || (allowVariable && node.name === "x") || (property === "fn" && parent?.isFunctionNode))) return;
    if (node.isOperatorNode && ["+", "-", "*", "/", "^"].includes(node.op)) return;
    if (node.isParenthesisNode) return;
    if (node.isFunctionNode && approvedFunctions.has(node.name) && node.args.length === 1) return;
    throw new Error("Unsupported plot operation");
  });
  return ast.compile();
}

let plotSequence = 0;
async function drawPlot(group, node, ink) {
  const [xmin, xmax] = node.data.domain ?? [-5, 5];
  const code = await compileExpression(node.data.formula, true);
  const { yRange, segments } = plotSamples(x => code.evaluate({ x }), [xmin, xmax], node.data.yDomain);
  const [ymin, ymax] = yRange;
  const x0 = node.w * .1, x1 = node.w * .94, y0 = node.h * .12, y1 = node.h * .80;
  const fx = x => x0 + (x - xmin) / (xmax - xmin) * (x1 - x0);
  const fy = y => y1 - (y - ymin) / (ymax - ymin) * (y1 - y0);
  group.append(el("rect", { x: x0, y: y0, width: x1 - x0, height: y1 - y0, rx: 5, fill: "#191f37" }));
  const font = Math.min(24, node.w * .037, node.h * .073);
  for (const tick of axisTicks([xmin, xmax])) {
    const x = fx(tick);
    group.append(path("M" + x + " " + y0 + " V" + y1, tick === 0 ? COLOR.muted : COLOR.grid, { "stroke-width": 2 }),
      label(String(tick), x, y1 + font * .9, font, { fill: COLOR.muted }));
  }
  for (const tick of axisTicks(yRange)) {
    const y = fy(tick);
    group.append(path("M" + x0 + " " + y + " H" + x1, tick === 0 ? COLOR.muted : COLOR.grid, { "stroke-width": 2 }),
      label(String(tick), x0 - 7, y, font, { "text-anchor": "end", fill: COLOR.muted }));
  }
  const clipId = "plot-" + (++plotSequence);
  const defs = el("defs"), clip = el("clipPath", { id: clipId });
  clip.append(el("rect", { x: x0, y: y0, width: x1 - x0, height: y1 - y0 }));
  defs.append(clip); group.append(defs);
  const curve = segments.map(segment => "M" + segment.map(point =>
    fx(point.x).toFixed(2) + " " + fy(point.y).toFixed(2)).join(" L")).join(" ");
  group.append(path(curve, ink, { "clip-path": "url(#" + clipId + ")", "data-curve": "" }),
    label("y = " + node.data.formula, node.w * .52, node.h * .95, font, { fill: COLOR.text }));
}

async function computedMath(group, node, ink) {
  const { expression, linear } = node.data;
  if (!expression && !linear) return;
  try {
    const statement = expression ?? "-(" + linear[1] + ")/(" + linear[0] + ")";
    const value = (await compileExpression(statement, false)).evaluate();
    if (!Number.isFinite(value)) throw new Error("Undefined result");
    const formatted = Number(value.toPrecision(10)).toString();
    group.append(label((linear ? "x = " : "Result: ") + formatted, node.w / 2, node.h * .86,
      Math.min(31, node.h * .1), { fill: ink, "data-computation": "" }));
  } catch {
    group.append(label("Calculation unavailable", node.w / 2, node.h * .86, 22, { fill: COLOR.muted }));
  }
}

function flowDiagram(group, node, ink) {
  const { labels, edges } = node.data;
  const cols = Math.min(4, labels.length);
  const rows = Math.ceil(labels.length / cols);
  const cellW = node.w / cols;
  const cellH = node.h / rows;
  const tileW = cellW * .69;
  const tileH = Math.min(cellH * .52, tileW * .40);
  const centers = labels.map((_, i) => ({
    x: (i % cols + .5) * cellW, y: (Math.floor(i / cols) + .5) * cellH,
  }));
  const connectors = el("g", { "data-flow-connectors": "" });
  for (const [from, to] of edges) {
    const a = centers[from], b = centers[to];
    if (from === to) {
      const x = a.x, y = a.y - tileH * .5;
      connectors.append(path("M" + (x - 8) + " " + y + " c-20 -22 36 -22 16 0", ink));
      continue;
    }
    const horizontal = a.y === b.y;
    const dx = Math.sign(b.x - a.x), dy = Math.sign(b.y - a.y);
    const begin = horizontal ? { x: a.x + dx * tileW / 2, y: a.y } : { x: a.x, y: a.y + dy * tileH / 2 };
    const end = horizontal ? { x: b.x - dx * tileW / 2, y: b.y } : { x: b.x, y: b.y - dy * tileH / 2 };
    const middle = (begin.y + end.y) / 2;
    const span = horizontal ? " H" + end.x : " V" + middle + " H" + end.x + " V" + end.y;
    const cap = Math.min(10, tileH * .21);
    const head = horizontal
      ? [[end.x - dx * cap, end.y - cap / 2], [end.x, end.y], [end.x - dx * cap, end.y + cap / 2]]
      : [[end.x - cap / 2, end.y - dy * cap], [end.x, end.y], [end.x + cap / 2, end.y - dy * cap]];
    connectors.append(path("M" + begin.x + " " + begin.y + span, ink, { "stroke-width": 2 }),
      poly(head, ink, { fill: ink, "stroke-width": 1 }));
  }
  group.append(connectors);
  labels.forEach((value, i) => {
    const tile = el("g", { transform: "translate(" + (centers[i].x - tileW / 2) + " " + (centers[i].y - tileH / 2) + ")" });
    tile.append(rect(tileW, tileH, ink, Math.min(10, tileH / 4)));
    const font = Math.max(5, Math.min(28, (tileW - 5) / Math.max(5, value.length * .6), tileH * .43));
    tile.append(label(value, tileW / 2, tileH / 2, font));
    group.append(tile);
  });
}

async function addFlow(group, node, ink) {
  const { default: assets } = await import("./mermaid-diagrams.mjs");
  const source = assets[JSON.stringify([node.data.labels, node.data.edges])];
  if (!source) {
    flowDiagram(group, node, ink);
    return;
  }
  const image = new DOMParser().parseFromString(source, "image/svg+xml").documentElement;
  image.setAttribute("width", node.w);
  image.setAttribute("height", node.h);
  group.append(document.importNode(image, true));
}

function addRich(group, node, ink) {
  if (node.kind === "math") {
    const foreign = el("foreignObject", { width: node.w, height: node.h });
    const layout = document.createElementNS("http://www.w3.org/1999/xhtml", "div");
    layout.className = "math-layout";
    foreign.append(layout);
    group.append(foreign);
    const fallback = label(node.data.formula, node.w / 2, node.h / 2, Math.min(29, node.w / 20), { "data-math-fallback": "" });
    fallback.setAttribute("visibility", "hidden");
    group.append(fallback);
    const typeset = math().then(katex => {
      if (typeof MathMLElement !== "function") throw new Error("Native MathML unavailable");
      katex.render(node.data.formula, layout, {
        output: "mathml", displayMode: true, trust: false, throwOnError: true, strict: "error", maxExpand: 120, maxSize: 10,
      });
    }).catch(() => { foreign.remove(); fallback.removeAttribute("visibility"); });
    return Promise.all([typeset, computedMath(group, node, ink)]);
  }
  if (node.kind === "plot") {
    return drawPlot(group, node, ink).catch(() => writeLines(group, "Plot expression unavailable", node.w, node.h));
  }
  if (node.kind === "flowchart") return addFlow(group, node, ink);
  return Promise.resolve();
}

export function movePendulum(arm, node, time) {
  const angle = pendulumAngle(node.data.values, time / 1000) * 180 / Math.PI;
  arm.setAttribute("transform", `rotate(${angle} ${node.w / 2} ${node.h * .16})`);
}

function paintPendulum(group, node, ink) {
  const { w, h, data } = node;
  const x = w / 2, y = h * .16, length = h * .57;
  const arc = path(`M${x - length / 2} ${y + length * .866} A${length} ${length} 0 0 0 ${x + length / 2} ${y + length * .866}`, COLOR.grid);
  const arm = el("g", { "data-pendulum": "" });
  arm.append(path(`M${x} ${y} V${y + length}`, ink), circle(x, y + length, h * .085, "#f5b282", { stroke: "#ffe2bc", "stroke-width": 4 }));
  group.append(
    path(`M${x} ${y} V${y + length * 1.16}`, COLOR.grid, { "stroke-dasharray": "9 10" }), arc,
    arm, circle(x, y, h * .025, ink),
    label("Length  " + data.values[0] + " m", w * .25, h * .93, 24),
    label("Release angle  " + data.values[1] + "°", w * .75, h * .93, 24),
  );
  movePendulum(arm, node, 0);
}

export function paint(group, node, sketch = false) {
  const { kind, w, h, label: text, data = {} } = node, ink = node.color || COLOR.accent;
  if (kind === "diagram") {
    try { group.append(safeDiagram(data.svg, w, h)); }
    catch { writeLines(group, "Diagram unavailable", w, h); }
  } else if (kind === "pendulum") {
    paintPendulum(group, node, ink);
  } else if (kind === "illustration") {
    illustrate(group, node, el);
  } else if (kind === "model3d") {
    group.dataset.model = "true";
    illustrate(group, { ...node, data: { composition: "nebula" } }, el);
    orbit(group, w, h, ink, data.model.type === "pulsar", []);
    group.append(label("3D scene preview", w / 2, h * .9, 24));
  } else if (kind in shapes) {
    group.append(shapes[kind](w, h, ink));
    if (text) writeLines(group, text, w, h);
    if (sketch && ["rect","pill","circle","ellipse"].includes(kind)) {
      return strokes().then(rough => {
        const painter = rough.svg(group.ownerSVGElement);
        const pen = { seed: 7, stroke: ink, strokeWidth: 2, roughness: 1.5 };
        group.append(kind === "circle" || kind === "ellipse" ? painter.ellipse(w/2, h/2, w-9, h-9, pen) :
          painter.rectangle(4, 4, w-8, h-8, pen));
      });
    }
  } else if (["arrow", "dashed-arrow", "line", "wave", "spring"].includes(kind)) {
    if (kind.endsWith("arrow")) group.append(arrow(w, h, ink, kind === "dashed-arrow"));
    else if (kind === "line") group.append(path("M0 " + h / 2 + " H" + w, ink));
    else group.append(path("M " + sampledCurve(w, h, h * .22, kind === "wave" ? 2 : 8), ink));
    if (text) group.append(label(text, w / 2, h * .85, Math.min(25, h / 3)));
  } else if (["orbit", "atom"].includes(kind)) {
    orbit(group, w, h, ink, kind === "atom", data.labels);
  } else if (["timeline", "grid"].includes(kind)) {
    cards(group, w, h, data.labels ?? ["One", "Two", "Three"], ink, kind);
  } else if (kind === "pie") {
    pie(group, w, h, data.values || [1, 2], data.labels || [], ink);
  } else if (kind === "bars" || kind === "line-chart") {
    graph(group, w, h, data.values || [2, 4, 3, 5], ink, kind === "bars", data.labels);
  } else if (["math", "plot", "flowchart"].includes(kind)) {
    return addRich(group, node, ink);
  } else if (["text", "badge", "quote", "callout", "code"].includes(kind)) {
    if (kind !== "text") group.append(rect(w, h, kind === "callout" ? COLOR.gold : COLOR.grid, kind === "badge" ? h / 2 : 18));
    writeLines(group, text || (data.labels?.join("\n") ?? kind), w, h, kind === "code");
  } else {
    pictogram(group, kind, w, h, ink);
  }
  return Promise.resolve();
}
