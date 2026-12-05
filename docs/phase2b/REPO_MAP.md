# Phase 2B repository map

The baseline is `studio` at `8882785`. This checkout contains Android modules `:app` and `:core:design`, with separate Node projects for Canvas and the Worker.

| Area | Existing path |
| --- | --- |
| Chat routing and streaming UI state | `app/src/main/java/com/agnoton/app/FoundationViewModel.kt` and `brain/BrainGateway.kt` in the same package tree |
| On-device text | `app/src/main/java/com/agnoton/app/offline/OfflineModel.kt` |
| Gateway client and service | `app/src/main/java/com/agnoton/app/brain/BrainGateway.kt`, `gateway/worker.mjs` and `gateway/wrangler.jsonc` |
| Android Canvas host | `app/src/main/java/com/agnoton/app/canvas/SceneWeb.kt`, `CanvasScreen.kt` and `BoardWorkspace.kt` |
| Scene DSL and renderer | `canvas/web/explainer/dsl.mjs`, `runtime.mjs`, `director.mjs` and `primitives.mjs` |
| Scene generation | `app/src/main/java/com/agnoton/app/canvas/Explainers.kt`, `canvas/web/explainer/pendulum.mjs` and `gateway/scene.mjs` |
| Preferences and storage | `app/src/main/java/com/agnoton/app/data/FoundationState.kt` and encrypted DataStore in the `data` package |
| Dependency wiring | Manual wiring in `MainActivity.kt` and `FoundationViewModel.kt` |
| Tests | `app/src/test`, `app/src/debug` instrumentation fixtures, `canvas/test`, `canvas/tools/smoke.mjs` and `gateway/*.test.mjs` |
| CI | `.github/workflows/phase-zero.yml`, `phase-five-device.yml` and `beta-release.yml` |

Run 1 puts its engine, Android process host, platform adapter and catalog under `app/brain/local`. See [the architecture decision](../decisions/0014-local-first-engine.md).
