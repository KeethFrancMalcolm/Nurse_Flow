# Development status

## Phase 1A implementation checkpoint

Branch: `chatgpt/nurseflow-overhaul`, starting at `7ef6ac287ee5fcc588c3d7fc84449ca0a888e280`. This checkpoint is local.

- Enabled core library desugaring with `desugar_jdk_libs:2.1.5` and kept minSdk 24.
- Self-managed startup resolves an opaque installation owner through the guest session interface. Android’s no-backup directory excludes the ID from backup and device transfer. The entry screen shows the current roster period.
- The connected route performs Firebase bootstrap only after explicit selection. Its auth listener, ViewModel store and in-memory UI state are scoped to the route and active owner. Activity recreation opens the guest entry again.
- CI smoke now checks guest cold launch, the roster period and owner ID across force-stop while offline on API 24, 25 and 34. API 34 checks the connected screen separately. Reports contain device API and APK SHA-256, with interactive OAuth explicitly unexercised.

### Verification

- `:app:testDebugUnitTest` passed all 15 tests, including the guest storage and leap-month roster-period tests under Robolectric API 24 and 25. Robolectric verifies session recreation and application logic in the JVM.
- `:app:assembleDebug` succeeded. Verified debug APK signature, minSdk 24 and desugared LocalDate references in the packaged DEX. APK SHA-256: `5c23b593f959d869f6769b6d034e6fd8f3676f3b2cbd545d89d9dacdc39148da`.
- `:app:lintDebug` succeeded with zero errors and 51 warnings. All 204 baseline NewApi findings were resolved through desugaring with lint checks active.
- Shell syntax and workflow YAML checks passed. Simulated ADB covered guest-only branches for both older APIs, diagnostic and configured-login paths on API 34, and rejection of an ID change. Private test markers and IDs were absent from the smoke reports.

### Device checks pending

API 24 and 25 guest launch, roster period and force-stop/relaunch on an Android device, plus API 34 guest and connected smoke, remain pending. This Cloud machine has no KVM, running emulator or attached Android device. The previous main run failed before emulator launch and supplies no device evidence for this checkpoint. There is no hosted run for the local revision. Interactive OAuth was not exercised.

## Phase 0A review checkpoint

Branch: `chatgpt/nurseflow-overhaul`. Base: `8ec65d5ae8e7a5a6596e47dd33fd8c7e5fc7e5f6` on main. Checkpoint commit: the commit containing this revision of DEVELOPMENT_STATUS.md (`git log -1 --format=%H -- DEVELOPMENT_STATUS.md`). Main and the backup-before-v1.4 reference were preserved.

- Established permanent engineering instructions, product plan, architecture audit and decision record, Phase 1 implementation plan, design guidance and testing/device documentation.
- Replaced the failing smoke runner's privileged SDK installer with the hosted SDK tools, retained the KVM/API 34 smoke contract, bounded the ADB device wait and limited artifact data to fixed event labels and status.
- Left product implementation, dependency versions, minSdk, Firestore rules, signing strategy and production data outside the checkpoint.

## Validation

- Fresh Kotlin/Robolectric run passed 11 of 11 tests. No skips or failures.
- Debug assemble succeeded using the retained outputs for the unchanged Android source. APK signature passed apksigner verification. This diagnostic build uses local debug signing and lacks Firebase project configuration.
- Cloud Firestore rules tests ran locally against the demo emulator after the network policy included storage.googleapis.com. All 16 passed and the emulator shut down.
- YAML parsing and Bash syntax checks passed. Five simulated workflow cases passed their expected assertions for diagnostic, configured login, missing process, crash and device timeout. Hosted smoke runtime remains unverified.
- Existing Android lint report at the base commit contains 204 API 26 java.time errors at minSdk 24 and 51 warnings. No Android source or Gradle dependency changes altered that baseline.

## Defects, debt and blockers

- API 24/25 may fail in date/time paths. Baseline lint remains failing. Tooling needs a targeted core-library desugaring assessment and device coverage.
- Personal startup depends on configured Firebase and signed-in cloud identity. Room persistence, owner isolation, safe import, linking and transactional Work-managed workflows are future checkpoints.
- Cloud has no KVM for the documented emulator. GitHub main run 47345959146 failed inside the former action with a sudo error. Detailed log download remains blocked by network policy. Review a hosted smoke run on a pull request or supported manual dispatch and verify OAuth and update install on a physical test device with registered persistent signing.
- The named Orion Store screenshots were unavailable in this workspace. Design guidance records the supplied requirements for review before visual work.

Original Phase 0A recommendation: validate desugaring on API 24/25 and introduce Firebase-independent personal startup backed by a stable, locally scoped guest identity, then follow the staged Room and import plan in docs/architecture/phase-1-plan.md.
