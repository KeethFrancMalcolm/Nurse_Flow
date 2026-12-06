# Phase 0A tests and baseline

## Lint, Android and rules

Baseline lint XML for commit 8ec65d5 reports **204 errors, 51 warnings**. All 204 errors are NewApi findings for API 26 java.time calls with minSdk 24. Grouping by affected code gives 97 domain findings (roster periods 48, conflicts 28, combined shifts 21), 63 screen findings (calendar 45, overtime/leave 17, home 1), 16 repository, 15 reminders, 5 diagnostics, 4 ViewModel and 4 scanner. Prioritize common date/period calculations, calendar render and reminder execution on API 24/25.

| Warning group | Count | Priority |
| --- | ---: | --- |
| CredentialManagerMisuse | 2 | Handle NoCredentialException and defined recovery in auth flows. |
| UseKtx, ApplySharedPref | 20 | Assess synchronous writes and correctness before changing preference calls. |
| ConstantLocale | 1 | Avoid stale locale in period formatting after locale changes. |
| GradleDependency, NewerVersionAvailable | 12 | Review only when an approved task needs a version change. |
| UnusedResources, IconLauncherShape, IconLocation, RedundantLabel | 16 | Address with the visual/accessibility checkpoints. |

Lint did not report separate security or data-loss errors in this output. See the architecture audit for source-derived risks requiring regression work. Core library desugaring is the preferred candidate for shared java.time use. Verify the desugared API surface and test on API 24/25. Use version guards only for features with supported fallback behavior. Use compatible replacements where desugaring lacks coverage. Keep all checks active and retain minSdk 24.

Run the Android checks listed in AGENTS.md. Validate the APK signature using SDK apksigner. For Firestore tests from a fresh Cloud shell run `bash /workspace/scratch/nurseflow/run-firestore-tests.sh`. The helper uses a local demo project and alternate loopback port 8185. Cloud now allows storage.googleapis.com and the local rules run completed with 16 passed. Outside Cloud follow the lockfile and emulators:exec commands in android-ci.yml. Check pass/fail counts and use synthetic fixtures.

## CI and signing

GitHub job metadata on main run 47345959146 shows rules and Android unit/APK jobs succeeded and the cold launch/UI/restart step failed. The KVM permissions step completed. The failed job annotation reports that sudo exited 1. Detailed logs were denied by Cloud policy at results-receiver.actions.githubusercontent.com, so the exact command is unknown. The pinned emulator action source unconditionally ran sudo mkdir on the preinstalled SDK cmdline-tools path, a reproducible directory collision if that path exists, and also recursively changed SDK permissions. The workflow now uses the hosted SDK tools with no privileged SDK installation. Run 47302169781 reported no emulator job. Earlier runs 47296794480 and 47271329813 failed at the Kotlin/Robolectric and trusted keystore steps respectively. These are job-step observations.

Keep GitHub-hosted Ubuntu with KVM, API 34 Google APIs x86_64, headless software graphics and a disposable Pixel 6 AVD. Install emulator, platform-tools and that image via sdkmanager, create the AVD with avdmanager and pin adb to emulator-5554. The workflow owns emulator process cleanup. On the next eligible GitHub run confirm /dev/kvm is usable by the runner, the image and SDK/platform-tools install, adb devices lists the selected device, boot completes and the staged APK installs. The workflow triggers on main pushes and PRs targeting main, plus manual dispatch. The development branch push alone does not exercise it. The Cloud instance lacks /dev/kvm and cannot verify the accelerated smoke run.

Trusted development builds use the same provisioned DEV_DEBUG_KEYSTORE_BASE64 key across runs and validated GOOGLE_SERVICES_JSON_BASE64 from an approved Firebase test project. Register the certificate's SHA-1/SHA-256 and validate the expected Android package and OAuth web client. Provision only through secure secret settings. Keep release signing separate. Ephemeral CI keys are for clean compile-only installs, and cannot validate upgrade installation. Artifacts include SHA/checksums and configured signing/Firebase classification. A compiled APK or a rendered login screen provides no evidence that interactive sign-in succeeded.

Phase 0A bounds adb device wait and replaces raw log/UI artifacts with fixed event labels and smoke status. YAML parsing and Bash syntax checks passed. Local verification exercised the workflow launch step and diagnostic and configured launches with simulated SDK tools and ADB, plus missing process, crash and timeout failures. Hosted emulator behavior remains pending.

## Physical-device checks

Use a dedicated test device or profile and synthetic records. Install the diagnostic build fresh and verify the Firebase diagnostic screen and force-stop/relaunch. Use approved test Firebase config and a persistent test key for a configured build and verify login screen and Google sign-in interactively on a Google Play services device. Check sign-out and app restart. Verify update install with the same certificate, package and compatible version using adb install -r and confirm retained records across restart. The CI smoke script uninstalls first and belongs on disposable emulators only. Do not uninstall on a data-bearing device. Record device/API, APK fingerprint/classification, steps, actual results and blockers without credentials or personal data. Repeat on API 24/25 when validating compatibility.

## Phase 1A startup matrix

The Phase 1A workflow adds API 24 and 25 to the hosted API 34 emulator job. Each fresh install starts in airplane mode and must show Self-managed and its current roster period. The smoke script force-stops the app, launches it again and compares the two guest owner IDs privately via `run-as`. API 34 then exits airplane mode and explicitly opens the connected workspace to check the diagnostic or configured login screen. Smoke reports record the device API, APK SHA-256 and phase statuses. Raw UI content and the owner ID are excluded. Interactive OAuth is outside the smoke test.

On a disposable emulator, run `bash ci/scripts/emulator-smoke-test.sh <apk> <firebase-config-mode> guest-only` for the API 24/25 checks, or omit `guest-only` on API 34 for the full route check. For a physical device with an approved configuration, use the manual test instructions above. Use a fresh test install and synthetic data.
