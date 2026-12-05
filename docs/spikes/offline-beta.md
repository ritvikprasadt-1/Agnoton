# Offline and beta qualification

## Offline demo on Android 15

Before the test, open **Settings → Offline** and choose **Download English speech pack** or **Download Hindi speech pack**. Use **Install an offline voice** to open the supported Android voice installer. Optionally download the SmolLM2 model and wait for the installed status. Save an explainer board while connected.

For the offline Python step, install Termux from F-Droid or GitHub and complete its first launch while online. Run `pkg install python`. In `~/.termux/termux.properties`, set `allow-external-apps=true` and run `termux-reload-settings`. In Agnoton Builder, tap **Run offline Python demo** and grant the Termux permission when Android asks. [Termux command setup](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)

Enable airplane mode and verify Wi-Fi and mobile data are both disabled.

1. Use the microphone to ask “What time is it?” Send the transcription and use **Read aloud**. Record recognition language, Android speech engine and voice.
2. Ask “Remind me in 1 minute to stretch.” Verify its status and the due notification.
3. Reopen the saved explainer board and play it. Record the first rendered frame and whether audio works.
4. Open Builder and preview a site, save it, and export a ZIP. Tap **Run offline Python demo** and check that Termux reports exit code zero and prints 36. **Check main.py syntax** parses a project file without executing it.

## Budgets

The model is 373,719,040 bytes and needs at least 800 MiB free for staging and verification. The full pinned file downloaded from the host and matched its SHA-256 in the workspace. Inference requires a 64-bit process, 4 GiB usable RAM and at least 1,350 MiB free RAM at the time of a request. The CPU token context is 768. The base APK includes the LiteRT-LM native library. Actual install size and device memory, performance and thermal profiles need measurements during beta. On less capable phones the deterministic commands and cached scenes remain available. [Integrity result](../evidence/phase78-offline.txt)

The native speech path, on-device generative inference and actual Termux execution need a physical run. PDF extraction covers the text layer on Android 15 or newer. Scanned PDFs and pixel-only images still need OCR.

## Android 16 preview measurements

| Measure | Version 0.8.1 result |
| --- | --- |
| Universal signed APK | 50,677,356 bytes for Play and 50,696,356 bytes for Power |
| Five Play debug cold starts after force-stop | 1,943, 1,931, 1,720, 1,868 and 1,862 ms. Median 1,868 ms. |
| Play debug memory after startup | 76.5 MiB PSS and 177.6 MiB RSS. No local model loaded. |
| ART trace | 1,660 app-owned entries captured from the preview process. |

The emulator was `sdk_gphone64_x86_64`. These samples describe the emulator after the offline smoke checks. The cold-start median exceeded 1,500 ms. The frame sample contained two frames and is insufficient for a frame-rate conclusion. [Run and evidence](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47515082318/artifacts/15930877184)

The 0.8.2 test-signed release smoke recorded first launches of 2,545 ms on Play and 5,488 ms on Power. After the offline checks, five Play cold starts after force-stop measured 1,116, 1,167, 1,034, 987 and 1,024 ms. The median was 1,034 ms. The Android 16 emulator reported 24.7 MiB PSS and 128.8 MiB RSS after startup, with no model loaded. Benchmark matched production variants on a phone to measure the profile's impact. [Signed release evidence](https://github.com/ritvikprasadt-1/Agnoton/actions/runs/47516601449/artifacts/15931354181)

## Baseline profile

Agnoton 0.8.2 uses 159 recorded startup rules for the main activity, chat, state and design code. AGP merges them with library profiles and R8 rewrites the identifiers for release. Run `scripts/emulator-startup-profile.sh` against a debuggable preview on an emulator to refresh the trace after a major startup change. Compare matched production builds with and without the app rules using Macrobenchmark on the same phone before judging impact. [Baseline profile decision](../decisions/0013-startup-profile.md)
