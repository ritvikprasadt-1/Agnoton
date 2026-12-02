# Phase 0 audit

The initial Agnoton checkout at `493af5d` contained a README. The owner confirmed there is no Agnoton prototype. The workspace had no `/reference` directory. This is a greenfield build, and the five issues in §10 are acceptance checks for their respective features.

## Companion reference

The owner supplied *a JARVIS that actually works*. The attachment exceeds the executor's 32 MiB transfer limit. Findings are grounded in the matching public video's timestamped transcript and the creator's Roamies project description. The footage and its visual details were unavailable for direct inspection. [Original walkthrough](https://www.youtube.com/watch?v=bl9646MVDA4) · [Timestamped transcript index](https://learningatlas.us/learning/video/bl9646MVDA4) · [Creator's project](https://github.com/KenKaiii/Roamies)

| Reference behavior | Agnoton acceptance example |
| --- | --- |
| The walkthrough opens with a narrated visual explanation of a black hole around 0:00. | Open the companion over another task, request a visual explanation, and see a labelled scene accompanied by narration. |
| The walkthrough includes reading the current app and changing visible values. | Identify what the agent is reading, request a reversible change on an authorized screen, and look for a verified read-back and a Stop control. |
| Around 2:28, the assistant confirms a gym reminder and the creator shows memory. | Schedule a local reminder from the orb and verify it appears with the correct time in the timeline. |
| From around 3:37, setup includes choosing a look and size, granting capabilities, connecting a model, and optionally enabling voice. | Keep the orb and its size, look and voice controls. Request capabilities as needed and explain available fallbacks when skipped. |
| The creator describes a speaking orb, on-screen pointers, and a panel for activity and memory. | Adapt these behaviors to touch using an edge-snapped orb, hold-to-talk, a status chip, a quick panel and visible task controls. |

The desktop setup uses desktop permissions and provider selection. Agnoton uses Android capability onboarding and routes cloud completions through its gateway. The reference project is licensed under AGPL-3.0 and serves as behavioral inspiration. [Roamies](https://github.com/KenKaiii/Roamies)

## §10 crosswalk

| Reported symptom | Acceptance check for Agnoton | Status |
| --- | --- | --- |
| Key or settings re-entry | Save a test key and preferences, force-stop, relaunch, and verify each persists. Check that plaintext is absent from app storage and logs. | Planned for secure settings |
| Cards get stuck | Dismiss a card, let another expire, and recreate the app with a third visible. Check each state transition. | Planned for chat and companion |
| App open or text entry fails | Open an allowed fixture app through an intent, enter a value on a capable device, and compare the observed text to the request. Exercise the incapable-device fallback. | Device spikes pending |
| Explanations work for one topic | Render three varied scenes in Phase 0 and run the 20-prompt generality suite in the canvas phase. | Three hand-written scenes prepared |
| Launch lacks brand animation | Capture cold starts and verify the branded Android splash and Reduce Motion behavior. | Planned for the foundation phase |
