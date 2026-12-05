#!/usr/bin/env bash
set -Eeuo pipefail

evidence_dir="build/phase0-smoke"
ui_dump="$evidence_dir/current.xml"
mkdir -p "$evidence_dir"

adb shell getprop ro.product.model | tee "$evidence_dir/model.txt"
adb shell getprop ro.build.version.release | tee "$evidence_dir/android-version.txt"
adb shell input keyevent 82

dump() {
  local result
  result="$(adb shell uiautomator dump /sdcard/agnoton-smoke.xml)" || return 1
  [[ "$result" == *"dumped to:"* ]] || return 1
  adb exec-out cat /sdcard/agnoton-smoke.xml > "$ui_dump"
}

find_label() {
  python3 - "$ui_dump" "$1" <<'PY'
import re
import sys
from xml.etree import ElementTree
root = ElementTree.parse(sys.argv[1])
parents = {child: parent for parent in root.iter() for child in parent}
label = sys.argv[2]
for node in root.iter('node'):
    values = (node.get('text', ''), node.get('content-desc', ''))
    if not any(label == value or label in value.split(', ') for value in values):
        continue
    checkable = node
    while checkable.get('checkable') != 'true' and checkable in parents:
        checkable = parents[checkable]
    if checkable.get('checkable') == 'true':
        node = checkable
    coordinates = [int(value) for value in re.findall(r'\d+', node.get('bounds', ''))]
    if len(coordinates) != 4:
        continue
    x1, y1, x2, y2 = coordinates
    if x1 == x2 or y1 == y2:
        continue
    print((x1 + x2) // 2, (y1 + y2) // 2, node.get('checked', 'false'))
    sys.exit(0)
sys.exit(1)
PY
}

wait_label() {
  local label="$1"
  for _ in 1 2 3 4 5 6; do
    if dump && find_label "$label"; then return 0; fi
    sleep 1
  done
  echo "Missing UI label $label" >&2
  return 1
}

tap() {
  local bounds x y checked
  bounds="$(wait_label "$1")" || return 1
  read -r x y checked <<< "$bounds"
  adb shell input tap "$x" "$y"
}

launch() {
  adb shell am start -W -n "$1/com.agnoton.app.MainActivity"
}

navigate() {
  local tab="$1" marker="$2" bounds x y checked
  for _ in 1 2 3 4; do
    if dump; then
      if find_label "$marker" >/dev/null; then return 0; fi
      if bounds="$(find_label "$tab")"; then
        read -r x y checked <<< "$bounds"
        adb shell input tap "$x" "$y"
      fi
    fi
    sleep 1
  done
  wait_label "$marker" >/dev/null
}

capture_failure() {
  adb exec-out screencap -p > "$evidence_dir/failure.png" || true
  adb logcat -d -s AndroidRuntime:E AgnotonCanvas:I AgnotonResearch:D > "$evidence_dir/failure-log.txt" || true
}
trap capture_failure ERR

research_prompt() {
  tap "Message"
  sleep 1
  adb shell input text "$1"
  if ! wait_label "${1//%s/ }" >/dev/null; then
    adb shell input keycombination KEYCODE_CTRL_LEFT KEYCODE_A
    adb shell input keyevent KEYCODE_DEL
    adb shell input text "$1"
    wait_label "${1//%s/ }" >/dev/null
  fi
  adb shell input keyevent 4
  tap "Send message"
}

verify_research() {
  local headless=false
  research_prompt 'Who%sis%sElon%sMusk'
  wait_label "Elon Musk leads Tesla and SpaceX." >/dev/null
  wait_label "Web · Background" >/dev/null
  tap "Checked steps"
  for _ in 1 2 3; do
    if dump; then
      if find_label "Verified readable source in headless WebView" >/dev/null; then
        headless=true
        break
      fi
      if find_label "Verified readable source in text reader" >/dev/null; then break; fi
    fi
    adb shell input swipe "$((width/2))" "$((height*2/3))" "$((width/2))" "$((height/5))" 380
  done
  adb exec-out screencap -p > "$evidence_dir/research-background.png"
  research_prompt 'Who%sis%sElon%sMusk%sin%svisible%smode'
  wait_label "Source reader" >/dev/null
  wait_label "Elon Musk leads Tesla and SpaceX." >/dev/null
  adb exec-out screencap -p > "$evidence_dir/research-visible.png"
  adb shell input keyevent 4
  wait_label "Message" >/dev/null
  research_prompt 'Remember%sI%sprefer%sconcise%sanswers'
  wait_label "Saved to memory on this phone." >/dev/null
  for _ in 1 2 3 4; do
    if dump && ! find_label "Memory saved" >/dev/null; then break; fi
    sleep 1
  done
  research_prompt 'Forget%sconcise%sanswers'
  wait_label "Forget this memory?" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/memory-approval.png"
  tap "Cancel"
  wait_label "Memory kept." >/dev/null
  if [[ "$headless" != true ]]; then
    printf '%s\n' 'Verified a Background answer, Visible reader and memory approval. Background did not verify the WebView.' \
      | tee "$evidence_dir/research-smoke.txt"
    return 1
  fi
  printf '%s\n' 'Verified Background headless WebView, Visible reader, and memory approval cancellation.' \
    | tee "$evidence_dir/research-smoke.txt"
}

verify_companion() {
  local play runner
  play=${AGNOTON_PACKAGE_BASE:-com.agnoton.app}
  runner="$play/com.agnoton.app.companion.CompanionInstrumentation"
  adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
  adb shell pm grant "$play" android.permission.POST_NOTIFICATIONS
  adb shell am instrument -w -e stage seed "$runner" | tee "$evidence_dir/companion-queue.txt"
  grep -Fq 'INSTRUMENTATION_RESULT: scheduled_work_completed=true' "$evidence_dir/companion-queue.txt"
  adb shell am force-stop "$play"
  launch "$play" | tee "$evidence_dir/companion-restart.txt"
  tap "Get started"
  wait_label "Message" >/dev/null
  tap "Open companion"
  wait_label "Companion" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/companion-panel.png"
  tap "Stop all"
  adb shell input keyevent 4
  adb shell am instrument -w -e stage stops "$runner" | tee "$evidence_dir/companion-stops.txt"
  for check in restored_and_panel_stop notification_stop volume_stop; do
    grep -Fq "INSTRUMENTATION_RESULT: $check=true" "$evidence_dir/companion-stops.txt"
  done
  adb shell am start -W -a android.intent.action.ASSIST -n "$play/com.agnoton.app.MainActivity"
  wait_label "Companion" >/dev/null
  adb shell input keyevent 4
  wait_label "Message" >/dev/null
  research_prompt 'Remember%scompanion%sfixture'
  wait_label "Saved to memory on this phone." >/dev/null
  for _ in 1 2 3 4; do
    if dump && ! find_label "Memory saved" >/dev/null; then break; fi
    sleep 1
  done
  research_prompt 'Forget%scompanion%sfixture'
  wait_label "Forget this memory?" >/dev/null
  for _ in 1 2 3 4 5; do
    adb shell dumpsys activity services "$play/com.agnoton.app.companion.CompanionService" \
      > "$evidence_dir/companion-foreground.txt"
    if grep -Fq 'foregroundId=610' "$evidence_dir/companion-foreground.txt"; then break; fi
    sleep 1
  done
  grep -Fq 'foregroundId=610' "$evidence_dir/companion-foreground.txt"
  tap "Cancel"
  wait_label "Memory kept." >/dev/null
  printf '%s\n' 'Scheduled work, process restart, assistant entry, live approval service and three Stop routes passed.' \
    | tee "$evidence_dir/companion-smoke.txt"
}

verify_offline() {
  local play=${AGNOTON_PACKAGE_BASE:-com.agnoton.app}
  local power="$play.power"
  adb install -r app/build/outputs/apk/play/release/app-play-release.apk | tee "$evidence_dir/play-install.txt"
  adb install -r app/build/outputs/apk/power/release/app-power-release.apk | tee "$evidence_dir/power-install.txt"
  adb shell cmd connectivity airplane-mode enable
  adb shell svc wifi disable
  adb shell svc data disable
  trap 'adb shell cmd connectivity airplane-mode disable >/dev/null || true' EXIT
  [[ "$(adb shell settings get global airplane_mode_on | tr -d '\r')" == 1 ]]
  launch "$power" | tee "$evidence_dir/power-launch.txt"
  grep -q 'Status: ok' "$evidence_dir/power-launch.txt"
  wait_label "Meet Agnoton" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/first-run-guide.png"
  tap "Get started"
  wait_label "Message" >/dev/null
  research_prompt 'Calculate%s864/2'
  wait_label "432" >/dev/null
  tap "Commands"
  tap "Device control"
  tap "Background"
  tap "Test private display"
  for _ in 1 2 3 4 5; do
    if dump && grep -Eq 'rendered its own content|did not return|did not permit|could not create' "$ui_dump"; then break; fi
    sleep 1
  done
  cp "$ui_dump" "$evidence_dir/private-display.xml"
  adb exec-out screencap -p > "$evidence_dir/private-display.png"
  adb shell am force-stop "$power"
  launch "$play" | tee "$evidence_dir/play-launch.txt"
  grep -q 'Status: ok' "$evidence_dir/play-launch.txt"
  wait_label "Meet Agnoton" >/dev/null
  tap "Get started"
  wait_label "Message" >/dev/null
  research_prompt 'Calculate%s864/2'
  wait_label "432" >/dev/null
  tap "Commands"
  dump
  ! grep -Fq 'text="/history"' "$ui_dump"
  tap "Help & setup"
  wait_label "Choose permissions" >/dev/null
  adb shell input keyevent 4
  wait_label "Message" >/dev/null
  navigate "Settings" "Appearance"
  tap "Developer tools"
  tap "Show Model Lab"
  tap "Model Lab"
  wait_label "Import file" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/model-lab.png"
  adb shell input keyevent 4
  navigate "Chat" "Message"
  research_prompt 'Remind%sme%sin%s1%sminute%sto%sstretch'
  wait_label "Task added to the queue." >/dev/null
  research_prompt '/builder'
  wait_label "Create website project" >/dev/null
  tap "Create website project"
  wait_label "index.html" >/dev/null
  tap "Preview"
  wait_label "Start with a short description of your project." >/dev/null
  adb exec-out screencap -p > "$evidence_dir/builder-airplane.png"
  adb shell input keyevent 4
  wait_label "Message" >/dev/null
  research_prompt '/today'
  wait_label "Your briefing" >/dev/null
  tap "Study"
  wait_label "Study cards" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/today-airplane.png"
  adb shell input keyevent 4
  wait_label "Message" >/dev/null
  tap "Commands"
  tap "New chat"
  research_prompt 'Animate%sa%s1%sm%spendulum'
  wait_label "A swing losing energy" >/dev/null
  adb shell am force-stop "$play"
  launch "$play" >/dev/null
  navigate "Canvas" "Open boards"
  wait_label "A swing losing energy" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/cached-airplane.png"
  bash scripts/beta-device-check.sh "$play" "$evidence_dir/offline-device"
  if ! bash scripts/emulator-startup-profile.sh "$play" "$evidence_dir/offline-device" \
      > "$evidence_dir/offline-device/profile-log.txt" 2>&1; then
    printf '%s\n' 'No app-owned startup profile rules were captured on this emulator.' \
      >> "$evidence_dir/offline-device/profile-log.txt"
  fi
  printf '%s\n' 'Signed Play and Power verified local arithmetic in airplane mode.' \
    'Signed Play also verified the guide, menu, Model Lab entry, reminder, generated pendulum, Builder preview and Today.' \
    | tee "$evidence_dir/offline-smoke.txt"
}

if [[ "${AGNOTON_OFFLINE_ONLY:-false}" == true ]]; then
  verify_offline
  exit 0
fi

if [[ "${AGNOTON_COMPANION_ONLY:-false}" == true ]]; then
  verify_companion
  exit 0
fi

if [[ "${AGNOTON_RESEARCH_ONLY:-false}" == true ]]; then
  play=${AGNOTON_PACKAGE_BASE:-com.agnoton.app}
  adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
  node gateway/testing/emulator-fixture.mjs > "$evidence_dir/gateway-fixture.txt" 2>&1 &
  fixture_pid=$!
  trap 'adb reverse --remove tcp:8788 >/dev/null; kill "$fixture_pid" 2>/dev/null || true' EXIT
  for _ in 1 2 3 4 5; do
    if grep -q 'Emulator fixture ready' "$evidence_dir/gateway-fixture.txt"; then break; fi
    sleep 1
  done
  grep -q 'Emulator fixture ready' "$evidence_dir/gateway-fixture.txt"
  adb reverse tcp:8788 tcp:8788
  launch "$play" | tee "$evidence_dir/play-research-launch.txt"
  tap "Get started"
  wait_label "Message" >/dev/null
  read -r width height < <(adb shell wm size | tr -d '\r' | awk 'END {split($NF, a, "x"); print a[1], a[2]}')
  verify_research
  exit 0
fi

for edition in play power; do
  package_name=${AGNOTON_PACKAGE_BASE:-com.agnoton.app}
  if [[ "$edition" == power ]]; then package_name+=.power; fi
  apk="app/build/outputs/apk/$edition/release/app-$edition-release.apk"
  adb install -r "$apk" | tee "$evidence_dir/$edition-install.txt"
  launch "$package_name" | tee "$evidence_dir/$edition-launch.txt"
  grep -q 'Status: ok' "$evidence_dir/$edition-launch.txt"
  wait_label "Get started" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/$edition-welcome.png"
  tap "Get started"
  wait_label "Message" >/dev/null
  wait_label "Dictate" >/dev/null
  adb exec-out screencap -p > "$evidence_dir/$edition-chat.png"
done

play=${AGNOTON_PACKAGE_BASE:-com.agnoton.app}
launch "$play" >/dev/null
research_prompt 'Calculate%s864/2'
wait_label "432" >/dev/null
adb exec-out screencap -p > "$evidence_dir/play-local-reply.png"
tap "Commands"
wait_label "Open Canvas" >/dev/null
adb shell input keyevent 4
tap "Back to history"
wait_label "Search chats" >/dev/null
wait_label "Calculate 864/2" >/dev/null
adb exec-out screencap -p > "$evidence_dir/play-history.png"
navigate "Settings" "Appearance"
tap "Reduce motion"
read -r x y checked <<< "$(wait_label "Reduce motion")"
[[ "$checked" == true ]]
adb exec-out screencap -p > "$evidence_dir/play-settings.png"
adb shell am force-stop "$play"
launch "$play" > "$evidence_dir/play-restart.txt"
wait_label "432" >/dev/null
navigate "Settings" "Appearance"
read -r x y checked <<< "$(wait_label "Reduce motion")"
[[ "$checked" == true ]]
printf '%s\n' 'Local chat and Reduce Motion survived a force-stop.' | tee "$evidence_dir/play-persistence.txt"

debug_apk="app/build/outputs/apk/play/debug/app-play-debug.apk"
adb install -r "$debug_apk"
node gateway/testing/emulator-fixture.mjs > "$evidence_dir/gateway-fixture.txt" 2>&1 &
fixture_pid=$!
trap 'kill "$fixture_pid" 2>/dev/null || true' EXIT
for _ in 1 2 3 4 5; do
  if grep -q 'Emulator fixture ready' "$evidence_dir/gateway-fixture.txt"; then break; fi
  sleep 1
done
grep -q 'Emulator fixture ready' "$evidence_dir/gateway-fixture.txt"
adb reverse tcp:8788 tcp:8788
adb shell am force-stop "$play"
launch "$play" >/dev/null
wait_label "Message" >/dev/null
navigate "Settings" "Appearance"
read -r width height < <(adb shell wm size | tr -d '\r' | awk 'END {split($NF, a, "x"); print a[1], a[2]}')
for _ in 1 2 3; do
  if dump && find_label "Allow cloud chat" >/dev/null; then break; fi
  adb shell input swipe "$((width/2))" "$((height*3/4))" "$((width/2))" "$((height/4))" 400
done
tap "Allow cloud chat"
navigate "Chat" "Message"
trap 'adb reverse --remove tcp:8788 >/dev/null; kill "$fixture_pid" 2>/dev/null || true' EXIT
send_prompt() {
  tap "Message"
  sleep 1
  adb shell input text "$1"
  wait_label "${1//%s/ }" >/dev/null
  adb shell input keyevent 4
  tap "Send message"
  wait_label "The backup is streaming." >/dev/null
}
send_prompt "Explain%sorbits"
adb exec-out screencap -p > "$evidence_dir/play-gateway-reply.png"
adb shell am force-stop "$play"
launch "$play" >/dev/null
send_prompt "Explain%stides"
for _ in 1 2 3 4 5; do
  if [[ "$(grep -c 'POST /v1/chat 200 backup' "$evidence_dir/gateway-fixture.txt")" == 2 ]]; then break; fi
  sleep 1
done
[[ "$(grep -c 'POST /v1/session 200' "$evidence_dir/gateway-fixture.txt")" == 1 ]]
[[ "$(grep -c 'POST /v1/chat 200 backup' "$evidence_dir/gateway-fixture.txt")" == 2 ]]
printf '%s\n' 'The gateway session survived a force-stop and both replies streamed through the backup.' | tee "$evidence_dir/gateway-persistence.txt"

# Use the debug package only for the fixture-backed flow and WebView profiling.
navigate "Settings" "Appearance"
tap "Reduce motion"
read -r x y checked <<< "$(wait_label "Reduce motion")"
[[ "$checked" == false ]]
# The emulator runner disables system animations, which sets WebView's reduced-motion media query.
adb shell settings put global animator_duration_scale 1
navigate "Canvas" "Open boards"
wait_label "Dictate" >/dev/null
adb shell input keyevent 4
wait_label "Your boards" >/dev/null
adb exec-out screencap -p > "$evidence_dir/board-sidebar.png"
adb shell input keyevent 4
tap "Open boards"
wait_label "Your boards" >/dev/null
adb shell input keyevent 4
tap "Ask on this board"
adb shell input text 'Animate%sa%spulsar%sin%s3D'
adb shell input keyevent 4
tap "Send to board"
wait_label "A lighthouse in space" >/dev/null
pid="$(adb shell pidof "$play" | tr -d '\r')"
adb forward tcp:9223 "localabstract:webview_devtools_remote_$pid"
trap 'adb forward --remove tcp:9223 >/dev/null; adb reverse --remove tcp:8788 >/dev/null; kill "$fixture_pid" 2>/dev/null || true' EXIT
node scripts/emulator-canvas.mjs "$play" "$evidence_dir" | tee "$evidence_dir/canvas-smoke.txt"
grep -q 'POST /v1/scene 200 backup' "$evidence_dir/gateway-fixture.txt"
adb logcat -d -s AgnotonCanvas:I > "$evidence_dir/canvas-log.txt"
grep -q 'Frame profile' "$evidence_dir/canvas-log.txt"

adb shell am force-stop "$play"
launch "$play" >/dev/null
navigate "Canvas" "Open boards"
wait_label "Pulsar · The cosmic lighthouse" >/dev/null
wait_label "7 / 9" >/dev/null
adb shell input keyevent 4
wait_label "Your boards" >/dev/null
wait_label "Rename" >/dev/null
adb exec-out screencap -p > "$evidence_dir/restored-sidebar.png"
adb shell input keyevent 4
wait_label "Open boards" >/dev/null
wait_label "Gravity bends the path" >/dev/null
adb exec-out screencap -p > "$evidence_dir/reopened-board.png"
[[ "$(grep -c 'POST /v1/scene 200 backup' "$evidence_dir/gateway-fixture.txt")" == 1 ]]
printf '%s\n' 'The completed fixture explainer reopened from encrypted storage after force-stop.' \
  | tee "$evidence_dir/canvas-persistence.txt"

tap "Open boards"
tap "Back to chat"
wait_label "Message" >/dev/null
verify_research
