export const VERSION = 1;
export const BOARD = Object.freeze({ width: 960, height: 540 });
export const LIMITS = Object.freeze({ lines: 440, line: 4096, scenes: 7, elements: 120, duration: 30000 });
export const PRIMITIVES = Object.freeze([
  "rect", "pill", "circle", "ellipse", "diamond", "triangle", "hexagon", "star", "cloud",
  "person", "clock", "flag", "book", "text", "badge", "quote", "callout", "code",
  "line", "arrow", "dashed-arrow", "wave", "spring", "orbit", "atom", "molecule",
  "battery", "resistor", "capacitor", "switch", "magnet", "ray", "globe", "pin",
  "timeline", "grid", "bars", "line-chart", "pie", "plot", "math", "flowchart",
]);
const ANIMATABLE = ["x", "y", "opacity", "rotation"];
const identifier = { type: "string", pattern: "^[A-Za-z][A-Za-z0-9_-]{0,39}$" };
const number = { type: "number", minimum: -10000, maximum: 10000 };
const size = { type: "number", minimum: 4, maximum: 2000 };
const color = { type: "string", pattern: "^#[0-9A-Fa-f]{6}$" };
const time = { type: "integer", minimum: 0, maximum: LIMITS.duration };
const span = { type: "integer", minimum: 1, maximum: LIMITS.duration };
const str = maxLength => ({ type: "string", minLength: 1, maxLength });
const array = (items, maxItems, minItems = 0) => ({ type: "array", items, maxItems, minItems });
const object = (properties, required = Object.keys(properties)) =>
  ({ type: "object", properties, required, additionalProperties: false });

const modelNumber = { type: "number", minimum: -12, maximum: 12 };
const scaleNumber = { type: "number", minimum: 0.05, maximum: 5 };
const modelType = { enum: ["pulsar", "globe", "stellar-cutaway", "horizon", "custom"] };
const model = object({
  type: modelType,
  highlights: array({ enum: ["rotation-axis", "magnetic-beams", "observer", "layers", "horizon", "grid"] }, 6),
  spin: { type: "number", minimum: -4, maximum: 4 },
  meshes: array(object({
    shape: { enum: ["sphere", "cube", "cone", "cylinder", "torus", "octahedron"] },
    position: array(modelNumber, 3, 3),
    scale: array(scaleNumber, 3, 3),
    rotation: array(modelNumber, 3, 3),
    color,
  }, ["shape", "position", "scale", "color"]), 18, 1),
}, ["type"]);
const extraKinds = ["model3d", "diagram", "illustration", "pendulum"];

const data = object({
  values: array(number, 40, 1),
  labels: array(str(60), 12, 1),
  edges: array(array({ type: "integer", minimum: 0, maximum: 11 }, 2, 2), 24, 1),
  formula: str(180),
  expression: str(180),
  linear: array(number, 2, 2),
  domain: array(number, 2, 2),
  yDomain: array(number, 2, 2),
  model,
  svg: str(2600),
  palette: array(color, 3, 3),
  composition: { enum: ["nebula", "stellar-layers", "wavefield"] },
}, []);
const source = object({
  label: str(100),
  url: { type: "string", maxLength: 256, pattern: "^https://[^\\s]+$" },
});
const style = { label: str(160), color, opacity: { type: "number", minimum: 0, maximum: 1 }, rotation: number };
const geometry = { x: number, y: number, w: size, h: size };
const definitions = {
  scene: object({
    v: { const: VERSION }, id: identifier, title: str(100), durationMs: span, sources: array(source, 6),
  }, ["v", "id", "title", "durationMs"]),
  add: object({ id: identifier, kind: { enum: [...PRIMITIVES, ...extraKinds] }, ...geometry, ...style, data },
    ["id", "kind", "x", "y", "w", "h"]),
  update: object({ id: identifier, ...geometry, ...style }, ["id"]),
  animate: object({ id: identifier, property: { enum: ANIMATABLE }, from: number, to: number, at: time, durationMs: span }),
  narrate: object({ text: str(350), at: time, durationMs: span, highlight: identifier }, ["text", "at", "durationMs"]),
  camera: object({ x: number, y: number, zoom: { type: "number", minimum: 0.15, maximum: 8 }, at: time }),
  end: object({}),
};

export const schema = {
  $schema: "http://json-schema.org/draft-07/schema#",
  title: "Agnoton Scene DSL v1 operation",
  oneOf: Object.entries(definitions).map(([op, shape]) => ({
    ...shape, properties: { op: { const: op }, ...shape.properties }, required: ["op", ...shape.required],
  })),
};

function conforms(value, shape) {
  if ("const" in shape) return value === shape.const;
  if (shape.enum) return shape.enum.includes(value);
  switch (shape.type) {
    case "object":
      return value !== null && typeof value === "object" && !Array.isArray(value) &&
        shape.required.every(key => Object.hasOwn(value, key)) &&
        Object.keys(value).every(key => Object.hasOwn(shape.properties, key) && conforms(value[key], shape.properties[key]));
    case "array":
      return Array.isArray(value) && value.length >= shape.minItems && value.length <= shape.maxItems &&
        value.every(item => conforms(item, shape.items));
    case "string":
      return typeof value === "string" && value.length >= (shape.minLength ?? 0) &&
        value.length <= (shape.maxLength ?? LIMITS.line) && (!shape.pattern || new RegExp(shape.pattern, "u").test(value));
    default:
      return Number.isFinite(value) && (shape.type !== "integer" || Number.isInteger(value)) &&
        value >= shape.minimum && value <= shape.maximum;
  }
}

