# Progress

Phase 2 Canvas work started at the owner’s direction after rechecking Phase 0 and Phase 1. The owner confirmed Agnoton starts from a greenfield checkout. The [audit](AUDIT.md) uses the Roamies demo as an interaction reference.

## Acceptance and evidence

| Gate | Status |
| --- | --- |
| Audit and §10 crosswalk | Written from the initial checkout, owner clarification, and reference walkthrough sources |
| Scaffold and CI | Passed Gradle check, ktlint, detekt, Android Lint for both release flavours and signature verification. [Build output](evidence/android-build.txt) |
| Release install | Both test-signed APKs installed and launched on the Android 16 x86_64 emulator. [Run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46861722803) · [APK and screenshot artifact](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46861722803/artifacts/15595375365) |
| Play release on a physical phone | Install and launch passed on OPPO CPH2495 running Android 15 (API 35). The owner reported the result and supplied a screenshot of the Agnoton Play edition screen. |
| Device spikes S1–S5 | Physical test access pending |
| S6 offline scene spike | The original hand-written fixtures rendered at 60 fps in desktop Chromium. The Phase 2 Canvas added the Android WebView renderer and MP4/GIF exports. Physical timing and codec verification remain open. |
| S7 gateway spike | Ten Node tests passed. Wrangler also streamed through the primary and backup fixtures. Live providers pending. |

## Owner inputs for Phase 0 exit

- OPPO CPH2495 on Android 15 is available for owner-run tests. Identify a second test phone. S1 needs coverage across three device and OS combinations.
- Provide access to an authorized device test session or share the test logs from the phones. Keep the reported model and Android build in each result.
- Configure two compatible completion provider credentials in a Worker test environment using secret bindings. The local fixtures need no credentials.

## Phase 0 self-review

This slice implements the Phase 0 scaffold and early spike harnesses. The preview has a minimal dark theme and static launch screen. The product theme, preferences, launch animation and app features are scheduled for later phases. Release smoke signing is for test installs. The physical Power edition install, TalkBack, device performance and the remaining spike harnesses and measurements are open. The scene timing and single launch samples are from test environments. CI includes the Android build, gateway tests and emulator smoke test. Automated dependency licence and secret checks remain open.

## Phase 1 foundation

- Added the Android splash, an animated Compose orb, dark, light and system palettes, and Reduce Motion.
- Added onboarding, a chat composer, offline time and arithmetic, streaming cloud replies, a history tab, settings and Doctor.
- Added Keystore-encrypted DataStore for settings, chat history and the signed gateway session.
- Added Gateway v0 configuration, signed sessions, SQLite Durable Object quotas, a spend reservation and provider failover. [Gateway runbook](../gateway/README.md)
- The physical OPPO result above is for the Phase 0 build. Physical Phase 1 performance and TalkBack are pending. Live gateway credentials and a deployment route are pending.

### Phase 1 verification

| Check | Result |
| --- | --- |
| Build and install | Gradle checks, Kotlin tests and both release flavours passed in CI. Both installed and reached Chat on an Android 16 emulator. [Run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46870133914) · [Play test APK](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46870133914/artifacts/15597367972) |
| UI on a compact screen | Reviewed the 320 × 640 emulator captures. The welcome button and both starter prompts are visible. [Welcome](evidence/phase1-welcome.png) · [Chat](evidence/phase1-chat.png) |
| Keyless chat and persistence | Emulator verified the local answer, history and Reduce Motion after force-stop. The debug fixture issued one signed session, streamed two backup replies and reused the stored session after force-stop. [Android evidence](evidence/phase1-android.txt) |
| Gateway | All 15 Node tests passed. Local Workerd served the signed session and streamed failover through two HTTP fixtures. A SQLite budget rejected the request that would exceed the cap. [Output](evidence/phase1-gateway.txt) |
| Cold start | Fresh emulator launches took 2,299 ms for Play and 2,634 ms for Power. Play took 1,560 ms after force-stop. The 1.5 s target and the physical OPPO measurement remain open. |

The new app uses Android system fonts and a Compose-drawn orb. Bundled typography, physical TalkBack, text scaling at 200%, and physical Phase 1 verification remain open. Live cloud chat needs a hosted Worker and two configured providers.

