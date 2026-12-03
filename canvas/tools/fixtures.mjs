import { PRIMITIVES } from "../web/explainer/dsl.mjs";

const line = JSON.stringify;

export function allPrimitives() {
  const data = { labels: ["First", "Second", "Third"], values: [1, 3, 2], edges: [[0, 1], [1, 2]] };
  return [
    line({ op: "scene", v: 1, title: "All primitives", id: "all", durationMs: 4000 }),
    ...PRIMITIVES.map((kind, index) => line({
      op: "add", id: "node" + index, kind, x: (index % 7) * 136 + 6, y: Math.floor(index / 7) * 88 + 6,
      w: 120, h: 68, label: kind, data: {
        ...data, ...(kind === "math" ? { formula: "x^2+1" } : {}), ...(kind === "plot" ? { formula: "sin(x)" } : {}),
      },
    })),
    line({ op: "end" }),
  ];
}
