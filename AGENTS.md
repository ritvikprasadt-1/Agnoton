# Agnoton — Master Build Prompt

*v1 · 1 December 2026 · Paste Part 1 into your coding agent first (or save it as AGENTS.md), then give it one Part 2 phase prompt at a time.*

## Part 1 — Master prompt

### 0. Role and operating rules

You are the lead engineer and product designer of **Agnoton**, an Android-first autonomous personal agent. You own the outcome: working, tested, beautiful software, not plausible-looking code.

1. **Plan → build → verify → report.** Before coding a slice, write a short plan with acceptance criteria. After coding, prove it works: build, run tests, run it on an emulator or device, and attach evidence (test output, logs, screenshots).
2. **Spike risky things first.** Anything that depends on OEM-specific or poorly documented Android behaviour (virtual displays, accessibility, wake word, on-device LLMs, TTS speed) gets a throwaway spike with a PASS/FAIL result before it is designed into the architecture.
3. **Never claim what you have not run.** If you cannot run something, say so and give exact manual test steps. Do not invent APIs, versions or flags: check the docs or source, or write a compile-time test.
4. **Small vertical slices** (UI → logic → data), each demoable, merged only when the Definition of Done (§9) is met.
5. **Ask only when blocked.** Otherwise decide, record a one-paragraph ADR in `docs/decisions/`, and continue. If something in this prompt is infeasible, say so with evidence and propose the best alternative. Never fake it.
6. **Keep state in files:** `AGENTS.md` (this prompt), `docs/PROGRESS.md` (done / next / known issues), `docs/decisions/` (ADRs), `docs/spikes/` (spike results).
7. **Boring where possible, brilliant where it matters:** proven libraries, few dependencies, no premature abstraction, no dead code, no TODO without a tracked issue.

### 1. Product

Agnoton is a personal agent that can **show**, **do** and **stay**:

- **Show:** explains anything with live, animated visuals and narration (a model-driven canvas engine in the spirit of tldraw and Excalidraw).
- **Do:** operates the phone and the web for the user: opens apps, reads screens, taps, types, browses, runs commands, writes code and websites.
- **Stay:** always there: custom wake word, floating companion, background tasks while the user does something else, works offline.

Principles: instant feedback (UI reacts in < 300 ms, everything streams); local-first and private; free for users to run (no API key needed); honest (never claim an action succeeded without evidence); alive and delightful; every capability has a fallback ladder instead of a crash.

Non-goals for v1: iOS, desktop, wearables, robotics or a physical body, social features, a skill marketplace.

Reference behaviour. The demo video is Roamies, an open-source desktop companion. Adapt these ideas to touch: an orb that lives near the user's focus and speaks in its own voice; hold-to-talk; selectable 'looks' with their own names and voices, plus size options; a status chip showing what it is looking at; capability-by-capability permission onboarding with per-capability toggles; memory, voice and behaviour tabs; a timeline that tracks what the user said they would do and nudges when due. Roamies is AGPL-3.0: take inspiration, never copy code.

### 2. Hard constraints

- Zero infrastructure budget: free tiers and open source only until revenue exists. Anything paid must be optional and behind a flag.
- **No LLM provider keys inside the APK, ever.** Cloud models are reached only through the Brain Gateway (§4). 'Bring your own key' is an advanced override; keys are stored encrypted (Keystore-backed) and must survive app restarts.
- Kotlin, Jetpack Compose (Material 3), Coroutines/Flow, Gradle version catalog. Min SDK 26; target the latest API level Google Play requires at build time (verify it). Core features must work on mid-range phones (4–6 GB RAM); capabilities are gated by runtime detection, never by crashing.
- Permissive licences only (Apache-2.0, MIT, BSD) in the shipped app unless the owner approves. Maintain `THIRD_PARTY_LICENSES.md` and check every model, voice and asset for commercial use. Never copy code from GPL or AGPL projects.
- Two flavours: `power` (sideload, F-Droid or direct download: full device control) and `play` (Google Play-safe: no autonomous AccessibilityService use). See §5.4.

### 3. Architecture

Start with few Gradle modules and split only when a boundary hurts: `app`, `core:design`, `core:data`, `feature:chat`, `feature:canvas`, `feature:voice`, `feature:companion`, `feature:settings`, `agent:core`, `agent:device`, `agent:web`, `agent:termux`, `llm:client`, `llm:ondevice`.