## Phase 0 and 1 recheck

- Confirmed the earlier successful CI runs and the Phase 1 Play APK signature. That APK declares version 0.1.0, min API 26 and target API 36.
- Reran the local Android unit tests and detekt for the two flavours and both modules. The original suite of 15 gateway tests passed.
- The three Phase 0 desktop Chromium scenes replayed at 55.0, 58.0 and 59.0 fps in the recheck. The owner's OPPO CPH2495 launch is the physical evidence for the Phase 0 Play APK. Physical S1–S5 data, a live Worker with provider credentials, and the Phase 1 cold-start and TalkBack gates remain open.

## Phase 2 Canvas

- Bundles 20 short visual explainers, 42 primitives, KaTeX, built-in Mermaid diagrams, a function plotter and rough drawing. The Canvas tab supports playback, touch pan and zoom, in-session notes and ink, and follow-up questions in Chat.
- Ships a bounded Scene DSL shared by the render runtime and gateway, a signed scene stream, a public opt-in scene cache and a four-explainer encrypted cache on the phone.
- Provides single-scene PNG, SVG and PDF snapshots, plus short silent GIF and Android H.264 MP4 clips. [Canvas guide](../canvas/README.md)
- All 25 Canvas schema and golden tests passed. Browser CI rendered all 60 bundled scenes at a 412 × 880 viewport. The orbit scene was ready after 669 ms and measured 60.0 fps with 16.8 ms p95 frame time. Browser export checks cover PNG, SVG, GIF, the Android PDF input, and the 24 source frames for MP4. [Browser CI evidence](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47097340412/artifacts/15713334174) · [Local frame profile](evidence/phase2-chromium-profile.json) · [Canvas screenshot](evidence/phase2-canvas.png)
- All 17 gateway tests passed. Wrangler accepted both Durable Object bindings in a dry run. Local Workerd streamed two validated explanations after a primary 503 and refused the third at the configured spend cap. [Gateway fixture output](evidence/phase2-gateway-fixtures.txt) A live model run across the 20 prompts, a separate factual review model, physical frame and first-scene measurements, TalkBack, and OPPO hardware codec verification remain open. Math.js computes plot samples, arithmetic expressions and solutions to one-variable linear equations. KaTeX typesets formulas. Generated prose and symbolic reasoning beyond those operations still need factual review. The renderer currently uses SVG and 2D canvas capture. Model-authored scripting is outside the supported scene format.


The Android 16 x86_64 emulator installed both signed preview editions. Cold launches took 1,510 ms for Play and 2,638 ms for Power in the final run. Local chat and Reduce Motion survived force-stop, and the app reused one signed session for two fixture-backed replies. Android Canvas drew its first bundled scene after 348 ms and profiled at 60.0 fps with a 16.7 ms p95 frame time. A streamed scene reopened from encrypted storage after force-stop. Android shared all five formats. FFmpeg decoded all 24 frames of both the GIF and the MediaCodec H.264 MP4. Gateway, Canvas and Android CI passed. [Android measurements and export results](evidence/phase2-android.txt) · [Android CI evidence](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47101340940/artifacts/15715799969) · [Android Canvas screenshot](evidence/phase2-canvas-android.png)

Phase 2 uses a side-by-side package for the smoke-signed CI preview so it can be installed alongside the existing APK. Its app storage is separate. The regular Play and Power application IDs are unchanged. [Canvas decisions](decisions/0006-offline-canvas.md)

## Studio preview

Studio 0.3.0 includes an adaptive orbital launcher icon, a compact Chat header with history and commands, and a redesigned Canvas. The Canvas adds a searchable in-app library, transcript and chapter seeking, in-session lesson resume, Konva pen and shapes, and lazy Three.js rendering for pulsars, stellar cutaways, black holes, Earth and generated geometry. A 2D visual remains available if the WebView cannot create WebGL. Studio uses a separate package for test signing.

