#!/usr/bin/env bash
set -euo pipefail

apk="${1:?APK path required}"
firebase_mode="${2:?Firebase classification required}"
api="${EXPECTED_DEVICE_API:?Android API required}"
sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK root required}}"
export PATH="$sdk_root/cmdline-tools/latest/bin:$sdk_root/platform-tools:$sdk_root/emulator:$PATH"
export ANDROID_SERIAL=emulator-5554
image="system-images;android-$api;google_apis;x86_64"
log="${RUNNER_TEMP:?Runner temp directory required}/nurseflow-emulator.log"
report=build-artifacts/smoke-report/emulator-startup.txt

mkdir -p "$(dirname "$report")"
printf 'device_api=%s\n' "$api" > "$report"
prepare() {
  local stage="$1"
  shift
  local status=0
  "$@" || status=$?
  if ((status != 0)); then
    printf 'emulator_startup=preflight_failed\nemulator_preflight_stage=%s\nemulator_preflight_exit=%s\n' \
      "$stage" "$status" >> "$report"
    echo "::error::Hosted emulator setup failed at $stage (exit $status, API $api)."
    exit "$status"
  fi
}

prepare sdk_install sdkmanager --sdk_root="$sdk_root" --install platform-tools emulator "$image"
printf 'no\n' | prepare avd_create avdmanager create avd --name nurseflow-ci --package "$image" --device pixel_6

emulator_binary="$sdk_root/emulator/emulator"
prepare emulator_version "$emulator_binary" -version
if ! "$emulator_binary" -accel-check; then
  echo "emulator_startup=acceleration_unavailable" >> "$report"
  echo "::error::The Android emulator could not use hardware acceleration on the hosted runner."
  exit 1
fi
prepare adb_server adb start-server

"$emulator_binary" @nurseflow-ci -port 5554 -accel on -no-snapshot -no-window \
  -gpu swiftshader -noaudio -no-boot-anim -camera-back none \
  -partition-size 4096 > "$log" 2>&1 &
emulator_pid=$!
trap 'kill "$emulator_pid" 2>/dev/null || true' EXIT

emulator_failure() {
  local category=unknown
  if grep -qiE 'invalid.*gpu|unknown.*gpu|unknown.*option|invalid.*gpu mode' "$log"; then
    category=unsupported_emulator_option
  elif grep -qiE 'no space left|not enough disk|insufficient.*disk' "$log"; then
    category=insufficient_disk
  elif grep -qiE 'cannot.*kvm|failed.*kvm|kvm.*(denied|unavailable)' "$log"; then
    category=acceleration_unavailable
  elif grep -qiE 'failed to (initialize|create).*vulkan|could not initialize.*(display|egl|graphics)' "$log"; then
    category=graphics_initialization_failed
  elif grep -qiE 'panic:.*(image|avd|bios)|cannot find.*system.path|missing.*avd' "$log"; then
    category=avd_image_unavailable
  elif grep -qiE 'error while loading shared libraries' "$log"; then
    category=missing_emulator_library
  fi
  printf 'emulator_startup=process_exit\nemulator_failure_category=%s\n' "$category" >> "$report"
  echo "::error::The emulator stopped before registering with ADB (category: $category, API $api)."
}

connected=false
for ((attempt = 0; attempt < 60; attempt++)); do
  if ! kill -0 "$emulator_pid" 2>/dev/null; then
    emulator_failure
    exit 1
  fi
  if timeout 5s adb devices | awk -v serial="$ANDROID_SERIAL" '$1 == serial && $2 == "device" { found=1 } END { exit !found }'; then
    connected=true
    break
  fi
  sleep 2
done
if [[ "$connected" != true ]]; then
  echo "emulator_startup=adb_timeout" >> "$report"
  echo "::error::The emulator process stayed active but did not register with ADB (API $api)."
  exit 1
fi
echo "emulator_startup=adb_connected" >> "$report"

scope=guest-only
if [[ "$api" == 34 ]]; then scope=all; fi
bash "$(dirname "$0")/emulator-smoke-test.sh" "$apk" "$firebase_mode" "$scope"
