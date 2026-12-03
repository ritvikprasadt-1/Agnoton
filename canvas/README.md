# Canvas

The Android app bundles an offline renderer with 20 starter explainers and 42 reusable primitives. Mermaid generates the built-in flowchart assets at authoring time. New Scene DSL flowcharts use the local SVG layout. KaTeX produces native MathML with system fonts. Older WebViews show the formula as text. The renderer draws to a 960 × 540 SVG board. Its saved source is the [Scene DSL v1 JSON Schema](scene-v1.schema.json), and the [reducer](web/explainer/dsl.mjs) additionally enforces ordering, references, timing and scene limits. The runtime has no model-authored scripting API.

On Android, open **Canvas**, choose an explainer, and press **Play** or step through the scenes. Tap an object to draft a follow-up in Chat. **Canvas tools** contains drawing, notes, undo, sketch, quiz and export. The source opens in an external browser after a tap. Narration needs an installed offline English Android voice, and word highlighting depends on the engine reporting ranges. The export shares one scene. PNG and PDF are raster snapshots, SVG uses plain formula text in exported diagrams, and GIF and MP4 are silent 2.4-second 480 × 272 clips. Ink and notes stay in the current canvas session.

For a new topic, **New topic → Explain** uses the gateway when cloud chat is enabled. The latest four complete results are cached on the phone. Selecting public caching for a new request sends the topic to English Wikipedia to resolve the public article. Generation uses the canonical article title and excerpt when available. Private brain mode and disabled cloud chat still support bundled and locally cached scenes.

## Verify locally

From the repository root, run the schema and golden tests and the renderer in a mobile-sized Chromium window.

```sh
npm ci --prefix canvas
npm --prefix canvas test
npm --prefix canvas run bundle
CANVAS_CHROMIUM=/usr/bin/chromium node canvas/tools/smoke.mjs build/canvas-smoke
node --test gateway/*.test.mjs spikes/gateway/worker.test.mjs
```

Regenerate built-in diagrams after editing a flowchart in the catalog.

```sh
CANVAS_CHROMIUM=/usr/bin/chromium node canvas/tools/mermaid-fixtures.mjs
```

The browser test exercises each of the 60 built-in scenes, every primitive, incremental painting, annotations, narration messages and export preparation. It records screenshots and frame timing. The Android smoke test checks the native files and share sheet and records a separate device profile.
