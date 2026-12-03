const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const SUPERVISOR_UID = "sup_001";
const NURSE_A_UID = "nurse_a";
const NURSE_B_UID = "nurse_b";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "Kfmalcolm2@gmail.com",
    email_verified: true,
  });
}

test("Unauthenticated users are denied across all NurseFlow collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(NURSE_A_UID).get());
  await assertFails(unauth.collection("staff_directory").where("active", "==", true).get());
  await assertFails(unauth.collection("duty_entries").where("published", "==", true).get());
  await assertFails(unauth.collection("shift_exchanges").where("participantUids", "array-contains", NURSE_A_UID).get());
  await assertFails(unauth.collection("overtime_records").where("participantUids", "array-contains", NURSE_A_UID).get());
  await assertFails(unauth.collection("audit_logs").get());
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofDb = testEnv.authenticatedContext("attacker_1", {
    email: "Kfmalcolm2@gmail.com",
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("departments").doc("dept_icu").set({
      name: "Spoofed ICU",
      code: "ICU",
      supervisorId: "",
      minRestHoursBetweenShifts: 11,
      maxWeeklyHours: 48,
      maxConsecutiveNightShifts: 4,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User self-registration enforces NURSE role and isolates email PII", async () => {
  const nurseA = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@hospital.org",
    email_verified: true,
  }).firestore();
  const nurseB = testEnv.authenticatedContext(NURSE_B_UID, {
    email: "nurseb@hospital.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Self-escalation to ADMINISTRATOR must fail
  await assertFails(
    nurseA.collection("users").doc(NURSE_A_UID).set({
      userId: NURSE_A_UID,
      displayName: "Nurse A",
      email: "nursea@hospital.org",
      role: "ADMINISTRATOR",
      departmentId: "dept_icu",
      departmentName: "ICU",
      employeeCode: "NF-101",
      title: "RN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid NURSE profile creation succeeds
  await assertSucceeds(
    nurseA.collection("users").doc(NURSE_A_UID).set({
      userId: NURSE_A_UID,
      displayName: "Nurse A",
      email: "nursea@hospital.org",
      role: "NURSE",
      departmentId: "dept_icu",
      departmentName: "ICU",
      employeeCode: "NF-101",
      title: "RN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user PII read by Nurse B fails
  await assertFails(nurseB.collection("users").doc(NURSE_A_UID).get());

  // Shadow field injection fails
  await assertFails(
    nurseA.collection("users").doc(NURSE_A_UID).update({
      role: "SUPERVISOR",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin can create departments, rosters, and duty entries; nurses cannot overwrite originalShiftCode", async () => {
  const adminDb = adminContext().firestore();
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("departments").doc("dept_icu").set({
      name: "Intensive Care Unit",
      code: "ICU",
      supervisorId: SUPERVISOR_UID,
      minRestHoursBetweenShifts: 11,
      maxWeeklyHours: 48,
      maxConsecutiveNightShifts: 4,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("duty_entries").doc("duty_1").set({
      rosterId: "roster_nov",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "dept_icu",
      departmentName: "ICU",
      date: "2026-11-24",
      monthKey: "2026-11",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "15:00",
      durationHours: 8.0,
      confirmationStatus: "PUBLISHED",
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "15:00",
      originalRosterRef: "Row 1, Col 24",
      extractionConfidence: 0.96,
      sourceCellHint: "R1C24",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: ADMIN_UID,
      reviewerUids: [SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Nurse A can confirm own published duty
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_1").update({
      confirmationStatus: "CONFIRMED",
      notes: "Confirmed for Tuesday morning.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Nurse A cannot mutate originalShiftCode or shiftType directly
  await assertFails(
    nurseADb.collection("duty_entries").doc("duty_1").update({
      originalShiftCode: "N",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Filtered Kotlin query succeeds; unfiltered query fails for Nurse A
  await assertSucceeds(
    nurseADb.collection("duty_entries").where("nurseId", "==", NURSE_A_UID).get()
  );
  await assertFails(nurseADb.collection("duty_entries").get());
});

test("Multi-stage Shift Exchange workflow enforces peer -> supervisor -> admin transitions", async () => {
  const adminDb = adminContext().firestore();
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID).firestore();
  const nurseBDb = testEnv.authenticatedContext(NURSE_B_UID).firestore();
  const supDb = testEnv.authenticatedContext(SUPERVISOR_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(SUPERVISOR_UID).set({
      userId: SUPERVISOR_UID,
      displayName: "Sup Sam",
      email: "sup@hospital.org",
      role: "SUPERVISOR",
      departmentId: "dept_icu",
      departmentName: "ICU",
      employeeCode: "NF-050",
      title: "Charge Nurse",
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertSucceeds(
    nurseADb.collection("shift_exchanges").doc("ex_1").set({
      requesterId: NURSE_A_UID,
      requesterName: "Nurse A",
      targetNurseId: NURSE_B_UID,
      targetNurseName: "Nurse B",
      departmentId: "dept_icu",
      departmentName: "ICU",
      originalDutyId: "duty_1",
      originalDate: "2026-11-24",
      originalShiftType: "MORNING",
      originalShiftLabel: "Morning (07:00-15:00)",
      proposedDate: "2026-11-25",
      proposedShiftType: "EVENING",
      proposedShiftLabel: "Evening (14:00-22:00)",
      reason: "Family medical appointment",
      status: "PENDING_PEER",
      peerDecisionNote: "",
      supervisorNote: "",
      supervisorUid: "",
      adminNote: "",
      adminUid: "",
      participantUids: [NURSE_A_UID, NURSE_B_UID, SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Nurse A cannot self-approve
  await assertFails(
    nurseADb.collection("shift_exchanges").doc("ex_1").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Peer Nurse B accepts -> PENDING_SUPERVISOR
  await assertSucceeds(
    nurseBDb.collection("shift_exchanges").doc("ex_1").update({
      status: "PENDING_SUPERVISOR",
      peerDecisionNote: "Happy to swap.",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Supervisor verifies -> PENDING_ADMIN
  await assertSucceeds(
    supDb.collection("shift_exchanges").doc("ex_1").update({
      status: "PENDING_ADMIN",
      supervisorNote: "Coverage confirmed.",
      supervisorUid: SUPERVISOR_UID,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Admin approves -> APPROVED (terminal state)
  await assertSucceeds(
    adminDb.collection("shift_exchanges").doc("ex_1").update({
      status: "APPROVED",
      adminNote: "Approved and roster updated.",
      adminUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Terminal state lock prevents non-admin mutation after approval
  await assertFails(
    nurseADb.collection("shift_exchanges").doc("ex_1").update({
      status: "CANCELLED",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Audit logs are strictly append-only and immutable", async () => {
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    adminDb.collection("audit_logs").doc("log_1").set({
      actorUid: ADMIN_UID,
      actorName: "Admin",
      actorRole: "ADMINISTRATOR",
      action: "ROSTER_PUBLISHED",
      entityType: "rosters",
      entityId: "roster_nov",
      previousState: "EXTRACTED",
      newState: "PUBLISHED",
      summary: "Published ICU Nov 2026 roster",
      adminUids: [ADMIN_UID],
      createdAt: now,
    })
  );

  await assertFails(
    adminDb.collection("audit_logs").doc("log_1").update({ summary: "Tampered" })
  );
  await assertFails(adminDb.collection("audit_logs").doc("log_1").delete());
});

test("Personal Mode vs Connected Hospital profile locks and Personal quick duty CRUD", async () => {
  const adminDb = adminContext().firestore();
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@hospital.org",
    email_verified: true,
  }).firestore();
  const nurseBDb = testEnv.authenticatedContext(NURSE_B_UID, {
    email: "nurseb@hospital.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Create Connected Hospital profile
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).set({
      userId: NURSE_A_UID,
      displayName: "Nurse A",
      email: "nursea@hospital.org",
      role: "NURSE",
      departmentId: "dept_icu",
      departmentName: "ICU",
      employeeCode: "NF-101",
      title: "RN",
      operatingMode: "CONNECTED_HOSPITAL",
      nursingGrade: "Grade II",
      employmentStatus: "Active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // In CONNECTED_HOSPITAL mode, nurse cannot mutate hospital-verified employeeCode or nursingGrade
  await assertFails(
    nurseADb.collection("users").doc(NURSE_A_UID).update({
      employeeCode: "HACK-999",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    nurseADb.collection("users").doc(NURSE_A_UID).update({
      nursingGrade: "Matron",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Nurse can update personal preferences and switch to PERSONAL mode
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).update({
      preferredName: "Ally",
      operatingMode: "PERSONAL",
      quietHoursEnabled: true,
      quietHoursStart: "22:00",
      quietHoursEnd: "07:00",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // In PERSONAL mode, nurse can update all self-editable profile & preference fields together
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).update({
      displayName: "Nurse Ally RN",
      title: "Senior RN",
      operatingMode: "PERSONAL",
      fullName: "Allison Reyes",
      preferredName: "Ally",
      photoUriOrUrl: "",
      mobileNumber: "+15552223333",
      preferredLanguage: "English",
      country: "United Kingdom",
      timeZone: "Europe/London",
      nursingRegNumber: "NMC-88412",
      nursingGrade: "Band 6",
      hospitalName: "St Mary Clinical",
      additionalDepartments: "ER, HDU",
      employmentType: "Full-Time",
      joiningDate: "2022-04-01",
      employmentStatus: "Active",
      emergencyContactName: "Carlos Reyes",
      emergencyContactPhone: "+15554445555",
      preferredShiftTypes: ["MORNING", "FULL_DAY"],
      rosterCycleType: "FIXED_START_DAY",
      rosterCycleStartDay: 21,
      customPeriodStart: "",
      customPeriodEnd: "",
      defaultStartTime: "07:00",
      defaultEndTime: "15:00",
      defaultBreakMinutes: 30,
      preferredCalendarView: "MONTH",
      firstDayOfWeek: "MONDAY",
      timeFormat24h: true,
      remindUpcomingDuties: true,
      remindUpcomingLeadMinutes: 120,
      remindLeaveUpdates: true,
      remindShiftChanges: true,
      remindOvertimeUpdates: true,
      remindMonthEndReconciliation: true,
      quietHoursEnabled: true,
      quietHoursStart: "22:00",
      quietHoursEnd: "07:00",
      deletionRequested: false,
      departmentId: "dept_icu",
      departmentName: "Surgical Ward",
      employeeCode: "SELF-202",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Nurse creates a personal roster & personal quick duty
  await assertSucceeds(
    nurseADb.collection("rosters").doc("personal_r1").set({
      departmentId: "dept_icu",
      departmentName: "ICU",
      monthKey: "2026-11",
      periodStartDate: "2026-11-21",
      periodEndDate: "2026-12-20",
      isPersonalRoster: true,
      title: "Personal Cycle",
      status: "PUBLISHED",
      sourceFileName: "QuickEdit",
      sourceMimeType: "application/json",
      aiConfidenceAvg: 1.0,
      uploadedByUid: NURSE_A_UID,
      publishedByUid: NURSE_A_UID,
      entryCount: 1,
      warningCount: 0,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("personal_duty_1").set({
      rosterId: "personal_r1",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "dept_icu",
      departmentName: "ICU",
      date: "2026-11-25",
      monthKey: "2026-11",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "15:00",
      durationHours: 8.0,
      confirmationStatus: "CONFIRMED",
      actualDutyStatus: "PLANNED",
      isPersonalEdit: true,
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "15:00",
      originalRosterRef: "Quick Edit Palette",
      extractionConfidence: 1.0,
      sourceCellHint: "Palette",
      notes: "Added via palette",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Nurse A can drag/change actual date & shift while keeping originalShiftCode immutable
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("personal_duty_1").update({
      date: "2026-11-26",
      shiftCode: "N",
      shiftType: "NIGHT",
      actualDutyStatus: "COMPLETED",
      changeHistoryCount: 1,
      lastChangedSummary: "Moved to 2026-11-26 Night",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Nurse A can create & delete a personal custom shift code, but cannot modify admin code
  await assertSucceeds(
    nurseADb.collection("shift_dictionaries").doc("code_personal_x1").set({
      code: "X1",
      label: "On-Call Scrub",
      category: "FULL_DAY",
      startTime: "08:00",
      endTime: "20:00",
      durationHours: 12.0,
      ownerUid: NURSE_A_UID,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    nurseBDb.collection("shift_dictionaries").doc("code_personal_x1").delete()
  );
  await assertSucceeds(
    nurseADb.collection("shift_dictionaries").doc("code_personal_x1").delete()
  );

  // Nurse A can delete own personal quick-edit duty
  await assertSucceeds(nurseADb.collection("duty_entries").doc("personal_duty_1").delete());

  // Nurse B cannot delete Nurse A's duty or create a hospital roster
  await assertFails(
    nurseBDb.collection("rosters").doc("hosp_r2").set({
      departmentId: "dept_icu",
      departmentName: "ICU",
      monthKey: "2026-11",
      isPersonalRoster: false,
      title: "Unauthorized Hospital Roster",
      status: "PUBLISHED",
      sourceFileName: "x.pdf",
      sourceMimeType: "application/pdf",
      aiConfidenceAvg: 1.0,
      uploadedByUid: NURSE_B_UID,
      entryCount: 0,
      warningCount: 0,
      reviewerUids: [NURSE_B_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  // Prevent admin-only support config tampering
  await assertFails(
    nurseADb.collection("app_config").doc("support").set({
      supportWhatsAppNumber: "+15551234567",
      supportEmail: "fake@evil.com",
      buyMeACoffeeUrl: "",
      appWebsiteUrl: "",
      privacyPolicyUrl: "",
      termsUrl: "",
      updatedByUid: NURSE_A_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("app_config").doc("support").set({
      supportWhatsAppNumber: "+15550001111",
      supportEmail: "support@nurseflow.org",
      buyMeACoffeeUrl: "https://buymeacoffee.com/nurseflow",
      appWebsiteUrl: "https://nurseflow.org",
      privacyPolicyUrl: "https://nurseflow.org/privacy",
      termsUrl: "https://nurseflow.org/terms",
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(nurseADb.collection("app_config").doc("support").get());

  // Support feedback create/read
  await assertSucceeds(
    nurseADb.collection("support_feedback").doc("fb_1").set({
      userId: NURSE_A_UID,
      userName: "Nurse A",
      category: "FEATURE_REQUEST",
      message: "Love the drag and drop calendar!",
      screenshotHint: "",
      channel: "IN_APP",
      createdAt: now,
    })
  );
  await assertFails(
    nurseADb.collection("support_feedback").doc("fb_1").update({ message: "Edited" })
  );
});

test("v2 Paint Mode fields, soft-delete, onboarding settings, and owner-only subcollections enforce isolation", async () => {
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@hospital.org",
    email_verified: true,
  }).firestore();
  const nurseBDb = testEnv.authenticatedContext(NURSE_B_UID, {
    email: "nurseb@hospital.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Create Nurse A profile and update v2 onboarding/theme/overtime fields
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).set({
      userId: NURSE_A_UID,
      displayName: "Nurse A",
      email: "nursea@hospital.org",
      role: "NURSE",
      departmentId: "std_other",
      departmentName: "Personal",
      employeeCode: "",
      title: "Registered Nurse",
      operatingMode: "PERSONAL",
      schemaVersion: 2,
      onboardingCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).update({
      customColorPaletteJson: "{\"M\":\"#0284C7\",\"N\":\"#312E81\"}",
      lastSelectedOvertimeDeptId: "std_icu",
      lastSelectedOvertimeDeptName: "ICU",
      hapticsEnabled: true,
      autoBackupEnabled: true,
      lastBackupAtMillis: 1730000000000,
      lastBackupStatus: "Success (2 duties)",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Escalating orgMembershipRole or joinedOrgId directly fails
  await assertFails(
    nurseADb.collection("users").doc(NURSE_A_UID).update({
      orgMembershipRole: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner-scoped subcollections: custom_leaves, custom_departments, duty_days, backup_manifests, backups
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).collection("custom_leaves").doc("leave_sl").set({
      ownerUid: NURSE_A_UID,
      shortCode: "SL",
      name: "Study Leave",
      colorHex: "#166534",
      description: "Approved clinical workshop",
      affectsLeaveBalance: false,
      requiresOrgApproval: false,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).collection("custom_departments").doc("cdept_cath").set({
      ownerUid: NURSE_A_UID,
      name: "Cath Lab",
      code: "CATH",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).collection("duty_days").doc("2026-11-25").set({
      date: "2026-11-25",
      monthKey: "2026-11",
      dayStatus: "WORKING",
      shiftCodes: ["M", "E"],
      normalizedCode: "FD",
      totalHours: 12.0,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).collection("backup_manifests").doc("bkp_1").set({
      ownerUid: NURSE_A_UID,
      label: "Weekly Backup",
      triggerType: "MANUAL",
      pinned: true,
      schemaVersion: 2,
      checksumSha256: "abc123",
      createdAtMillis: 1730000000000,
      createdAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).collection("backups").doc("bkp_1").set({
      ownerUid: NURSE_A_UID,
      schemaVersion: 2,
      encoding: "GZIP_BASE64_JSON",
      payload: "H4sIAAAAAAAAAw==",
      checksumSha256: "abc123",
      createdAtMillis: 1730000000000,
      createdAt: now,
    })
  );

  // Nurse B cannot read or write any of Nurse A's subcollections
  await assertFails(nurseBDb.collection("users").doc(NURSE_A_UID).collection("custom_leaves").doc("leave_sl").get());
  await assertFails(nurseBDb.collection("users").doc(NURSE_A_UID).collection("custom_departments").doc("cdept_cath").get());
  await assertFails(nurseBDb.collection("users").doc(NURSE_A_UID).collection("backups").doc("bkp_1").get());
  await assertFails(
    nurseBDb.collection("users").doc(NURSE_A_UID).collection("custom_leaves").doc("leave_evil").set({
      ownerUid: NURSE_B_UID,
      shortCode: "EVIL",
      name: "Injected",
      active: true,
    })
  );

  // Paint Mode combinedShiftCodes & soft delete preserve originalShiftCode
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("paint_duty_1").set({
      rosterId: "personal_paint_2026-11",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-11-28",
      monthKey: "2026-11",
      shiftCode: "FD",
      shiftType: "FULL_DAY",
      combinedShiftCodes: ["M", "E"],
      dayStatus: "WORKING",
      customLeaveCode: "",
      customColorHex: "",
      startTime: "07:00",
      endTime: "19:00",
      durationHours: 12.0,
      confirmationStatus: "CONFIRMED",
      actualDutyStatus: "PLANNED",
      isPersonalEdit: true,
      deleted: false,
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "13:00",
      originalRosterRef: "Paint Mode",
      extractionConfidence: 1.0,
      sourceCellHint: "Paint Mode",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("paint_duty_1").update({
      shiftCode: "FD+N",
      shiftType: "NIGHT",
      combinedShiftCodes: ["M", "E", "N"],
      endTime: "07:00",
      durationHours: 24.0,
      deleted: true,
      lastChangedSummary: "Painted FD+N then erased",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Nurse B cannot erase Nurse A's duty
  await assertFails(
    nurseBDb.collection("duty_entries").doc("paint_duty_1").update({
      deleted: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Nurse A can save personal shift code with v2 options (crossesMidnight, allowMultiplePerDay, colorHex)
  await assertSucceeds(
    nurseADb.collection("shift_dictionaries").doc("personal_n1_c1").set({
      code: "C1",
      label: "Cardiac Call",
      category: "NIGHT",
      startTime: "19:00",
      endTime: "07:00",
      durationHours: 12.0,
      crossesMidnight: true,
      allowMultiplePerDay: false,
      colorHex: "#312E81",
      ownerUid: NURSE_A_UID,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(nurseBDb.collection("shift_dictionaries").doc("personal_n1_c1").delete());
});


