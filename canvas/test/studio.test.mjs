import assert from "node:assert/strict";
import { test } from "node:test";
import { compilePlan, localPlan, STUDIO_LESSONS } from "../web/explainer/director.mjs";
import { plotSamples, axisTicks } from "../web/explainer/plot.mjs";

function first(plan) { return compilePlan(plan).scenes[0].nodes.get("subject"); }

test("offline Director selects animated teaching, exact functions and new 3D geometry", () => {
  assert.equal(first(localPlan("What is a pulsar animated?")).data.model.type, "pulsar");
  assert.equal(first(localPlan("How do black holes form?")).data.model.type, "stellar-cutaway");
  assert.equal(first(localPlan("Show the Earth globe in 3D")).data.model.type, "globe");
  const plot = first(localPlan("plot 1/x from -4 to 4"));
  assert.deepEqual(plot.data, { formula: "1/x", domain: [-4, 4] });
  const custom = first(localPlan("Build a 3D cube and sphere"));
  assert.deepEqual(custom.data.model.meshes.map(mesh => mesh.shape), ["cube", "sphere"]);
  assert.equal(first(localPlan("Illustrate a nebula")).data.composition, "nebula");
  assert.equal(localPlan("Can you explain inflation?"), null);
  for (const lesson of STUDIO_LESSONS) assert.ok(compilePlan(lesson).closed);
});

test("Director rejects unsupported tools, malformed geometry and invalid graph ranges", () => {
  const visual = (tool, args) => ({ title: "Probe", scenes: [{ title: "Probe", narration: "Preview.", visual: { tool, args } }] });
  assert.throws(() => compilePlan(visual("execute", {})), /visual tool call/);
  assert.throws(() => compilePlan(visual("render_3d_scene", { model_type: "custom", script: "invalid" })), /visual tool call/);
  assert.throws(() => compilePlan(visual("render_3d_scene", { model_type: "custom" })), /model descriptor/);
  assert.throws(() => compilePlan(visual("plot_graph", { equation: "x", x_range: [5, -5] })), /plot domain/);
});

test("graph samples preserve mathematical values and break at a pole", () => {
  const exact = plotSamples(x => x * x, [-4, 4], undefined, 9);
  assert.deepEqual(exact.segments.flat().map(({ y }) => y), [16, 9, 4, 1, 0, 1, 4, 9, 16]);
  const reciprocal = plotSamples(x => 1 / (x - .11), [-4, 4], [-10, 10]);
  assert.ok(reciprocal.segments.length > 1);
  assert.ok(reciprocal.segments.every(segment => segment.at(0).x > .11 || segment.at(-1).x < .11));
  assert.deepEqual(axisTicks([-4, 4]), [-4, -2, 0, 2, 4]);
});
