# Phase 3 dictation

The first voice slice uses Android's explicit on-device recognition API on Android 12 and newer. It requests the selected locale, `en-IN` or `hi-IN`, and puts recognized text in the active composer for review. Android's default recognition service is an explicit Voice setting because the service can use the network. Private mode selects the on-device path. Leaving the screen ends the recognition session. Canvas pauses narration before listening.

## OPPO CPH2495 on Android 15

1. Set **Settings → Voice → English**. Leave **Use Android system speech service** off. Enable airplane mode.
2. Open Canvas, tap the microphone, allow access, and say “Animate a two metre pendulum.” Check that the text appears in the composer and waits for Send.
3. Repeat in Chat and switch to another screen while the microphone is active. Confirm the Android microphone indicator turns off.
4. Select Hindi and repeat with “दो मीटर का पेंडुलम दिखाओ.” Check the recognized text and the time from the end of speech until it appears.
5. Deny microphone access in Android settings. Tap Dictate and check that the app explains how to restore access. If the offline recognizer cannot handle the locale, record the message and test the explicitly enabled system service separately.

Physical speech accuracy, latency and microphone behavior are pending. Custom wake word, Sherpa keyword spotting, Piper and Kokoro benchmarks remain separate Phase 3 work.
