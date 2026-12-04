import { BOARD, parseDocument } from "./dsl.mjs";
import { pendulumLesson } from "./pendulum.mjs";

export const TOOLS = Object.freeze([
  "draw_diagram", "plot_graph", "render_3d_scene", "generate_illustration",
]);

const diagram = (labels, edges) => ({ labels, edges });
const call = (tool, args) => ({ tool, args });
const scene = (title, narration, visual) => ({ title, narration, visual });
const model = (type, highlights, spin) => call("render_3d_scene", { model_type: type, highlights, spin });
const palette = ["#3b2a92", "#ff83b2", "#79ebfc"];

export const STUDIO_LESSONS = [
  {
    id: "pulsar", title: "Pulsar · The cosmic lighthouse",
    source: { label: "NASA · Neutron stars", url: "https://imagine.gsfc.nasa.gov/science/objects/neutron_stars1.html" },
    scenes: [
      scene("A lighthouse in space", "A pulsar is a spinning neutron star. The magnetic axis can tilt away from the rotation axis. Watch the two bright beams sweep around the spinning star.",
        model("pulsar", ["rotation-axis", "magnetic-beams"], 0.52)),
      scene("Why Earth sees a pulse", "The marker is our line of sight. It lights up when the beam sweeps past it. Spin the view to see how the beams move around a different axis.",
        model("pulsar", ["rotation-axis", "magnetic-beams", "observer"], 0.60)),
      scene("A smaller star spins faster", "When a stellar core contracts, more of its mass is closer to the rotation axis. With roughly conserved angular momentum, its spin rate increases. This is the same effect as a skater pulling in their arms.",
        call("draw_diagram", { ...diagram(["Large radius", "Core contracts", "Faster spin"], [[0, 1], [1, 2]]) })),
    ],
  },
  {
    id: "stellar-collapse", title: "From massive star to black hole",
    source: { label: "NASA · Black holes", url: "https://science.nasa.gov/universe/black-holes/" },
    scenes: [
      scene("Inside a massive star", "Pressure gradients balance gravity while the star burns fuel. Successive stages of fusion leave layers around the core. Turn the model to look into the cutaway.",
        model("stellar-cutaway", ["layers"], 0.24)),
      scene("The core collapses", "Fusion beyond the iron group cannot release the energy needed to sustain the core. When support fails, the core collapses. A shock revived by neutrino heating can drive a supernova, and some stars collapse more directly.",
        call("generate_illustration", { detailed_prompt: "A luminous stellar shell expanding from a compact core", composition: "stellar-layers", palette: ["#5a286d", "#ff8a6b", "#ffe2a0"] })),
      scene("The event horizon", "A remnant can be a neutron star or a black hole. Inside a black hole’s event horizon, light cannot send a signal to distant observers. For a nonrotating black hole, a mass five times the Sun gives a radius of about 14.8 kilometres.",
        model("horizon", ["horizon"], 0.36)),
    ],
  },
  {
    id: "earth", title: "Earth · Latitude and longitude",
    source: { label: "NOAA · Latitude and longitude", url: "https://oceanservice.noaa.gov/facts/latitude.html" },
    scenes: [
      scene("A grid around Earth", "Latitude measures the angle north or south of the equator. Longitude measures the angle east or west of the prime meridian. Rotate the globe and follow the crossing lines.",
        model("globe", ["grid", "rotation-axis"], 0.16)),
      scene("Two coordinates locate a point", "A line of latitude alone circles the Earth. A pair of coordinates places you where a parallel and a meridian cross.",
        call("draw_diagram", { ...diagram(["Latitude", "Longitude", "Location"], [[0, 2], [1, 2]]) })),
    ],
  },
];

const fieldsByTool = Object.freeze({
  draw_diagram: ["svg_code", "labels", "edges"],
  plot_graph: ["equation", "x_range", "y_range"],
  render_3d_scene: ["model_type", "highlights", "spin", "meshes"],
  generate_illustration: ["detailed_prompt", "composition", "palette"],
});

function toolElement(visual) {
  const { tool, args } = visual ?? {};
  if (!TOOLS.includes(tool) || !args || typeof args !== "object" || Array.isArray(args) ||
      Object.keys(args).some(key => !fieldsByTool[tool].includes(key))) {
    throw new Error("Invalid visual tool call");
  }
  switch (tool) {
    case "draw_diagram":
      if (args.svg_code !== undefined && (args.labels !== undefined || args.edges !== undefined)) {
        throw new Error("Choose a single diagram source");
      }
      return args.svg_code === undefined
        ? { kind: "flowchart", data: { labels: args.labels, edges: args.edges } }
        : { kind: "diagram", data: { svg: args.svg_code } };
    case "plot_graph":
      return { kind: "plot", data: { formula: args.equation, domain: args.x_range, yDomain: args.y_range } };
    case "render_3d_scene":
      return { kind: "model3d", data: { model: {
        type: args.model_type, highlights: args.highlights, spin: args.spin, meshes: args.meshes,
      } } };
    case "generate_illustration":
      if (typeof args.detailed_prompt !== "string" || !args.detailed_prompt.trim() || args.detailed_prompt.length > 160) {
        throw new Error("A short illustration brief is required");
      }
      return { kind: "illustration", label: args.detailed_prompt,
        data: { composition: args.composition ?? "nebula", palette: args.palette ?? palette } };
  }
}