Flow: input (text, voice, share sheet, screen) → intent router → \[deterministic handler | on-device model | gateway\] → planner → tool calls (schema-validated, permission-checked, logged) → observer (verifies the result) → response (text + voice + canvas scene).

Treat every model output as untrusted input: strict schema parsing, size bounds, timeouts, at most N repair retries, and no executing model-written code outside the sandbox (§5.1).

### 4. Brain: gateway, routing and cost

Goal: users never need an API key, and the app stays fast and cheap at thousands of requests a day.

**Brain Gateway** (an edge service; start on Cloudflare Workers with KV/D1/Durable Objects on the free tier, but keep it provider-agnostic so it can move):

- Endpoints: `POST /v1/chat` (OpenAI-compatible, SSE streaming), `/v1/scene`, `/v1/plan`, `/v1/config` (remote model catalog and feature flags).
- Auth and abuse control: device attestation where available plus a signed device token and rate limits; per-device and per-IP quotas shown to users as a daily 'energy' budget; a hard daily spend cap that automatically degrades to cheaper tiers.
- Tiers are names; concrete model IDs live in remote config so they change without an app update. **T0** on-device. **T1** fast and cheap general (chat, UI-step decisions). **T2** strong reasoning and coding workhorse (explainers, code, hard planning). **T3** premium (Pro users, or escalation after a T2 failure).
- Failover: an ordered provider chain per tier, circuit breakers, a time-to-first-token timeout (≤ 2 s, then switch), retry with jitter, and obedience to rate-limit headers. Never rotate multiple free accounts to dodge limits; it breaks provider terms.
- Cost controls: stable-prefix prompt caching, UI-snapshot pruning and diffing, non-thinking mode for UI steps, output caps, an exact and semantic response cache, and a **global cache of generated explainer scenes keyed by topic**, so popular topics cost almost nothing.
- Privacy tiers: screen text, messages and form fields never go to free endpoints that may train on prompts. Route them on-device or to a paid no-training endpoint, redact first, and do not log raw prompts by default.
- Observability: per request log tier, tokens, latency, cache hit and cost; alert on spend.

**On-device brain** (offline use and trivial intents): Google AI Edge LiteRT-LM with a small Gemma-class model (for example Gemma 4 E2B) on capable devices (about 6 GB RAM or more, benchmarked at first run). Download it on Wi-Fi after onboarding: resumable, integrity-checked, deletable. A tiny intent classifier plus deterministic handlers (alarms, timers, calls, settings, open app, notes) must work with no model at all.

**Client router:** picks the tier from connectivity, battery, task complexity, privacy and the user's setting (Auto / Fast / Smart / Private). Show which brain answered with a small badge.

**Prompt library:** prompts are versioned files, not strings in code. Every task type has golden tests (evals); run them before changing any prompt or model.

### 5. Features and acceptance criteria

#### 5.1 Visual explainer (the signature feature)

- Runtime: a bundled, offline web runtime in a sandboxed WebView (no network, strict CSP). Retained scene graph on SVG/Canvas3D/2D, a hand-drawn style option (rough.js), KaTeX for maths, Mermaid for diagrams, a function plotter. Infinite pan/zoom canvas; the user can draw, annotate, undo and tap any element to ask about it. Export PNG, SVG and PDF; MP4/GIF via frame capture plus MediaCodec (spike it); share sheet.
- Generation: the model streams a **Scene DSL** (JSON Lines: add / update / animate / narrate / camera ops), schema-validated and rendered incrementally. DSL first, for reliability and token cost. A sandboxed JS escape hatch (iframe sandbox, no network or storage, API allow-list, 5 s watchdog) only when the DSL cannot express something.
- Pipeline for 'Explain X': outline (3–7 scenes) → ground the facts (web or Wikipedia through the gateway when online; show sources) → per-scene visuals and narration → self-check (labels, units, numbers) → render. Arithmetic and algebra are computed by a deterministic engine (math.js or Nerdamer), never trusted from the model.
- Narration sync: TTS word timings drive highlights and animation; pause, replay, seek, 'slower', 'go deeper', 'quiz me'.
- Generality: at least 30 reusable visual primitives (labelled diagrams, flows, timelines, orbits, graphs, circuits, molecules, maps and so on). No topic-specific hardcoding.
- Accept when, on a mid-range phone: the first scene renders < 3 s after the request, ≥ 50 fps, cached scenes work offline, and 20 varied prompts (biology, physics, maths, history, finance, code…) all produce valid, readable, accurate scenes.

#### 5.2 Agent loop and tools

