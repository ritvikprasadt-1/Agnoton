# S2 · AccessibilityService

**Emulator PASS. Physical measurement pending.** The Power service passed 30/30 fixture cases each on Android 14 and Android 16 x86_64 emulators in Phase 5. The fixture verified node actions, gesture fallback, local visual changes, password-screen refusal and secret-log redaction. Performance metrics and physical samples are still pending. [Qualification output](../evidence/phase5-device.txt)

On a Power debug build with the service harness installed, enable the accessibility service and open a test screen containing an ordinary field, a password field, a node-action button and a gesture-only control. Capture a pruned snapshot and record raw versus pruned node count, serialized bytes, tokens and pruning time. Check that the password value is absent and the snapshot fits the approximately 1,500-token target. Invoke the node-action button and set the ordinary field to `Agnoton S2`. Read the state back. Execute `dispatchGesture` on the other control and verify its state change even after a snapshot refresh. Repeat ten times and record success count and median and p95 latency.

[Android AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
