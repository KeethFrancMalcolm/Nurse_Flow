# Development status

## Part 3B development APK

NurseFlow 2.1.2, version code 5, is ready for physical-device review on `chatgpt/nurseflow-overhaul`. The APK was built from `22392087e513883bcbf4e0d7fb592c02a7659923`. This entry records the build and does not change its app sources. Package `com.aistudio.nurseflow.vrktqm`, minSdk 24 and targetSdk 36. The Room schema and original signing certificate are retained.

- Home, Records and reports now count the full duration of each overtime entry in the roster period containing its logged date. The regression reproduces the eight-to-six mismatch with an 18:00–02:00 entry on the last day of the period. The old report calculation counted only the six hours before midnight and merged overlapping overtime entries.
- Self-managed editors and scanner formats use shared shift interpretation. EN, E/N and E+N produce Evening and Night. FD+N preserves all three components and their recorded intervals. Ambiguous leave and time codes require a confirmed mapping.
- SmartScan Settings manages defaults, layouts, aliases and optional Gemini credentials. SmartScan can review a compact grid, confirm dates and manually align one employee row across adjacent pages. Uncertain cells require confirmation and existing duties require explicit replacement. Gemini requires per-request review of the selected crop before transmission. Native PDF text extraction is available on Android 15 and later for PDFs with usable text. Earlier Android versions and scanned PDFs use raster recognition. Crossed-out or corrected handwriting still requires manual review.
- Calendar move, copy and swap update atomically and offer undo. Historical shift times and source metadata survive a transfer, and holiday markers remain on their dates. The existing Work-managed authorization path is retained.
- Self-managed motion uses scroll-linked headers, a sliding tab indicator, grouped settings and contrast-checked palette transitions. The app derives optional Home duty progress from recorded shift times.

### Validation and artifacts

