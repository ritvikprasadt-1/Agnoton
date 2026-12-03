import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
import assert from "node:assert/strict";
import { test } from "node:test";
import Ajv from "ajv";
import { library, exampleLines } from "../web/explainer/catalog.mjs";
import { appendLine, createDocument, frame, parseDocument, PRIMITIVES, schema } from "../web/explainer/dsl.mjs";

import { allPrimitives } from "../tools/fixtures.mjs";

const read = name => JSON.parse(readFileSync(new URL(name, import.meta.url)));
const golden = read("./golden.json");
const validator = new Ajv().compile(schema);
const line = JSON.stringify;
const example = exampleLines(library[0]);

test("published JSON Schema matches the runtime validator definition", () => {
  assert.deepEqual(read("../scene-v1.schema.json"), schema);
});

test("the library contains exactly 20 distinct prompts", () => {
  assert.equal(library.length, 20);
  assert.equal(new Set(library.map(item => item.prompt)).size, 20);
});

for (const item of library) {
  test(item.prompt, () => {
    const lines = exampleLines(item);
    assert.equal(createHash("sha256").update(lines.join("\n")).digest("hex"), golden[item.id]);
    for (const entry of lines) assert.ok(validator(JSON.parse(entry)), JSON.stringify(validator.errors));
    const result = parseDocument(lines);
    assert.equal(result.scenes.length, 3);
    for (const scene of result.scenes) {
      assert.ok(scene.nodes.size > 0);
      assert.equal(scene.sources[0].url, item.source.url);
      assert.equal(scene.narration.length, 1);
      assert.equal(frame(scene, 425).values.get("subject").opacity, 0.675);
      assert.equal(frame(scene, scene.durationMs).narration, undefined);
    }
  });
}

test("all 42 primitive types survive reduction", () => {
  assert.equal(PRIMITIVES.length, 42);
  const result = parseDocument(allPrimitives());
  assert.deepEqual([...result.scenes[0].nodes.values()].map(node => node.kind), PRIMITIVES);
});

test("rejected operations leave retained state unchanged", () => {
  const book = createDocument();
  for (const entry of example.slice(0, 2)) appendLine(book, entry);
  const invalid = [
    '{"op":"add","kind":"script"}', '{"op":"__proto__"}', 'null', '[]', '{"op":"update","id":"missing","x":0}',
    '{"op":"update","id":"subject","__proto__":{}}', '{"op":"animate","id":"subject","property":"opacity","from":0,"to":2,"at":0,"durationMs":1}',
    '{"op":"camera","at":99999,"x":1,"y":1,"zoom":1}', '{"op":"note","text":"invalid"}',
    '{"op":"scene","v":1,"id":"new","title":"unsafe","durationMs":10,"sources":[{"label":"bad","url":"javascript:alert(1)"}]}',
  ];
  for (const entry of invalid) {
    assert.throws(() => appendLine(book, entry), /Scene DSL/);
    assert.equal(book.count, 2);
    assert.equal(book.current.nodes.size, 1);
  }
  assert.throws(() => parseDocument(example.slice(0, -1)), /incomplete/);
  assert.throws(() => appendLine(book, " ".repeat(4097)), /too long/);
});

test("applies update, camera and timeline while preserving valid seek state", () => {
  const book = createDocument();
  for (const entry of example.slice(0, 4)) appendLine(book, entry);
  for (const op of [
    { op: "update", id: "subject", x: 15, color: "#FFFFFF" },
    { op: "camera", x: 32, y: 12, zoom: 2, at: 100 },
  ]) appendLine(book, line(op));
  assert.equal(book.current.nodes.get("subject").x, 15);
  assert.equal(frame(book.current, 99).camera, undefined);
  assert.deepEqual(frame(book.current, 100).camera, { x: 32, y: 12, zoom: 2, at: 100 });
  assert.equal(frame(book.current, 425).narration.highlight, "subject");
});
