# Phase 5 device qualification

## Fixture suite

Run the GitHub **Device control qualification** workflow. It installs the Power debug fixture on Android 14 and Android 16 emulators. The instrumentation produces an independent result for 30 requests, including node taps, text entry in six writing systems, tap and text sequences, and gesture-only controls. It also checks password screen refusal, Background leaving display 0 untouched, local visual change, and the absence of a synthetic password marker in Android logs. The workflow signs Play and Power test APKs and checks that Play lacks the service and both signed builds omit the instrumentation.

## Physical acceptance

The owner has an OPPO CPH2495 running Android 15. A second physical device is still needed. The emulator fixture suite can run on a test phone using the debug artifact and Android tooling. On a mobile-only setup, open the debug app and select **Settings → Device control → Device test screen** for a manual sample. Use only the synthetic input values in the fixture suite.

1. Install the Power debug APK. Enable **Agnoton visible controls** through the Android Accessibility screen and return to Agnoton.
2. Select **Device test screen → Inspect controls → Confirm**, then go back to Agnoton. Confirm that the control list includes `fixture_primary`, `fixture_input` and `fixture_gesture`.
3. Add a tap on `fixture_primary` with expected result ID `fixture_done`. Review, confirm, verify the fixture changes, return to Agnoton, and save the skill. Reopen the fixture from Agnoton, confirm replay and verify read-back.
4. Add a text entry for `fixture_input` using `Agnoton`, `नमस्ते` and a separate run with a different harmless value. Verify the new value is requested on replay. Add a tap for `fixture_gesture` with expected proof `fixture_done` and check its visual change.
5. Select Background. Check that selecting the mode launches no app and sends no input. The separate S1 qualification must still test real actions on an isolated secondary display.
6. Open Play and verify Wi-Fi settings and app launch from Device control. Open the Power overlay while TalkBack is active and verify Stop is reachable. Record the device model, Android version, source commit, success count and failing cases. For hardware acceptance, run all 30 fixture rows on each device and independently test selected real app flows.

The hardware gate is 24 of 30 or better on each of two physical devices. Shizuku requires a separate isolation result. Emulator tests cannot establish the OEM behaviour of the OPPO or a second handset.
