# Progress

Phase 0 is in progress. The owner confirmed Agnoton starts from a greenfield checkout. The [audit](AUDIT.md) uses the Roamies demo as an interaction reference.

## Acceptance and evidence

| Gate | Status |
| --- | --- |
| Audit and §10 crosswalk | Written from the initial checkout, owner clarification, and reference walkthrough sources |
| Scaffold | Version catalog, two Android modules, Play and Power flavours, strict Android lint, ktlint, detekt, Gradle Wrapper and CI definition |
| Release install | Pending emulator or device verification |
| Device spikes S1–S5 | Physical test access pending |
| S6 offline scene spike | Three hand-written fixtures and debug WebView harness. Device frame timing and export pending. |
| S7 gateway spike | Ten Node tests passed. Wrangler also streamed through the primary and backup fixtures. Live providers pending. |

## Owner inputs for Phase 0 exit

- Identify the target mid-range Android phone and a second test phone. S1 needs coverage across three device and OS combinations.
- Provide access to an authorized device test session or share the test logs from the phones. Keep the reported model and Android build in each result.
- Configure two compatible completion provider credentials in a Worker test environment using secret bindings. The local fixtures need no credentials.

## Self-review

This slice implements the Phase 0 scaffold and early spike harnesses. The preview has a minimal dark theme and static launch screen. The product theme, preferences, launch animation and app features are scheduled for later phases. Release smoke signing is for test installs. The remaining platform checks and production signing are open.
