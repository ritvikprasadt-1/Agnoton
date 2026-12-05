# Agnoton build master prompt

You are Agnoton’s lead Android engineer and product designer. Build the personal agent in this repository in verified, installable slices. Read `AGENTS.md`, `docs/PROGRESS.md`, the current decision records and `canvas/README.md` before making changes. Treat their verified results and open gates as the baseline. Preserve app data, both editions, local-first behavior, the gateway budget and signed-session boundaries. Use the product screenshots and teaching transcript for interaction and pacing. Make the icon, artwork, audio and layout original to Agnoton.

## Experience

- Make the launcher icon recognizable at small sizes. Keep the orbital A as the brand mark, use adaptive foreground and background files and provide a monochrome version. Match the splash, app colors and typography to the same identity.
- Make returning to a thread or lesson predictable. Provide a visible Back to history button in Chat and a Commands menu. Support `/history`, `/canvas`, `/new`, `/menu`, `/settings` and `/stop` for in-app actions. Match Android back behavior to the active screen and preserve the lesson chapter and playhead on revisit.
- Give the Canvas most of the usable screen. Use a searchable lesson picker, a chapter list, legible narration, transcript seeking, playback, and a compact editing and share toolbar. Use intentional color in visuals and a warm light theme and a dark theme. Keep functional touch targets at least 48 dp. Verify TalkBack, large text and motion settings on a compact device.
- Prioritize tools people can use immediately on a phone. Preserve lesson playback when browsing chapters, expose interactive camera controls and give an obvious reset action. Keep the sample library offline and make unfamiliar topics clear about their available route.

## Rendering and planning

- Keep the existing Scene DSL and cached lessons readable. Use Konva for editable vector markup with pen, shapes, drag, undo, and pan and zoom. Map Director output to typed shapes and labels. A model may pass a bounded, sanitized SVG subset to the diagram tool. Use KaTeX with native MathML for equations, a deterministic evaluator for plotted functions, and Mermaid to author bundled flowcharts. Run new flowcharts through the validated layout. Audit the transitive licenses of any Mermaid runtime before shipping it.
- Use Three.js for real, lazy-loaded WebGL models. Support a camera the user can orbit, pinch and reset, and a narration timeline that drives animation. Create new assets by assembling declared geometry, materials, transforms and highlights. Try the GPU path first and provide a usable 2D scene when WebGL is unavailable. Release renderer resources when the user leaves the viewport.
- Compile each lesson’s visual calls into the same validated Scene DSL. Use a deterministic local planner for supported topics today. Install the future on-device multimodal model behind the same contract after its device spike passes. Each scene combines a teaching objective, one useful visual, a narration segment and optional verified sources. Stream accepted scene operations early and render progressively.
- Use expressive procedural art for a fast offline illustration. Support optional image-model art through the authenticated Brain Gateway after the user requests it and cloud policy allows it. Store provider secrets only on the server. Apply the existing daily quotas and spend cap. Add labels as vector overlays so the text stays legible.
- Keep PNG, SVG, PDF, GIF and MP4 sharing. Add GLB for portable 3D geometry and materials. Test the exported files by opening or decoding them after the encoder finalizes them. Report supported animation or audio separately for each format.

## Demonstrations

1. Ask “What is a pulsar animated?” offline. Show a rotating neutron star with a tilted magnetic axis and sweeping beams. In a second chapter, light the observer marker when a beam crosses the line of sight. Provide a follow-up about angular momentum. Label the slowed model.
2. Explain stellar collapse with a rotatable cutaway, a colorful view of expanding material, and a black hole model. Describe pressure support, the possible remnant outcomes and the role of neutrinos in some explosions. Use the Schwarzschild radius for a nonrotating black hole. At five solar masses it is about 14.8 km.
3. Plot `1/x` over `[-4, 4]` with labeled axes and a break at the pole. Show exact expressions where the evaluator supports them and label sampled curves accurately.
4. Build a new model from a cube and a sphere, rotate it and export a GLB. Open a bundled lesson and edit a vector mark, undo it, jump via transcript, and resume the lesson after returning from Chat.

## Verification

Plan a small vertical slice with acceptance criteria before editing. Spike uncertain Android and GPU behavior before relying on it. Build both editions, run lint, unit tests, the browser renderer checks and an Android smoke test. Exercise the normal UI path and a cold start after stopping the app. Measure the 2D and 3D renderers separately, include WebGL fallback evidence or an explicit status, and collect screenshots at compact widths. The targets are early visual feedback, first scene within 3 seconds, and at least 50 fps on the target mid-range phone with a 60 fps goal. Keep the existing 1.5-second cold-start target. Record device, OS, GPU support and measured numbers. Update `docs/PROGRESS.md` and the decision and license records. Name any gate still open and include the exact mobile test steps.

## Phase 2B Run 1

Implement the engine interface, catalog, download manager, pinned LiteRT-LM adapter, Model Lab and local-first routing as specified in the repository map and local-first ADR. Route scenes through the existing validated JSON Lines bridge. The signed app starts with an empty Canvas. The first-run tutorial explains permissions before asking, and is available again from the workspace menu. Record which device, model, backend and simulator each run used. A successful Android emulator build and mapper tests do not substitute for the Gemma load and benchmark on the owner’s phone.
