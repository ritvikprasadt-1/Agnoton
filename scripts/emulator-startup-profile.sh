#!/usr/bin/env bash
set -Eeuo pipefail

package=${1:?Supply the installed test package}
output=${2:?Supply an evidence directory}
mkdir -p "$output"
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]] || exit 1
adb shell am broadcast -a androidx.profileinstaller.action.SAVE_PROFILE \
  -n "$package/androidx.profileinstaller.ProfileInstallReceiver"
sleep 2
timeout 12 adb root
timeout 12 adb wait-for-device
adb shell cmd package dump-profiles --dump-classes-and-methods "$package"
adb shell cat "/data/misc/profman/$package-primary.prof.txt" | tr -d '\r' \
  | awk '/^[HSP]*Lcom\/agnoton\//' > "$output/agnoton-profile.txt"
test -s "$output/agnoton-profile.txt"