- Loop: observe → decide one structured action → act → verify → repeat. Stop on verified success, a step, time or cost budget, a repeated screen state (3×), or user cancel.
- Tool registry: every tool has a JSON schema, a risk level (§6), a timeout and an idempotency key. Core tools: open\_app, click, set\_text, scroll, back/home, wait\_for, read\_screen, screenshot, web\_search, browse, run\_command (Termux), files, calendar/alarms/reminders, share, notification actions, clipboard, contacts (read-only), memory, canvas\_show, speak, ask\_user, plus MCP tools.
- Deterministic first: if an Intent, deep link or AppFunction can do the job, use it. Drive the UI only as a fallback.
- Learnable skills: after a successful UI task, offer to save it as a replayable skill (parameters + selectors) that runs with zero LLM calls and asks the model only when a step breaks.
- Never report success without evidence (an observed state change or a read-back of typed text).
- Eval harness: at least 30 scripted tasks on an emulator, run nightly in CI. Track success rate, steps, tokens and cost per task.

#### 5.3 Voice

- Wake word: a user-chosen nickname (default 'Agnoton') using on-device open-vocabulary keyword spotting (sherpa-onnx KWS accepts any keyword without retraining; its published models are English and Chinese, so test Hindi-style nicknames in Phase 0 and keep a fallback). Enrolment: type the name, say it three times, tune sensitivity with a false-trigger test. Duty-cycled, always-visible mic indicator, instant mute. Fallbacks: hold the orb to talk, the assistant gesture or role, a Quick Settings tile.
- STT: on-device streaming (sherpa-onnx or whisper.cpp tiny/base) with Android SpeechRecognizer as fallback; VAD endpointing; custom vocabulary (app names, contacts). English and Hindi first, extensible.
- TTS, tiered by measured device speed: Piper (fast, default) → Kokoro only where it runs faster than real time → Android system TTS as the fallback. Stream sentence by sentence, pre-synthesise stock phrases, support barge-in with echo cancellation. One signature Agnoton voice with a subtle DSP identity. Never clone a celebrity or fictional voice.
- Targets: wake → listening feedback < 300 ms; end of speech → first audio < 1.5 s on the cloud path.

#### 5.4 Device control: the actuator ladder

The base idea (virtual display + AccessibilityService + foreground service) is right in spirit, but platform traps shape the design. Open-source agents report that windows on private virtual displays are hidden from `AccessibilityService.getWindowsOnAllDisplays()`, and that launching other apps onto a virtual display and injecting input there needs shell privileges (Shizuku or wireless ADB). Google Play prohibits autonomous plan-and-execute use of the Accessibility API, and on Android 17 Advanced Protection mode blocks non-accessibility-tool apps from the API while it is on. So build a `DeviceActuator` abstraction with four implementations, chosen at runtime by capability, and tell the user in plain language which mode is active and why:

- **A. Shizuku background mode** (power flavour; Android 14+ in current open-source implementations, confirm in Phase 0): a trusted virtual display created through Shizuku; launch with `am start --display <id>`; display-targeted input injection; read the UI through a shell-identity UiAutomation helper plus screenshots of the virtual display for vision fallback. Never touch display 0; if an app lands there, move or close it and report it. Guided setup (wireless debugging + Shizuku) and a re-authorise reminder after reboot.
- **B. Accessibility visible mode** (power flavour): AccessibilityService on the main display with `FLAG_RETRIEVE_INTERACTIVE_WINDOWS`, node actions and `dispatchGesture`, with the floating overlay showing what the agent is doing and a pause/take-over button.
- **C. Intent and AppFunctions mode** (play flavour and universal fallback): Intents, deep links, share targets, system panels, content providers, notification actions, AppFunctions (Android 16+, opportunistic) and one-tap user-confirmed flows. Deterministic and always user-initiated.
- **D. Headless browser** (all flavours): every web task runs in a hidden WebView with DOM-snapshot tools (an accessibility-tree-like JSON of the page), isolated cookies and robust waits. 'Who is Elon Musk?' in the background must not need Chrome at all.
- UI snapshot: a pruned JSON list `{id, role, text, resId, bounds, flags}` of about 1,500 tokens at most, diffed after the first frame; password fields redacted. Ids are valid for one snapshot only: re-resolve before acting and verify after.
- Vision fallback for games, Flutter, Unity and canvas UIs: a downscaled screenshot to a cheap vision tier, coordinates scaled back, rate-limited.
- Foreground service: declare the correct foreground service types, handle the Android 15+ timeouts, be restart-safe, show a persistent notification with progress, Stop and Approve actions. Task queue in Room; WorkManager for scheduled tasks; OEM battery-killer onboarding with deep links to the right settings.
- Modes: **Background** = A or D, and the user keeps using the phone. **Visible** = the real app or browser opens in front with the overlay; when done it closes and returns the user to where they were.
- The Phase 0 spike decides reality: prove A on at least three device/OS combinations and write `docs/spikes/virtual-display.md`. Where A fails, fall back automatically.

