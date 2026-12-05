#!/usr/bin/env bash
set -Eeuo pipefail

report=build/device-evidence
mkdir -p "$report"
fixture_package=com.agnoton.app.device60preview.power
service="$fixture_package/com.agnoton.app.device.VisibleControlService"
runner="$fixture_package/com.agnoton.app.device.DeviceInstrumentation"

adb shell getprop ro.product.model > "$report/model.txt"
adb shell getprop ro.build.version.release > "$report/android-version.txt"
adb shell getprop ro.build.version.sdk > "$report/android-api.txt"
adb shell input keyevent 82
adb install -r build/device-fixture/app-power-debug.apk
adb shell settings put secure enabled_accessibility_services "$service"
adb shell settings put secure accessibility_enabled 1
for _ in 1 2 3 4 5 6; do
    if adb shell dumpsys accessibility | tr -d '\r' | rg -q 'Service\[label=Agnoton visible controls'; then break; fi
    sleep 1
done

adb logcat -c
adb shell am instrument -w "$runner" | tee "$report/device-suite.txt"
rg -q 'INSTRUMENTATION_CODE: -1' "$report/device-suite.txt"
rg -q 'INSTRUMENTATION_RESULT: blocked_sensitive_screen=true' "$report/device-suite.txt"
rg -q 'INSTRUMENTATION_RESULT: background_left_display_zero_untouched=true' "$report/device-suite.txt"
if adb logcat -d | rg 'DeviceFixtureSecretCannotAppear6428571' >/dev/null; then
    echo "FAIL: synthetic private field appeared in Android logs" | tee "$report/log-redaction.txt"
    exit 1
fi
echo "PASS: synthetic private field absent from Android logs" | tee "$report/log-redaction.txt"