The offline Director compiles structured diagram, plot, 3D model and illustration calls. The existing local Math.js evaluator computes graph samples, and the plotter adds axes and discontinuity handling. Procedural artwork is bundled. The optional image-model route uses the gateway’s signed session and budget. The on-device model and live image provider remain to be connected. [Build master prompt](prompts/BUILD_MASTER_PROMPT.md) · [Brain system prompt](prompts/BRAIN_SYSTEM_PROMPT.md) · [Renderer decision](decisions/0007-studio-renderers.md)

The browser exercised the 20 original lessons, the searchable picker, drawing and shape moves with undo, caption timing, lesson resume, WebGL rotation, GLB output and a graph that breaks at its pole. Chromium captured all 24 frames of the 3D pulsar clip with distinct first and last images. Blocking WebGL2 produced the labeled 2D fallback. The local Canvas suite passed 28 tests and the gateway suite passed 18. [Pulsar screenshot](evidence/studio-pulsar.png) · [Stellar cutaway screenshot](evidence/studio-stellar-cutaway.png)

The animated pulsar measured 59.7 fps over 180 frames in desktop Chromium, with a 16.8 ms 95th-percentile frame interval. The Play preview is version 0.3.0, build 4, and its APK signature verified. Install it on a phone by extracting `app-play-release.apk` from the ZIP, then open **Canvas → Pulsar** and tap **Play**. Actual WebGL support, performance and accessibility on the OPPO CPH2495 running Android 15 still need a device check. [Play preview ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47298374522/artifacts/15822279098)

Android, Canvas and gateway CI passed for the Studio app. The Android 16 x86_64 emulator installed both signed editions and verified the Commands menu, Back to history, preference and chat persistence, fixture-backed streaming and the animated Three.js pulsar. The first bundled scene was ready after 788 ms. The 2D orbit lesson ran at 57.7 fps with a 16.7 ms 95th-percentile frame interval. Android shared SVG, PNG, PDF, GIF and MP4. FFmpeg decoded all 24 frames from each exported clip. The streamed fixture lesson reopened from encrypted storage after force-stop. Cold launches took 2,589 ms for Play and 1,942 ms for Power, above the 1,500 ms target in this run. [CI run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47301473083) · [Android logs and exports](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47301473083/artifacts/15825795326) · [Pulsar on Android](evidence/studio-android-pulsar.png)

## Saved boards

Canvas opens a continuous document with a persistent composer. Android Back and the toolbar open the native drawer. The drawer supports creating, finding, reopening, pinning and renaming boards. Generated sections append to the document and save along with notes and ink. The latest chapter and playback position resume from encrypted storage. Normal builds start blank. The preview offers examples through the drawer. [Board decision](decisions/0008-saved-boards.md)

The offline pendulum solver uses the requested length, launch angle and damping in a small-angle model and generates both the moving bob and its angle plot. Cloud follow-ups pass the current chapter title to the configured gateway with public sharing disabled. Arbitrary new model-authored scenes still require a live gateway.

Chromium verified production-blank startup, new motion for a 2.4 m pendulum, a graph added to the same board, compact chapter dialog bounds, and note and playback restoration after a page reload. Both Android editions passed the independent-board persistence test. [Restored browser board](evidence/boards-restored.png) · [Signed Play preview ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47311232953/artifacts/15829620441)

Both signed editions installed in the successful Android 16 x86_64 CI run. The emulator opened the drawer with Android Back and the toolbar, animated the Three.js pulsar, appended fixture-generated chapters, and restored chapter 7 of 9 and the saved drawer entry after force-stop. Android shared SVG, PNG, PDF, GIF and MP4. FFmpeg decoded all 24 frames from each clip. A normal Play release also passed local lint and packaging with examples disabled at startup. [CI run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47313077590) · [Restored sidebar](evidence/boards-android-sidebar.png) · [Reopened board](evidence/boards-android-restored.png) · [Android logs and exports](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47313077590/artifacts/15830201651)

The emulator rendered the appended 2D scene at 46.0 fps with a 16.8 ms p95 frame interval, below the 50 fps target. Cold starts measured 2,039 ms for Play and 2,250 ms for Power, above the 1,500 ms target. The restored scene was ready 390 ms after the WebView started. Physical performance, TalkBack and large text on the OPPO CPH2495 remain open. Live model-generated lessons still require a configured gateway and a live acceptance run.

## Phase 3 voice