export function compilePlan(plan) {
  return parseDocument(plan.lines ?? planLines(plan));
}

export function planLines(plan) {
  if (!Array.isArray(plan?.scenes) || !plan.scenes.length || plan.scenes.length > 7 ||
      typeof plan.title !== "string" || !plan.title.trim() || plan.title.length > 100) {
    throw new Error("Invalid lesson plan");
  }
  const lines = plan.scenes.flatMap((item, index) => {
    const visual = toolElement(item?.visual);
    const durationMs = item.durationMs ?? 12500;
    const full = ["model3d", "illustration"].includes(visual.kind);
    return [
      JSON.stringify({ op: "scene", v: 1, id: "chapter-" + (index + 1), title: item.title, durationMs,
        ...(plan.source ? { sources: [plan.source] } : {}) }),
      JSON.stringify({ op: "add", id: "subject", x: full ? 0 : 55, y: full ? 0 : 27,
        w: full ? BOARD.width : 850, h: full ? BOARD.height : 455, color: "#8df5cf", ...visual }),
      JSON.stringify({ op: "narrate", text: item.narration, at: 0, durationMs, highlight: "subject" }),
    ];
  });
  lines.push('{"op":"end"}');
  return lines;
}

const shapes = {
  cube: "cube", box: "cube", sphere: "sphere", cone: "cone",
  cylinder: "cylinder", torus: "torus", octahedron: "octahedron",
};
const topicId = text => text.toLowerCase().trim();
export function localPlan(query) {
  const pendulum = pendulumLesson(query);
  if (pendulum) return pendulum;
  const text = topicId(query);
  const known = STUDIO_LESSONS.find(item => item.id === text || topicId(item.title) === text);
  if (known) return known;
  if (/\bpulsars?\b/u.test(text)) return STUDIO_LESSONS[0];
  if (/\b(?:black holes?|supernova|stellar collapse)\b/u.test(text)) return STUDIO_LESSONS[1];
  if (/\b(?:earth|globe|latitude|longitude)\b/u.test(text) && /\b(?:3d|globe|latitude|longitude)\b/u.test(text)) {
    return STUDIO_LESSONS[2];
  }
  const graph = text.match(/^(?:plot|graph)\s+(?:y\s*=\s*)?(.+?)(?:\s+from\s+(-?\d+(?:\.\d+)?)\s+to\s+(-?\d+(?:\.\d+)?))?$/u);
  if (graph) {
    const equation = graph[1];
    const range = graph[2] === undefined ? [-5, 5] : [Number(graph[2]), Number(graph[3])];
    const title = "y = " + equation.slice(0, 72);
    return { title, scenes: [scene(title, "Every point on this curve is calculated from the equation. Pan or zoom to inspect the curve.",
      call("plot_graph", { equation, x_range: range }))] };
  }
  if (/\b(?:3d|model|rotate|rotating|build|spin)\b/u.test(text)) {
    const names = [...text.matchAll(/\b(cube|box|sphere|cone|cylinder|torus|octahedron)s?\b/gu)].slice(0, 6);
    if (names.length) {
      const count = names.length;
      const title = count === 1 ? "3D " + names[0][1] : "Your 3D geometry model";
      const meshes = names.map(([, name], i) => ({ shape: shapes[name], color: palette[i % palette.length],
        position: [(i - (count - 1) / 2) * 1.6, 0, 0], scale: [.75, .75, .75], rotation: [0, i * .22, 0] }));
      return { title, scenes: [scene(title, "Drag to orbit, pinch to zoom, and press Play to see the geometry turn. Share a GLB to reuse the model.",
        call("render_3d_scene", { model_type: "custom", spin: .45, meshes }))] };
    }
  }
  if (/^(?:illustrate|paint|draw an illustration|generate (?:an )?illustration)\s+/.test(text)) {
    const composition = /(?:star|core|sun)/.test(text) ? "stellar-layers" : /(?:wave|ocean)/.test(text) ? "wavefield" : "nebula";
    return { title: "Abstract illustration", scenes: [scene("Abstract illustration", "An original procedural illustration with layered colour and texture.",
      call("generate_illustration", { detailed_prompt: query.trim().slice(0, 160), composition }))] };
  }
  return null;
}
