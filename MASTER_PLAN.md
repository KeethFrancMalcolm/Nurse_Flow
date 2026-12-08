# NurseFlow 2.0 master plan

## Product and operating modes

Build a premium nurse-first native Android duty manager with Kotlin, Compose and Material 3 Expressive. Prioritize offline reliability, privacy, simplicity, visual expression and fast operation during shifts. English ships first. Use Android string resources for future Sinhala and Tamil. Exclude ads, rewards, gamification, social feeds, compulsory cloud AI, redundant dashboards, placeholders and invasive personal-mode administration.

**Self-managed.** A standalone workspace without network, Firebase configuration, sign-in, hospital, team or approvals. Durable offline personal calendar, manual duties, full-screen painting, scanner, combined and custom shifts, changes and exchange notes, overtime and optional earnings, leave/balances, monthly summaries, reports, reminders, widgets and backup/restore. Google sign-in and cloud backup are optional. Private edits persist through restarts, process death and reboot.

**Work-managed.** Independent nursing teams with optional organization management and multiple active memberships. Roles are nurse, in-charge, delegated deputy, organization administrator and restricted platform administrator. Support secure creation, revocable and optionally expiring invitation codes that confer no administrative privilege, membership approvals/removals, role revocation, team shifts and periods, and scoped notifications. In-charges can create, import from photos, Excel and PDF, allocate and paint across nurses, draft and review monthly rosters, publish versioned official rosters, compare versions, inspect history, see daily staffing and detect conflicts.

A duty change updates the assignment only upon authorized approval, atomically with the request. Exchanges move from request to peer acceptance/rejection to in-charge decision. Approval atomically updates both assignments. Cover cancellation, concurrent requests, stale assignments and duplicate writes. Overtime and leave support submission, review, approval, rejection and correction. Keep submitted, approved, rejected and paid overtime distinct and preserve reviewer, times and scoped audit history.

Switching workspaces preserves both independently. Team and organization roles have no access to private duties, overtime, notes, backups or scanner templates. Enforce owner-only personal access, active membership and team isolation at the data layer, server-authorized privileged operations, bounded audit trails, transactional approvals, idempotence and revocation-aware synchronization. Keep patient-identifiable data and sensitive details out of storage, transmission and logs. Client visibility is not authorization. Verify boundaries with regression tests.

## Architecture and migration

Room is the personal source of truth. DataStore holds preferences, WorkManager schedules deferred operations, and Kotlin coroutines and Flow connect data, domain and UI. Start in the existing module. Personal duties, overtime, leave, shifts and roster templates have personal interfaces. Team memberships, official rosters and approvals have distinct team interfaces. Authentication, backup and sync have replaceable adapters and explicit sync status. Firebase Auth and Firestore are initial legacy-compatible adapters. Keep provider types at the adapter boundary and initialize cloud features independently of startup.

Before Work-managed implementation compare Firestore and Supabase PostgreSQL against actual isolation, authorization, transactions, sync, scalability, operational cost and migration needs. Production migration or provider replacement requires explicit approval.

Design non-destructive, versioned import of personal duties, shift definitions, overtime, leave, preferences and authenticated legacy cloud data. Preserve ownership, IDs and historical time snapshots. Use deterministic IDs and idempotent staging, detect duplicates, verify counts and hours, and quarantine ambiguous records privately. Ambiguous records cannot enter official rosters. Preserve original records pending verified migration and explicit permission. Scope each query and file to its owner, reset session data on account changes, and require explicit linking and separate upload consent for guest data. See docs/architecture/phase-1-plan.md.

## Duties, painting and records

Default Morning 07:00–13:00, Evening 13:00–19:00 and Night 19:00–07:00 next day. Support M, E, N, M+E, M+N, E+N, M+E+N, OFF, annual and casual leave, other/custom leave and custom shifts with editable times. Holidays are independent of work status. Preserve the shift times recorded historically. Handle overnight and cross-month intervals, 21st–20th or configured periods, configurable rest warnings and actual hours without counting overlaps twice. Reject unknown shift codes and distinguish unassigned from OFF.

Full-screen Paint Mode hides bottom navigation. Provide tap, drag, range selection, combined shifts, custom shifts and leave palettes, segmented colors, eraser, copy/paste, patterns and one undo per stroke with redo. Keep local drafts, live monthly summaries, atomic batch saves and clear saved, unsaved and sync state. Haptics are configurable. Personal edits never overwrite official assignments.

Overtime records date, department, start/end, duration and optional notes. Allow custom departments, remember the last selection, total monthly hours and optionally estimate earnings at the user's hourly rate. Label estimates unofficial. PDF, CSV and JSON reports distinguish scheduled, actual, submitted and approved hours.

## SmartScan 2.0