The first slice adds permission-gated dictation to Chat and Canvas with English and Hindi settings. Speech fills an editable draft. Canvas pauses narration before listening. The Android recognizer runs on device by default and the optional system path is disabled in Private mode. Android smoke coverage verified the microphone control in both composers and local release lint passed. Physical speech accuracy and timings, wake word and additional speech synthesis engines are open. [Device test steps](spikes/dictation.md)

## Phase 4 web research and memory

Ask `Who is Elon Musk?` for a sourced answer in Chat. Add `in visible mode` to open the in-app reader or choose a mode in **Settings → Web research**. `Search the web for Mercury` lists English Wikipedia matches. `Browse https://example.org/` reads a public page. A checked-steps disclosure records the actions that returned evidence. Private mode disables network research.

`Remember I prefer concise answers`, `What do you remember?`, and `What did I say about orbit?` use local storage. **Settings → Open Memory** lists searchable notes. `Forget concise answers` asks before deleting the matching note. `Share source` asks for the source link and then opens the Android share sheet, with reusable site scopes at the applicable trust levels. [Research decision](decisions/0009-read-only-web.md)

Both editions passed all 36 scripted research tasks, exceeding the 80% gate. The cases cover 18 subjects in both modes with fixture responses. Additional tests passed for untrusted page content, blocked local network destinations, trust scopes and memory. [Evaluation output](evidence/phase4-web-eval.txt)

Android 16 emulator verification used the Play fixture build. It answered “Who is Elon Musk?” through the hidden WebView in Background mode, displayed the same source in the Visible reader and kept a memory after deletion approval was cancelled. Both signed editions built in CI. The Play 0.5.2 preview installs as a separate app with separate storage. [Background](evidence/phase4-background.png) · [Visible](evidence/phase4-visible.png) · [Approval](evidence/phase4-approval.png) · [CI run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47361115044) · [Signed Play APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47361115044/artifacts/15856330523)

The WebView observes a document reconstructed from extracted public text. Sites that require sign-in or client-side JavaScript to reveal content are outside this reader's coverage. A live Wikimedia check passed from the workspace. Live research and TalkBack on the OPPO CPH2495 running Android 15 remain open.

## Phase 5 device control preview

