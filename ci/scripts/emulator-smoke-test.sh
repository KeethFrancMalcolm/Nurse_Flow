#!/usr/bin/env bash
set -euo pipefail

PACKAGE_ID="com.aistudio.nurseflow.vrktqm"
ACTIVITY_COMPONENT="${PACKAGE_ID}/com.example.MainActivity"
APK_PATH="${1:?Usage: emulator-smoke-test.sh <apk-path> <firebase-config-mode> [guest-only|all]}"
FIREBASE_CONFIG_MODE="${2:-missing_secret}"
REPORT_DIR="build-artifacts/smoke-report"

mkdir -p "$REPORT_DIR"
SUMMARY_FILE="${REPORT_DIR}/smoke-test-summary.txt"

if [ ! -f "$APK_PATH" ]; then
  echo "::error::APK file not found at $APK_PATH"
  exit 1
fi

UI_DIR=$(mktemp -d)
cleanup() {
  adb shell rm -f /sdcard/nurseflow-smoke.xml >/dev/null 2>&1 || true
  rm -rf "$UI_DIR"
}
trap cleanup EXIT

EXPECT_LOGIN="false"
if [ "$FIREBASE_CONFIG_MODE" = "verified_secret" ] || [ "$FIREBASE_CONFIG_MODE" = "verified_workspace" ]; then
  EXPECT_LOGIN="true"
fi

