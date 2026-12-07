#!/usr/bin/env bash
set -euo pipefail

: "${RELEASE_TAG:?}" "${APK_FILENAME:?}" "${GITHUB_SHA:?}" "${GITHUB_OUTPUT:?}"
: "${ANDROID_TESTS:?}" "${FIRESTORE_TESTS:?}" "${LINT_COUNTS:?}" "${SMOKE_RESULT:?}" "${FIREBASE_MODE:?}"
[[ "$RELEASE_TAG" =~ ^nurseflow-v([0-9]+\.[0-9]+\.[0-9]+)-dev-[a-z0-9]+(-[a-z0-9]+)*$ ]]
expected_version=${BASH_REMATCH[1]}
[[ "$APK_FILENAME" =~ ^nurseflow-debug-[a-z0-9-]+-[a-f0-9]{8}\.apk$ ]]
[[ "$GITHUB_SHA" =~ ^[a-f0-9]{40}$ ]]
[[ "$LINT_COUNTS" =~ ^0\ errors,\ [0-9]+\ warnings$ ]]
[[ "$ANDROID_TESTS" =~ ^[0-9]+/[0-9]+\ passed,\ [0-9]+\ skipped$ ]]
[[ "$FIRESTORE_TESTS" =~ ^[0-9]+/[0-9]+\ passed$ ]]
[[ "$SMOKE_RESULT" == success || "$SMOKE_RESULT" == skipped ]]
[[ "$FIREBASE_MODE" == verified_secret || "$FIREBASE_MODE" == missing_secret ]]

sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK root required}}"
tools="$sdk_root/build-tools/36.0.0"
input=build-artifacts/release-input
output=build-artifacts/release
checkpoint="docs/releases/$RELEASE_TAG.md"
apk="$input/$APK_FILENAME"
asset="NurseFlow-v$expected_version-dev.apk"

# Public fingerprint of the signer of the original Part 1 and Part 2 update APKs.
expected_cert=761604d1b41e32b7eedd202e29d9f29d6c91500d2309a2825a7b92ccb869934a
actual_cert=$("$tools/apksigner" verify --print-certs "$apk" |
  awk -F ': ' '/^Signer #[0-9]+ certificate SHA-256 digest:/ { print $2 }')
[[ "$actual_cert" == "$expected_cert" ]] || {
  echo "::error::The APK is not signed by the existing NurseFlow development certificate."
  exit 1
}
actual_digest=$(sha256sum "$apk" | cut -d ' ' -f 1)
grep -Fxq "$actual_digest  $APK_FILENAME" "$input/SHA256SUMS.txt" || {
  echo "::error::The APK hash differs from the tested build artifact."
  exit 1
}
grep -Fxq "commit_sha=$GITHUB_SHA" "$input/build-metadata.txt"

badging=$("$tools/aapt2" dump badging "$apk")
package=$(sed -n "s/^package: name='\([^']*\)' .*/\1/p" <<< "$badging")
version=$(sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p" <<< "$badging")
version_code=$(sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p" <<< "$badging")
[[ "$package" == com.aistudio.nurseflow.vrktqm && "$version" == "$expected_version" && "$version_code" =~ ^[1-9][0-9]*$ ]]
grep -Eq "^(minSdkVersion|sdkVersion):'24'$" <<< "$badging"
IFS= read -r title < "$checkpoint"
[[ "$title" =~ ^#\ NurseFlow\ .+ ]]
title=${title#\# }

mkdir -p "$output"
install -m 644 "$apk" "$output/$asset"
(cd "$output" && sha256sum "$asset" > SHA256SUMS.txt)
{
  tail -n +2 "$checkpoint"
  printf '\n### Build verification\n\n'
  printf -- '- Version %s (code %s), commit `%s`.\n' "$version" "$version_code" "$GITHUB_SHA"
  printf -- '- Android unit and Robolectric tests: %s. Firestore emulator rules: %s.\n' "$ANDROID_TESTS" "$FIRESTORE_TESTS"
  printf -- '- Android lint: %s.\n' "$LINT_COUNTS"
  if [[ "$SMOKE_RESULT" == success ]]; then
    printf -- '- Hosted startup smoke passed on API 24, 25 and 34. The API 34 check also opened the connected route.\n'
  else
    printf -- '- Hosted emulator startup was skipped for this manual run.\n'
  fi
  printf -- '- Interactive Google OAuth and physical-device update installation were unexercised.\n'
  if [[ "$FIREBASE_MODE" == missing_secret ]]; then
    printf -- '- This APK opens the configuration diagnostic from the connected route.\n'
  else
    printf -- '- Firebase Android configuration was supplied from the configured repository secret.\n'
  fi
  printf -- '- Android signature verified against the existing development certificate `%s`.\n' "$actual_cert"
  printf -- '- APK SHA-256 `%s`.\n' "$actual_digest"
  printf '\n### Installation\n\nDownload %s and open it with the Android package installer. Update the existing NurseFlow development install in place to retain its data. You can also use `adb install -r %s`.\n' "$asset" "$asset"
} > "$output/release-notes.md"
printf 'title=%s\nasset=%s\n' "$title" "$asset" >> "$GITHUB_OUTPUT"
