# Development status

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

Next recommended checkpoint after review: validate desugaring on API 24/25 and introduce Firebase-independent personal startup backed by a stable, locally scoped guest identity, then follow the staged Room and import plan in docs/architecture/phase-1-plan.md.