**Settings → Device control** and **\`/device\`** open the device workspace. Both editions can launch apps and Android settings panels. Power adds explicitly confirmed Visible actions, selector inspection, verified taps and typing, a Stop overlay, local visual verification and encrypted skill replay. Typed values are requested again on replay. [Device decision](decisions/0010-device-control.md)

Background device control stays unavailable while the Shizuku isolation spike has zero physical results. The gate requires at least 24 of 30 tasks on each of two physical devices and zero display-0 intrusions under isolated background execution. [Qualification instructions](spikes/device-qualification.md) · [Shizuku spike](spikes/virtual-display.md)

The Power fixture passed 30 of 30 cases on the Android 14 and Android 16 x86_64 emulators. Both passed the gesture fallback, local visual verification, password-screen refusal and the Background rejection check. A synthetic password marker was absent from Android logs on both emulators. Both signed releases passed lint and manifest checks. The Play manifest omits the service, and both release manifests omit test instrumentation. [Recorded output](evidence/phase5-device.txt) · [Qualification run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47470997459)

Use the test-signed 0.6.0 Power preview for Visible interactions and the Play preview for Android intents. These previews use separate app storage from earlier builds. The local image check verifies a change around the specific approved position. Skill recordings omit entered text and visual taps. The OPPO CPH2495 and a second physical device still need device and TalkBack qualification. [Power APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47469435581/artifacts/15910798014) · [Play APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47469435581/artifacts/15911910344)

## Phase 6 companion preview

The in-app orb opens a quick panel with dictation, Background and Visible research modes, a Canvas entry, task status and Stop all. Reminders and public research use an encrypted-payload Room queue and WorkManager. Task details provide a result peek and open verified research in the Visible reader. Active user-started work exposes Stop and Review approval in the notification. Android’s assistant action opens the panel. [Companion decision](decisions/0011-companion-scheduling.md)

The eight-hour idle run, TalkBack and OPPO and Samsung battery-guide tests need physical devices. The companion stays inside Agnoton to preserve secure-window isolation, and hidden-display peek and take-over remain gated by the Shizuku spike. [Qualification checklist](spikes/companion-qualification.md)

The Android 16 x86_64 emulator completed a scheduled reminder, recovered the task queue after force-stop, opened the companion through the Assist action and verified the live approval foreground service. The test passed the quick-panel Stop button, the notification Stop action and the foreground volume-key handler. Both signed editions built in CI and carry the expected service type and permission in the packaged manifests. [Captured results](evidence/phase6-companion.txt) · [Panel screenshot](evidence/phase6-companion.png) · [CI run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47477484290)

The 0.7.0 test-signed previews install alongside earlier previews with separate storage. [Play APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47477484290/artifacts/15914124814) · [Power APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47477484290/artifacts/15915670007)

## Phases 7 and 8 preview

Settings → Offline manages a revision-pinned SmolLM2 download. Agnoton verifies the model before installing it and gates inference on available memory. Chat adds local spoken replies and deterministic minute-based reminders. Explicit Cloud chat jobs keep one encrypted prompt in the queue until connectivity is available. `/builder` opens the multi-file editor, static offline preview, ZIP export and fixed Termux Python run and syntax check. [Architecture decision](decisions/0012-offline-and-local-tools.md) · [Offline demo and RAM budgets](spikes/offline-beta.md)

`/today` opens the local briefing, daily routines, notification counts, selected-text and PDF evidence, study cards, saved device skills, MCP discovery and privacy counters. Android sharesheet and text-selection entry points lead to the reader. A widget, launcher shortcut and tile open Today. [Beta gates](release/beta-checklist.md) · [Power channel](release/power-channel.md) · [Play policy](release/play-policy.md) · [Store copy](release/listing.md) · [Privacy policy draft](release/privacy-policy.md)

The 0.8.1 Play debug preview passed the offline smoke checks and captured an ART startup trace on Android 16. The 0.8.2 signed APKs include 159 app startup rules from that trace. CI installed both editions and verified local arithmetic with airplane mode on and Wi-Fi and mobile data off. Play also created a reminder, rendered a Builder preview, opened Today Study and restored a saved 3D board after force-stop. Gradle checks, release lint, Canvas and gateway jobs passed. [CI run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47516601449) · [Evidence and APK hashes](evidence/phase78-offline.txt) · [Builder](evidence/phase78-builder.png) · [Today Study](evidence/phase78-today.png) · [Restored board](evidence/phase78-cached.png)

The test-signed previews install alongside older previews with their own app storage. [Play APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47516601449/artifacts/15931935266) · [Power APK ZIP](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47516601449/artifacts/15931312405)

The optional CPU model was chosen to keep the download to 356 MiB. Audio uses Android’s installed recognizer and voice. Termux exposes a fixed Python demo and a syntax check. The reader covers selected text and PDF text layers on Android 15 and newer. MCP discovers public HTTPS tools after an explicit request. Managed MCP credentials and tool execution, screen capture and OCR remain open.

The physical airplane-mode demo still needs microphone, spoken output, a due reminder, a model inference run and the Termux callback. A live gateway is needed for the queued cloud chat test. Battery, TalkBack, the production startup benchmark and beta reliability still need evidence. Test-signing and lint checks do not complete the owner-key signing or Play submissions. [Offline test steps](spikes/offline-beta.md) · [Accessibility and device matrix](release/accessibility-oem.md)

## Phase 2B Run 1

The Local Brain preview adds an opt-in T0 route, a bound `:brain` process, direct import of the pinned Gemma 4 E2B and E4B files, a resumable Wi-Fi download and Model Lab benchmark export. Chat and Canvas start empty in signed builds. The first-run guide explains permissions and can be opened again through Help & setup. Today uses wrapping tabs and Canvas keeps its playback controls above the board. The Power private-display check reports whether Android returned an Agnoton-owned frame. Cross-app hidden-display actions remain gated by the OEM spike. [Run 1 and phone steps](phase2b/RUN_1.md) · [Engine limits](phase2b/ENGINE_GAPS.md) · [UI references](phase2b/UI_REFERENCES.md)