Primary recognition is free to operate offline. Evaluate bundled ML Kit, native Kotlin interpretation, direct CSV/XLSX parsing including multi-sheet input, multi-page PDFs and camera/gallery import. Provide crop, rotation, perspective and contrast correction, grid and cell detection. Evaluate OpenCV or alternate OCR only if benchmarks justify it. Cover printed and feasible handwritten rosters, horizontal and vertical layouts, multiple employees with row selection, custom abbreviations, combined codes, cross-month dates, missing/ambiguous cells, review, corrections and duplicates. Keep reusable private local templates with confirmed layouts, employee identifiers, rows and mappings. Template reuse stores user choices. Never invent or silently import uncertain duties. Provide manual fallback at every failure. Benchmark printed and handwritten samples separately with anonymized representative inputs and disclose measured limitations. Optional cloud assistance requires consent, secure configuration and cost limits. Keep developer-owned keys off the client. Protect optional user-supplied keys with Android Keystore and exclude patient-identifiable inputs.

## Design and navigation

See docs/design/design-system.md. Self-managed destinations are Home, Calendar, Records and Profile. Work-managed nurse destinations are Home, Roster, Requests and Profile. In-charge destinations are Team, Roster, Approvals and Profile. Use a floating pill where appropriate with keyboard, gesture, inset and accessibility support. Keep scanner and overtime actions contextual.

Home prioritizes today's and next duty, roster period, monthly hours, overtime, pending actions and quick access to Scan Roster, Paint Duties and Log Overtime. Distinguish active, upcoming and historical conflicts and keep old warnings off the dashboard.

Profile includes avatar, name, designation, optional professional details, workspace switcher, edit profile, settings, reports/exports, backup/restore, help, about and sign-out where applicable. Settings group Calendar and duties, Look and feel, Notifications and reminders, Smart scanner, Data and backup, Account and privacy, Workspace and teams, Help and support. Use hierarchy and useful shortcuts, add search when justified, and remove duplicate or inactive controls.

## Part 3B acceptance

Attribute personal overtime to its logged start date and keep the full entered interval. Home, Records and exports share the same roster-period inclusion rule. Scheduled minutes still use the union of working intervals in the selected period.

Use one Self-managed shift interpreter for offline and Gemini review, delimited, PDF and spreadsheet imports, and editor selection. Preserve the selected components with their historical times. Recognize compound aliases, require confirmed mappings for ambiguous codes, and keep holiday markings independent. Visual row alignment and direct date correction must remain available when a photographed grid cannot be read. Require review for uncertain cells and explicit approval for replacing existing duties. Gemini is optional and requires a user-supplied protected key, a currently listed model, a preview of the selected crop, and per-request consent.

Offer atomic personal duty move, copy and swap with undo and an accessible date picker. Preserve official assignments and their approval workflow. Refine the existing destinations with scroll-linked titles, a sliding tab indicator, connected settings rows, and contrast-aware motion. Physical tests remain the acceptance point for the interactions and handwriting benchmark. Keep emulator smoke outside development publication.

## Delivery strategy

1. **Part 1 — Standalone core.** Ship an installable native APK with independent personal startup, Room and DataStore, Material 3 styling, calendar and durable painting, overtime, leave, records, reports, settings and local backup. Preserve the legacy connected route. Verify data and build behavior with synthetic examples and report unavailable device checks explicitly.
2. **Part 2 — SmartScan and teams.** Complete offline recognition, consent-gated cloud assistance, account linking, optional cloud backup, team management and official approvals. Evaluate cloud providers before changing backend architecture.
3. **Part 3 — Release qualification.** Finish integration and migration verification, harden security, refine motion and accessibility, validate performance and device coverage, and prepare production release.

The roadmap below records the individual technical phases that inform these delivery parts.

## Roadmap and acceptance

| Phase | Scope and acceptance |
| --- | --- |
| 0 | Foundation. Phase 0A establishes the branch, durable project memory, targeted architecture/signing/CI and lint audits, evidence-based CI fixes, regression evidence and a Phase 1 plan. Preserve main and backups. |
| 1 | Personal architecture and safe migration. Prove blank-install offline startup, durable private records, restart/reboot, idempotent import, owner isolation and optional linking without upload. |
| 2 | Material 3 Expressive design and role navigation. Validate themes, motion, haptics, accessibility, insets and reachable destinations. |
| 3 | Complete Self-managed functionality. Validate time math, painting, leave, overtime, report exports, backups, reminders and widgets offline. |
| 4 | SmartScan 2.0. Validate supported formats, accuracy, review, templates, deduplication and manual fallback. |
| 5 | Work-managed teams and rosters. Complete provider evaluation, verify transactional approvals, role and workspace isolation, concurrency and audit history. |
| 6 | Profile, settings, backup, privacy and support. Validate every visible control and private, restorable exports. |
| 7 | Release polish. Validate runtime, accessibility, performance, privacy and security regressions plus physical-device sign-in and update install. |

Implement one approved checkpoint at a time. Reuse working toolchains, caches and tested components. Prefer targeted tests in development and regression suites at checkpoints. Reassess repeated failures after two attempts. Record actual results and open issues in DEVELOPMENT_STATUS.md. Production changes, destructive imports and branch merges are outside Phase 0A.
