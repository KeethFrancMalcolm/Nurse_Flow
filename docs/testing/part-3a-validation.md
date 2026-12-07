# Part 3A verification and device handoff

Part 2 is preserved at local tag `nurseflow-part2-checkpoint` and in the [signed Part 2 APK](/workspace/shared/downloads/NurseFlow-2.1.0-Part2-debug.apk). This checklist links acceptance claims to the evidence available for each area. See DEVELOPMENT_STATUS.md for the final test counts, build and distribution result.

| Requirement | Automated evidence and qualification boundary |
| --- | --- |
| Appearance and accessibility | The appearance resolver covers all mode, system and dynamic color combinations. Part 3A tests the 4.5:1 shift text threshold across built-in and representative custom colors, including segmented duties. Scalloped shapes, selected controls, haptic preferences, insets and keyboard handling were source-reviewed. Physical interaction, system-bar contrast with actual wallpaper palettes, dialogs, TalkBack, font scaling and visual refinement still need device feedback. |
| Offline personal data | Guest owner and roster-period checks run through Robolectric at API 24/25. Room tests cover owner isolation, durable writes and painter draft save/undo, overlapping duties, leave and merge-only restore. DataStore settings, Part 1 overtime compatibility and local photo storage have regression tests. Real force-stop, reboot, gesture painting, reminders, camera/photo picker, clock/date picker and install-over-Part-2 checks need Android runtime. |
| Calendar, reports and support | Duty and holiday overlays are separate. Bundled dates, holiday categories and parser rejection of incomplete editions are covered by fixtures. Reports and exports are implemented. Verify actual share and file behavior for CSV, JSON, PDF and redacted screenshot manually. Official holiday refresh remains pending because Cloud cannot reach the issuer. |
| SmartScan | Synthetic OCR tokens exercise interpretation and uncertainty, both orientations, multiple employees, cross-month dates, combined duties, unknown shifts, manual review and duplicate handling. Automated workbook fixtures include multiple sheets and absolute OpenXML relationships. Legacy cloud failure uses a fake gateway with no network call. Real Android OCR, PDF rendering, crop/rotate, scan memory traces and benchmarks for representative printed and handwritten data remain device checks. Over-limit PDFs are refused instead of losing pages. |
| Connected authorization | Local Firestore rules cover owner and participant boundaries, role validation and official duty protections. The membership gate now observes custom administrator and membership records. Legacy single-duty approval checks the original assignment and applies it with its request atomically. Full team-scoped queries, invitation lifecycle, roster version history, atomic two-person exchange, idempotent submissions, and tenant-scoped overtime/leave audit and approvals remain gaps. Optional guest account linking, cloud backup, home-screen widgets and an audited legacy cloud-data migration are also pending. Production rules are unchanged. |
| Startup and performance | Calendar renders groups keyed by date. Home time updates pause when the activity is stopped. The scanner checks cancellation between PDF pages, bounds decoded images and releases intermediate buffers. Device startup latency, frame timing, memory traces and battery draw remain unmeasured. |

## Device checklist

1. Install over the verified Part 2 APK using the same package and signer. Verify synthetic records, saved settings and an unsaved painter draft stay present. Use a separate disposable profile for clean install and force-stop smoke on API 24, 25 and 34.
2. Toggle Light and Dark against opposite system appearance, then test AMOLED and Material You. Check selection contrast, TalkBack, enlarged text, system bars, picker dialogs, the overtime keyboard and both navigation modes.
3. Paint combined duties and leave, undo a drag as one stroke, redo, change the roster year, and confirm holidays coexist with duties. Save overnight overtime, inspect its rate history, and verify local photo, backup restore and CSV, JSON and PDF exports.
4. Scan anonymized printed and handwritten photos, a rotated multipage PDF and a multi-sheet workbook in airplane mode. Record correct and review-needed cells separately for each input. Test duplicate and unknown cell rejection and manual correction.
5. Visit connected mode from a clean profile and cancel the warning. Exercise login, membership and revocation using an approved test project. Verify a single-duty request does not change an official roster before approval. Keep two-person swaps and organization-level qualification pending.

## Development pre-releases

The existing Android workflow accepts `nurseflow-vMAJOR.MINOR.PATCH-dev-checkpoint` tags whose commits belong to `chatgpt/nurseflow-overhaul`. The tag's version must match the APK manifest and a matching Markdown file must exist in `docs/releases/`. For manual publication, run the Android workflow from that branch with `publish_dev_release=true` and the desired `release_tag` input.

Release publication requires successful Android assembly, unit tests, Firestore rules tests, lint, the development signing secret and its pinned certificate. Android smoke runs independently through **NurseFlow Optional Android Startup Smoke** and reuses an existing CI APK. On the development branch, where GitHub dispatch may require the workflow to be present on the default branch, use the existing **NurseFlow CI & Debug APK** manual entry with `smoke_run_id` set to the completed CI run ID and publication unchecked. A failure in the optional workflow has no effect on pre-release publication. Track any actual app failure as a product defect and distinguish it from an emulator that never starts the app. CI classifies a build without Firebase configuration as diagnostic. A Firebase-configured release uses the approved repository secret. The original CI APK remains an artifact if the publication job cannot finish. The published asset and `SHA256SUMS.txt` are verified against the tested revision. Existing releases are preserved.


## Restore GitHub Actions signing

The original persistent development key is the Git-ignored `/workspace/Nurse_Flow/debug.keystore` with alias `androiddebugkey`. Its public SHA-256 certificate fingerprint is `761604d1b41e32b7eedd202e29d9f29d6c91500d2309a2825a7b92ccb869934a`. Use this exact file or its existing secure backup. Keep the file private.

From a trusted shell that can read the original keystore, sign in to the GitHub CLI as an owner or administrator able to create Actions repository secrets. Run the following with shell tracing disabled. The encoded file goes directly to GitHub without printing it.

```bash
set +x
base64 -w0 /workspace/Nurse_Flow/debug.keystore |
  gh secret set DEV_DEBUG_KEYSTORE_BASE64 --repo KeethFrancMalcolm/Nurse_Flow
```

If using GitHub's web UI, open **Settings → Secrets and variables → Actions → New repository secret**. Name the secret `DEV_DEBUG_KEYSTORE_BASE64` and enter the single-line Base64 encoding of the original file through your trusted local environment. Keep the encoded value out of chat, logs, tickets and commits. Use the approved Firebase test-config secret only when a configured build is required.