export function createDocument() {
  return { scenes: [], current: null, count: 0, closed: false };
}

function reject(reason) {
  throw new Error("Scene DSL: " + reason);
}

function parseLine(line) {
  if (typeof line !== "string" || line.length > LIMITS.line) reject("line too long");
  let operation;
  try { operation = JSON.parse(line); } catch { reject("invalid JSON line"); }
  const shape = Object.hasOwn(definitions, operation?.op) && definitions[operation.op];
  if (!shape) reject("unknown operation");
  const { op, ...fields } = operation;
  if (!conforms(fields, shape)) reject("invalid " + op);
  return operation;
}

function validateElement(node) {
  const { kind, data: fields = {} } = node;
  if (kind === "model3d" && (!fields.model || (fields.model.type === "custom" && !fields.model.meshes))) {
    reject("valid model descriptor required");
  }
  if (kind === "diagram" && !fields.svg) reject("SVG diagram required");
  if (kind === "illustration" && !fields.composition) reject("illustration composition required");
  if (kind === "pendulum") {
    const [length, angle, damping] = fields.values ?? [];
    if (fields.values?.length !== 3 || length < .1 || length > 8 || angle < 1 || angle > 30 || damping < 0 || damping > .75) {
      reject("invalid pendulum parameters");
    }
  }
  if ((kind === "math" || kind === "plot") && !fields.formula) reject("formula required");
  if (fields.expression || fields.linear) {
    if (kind !== "math" || (fields.expression && fields.linear)) reject("invalid computation");
    if (fields.linear?.[0] === 0) reject("linear coefficient must be nonzero");
  }
  if ([fields.domain, fields.yDomain].some(domain => domain && domain[1] <= domain[0])) reject("invalid plot domain");
  if (kind === "flowchart") {
    if (!fields.labels || !fields.edges || fields.edges.some(edge => edge.some(i => i >= fields.labels.length))) {
      reject("invalid flowchart");
    }
  }
  if (kind === "pie" && fields.values?.some(value => value <= 0)) reject("pie values must be positive");
}

function applyToScene(scene, operation) {
  const { op, id, at, durationMs, ...rest } = operation;
  switch (op) {
    case "add":
      if (scene.nodes.has(id) || scene.nodes.size >= LIMITS.elements) reject("duplicate or excessive elements");
      validateElement(rest);
      if (rest.kind === "model3d" && [...scene.nodes.values()].some(node => node.kind === "model3d")) {
        reject("one 3D viewport per scene");
      }
      scene.nodes.set(id, { id, ...rest });
      return;
    case "update":
      if (!scene.nodes.has(id) || !Object.keys(rest).length) reject("missing target or empty update");
      scene.nodes.set(id, { ...scene.nodes.get(id), ...rest });
      return;
    case "animate":
      if (!scene.nodes.has(id) || at + durationMs > scene.durationMs ||
          (rest.property === "opacity" && [rest.from, rest.to].some(value => value < 0 || value > 1))) {
        reject("invalid animation target or timing");
      }
      scene.animations.push({ id, at, durationMs, ...rest });
      return;
    case "narrate": {
      const last = scene.narration.at(-1);
      if (at + durationMs > scene.durationMs || (rest.highlight && !scene.nodes.has(rest.highlight)) ||
          (last && last.at + last.durationMs > at)) reject("invalid narration timing or target");
      scene.narration.push({ at, durationMs, ...rest });
      return;
    }
    case "camera":
      if (at > scene.durationMs) reject("invalid camera time");
      scene.cameras.push({ at, ...rest });
      scene.cameras.sort((a, b) => a.at - b.at);
      return;
    default:
      reject("unexpected operation");
  }
}

/** A rejected line leaves the retained model untouched. */
export function appendLine(document, line) {
  const operation = parseLine(line);
  if (document.closed || document.count >= LIMITS.lines) reject("stream already ended or too many operations");
  if (operation.op === "scene") {
    if (document.scenes.length >= LIMITS.scenes || document.scenes.some(scene => scene.id === operation.id)) {
      reject("duplicate or excessive scenes");
    }
    if (document.current?.nodes.size === 0) reject("empty scene");
    const { id, title, durationMs, sources = [] } = operation;
    document.current = { id, title, durationMs, sources, nodes: new Map(), animations: [], narration: [], cameras: [] };
    document.scenes.push(document.current);
  } else {
    if (!document.current) reject("scene header required");
    if (operation.op === "end") {
      if (document.current.nodes.size === 0) reject("empty scene");
      document.closed = true;
    } else {
      applyToScene(document.current, operation);
    }
  }
  document.count++;
  return operation;
}

export function parseDocument(lines) {
  const document = createDocument();
  for (const line of lines) appendLine(document, line);
  if (!document.closed) reject("incomplete stream");
  return document;
}

export function frame(scene, elapsed) {
  const values = new Map();
  for (const animation of scene.animations) {
    if (elapsed < animation.at) continue;
    const progress = Math.min(1, (elapsed - animation.at) / animation.durationMs);
    const value = animation.from + progress * (animation.to - animation.from);
    const props = values.get(animation.id) ?? {};
    props[animation.property] = value;
    values.set(animation.id, props);
  }
  const narration = scene.narration.find(item => elapsed >= item.at && elapsed < item.at + item.durationMs);
  const camera = scene.cameras.findLast(item => item.at <= elapsed);
  return { values, narration, camera };
}
