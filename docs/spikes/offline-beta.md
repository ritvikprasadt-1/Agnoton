# Offline and beta qualification

## Offline demo on Android 15

Before the test, install a supported Android on-device speech pack and offline voice. Install Termux from F-Droid or GitHub and install Python from its trusted package repository. Enable the external command setting in Termux and grant the Android permission. Load a saved explainer while connected. Optionally download and verify the model in **Settings → Offline**.

Enable airplane mode and verify Wi-Fi and mobile data are both disabled.

1. Use the microphone to ask “What time is it?” Send the transcription and use **Read aloud**. Record recognition language, Android speech engine and voice.
2. Ask “Remind me in 1 minute to stretch.” Verify its status and the due notification.
3. Reopen the saved explainer board and play it. Record the first rendered frame and whether audio works.
4. Open Builder and preview a site, save it, and export a ZIP. Tap **Run offline Python demo** and check that Termux reports exit code zero and prints 36. **Check main.py syntax** parses a project file without executing it.

## Budgets

The model is 373,719,040 bytes and needs at least 800 MiB free for staging and verification. Inference requires a 64-bit process, 4 GiB usable RAM and at least 1,350 MiB free RAM at the time of a request. The CPU token context is 768. The base APK includes the LiteRT-LM native library. Actual install size and device memory, performance and thermal profiles need measurements during beta. On less capable phones the deterministic commands and cached scenes remain available.

The native speech path, on-device generative inference and actual Termux execution need a physical run. PDF extraction covers the text layer on Android 15 or newer. Scanned PDFs and pixel-only images still need OCR.
