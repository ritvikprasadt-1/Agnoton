# Progress

Phase 1 foundation work started at the owner’s direction while the physical spikes and live provider checks continue. The owner confirmed Agnoton starts from a greenfield checkout. The [audit](AUDIT.md) uses the Roamies demo as an interaction reference.

## Acceptance and evidence

| Gate | Status |
| --- | --- |
| Audit and §10 crosswalk | Written from the initial checkout, owner clarification, and reference walkthrough sources |
| Scaffold and CI | Passed Gradle check, ktlint, detekt, Android Lint for both release flavours and signature verification. [Build output](evidence/android-build.txt) |
| Release install | Both test-signed APKs installed and launched on the Android 16 x86_64 emulator. [Run](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46861722803) · [APK and screenshot artifact](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/46861722803/artifacts/15595375365) |
| Play release on a physical phone | Install and launch passed on OPPO CPH2495 running Android 15 (API 35). The owner reported the result and supplied a screenshot of the Agnoton Play edition screen. |
| Device spikes S1–S5 | Physical test access pending |
| S6 offline scene spike | Three hand-written fixtures rendered at 60 fps in desktop Chromium. Android WebView timing and MP4/GIF export implementation and verification are pending. |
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

The new app uses Android system fonts and a Compose-drawn orb. Bundled typography, physical TalkBack, text scaling at 200%, and physical Phase 1 verification remain open. Live cloud chat needs a hosted Worker and two configured providers. Phase 2 starts after the remaining foundation checks.
