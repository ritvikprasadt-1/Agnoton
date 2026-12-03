import { build } from "esbuild";
import { cp, mkdir } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { join } from "node:path";

const output = process.argv[2] || fileURLToPath(new URL("../generated/explainer", import.meta.url));
await mkdir(output, { recursive: true });
await build({
  entryPoints: [fileURLToPath(new URL("./vendor.mjs", import.meta.url))],
  outdir: output, bundle: true, splitting: true, format: "esm", minify: true,
  // Keep notices in the bundle, including notices for Mermaid's transitive modules.
  legalComments: "linked", outExtension: { ".js": ".mjs" }, target: ["chrome100"],
});
const katex = fileURLToPath(new URL("../node_modules/katex", import.meta.url));
await cp(join(katex, "dist", "katex.min.css"), join(output, "katex.css"));
await cp(join(katex, "dist", "fonts"), join(output, "fonts"), { recursive: true });
