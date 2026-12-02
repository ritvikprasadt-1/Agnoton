#!/usr/bin/env bash
set -euo pipefail

evidence_dir="build/phase0-smoke"
mkdir -p "$evidence_dir"
adb shell getprop ro.product.model | tee "$evidence_dir/model.txt"
adb shell getprop ro.build.version.release | tee "$evidence_dir/android-version.txt"
adb shell input keyevent 82

for edition in play power; do
  package_name=com.agnoton.app
  label="Play edition"
  if [[ "$edition" == power ]]; then
    package_name+=.power
    label="Power edition"
  fi
  apk="app/build/outputs/apk/$edition/release/app-$edition-release.apk"
  adb install -r "$apk" | tee "$evidence_dir/$edition-install.txt"
  adb shell am start -W -n "$package_name/com.agnoton.app.MainActivity" | tee "$evidence_dir/$edition-launch.txt"
  grep -q 'Status: ok' "$evidence_dir/$edition-launch.txt"
  adb shell uiautomator dump /sdcard/agnoton-smoke.xml
  adb exec-out cat /sdcard/agnoton-smoke.xml > "$evidence_dir/$edition-view.xml"
  grep -q "$label" "$evidence_dir/$edition-view.xml"
  adb exec-out screencap -p > "$evidence_dir/$edition.png"
done
