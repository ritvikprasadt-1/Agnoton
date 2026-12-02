# S2 · AccessibilityService

**Blocked.** Physical measurement and service integration are pending. Samples collected 0.

On a Power debug build with the service harness installed, enable the accessibility service and open a test screen containing an ordinary field, a password field, a node-action button and a gesture-only control. Capture a pruned snapshot and record raw versus pruned node count, serialized bytes, tokens and pruning time. Check that the password value is absent and the snapshot fits the approximately 1,500-token target. Invoke the node-action button and set the ordinary field to `Agnoton S2`. Read the state back. Execute `dispatchGesture` on the other control and verify its state change even after a snapshot refresh. Repeat ten times and record success count and median and p95 latency.

[Android AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
