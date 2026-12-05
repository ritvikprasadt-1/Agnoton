#!/usr/bin/env bash
set -Eeuo pipefail

package=${1:?Supply the installed Agnoton package name}
output=${2:?Supply an evidence directory}
mkdir -p "$output"
adb shell getprop ro.product.manufacturer > "$output/oem.txt"
adb shell getprop ro.product.model > "$output/model.txt"
adb shell getprop ro.build.version.release > "$output/android.txt"
for run in 1 2 3 4 5; do
    adb shell am force-stop "$package"
    adb shell am start -W -n "$package/com.agnoton.app.MainActivity"
done > "$output/cold-starts.txt"
adb shell dumpsys meminfo "$package" > "$output/memory.txt"
adb shell dumpsys activity exit-info "$package" > "$output/exit-info.txt"
adb shell dumpsys gfxinfo "$package" framestats > "$output/frames.txt"