wait_for_boot() {
  if ! timeout 120s adb wait-for-device; then
    echo "::error::ADB did not detect an Android device within 120 seconds."
    exit 1
  fi
  local tries=0
  while [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; do
    tries=$((tries + 1))
    if [ "$tries" -gt 60 ]; then
      echo "::error::Android emulator did not finish booting in time."
      exit 1
    fi
    sleep 2
  done
  adb shell settings put global window_animation_scale 0
  adb shell settings put global transition_animation_scale 0
  adb shell settings put global animator_duration_scale 0
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb shell input keyevent 82 >/dev/null 2>&1 || true
}

dump_ui_hierarchy() {
  local out_xml="$1"
  local attempt=0
  while [ "$attempt" -lt 4 ]; do
    attempt=$((attempt + 1))
    adb shell rm -f /sdcard/nurseflow-smoke.xml >/dev/null 2>&1 || true
    if adb shell uiautomator dump /sdcard/nurseflow-smoke.xml >/dev/null 2>&1; then
      if adb shell cat /sdcard/nurseflow-smoke.xml > "$out_xml" 2>/dev/null && [ -s "$out_xml" ]; then
        return 0
      fi
    fi
    sleep 2
  done
  echo "::error::Failed to dump Android UI hierarchy via uiautomator."
  return 1
}

assert_phase() {
  local phase_name="$1" expected="$2"
  local ui_xml="${UI_DIR}/ui-${phase_name}.xml"
  local log_file="${REPORT_DIR}/logcat-${phase_name}.txt"

  echo "=== Smoke Phase: ${phase_name} ==="
  sleep 6

  local pid
  pid="$(adb shell pidof "$PACKAGE_ID" 2>/dev/null | tr -d '\r' || true)"
  # Save fixed event labels only. Device logs and UI text can contain private data.
  adb logcat -d -v brief -s AndroidRuntime:E FirebaseBootstrap:I | awk '
    /FATAL EXCEPTION/ { print "FATAL EXCEPTION" }
    /Default FirebaseApp is not initialized/ { print "Default FirebaseApp is not initialized" }
    /FirebaseBootstrap.*FirebaseApp initialized/ { print "FirebaseBootstrap: FirebaseApp initialized" }
    /FirebaseBootstrap.*Missing Firebase configuration/ { print "FirebaseBootstrap: Missing Firebase configuration" }
  ' > "$log_file"

  if [ -z "$pid" ]; then
    echo "::error::[${phase_name}] Process ${PACKAGE_ID} is NOT alive after launch."
    exit 1
  fi
  echo "[${phase_name}] Process alive with PID=${pid}"

  if grep -qE "FATAL EXCEPTION|Default FirebaseApp is not initialized" "$log_file"; then
    echo "::error::[${phase_name}] Detected fatal crash or uninitialized FirebaseApp exception in logcat."
    cat "$log_file"
    exit 1
  fi

  dump_ui_hierarchy "$ui_xml"

  if [ "$expected" = "guest" ]; then
    if ! grep -q 'text="Self-managed ·' "$ui_xml" ||
       ! grep -q 'text="Current roster period:' "$ui_xml" ||
       grep -q 'FirebaseBootstrap:' "$log_file"; then
      echo "::error::Expected the guest workspace and roster period before Firebase initialization."
      exit 1
    fi
  elif [ "$EXPECT_LOGIN" = "true" ]; then
    if ! grep -q "FirebaseBootstrap: FirebaseApp initialized" "$log_file"; then
      echo "::error::[${phase_name}] Expected FirebaseBootstrap initialization confirmation in logcat for configured build."
      cat "$log_file"
      exit 1
    fi
    if grep -q "Firebase Configuration Required" "$ui_xml"; then
      echo "::error::[${phase_name}] Unexpected Firebase Configuration Diagnostic screen shown on Firebase-configured build."
      exit 1
    fi
    if ! grep -q "Sign in with Google" "$ui_xml"; then
      echo "::error::[${phase_name}] Expected Login screen ('Sign in with Google') to be rendered on configured build."
      exit 1
    fi
    echo "[${phase_name}] Verified FirebaseApp initialized and Login screen rendered."
  else
    if ! grep -q "FirebaseBootstrap: Missing Firebase configuration" "$log_file"; then
      echo "::error::[${phase_name}] Expected controlled FirebaseBootstrap missing-configuration log on an APK without Firebase configuration."
      cat "$log_file"
      exit 1
    fi
    if ! grep -q "Firebase Configuration Required" "$ui_xml"; then
      echo "::error::[${phase_name}] Expected controlled 'Firebase Configuration Required' diagnostic screen on an APK without Firebase configuration."
      exit 1
    fi
    echo "[${phase_name}] Verified controlled Firebase Configuration Diagnostic screen rendered without crashing."
  fi

  echo "${phase_name}_status=PASS" >> "$SUMMARY_FILE"
}

set_airplane_mode() {
  local mode="$1" state="$2"
  if ! adb shell cmd connectivity airplane-mode "$mode" >/dev/null 2>&1 ||
     [ "$(adb shell settings get global airplane_mode_on | tr -d '\r')" != "$state" ]; then
    adb shell settings put global airplane_mode_on "$state"
    local enabled=false
    if [ "$state" = 1 ]; then enabled=true; fi
    # Older Google APIs images allow the protected broadcast through the root emulator shell.
    adb shell su 0 am broadcast -a android.intent.action.AIRPLANE_MODE --ez state "$enabled"
  fi
  test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = "$state"
}

tap_text() {
  local label="$1" x y point
  for attempt in 1 2 3; do
    dump_ui_hierarchy "$UI_DIR/tap.xml"
    if point=$(python3 - "$UI_DIR/tap.xml" "$label" <<'PYTHON'
import re
import sys
import xml.etree.ElementTree as ET

for node in ET.parse(sys.argv[1]).iter("node"):
    text = node.get("text", "")
    if text == sys.argv[2] or text.startswith(sys.argv[2] + ",") or sys.argv[2] in text.splitlines():
        bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
        if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
            print((bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
            break
else:
    sys.exit(1)
PYTHON
    ); then
      read -r x y <<< "$point"
      adb shell input tap "$x" "$y"
      return
    fi
    local screen_height
    screen_height=$(adb shell wm size | tail -1 | sed -E 's/.*x([0-9]+).*/\1/' | tr -d '\r')
    [[ "$screen_height" =~ ^[0-9]+$ ]]
    adb shell input swipe 180 "$((screen_height * 7 / 10))" 180 "$((screen_height * 3 / 10))" 300
  done
  echo "::error::Could not find expected control $label."
  return 1
}

wait_for_boot
device_api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
[[ "$device_api" =~ ^[0-9]+$ ]]
if [[ -n "${EXPECTED_DEVICE_API:-}" && "$device_api" != "$EXPECTED_DEVICE_API" ]]; then
  echo "::error::The emulator API does not match the requested API."
  exit 1
fi
{
  echo "device_api=$device_api"
  echo "apk_sha256=$(sha256sum "$APK_PATH" | cut -d ' ' -f 1)"
  echo "firebase_config_mode=$FIREBASE_CONFIG_MODE"
  echo "interactive_oauth=NOT_EXERCISED"
} > "$SUMMARY_FILE"

adb uninstall "$PACKAGE_ID" >/dev/null 2>&1 || true
adb install -r -g "$APK_PATH"
adb shell pm path "$PACKAGE_ID"
echo "install_status=PASS" >> "$SUMMARY_FILE"

set_airplane_mode enable 1
adb shell svc wifi disable
adb shell svc data disable
adb logcat -c
adb shell am start -W -n "$ACTIVITY_COMPONENT"
tap_text "Continue"
assert_phase guest_cold_launch guest
first_owner=$(adb shell run-as "$PACKAGE_ID" cat no_backup/guest-owner-id | tr -d '\r')
if ! [[ "$first_owner" =~ ^[a-f0-9-]{36}$ ]]; then
  echo "::error::Guest owner ID is absent or invalid."
  exit 1
fi

adb shell am force-stop "$PACKAGE_ID"
adb logcat -c
adb shell am start -W -n "$ACTIVITY_COMPONENT"
assert_phase guest_restart guest
restarted_owner=$(adb shell run-as "$PACKAGE_ID" cat no_backup/guest-owner-id | tr -d '\r')
if [[ "$first_owner" != "$restarted_owner" ]]; then
  echo "::error::Guest owner ID changed after force-stop."
  exit 1
fi
echo "guest_owner_persistence=PASS" >> "$SUMMARY_FILE"

if [ "${3:-all}" = "guest-only" ]; then
  echo "cloud_entry=NOT_EXERCISED" >> "$SUMMARY_FILE"
else
  set_airplane_mode disable 0
  adb shell svc wifi enable
  adb shell svc data enable
  adb logcat -c
  tap_text "Profile"
  tap_text "Connected workspace"
  tap_text "Continue to connected workspace"
  assert_phase cloud_entry cloud
  if [ "$EXPECT_LOGIN" = "true" ]; then
    echo "cloud_screen=configured_login" >> "$SUMMARY_FILE"
  else
    echo "cloud_screen=configuration_diagnostic" >> "$SUMMARY_FILE"
  fi
fi

cat "$SUMMARY_FILE"
