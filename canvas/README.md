# Canvas

The offline renderer has 42 base primitives and Studio renderers for 3D, illustrations, diagrams and pendulum motion. Mermaid generates the preview flowchart assets at authoring time. New Scene DSL flowcharts use the local SVG layout. KaTeX produces native MathML with system fonts. Older WebViews show the formula as text. Each visual section uses a 960 × 540 SVG coordinate system. Its saved source is the [Scene DSL v1 JSON Schema](scene-v1.schema.json), and the [reducer](web/explainer/dsl.mjs) enforces ordering, references, timing and scene limits.

On Android, open **Canvas** and type in **Ask on this board**. Send a follow-up to append another section. The toolbar menu and Android Back open **Your boards**, where you can start a separate board, search, pin, rename or reopen it. Boards save completed sections, ink, notes and a recent reading position in Android Keystore-encrypted storage. The preview's **Try an example** opens the lesson library. Regular installations start blank.

Press **Play** to hear the chapter. The adjacent **Board tools** menu holds chapters, transcript, scrubber, speed, drawing, notes, undo, quiz and sharing. Tap a visual to draft a question in the board composer. The source opens in an external browser after a tap. Narration needs an installed offline English Android voice. Word highlighting depends on the engine reporting ranges. PNG and PDF are raster snapshots, SVG uses text for formulas and GIF and MP4 are silent 2.4-second 480 × 272 clips. GLB carries 3D geometry and materials at the current pose.

Try `Animate a 2.4 metre pendulum at 19 degrees`, `plot 1/x from -4 to 4`, or `build a 3D cube and sphere`. New topics beyond the offline planner require a configured Brain Gateway. Cloud follow-ups can send the active chapter title as context. Public sharing is disabled for prompts sent from the board composer. Private mode keeps generation on the phone and supports reopening saved boards.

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

## Studio

The preview's pulsar chapter shows a live 3D model. Drag or pinch to orbit or zoom. The second chapter lights an observer marker as the beam crosses its line of sight. Search the example picker for stellar collapse or Earth. Each selected example opens in its own saved board.

Use Draw, Box or Oval to place a vector mark. Move selects and drags a mark. Undo is available while the board is open. The local model can use the Director's tool contract when its runtime is integrated.

[Build master prompt](../docs/prompts/BUILD_MASTER_PROMPT.md) · [Brain system prompt](../docs/prompts/BRAIN_SYSTEM_PROMPT.md)
