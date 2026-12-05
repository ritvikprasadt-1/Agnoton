#!/usr/bin/env bash
set -Eeuo pipefail

report=build/device-evidence
mkdir -p "$report"
fixture_package=com.agnoton.app.companion70preview.power
service="$fixture_package/com.agnoton.app.device.VisibleControlService"
runner="$fixture_package/com.agnoton.app.device.DeviceInstrumentation"

adb shell getprop ro.product.model > "$report/model.txt"
adb shell getprop ro.build.version.release > "$report/android-version.txt"
adb shell getprop ro.build.version.sdk > "$report/android-api.txt"
adb shell input keyevent 82
adb install -r build/device-fixture/app-power-debug.apk
since=$(adb shell "date '+%m-%d %H:%M:%S.000'" | tr -d '\r')
adb shell am instrument -w "$runner" > "$report/device-suite.txt" 2>&1 &
instrumentation=$!
for _ in {1..30}; do
    if grep -Fq 'INSTRUMENTATION_STATUS: fixture_state=started' "$report/device-suite.txt"; then break; fi
    sleep 0.5
done
if grep -Fq 'INSTRUMENTATION_STATUS: fixture_state=started' "$report/device-suite.txt"; then
    # Instrumentation force-stops the target app on startup, which disables its accessibility service.
    adb shell settings put secure enabled_accessibility_services "$service"
    adb shell settings put secure accessibility_enabled 1
fi
wait "$instrumentation"
cat "$report/device-suite.txt"
grep -Fq 'INSTRUMENTATION_CODE: -1' "$report/device-suite.txt"
grep -Fq 'INSTRUMENTATION_RESULT: blocked_sensitive_screen=true' "$report/device-suite.txt"
grep -Fq 'INSTRUMENTATION_RESULT: background_left_display_zero_untouched=true' "$report/device-suite.txt"
if adb logcat -d -T "$since" | grep -F 'DeviceFixtureSecretCannotAppear6428571' >/dev/null; then
    echo "FAIL: synthetic private field appeared in Android logs" | tee "$report/log-redaction.txt"
    exit 1
fi
echo "PASS: synthetic private field absent from Android logs" | tee "$report/log-redaction.txt"
