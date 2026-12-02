# S1 · Shizuku virtual display

**Blocked.** There is no physical Android device available to the workspace. Samples collected 0. The result is pending across two physical devices and at least three device and Android build combinations.

## Run on each device

1. Record the model, Android release, build fingerprint and Shizuku version. Launch Shizuku using the documented wireless-debugging setup.
2. Open an inert screen on display 0 and record the foreground activity and a screenshot. Record the hidden display ID when the harness creates the display.
3. Launch Chrome and Settings on that display. In Chrome, open a local test page with a text field, tap the field on the hidden display and type `Agnoton S1` there. Verify the read-back on the same display. In Settings, open a read-only settings page and verify the title.
4. Compare the foreground activity and screenshot on display 0 before and after. Repeat three times. Record launch, tap, typing and UI-read result counts, elapsed milliseconds and any escaped activity. Pass requires all operations and zero changes caused by the harness on display 0.

[Shizuku setup](https://shizuku.rikka.app/guide/setup/) · [Android VirtualDisplay](https://developer.android.com/reference/android/hardware/display/VirtualDisplay)