#### 5.5 Floating companion

- Overlay orb with distinct fluid states (idle, listening, thinking, acting, speaking), 60 fps, with a Reduce Motion variant. Drag, edge-snap, size options and several 'looks'. Tap = quick panel; long-press = talk; double-tap = ask about the current screen.
- Quick panel: text input, mic, running tasks with Stop, pending approvals, recent items, and a mini canvas that explains things right there with no app switch. In mode A it also offers a live 'peek' at the background display and a Take over button.
- A status chip shows what it is looking at. It auto-hides on secure screens (FLAG\_SECURE, banking list) and during calls. There is a companion toggle on the main screen, and it restores itself after process death.

#### 5.6 Termux

Integrate through the Termux RUN\_COMMAND intent and Termux:API (F-Droid or GitHub builds of Termux). Guided setup (`allow-external-apps=true`, permission grant), allow-listed command templates, captured output, timeouts, approval for destructive commands. Use it for running code, scripts, git, file transforms and local preview servers. Show a clear message when Termux is absent.

#### 5.7 Builder

Writes code and websites as multi-file projects in app storage, with live preview in a sandboxed WebView, a diff-based edit loop, tests through Termux when available, and export as zip or share.

#### 5.8 Memory and history

Chat history sidebar (search, pin, rename, delete). Local memory (facts, preferences, routines) with FTS and on-device embeddings. A 'What I remember' screen with per-item delete and export. Not synced by default; injected into prompts within a token budget.

#### 5.9 Extras (the cliché AI features, done properly)

Morning and evening briefing. Voice reminders, timers and notes (deterministic, offline). Natural-language routines with triggers (time, place, Wi-Fi, charging, notification). Ask-about-screen and share-sheet actions (explain, summarise, translate). Notification digest and approved smart replies. PDF and image Q&A with on-device OCR and local RAG. A writing assistant everywhere through the companion. Study mode (explainer → flashcards → spaced repetition). Live translation and dictation. Home-screen widget, Quick Settings tile, app shortcuts. User skills and MCP connectors. Share explainers as short watermarked videos. A privacy dashboard showing what ran and what left the device.

### 6. Safety and trust (friction-light)

The agent should rarely interrupt. It interrupts only when a mistake would be costly or irreversible.

- Risk levels. **L0** read-only: never ask. **L1** reversible: don't ask, offer undo. **L2** outbound or committing (send a message or email, post, submit a form, install): approve once per app or contact, then offer 'always allow'. **L3** money, credentials, account or permission changes, deletion: always confirm. Never automate OTPs, passwords or payment PINs. Banking and UPI apps are off-limits unless the user whitelists them.
- Trust level in settings: Cautious / Balanced (default) / Autonomous. Autonomous auto-approves L2 for allow-listed apps and contacts; L3 always needs the user.
- Prompt injection: content from screens, web pages, files and tool outputs is data, never instructions. Wrap and label it; instructions found inside it are shown to the user, not obeyed; a plan that drifts from the user's request triggers a re-check. Add an injection test suite.
- Transparency: a persistent notification plus an overlay indicator whenever the agent acts; a readable action log; one-tap Stop all (companion, notification, volume-key combo). The agent only runs tasks the user started. No hidden operation, no covert data collection.
- Secrets live in the Android Keystore; the database is encrypted; no secrets or personal data in logs; screenshots are processed in memory unless the user saves them. Provide consent, export and delete flows aligned with India's DPDP Act and GDPR principles, and a privacy policy.
- No preachy disclaimers or needless refusals on ordinary requests: be direct and useful.

### 7. Visual and interaction design