- Debug assembly passed. Android unit and Robolectric tests passed 54/54. New coverage checks the overtime boundary, aliases and unknown codes, dated duty transfers and undo, scanner settings routing, uncertain AI results, and explicit replacement of an existing record. Local Firestore rules tests passed 17/17. Android lint passed with 0 errors and 70 warnings.
- APK SHA-256 `f9f9b557907e55268cdd681c09bf97c0baf72dfa21ecd8698f9dec9a27de5ea0`. Archive integrity and APK signature verified. SHA-256 certificate fingerprint `761604d1b41e32b7eedd202e29d9f29d6c91500d2309a2825a7b92ccb869934a` matches the 2.1.1 workspace APK. [Download APK](/workspace/shared/downloads/NurseFlow-v2.1.2-dev.apk) and [checksum](/workspace/shared/downloads/NurseFlow-v2.1.2-dev.sha256).
- GitHub published the `nurseflow-v2.1.2-dev-part3b` pre-release from `c15f038ee3423ae0639fbce40bdf399bee59546f` after the repository signing secret was configured. Hosted Android unit and Robolectric tests passed 54/54, Firestore rules tests passed 17/17, APK assembly passed, and lint passed with 0 errors and 94 warnings. The release job verified the original certificate. The hosted APK uses the Firebase diagnostic configuration and has SHA-256 `eaa50b2a16c0fe5a874842a7395c7043ef50d543e5bd0ea1fb4e4732082e55ad`. [Workflow run](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47978187732) · [Pre-release](https://github.com/KeethFrancMalcolm/Nurse_Flow/releases/tag/nurseflow-v2.1.2-dev-part3b) · [APK](https://github.com/KeethFrancMalcolm/Nurse_Flow/releases/download/nurseflow-v2.1.2-dev-part3b/NurseFlow-v2.1.2-dev.apk).

### Physical-device review

1. Install over 2.1.1 and check that existing duties, overtime, holidays and settings are present. Launch again in airplane mode.
2. Record overtime from 18:00 to 02:00 on the last date of a roster period. Check that Home, Records and the report include eight hours in that period.
3. Import a synthetic or anonymized roster with EN, FD+N, missing cells and a custom alias. Align the selected row, verify dates across the month boundary and confirm only the intended dates. Try changing a populated date and verify the replacement choice.
4. Try move, copy, swap and undo, including a public-holiday date. Check long-press handling, scrolling, theme switching with Material You, reduced-motion navigation and haptic feedback.

No Android emulator or device run was performed. Actual update installation, gestures, animation, haptics, the Android PDF/OCR path and live Gemini remain pending. The recording and screenshots were reviewed, but this checkpoint had no standalone roster image, paired PDF or confirmed reference cells for a measured accuracy comparison. Structured PDF, printed, handwritten and AI-assisted accuracy are therefore unmeasured. Production Firebase changes and a main merge remain outside this checkpoint.

## Part 3A delivery finalized

[Download the existing signed NurseFlow 2.1.1 development APK](/workspace/shared/downloads/NurseFlow-v2.1.1-dev.apk) and [SHA-256 checksum](/workspace/shared/downloads/NurseFlow-v2.1.1-dev.sha256). The build is version code 4 for `com.aistudio.nurseflow.vrktqm`, from `c20f6eae9e5f533176d8428ef160f26e3b32d883`. Rechecked its checksum and signature against Part 2 and the original Git-ignored `debug.keystore`. The file and its data compatibility are unchanged.

Completed validation for this APK remains 48/48 Android unit and Robolectric tests, 17/17 Firestore rules tests, successful debug assembly, and lint with 0 errors and 68 warnings. The workflow and documentation changes reused this evidence. No new Android build or emulator run was needed.

Implement → Compile → Test → Sign → Publish APK → Physical-device testing → User feedback. Commit validated increments. Development pre-releases require Android compilation, unit tests, lint, Firestore security tests and verification of the persistent signer. Android startup smoke runs separately on manual request and can reuse a completed APK artifact. Prior emulator failures occurred before app startup, so runtime verification is pending. External infrastructure retries need new evidence and authorization within the current scope. Record genuine application failures and fix them before declaring affected features ready.

GitHub pre-release publication remains blocked because Actions did not receive `DEV_DEBUG_KEYSTORE_BASE64`. The connector previously returned HTTP 403 for the secret public-key endpoint. The [existing GitHub Actions artifact](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47787306522/artifacts/16045648125) uses an ephemeral signer and is suitable for clean-install testing only. The workspace APK uses the original certificate for updating the Part 2 installation. See the [secure signing setup and physical-device checklist](docs/testing/part-3a-validation.md).

## Part 3A pre-release checkpoint

Part 2 is recoverable from local tag `nurseflow-part2-checkpoint` at `3c6e9d5bb30076d309cd5557d4efab25719f2cac` and the original signed APK. Part 3A is on `chatgpt/nurseflow-overhaul`. The Room schema, package and development certificate are retained.

- Added measurable duty-text contrast checks, grouped date lookups and a lifecycle-aware Home clock. Verified the appearance resolver independently of device theme and dynamic palette availability.
- Bounded scanner bitmap decoding, rejected PDFs beyond the fully reviewable page limit and cleaned temporary bitmaps. Automated tests opened an actual multi-sheet XLSX fixture, validated private profile photo storage, and exercised cloud fallback and rejection of omitted or unreadable duty data. Legacy cloud scanning asks before sending a document.
- Hardened legacy connected reads and official edits. Single-duty approvals re-read the request and assignment and commit together. The rules deny finalizing incomplete peer swaps. Leave approvals update configured balances transactionally. Server-side membership and administrator changes are observed. Local Firestore tests used demo data.
- Extended the Android workflow with an explicit pre-release tag and manual dispatch. Publication requires successful build, tests and lint, the original signing certificate, and checksum verification. The tagged run originally required GitHub's Android smoke matrix. Static validation and release-staging tests included rejected wrong signer, hash and version.

### Validation and artifacts

- Android unit and Robolectric tests passed 48/48. Debug APK assembly passed. Android lint passed with 0 errors, 68 warnings. The local Firestore emulator passed 17/17, including authorization, official publication, approval and concurrent decision checks. Five simulated ADB cases passed. The simulator exercised the shell assertions.
- [Signed NurseFlow 2.1.1 development APK](/workspace/shared/downloads/NurseFlow-v2.1.1-dev.apk) and [SHA-256 checksum](/workspace/shared/downloads/NurseFlow-v2.1.1-dev.sha256). Version code 4, minSdk 24, targetSdk 36, 76,274,155 bytes. APK SHA-256 `b37ef6b17c075bda7186ccf1286f14e579fca0369c871f2f39219ef4202a6568`. Android signature and archive integrity verified. The certificate matches Part 2.
- Candidate tag `nurseflow-v2.1.1-dev-part3a` points to `c20f6eae9e5f533176d8428ef160f26e3b32d883`. The [tagged GitHub run](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47785636933) passed Android unit tests, lint, assembly and Firestore rules tests and uploaded its [APK artifact](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47785636933/artifacts/16044441878). All three emulators timed out before ADB detected them. No app launch was observed. The release job was skipped.
- The [manual release run](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47787306522) used the same commit with emulator smoke explicitly skipped because the tagged run failed before launch. Build, lint and both test suites passed. Publication failed at the signing gate because `DEV_DEBUG_KEYSTORE_BASE64` was unavailable to Actions. The connector returned HTTP 403 for the repository secret public-key endpoint. GitHub retained the [compilation-only APK artifact](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47787306522/artifacts/16045648125). That artifact uses an ephemeral signer. The verified workspace APK uses the persistent Part 2 signer. GitHub reports no release for the tag.
- An early diagnostic dispatch cancelled the manual release run because both shared a concurrency group. Publication and qualification now use separate groups. The manual retry reached the signing gate. The [hosted smoke retry](https://github.com/KeethFrancMalcolm/Nurse_Flow/actions/runs/47787749843) used unchanged Android app sources, started ADB before the emulator, and switched software graphics modes. All three jobs exited 127 during the launcher step before app startup. Cloud could read job annotations but could not retrieve the runner logs or artifact bodies. The failing SDK command is unconfirmed. The launcher names its SDK, AVD, emulator and ADB preflight stages in sanitized CI reports. Four synthetic launcher cases passed, including an exit 127 before ADB. No Android runtime result was established.

### Remaining release qualification

Cloud has no KVM or attached Android device. Physical interaction, update installation, OCR accuracy and PDF rendering on Android, live holiday refresh, and interactive Google OAuth remain pending. The signed local artifact uses the missing-Firebase diagnostic configuration. Full Work-managed team isolation, invitations, versioned publication, multi-assignment peer approval, tenant-scoped authorization and idempotent submissions remain open. Production data and deployed rules were unchanged.

[Part 3A coverage matrix, device checklist and release instructions](docs/testing/part-3a-validation.md)

## Part 2 debug APK checkpoint

The local `chatgpt/nurseflow-overhaul` branch resumes from Part 1 commit `dfe819e`. The APK was built from the app sources in this checkpoint. Main and the existing signing lineage were preserved. This build uses the missing-Firebase diagnostic configuration.

- Appearance resolves System, Light, Dark and AMOLED independently of Material You. The selected appearance previews during onboarding. Home, the duty painter, calendar navigation, profile and settings use expressive controls and semantic shift colors.
- The bundled Sri Lanka holiday calendar is available offline with separate holiday categories. Manual refresh caches complete official editions and keeps the last edition on failure. Overtime uses interactive pickers and settings-based estimates. Legacy rates remain readable with currency unspecified when it was absent from the record.
- Professional details and profile photos stay local. Help and Support can preview diagnostics and redact a screenshot before sharing. The connected entry explains account and membership requirements and checks server-provisioned access before opening the legacy signed-in workspace.
- SmartScan bundles ML Kit Latin text recognition and reviews camera/gallery images, multi-page PDFs, multi-sheet XLSX, CSV and TSV. Layouts, employee labels and confirmed mappings can be saved privately on-device. Uncertain, existing and conflicting cells stay out of automatic import. Legacy XLS requires conversion.

### Verification

- `:app:testDebugUnitTest` passed 42 Kotlin and Robolectric tests, including appearance combinations, roster dates, Room persistence, holiday fixtures, scan review, layout reuse, and legacy overtime. `:app:assembleDebug` passed. `:app:lintDebug` passed with 0 errors and 68 warnings.
- Seventeen local Firestore rules tests passed, including owner/admin access to the membership gate and denial of client writes. Five simulated ADB cases passed the updated startup script. They check the script and report sanitization.
- Signed artifact: [NurseFlow 2.1.0 Part 2 debug APK](/workspace/shared/downloads/NurseFlow-2.1.0-Part2-debug.apk), package `com.aistudio.nurseflow.vrktqm`, version code 3, minSdk 24, targetSdk 36, 75,964,772 bytes. SHA-256 `8627641a2ec0b3dd7393c3218f391d569e546d534f00aa48e90171556ff314eb`. Archive integrity and Android signature passed. The certificate SHA-256 matches Part 1. APK contents include the Sri Lanka data and Latin OCR model.

### Pending validation and connected scope

- The Cloud environment has no KVM or attached Android device. API 24/25 date and guest startup plus API 34 smoke, Part 1 update installation, TalkBack and interaction checks, and printed and handwritten OCR benchmarks are pending. There is no hosted run for the local commit. Interactive OAuth and live membership were unexercised.
- Cloud network policy blocks the official Sri Lankan calendar hosts. The refresh parser and fallback were tested with synthetic input. A live refresh is pending.
- The connected route retains the existing Firebase cloud workflow with a membership gate. Full team-scoped authorization for legacy collections, team administration and account linking remain pending. The local rules were exercised with a demo project. Production deployment requires separate authorization.
- Next verification checkpoint is [physical-device validation of this APK](docs/testing/part-2-device-checklist.md) with synthetic data and a separate approved Firebase configuration for connected tests.

## Earlier Part 2 checkpoints

The clean Part 1 base is `dfe819e` on the local `chatgpt/nurseflow-overhaul` branch. The interrupted working tree contains the appearance resolver and onboarding preview, redesigned Home and painter, period navigation, bundled Sri Lankan holidays, overtime pickers and rate settings, local professional profile and photo editing, grouped settings, support and redaction, connected entry notice and access gate, and bundled printed-text OCR. Room schema and the existing development key were retained.

The resumed run passed all 30 Android unit and Robolectric tests, debug assembly and lint (0 errors, 68 warnings). All 17 local Firestore rules tests passed, including the new connected access rule. Pending qualification includes scanner safeguards and tests, holiday refresh and source boundaries, connected rules tests, device coverage and final signed artifact verification.

### SmartScan review checkpoint

OCR, CSV, TSV and XLSX now feed one employee/date review. Five focused tests cover vertical and horizontal layouts, cross-month headers, multiple sheets, quoted fields, blank and low-confidence cells, and duplicate or existing keys. Printed OCR keeps low-confidence cells out of the import until reviewed explicitly. The test tokens are synthetic and do not establish ML Kit recognition quality on an Android device.

### Holiday refresh and editor checkpoint

- The Sri Lanka calendar works from the bundled 2025–2027 edition. A manual Central Bank refresh validates the response and saves a complete year atomically for offline use. An inaccessible or incomplete response preserves the previous edition. The Cloud network denies access to the live Central Bank and government calendar hosts. Parser and bundled data checks used local fixtures.
- Overtime saves remain accessible while editing, with date and clock pickers and explicit recalculation at current rates. The offline Home view keeps the roster period near the top. The connected warning is also available when local storage reports a failure.
- All 38 Android unit and Robolectric tests and debug assembly passed. Five simulated ADB cases passed for the updated startup script, including guest relaunch, connected screens and detection of a changed owner ID. Device testing remains pending. See [Part 2 device checks](docs/testing/part-2-device-checklist.md).

## Part 1 standalone rebuild

Branch: `chatgpt/nurseflow-overhaul`. Started from the latest local Phase 1A checkpoint `bed94ad441d1d8e8ac9907fe11f8fad03cb9e7a1`.

- Added the native Self-managed workspace and first-run setup with Home, Calendar, Records and Profile. It starts with local identity, Room and DataStore and keeps the legacy connected route explicit.
- Added manual duties, multi-shift snapshots, holidays, change history, overtime, leave balances and planned leave, durable painting with undo/redo, local profile and appearance settings, and WorkManager reminders.
- Added period reports and CSV, JSON and PDF export, a checked local record backup with merge-only restore, conservative legacy backup import, structured CSV/XLSX preview with duty correction, and manual photo/PDF reference viewing.
- Applied the supplied Orion references to NurseFlow's navigation pill, tonal hierarchy, grouped controls and icon tiles. See the design system and the Part 1 defect register.

### Build and verification

- `:app:testDebugUnitTest` passed all 29 Kotlin and Robolectric tests. Room recreation, owner isolation, DataStore settings, paint transactions and undo/redo, overnight totals, backup integrity, merge deduplication and structured import were exercised with synthetic fixtures.
- Firestore emulator rules passed 16 tests using the existing demo project. No production writes occurred.
- `:app:assembleDebug` and `:app:lintDebug` passed. Lint reported 0 errors and 53 warnings with checks active. A Kotlin lint analyzer crash was resolved by replacing painter local function references with typed callbacks.
- Updated smoke assertions passed five simulated ADB scenarios, including first-run onboarding and force-stop owner checks. These were shell tests.
- APK: NurseFlow 2.0.0, version code 2, `com.aistudio.nurseflow.vrktqm`, minSdk 24, Self-managed debug, 32,771,149 bytes. Signature verified with the retained local development certificate. SHA-256 `e186fc0a9cc7169a9dd91095b5e5f47449979ba517656356656f448a4d953a8b`.
- Workspace artifact: `/workspace/shared/downloads/NurseFlow-2.0.0-Part1-debug.apk`. A hosted run needs a published workflow ref. The revision is local under the preceding no-push instruction.

### Verification boundaries

The cloud runner has no KVM or attached Android device. Real guest onboarding and relaunch, painter gestures, reminder delivery, update install and connected login remain pending on Android devices. The earlier main run is unrelated to Part 1 device verification. No separate NurseFlow error logs or prior Review Phase 1A conversation were available. The provided images were design references.

The legacy archive adapter imports verified personal duty rows. Legacy overtime entries lacking original times, ambiguous official entries and incomplete records stay in their source files. Live legacy Firebase migration remains unverified. Local backup contains record data, across installations with explicit consent. It leaves app preferences and transient painter state on their current installation. Work-managed feature expansion, account linking and OCR recognition are reserved for Part 2.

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
