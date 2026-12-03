import { build } from "esbuild";
import { cp, mkdir, readFile, readdir, writeFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { join } from "node:path";

const root = fileURLToPath(new URL("../", import.meta.url));
const output = process.argv[2] || join(root, "generated/explainer");
await mkdir(output, { recursive: true });
const { metafile } = await build({
  absWorkingDir: root,
  entryPoints: ["tools/vendor.mjs"],
  outdir: output, bundle: true, splitting: true, format: "esm", minify: true, metafile: true,
  legalComments: "linked", outExtension: { ".js": ".mjs" }, target: ["chrome100"],
});
const katex = join(root, "node_modules/katex");
await cp(join(katex, "dist", "katex.min.css"), join(output, "katex.css"));
await cp(join(katex, "dist", "fonts"), join(output, "fonts"), { recursive: true });

const runtimeModules = new Set(Object.keys(metafile.inputs).map(path =>
  path.match(/^node_modules\/(?:@[^/]+\/)?[^/]+/)?.[0]).filter(Boolean));
// The Mermaid package generates bundled SVG artwork before the Android build.
const mermaid = "node_modules/mermaid";
const packages = [...runtimeModules, mermaid].sort();
const embeddedNotice = {
  "seedrandom": "seedrandom.js",
  "javascript-natural-sort": "naturalSort.js",
};
const notices = [];
for (const directory of packages) {
  const path = join(root, directory);
  const { name, version, license } = JSON.parse(await readFile(join(path, "package.json"), "utf8"));
  if (!["MIT", "Apache-2.0", "BSD-2-Clause", "BSD-3-Clause"].includes(license)) {
    throw new Error("Canvas licence requires owner review: " + name + " (" + license + ")");
  }
  const files = (await readdir(path)).filter(file => /^(licen[cs]e|notice|copying|third_party_notices)(\.|$)/i.test(file));
  const contents = await Promise.all(files.map(file => readFile(join(path, file), "utf8")));
  if (!contents.length && embeddedNotice[name]) {
    const source = await readFile(join(path, embeddedNotice[name]), "utf8");
    const notice = source.match(/^\/\*[\s\S]*?\*\//)?.[0];
    if (notice) contents.push(notice);
  }
  if (!contents.length) throw new Error("Missing Canvas licence notice for " + name);
  const role = directory === mermaid ? "SVG generator" : "runtime";
  notices.push(name + " " + version + " · " + role + " · " + license + "\n\n" + contents.join("\n\n"));
}
await writeFile(join(output, "third-party-notices.txt"), notices.join("\n\n----------------\n\n"));
console.log("Checked " + runtimeModules.size + " runtime package licences and included Mermaid SVG generation notices.");