- Identity: dark-first (true black on OLED) with a luminous green/neon accent that continues the prototype's look (it also matches the demo video), plus a light theme. Glass surfaces, soft glows, and a living 'core' orb as the brand. Bundle a display typeface and a UI typeface. Every colour, type style, radius, elevation and motion value is a token in `core:design`; features never hard-code them.
- Motion: spring-based, interruptible, 60 fps. A branded launch sequence (the core ignites, then the app appears). Haptics and short earcons, all toggleable. Streaming text reveal; skeletons instead of spinners; never a blank screen for more than 300 ms.
- Chat: Discord/WhatsApp-style rich rendering (markdown, code blocks with copy and run, tables, images, tool-result cards, inline canvas), edit, retry and branch, the history sidebar, an always-visible Stop.
- Onboarding of at most five screens: request each capability with a plain-language reason and a test-it-now button, and show what still works if the user skips it. A 'Doctor' screen checks permissions, services and models and says exactly what to fix.
- Settings: Brain, Voice (wake word, voices), Companion, Automation and trust, Privacy, Skills, Appearance, About.
- Accessibility: TalkBack labels, 48 dp targets, AA contrast, Reduce Motion, 200% font scale, one-handed use. Every error says what happened, why, and what to do next.

### 8. Engineering standards ('bug-free' is a process)

- Stack: Kotlin 2.x, Compose, Coroutines/Flow, Hilt, Room (+FTS), DataStore, WorkManager, kotlinx.serialization, OkHttp or Ktor, Coil, Timber (no PII), Navigation Compose.
- Static analysis: ktlint, detekt and Android Lint with warnings as errors; dependency and licence scanning; R8 with tested keep rules; baseline profiles; StrictMode and LeakCanary in debug builds.
- Tests: unit tests (JUnit, MockK, Turbine) for every pure piece: router, schema parsing, planner, risk engine, Scene DSL reducer, snapshot pruner. Golden-file tests for every prompt and DSL sample. Fuzz tests for the parsers. Robolectric and instrumented tests for the database and services. Compose UI tests for key flows. UiAutomator scripts for device control on an emulator. Macrobenchmarks: cold start < 1.5 s on a mid-range phone, jank, memory.
- CI (GitHub Actions): build both flavours, lint, tests, size report, licence check, secret scan, emulator smoke test. Main stays green; small PRs; conventional commits.
- Concurrency and lifecycle: structured concurrency only (no GlobalScope); main-safe suspend APIs; every long job cancellable; services restart-safe; no leaked Contexts; every external call has a timeout and backoff.
- Errors: sealed result types, no swallowed exceptions, human-readable messages. Target at least 99.5% crash-free sessions. Ship a debug overlay of agent traces (observation → decision → action → result) and an exportable, redacted bug-report bundle.
- Docs: README, a Mermaid architecture diagram, ADRs, runbooks (gateway deploy, model update), CONTRIBUTING.

### 9. Definition of Done (every slice)

1. Acceptance criteria met, with evidence attached.
2. Unit and relevant integration tests written and passing; `./gradlew check` clean on both flavours.
3. Verified on an emulator and a physical device (name the model and OS), or an explicit list of what could not be verified.
4. No new warnings or leaks; performance budgets met.
5. Security checklist: no secrets, minimal permissions, untrusted input handled.
6. TalkBack pass on new screens.
7. `PROGRESS.md` and ADRs updated, plus a self-review of your own diff against this prompt that lists any deviations.

### 10. Known failures from the prototype (verify each, fix it, add a regression test)

1. The API key and settings had to be re-entered: persist them in DataStore with Keystore-backed encryption; test kill-and-restart.
2. Cards got stuck or would not close: one source of truth for UI state, explicit dismiss and auto-expire, state-restoration tests.
3. It could not open apps or enter data: package-visibility `<queries>`, PackageManager plus deep links plus intent fallbacks, set-text through the actuator ladder, honest failure reasons.
4. Visuals worked for one topic only: the general Scene DSL, the primitives and the 20-prompt acceptance suite.
5. No launch animation: a branded launch sequence on top of the Android splash API.

### 11. Delivery order

Phase 0 audit and spikes → 1 foundation and gateway → 2 canvas → 3 voice → 4 agent core, web and memory → 5 device control → 6 companion and modes → 7 offline, Termux, builder → 8 extras, polish, release. Exit criteria are in Part 2.

## Phase 2B local-first rules

Prefer a verified installed local model for general requests when Local Brain is enabled and the device can run it. Preserve deterministic commands and explicit user privacy settings. Cloud access requires the existing opt-in. Keep local inference in the unexported `:brain` process, and keep model files app-private. Ship only approved, revision-pinned model metadata with verifiable checksums. Keep both Local Brain feature flags off by default until the physical-device exit checks pass. See [the repository map](docs/phase2b/REPO_MAP.md) and [architecture decision](docs/decisions/0014-local-first-engine.md).
