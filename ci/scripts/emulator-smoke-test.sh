#!/usr/bin/env bash
set -euo pipefail

PACKAGE_ID="com.aistudio.nurseflow.vrktqm"
ACTIVITY_COMPONENT="${PACKAGE_ID}/com.example.MainActivity"
APK_PATH="${1:?Usage: emulator-smoke-test.sh <apk-path> <firebase-config-mode>}"
FIREBASE_CONFIG_MODE="${2:-missing_secret}"
REPORT_DIR="build-artifacts/smoke-report"

mkdir -p "$REPORT_DIR"
SUMMARY_FILE="${REPORT_DIR}/smoke-test-summary.txt"

if [ ! -f "$APK_PATH" ]; then
  echo "::error::APK file not found at $APK_PATH"
  exit 1
fi

UI_DIR=$(mktemp -d)
trap 'rm -rf "$UI_DIR"' EXIT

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
    adb shell rm -f /sdcard/window_dump.xml >/dev/null 2>&1 || true
    if adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1; then
      if adb shell cat /sdcard/window_dump.xml > "$out_xml" 2>/dev/null && [ -s "$out_xml" ]; then
        return 0
      fi
    fi
    sleep 2
  done
  echo "::error::Failed to dump Android UI hierarchy via uiautomator."
  return 1
}

assert_launch_and_ui() {
  local phase_name="$1"
  local ui_xml="${UI_DIR}/ui-${phase_name}.xml"
  local log_file="${REPORT_DIR}/logcat-${phase_name}.txt"

  echo "=== Smoke Phase: ${phase_name} ==="
  adb logcat -c
  adb shell am start -W -n "$ACTIVITY_COMPONENT"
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

  if [ "$EXPECT_LOGIN" = "true" ]; then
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
      echo "::error::[${phase_name}] Expected controlled FirebaseBootstrap missing-configuration log on compile-only build."
      cat "$log_file"
      exit 1
    fi
    if ! grep -q "Firebase Configuration Required" "$ui_xml"; then
      echo "::error::[${phase_name}] Expected controlled 'Firebase Configuration Required' diagnostic screen on compile-only build."
      exit 1
    fi
    echo "[${phase_name}] Verified controlled Firebase Configuration Diagnostic screen rendered without crashing."
  fi

  echo "${phase_name}_pid=${pid}" >> "$SUMMARY_FILE"
  echo "${phase_name}_status=PASS" >> "$SUMMARY_FILE"
}

wait_for_boot

{
  echo "package_id=${PACKAGE_ID}"
  echo "firebase_config_mode=${FIREBASE_CONFIG_MODE}"
  echo "expected_mode=$([ "$EXPECT_LOGIN" = "true" ] && echo "firebase_initialized_login_screen" || echo "controlled_diagnostic_screen")"
} > "$SUMMARY_FILE"

echo "=== Clean APK Installation ==="
adb uninstall "$PACKAGE_ID" >/dev/null 2>&1 || true
adb install -r -g "$APK_PATH"
adb shell pm path "$PACKAGE_ID"
echo "install_status=PASS" >> "$SUMMARY_FILE"

# Launch 1: Cold startup
assert_launch_and_ui "cold_launch_1"

# Launch 2: Force-stop and process restart
echo "=== Force-Stopping and Restarting Application ==="
adb shell am force-stop "$PACKAGE_ID"
sleep 2
assert_launch_and_ui "cold_restart_2"

if [ "$EXPECT_LOGIN" = "true" ]; then
  echo "auth_verification_note=Startup, FirebaseApp initialization, Login screen render, and process restart verified. Interactive Google OAuth completion still requires physical-device testing with registered SHA-1/SHA-256." >> "$SUMMARY_FILE"
else
  echo "auth_verification_note=Compile-only APK verified to render controlled diagnostic screen without crashing. Not authentication-ready." >> "$SUMMARY_FILE"
fi

echo "=== Android Emulator Startup Smoke Test PASSED ==="
cat "$SUMMARY_FILE"
