const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const { serverTimestamp } = require("firebase/firestore");
const assert = require("node:assert/strict");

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

  // A final duty-change decision and the assignment update must commit together.
  const request = adminDb.collection("shift_exchanges").doc("change_1");
  const duty = adminDb.collection("duty_entries").doc("duty_1");
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("shift_exchanges").doc("change_1").set({
      requesterId: NURSE_A_UID, requesterName: "Nurse A",
      targetNurseId: "", targetNurseName: "",
      departmentId: "dept_icu", departmentName: "ICU",
      originalDutyId: "duty_1", originalDate: "2026-11-24",
      originalShiftType: "MORNING", originalShiftLabel: "Morning",
      proposedDate: "2026-11-25", proposedShiftType: "EVENING", proposedShiftLabel: "Evening",
      reason: "Schedule request", status: "PENDING_ADMIN", peerDecisionNote: "",
      supervisorNote: "Reviewed", supervisorUid: SUPERVISOR_UID,
      adminNote: "", adminUid: "", participantUids: [NURSE_A_UID, SUPERVISOR_UID],
      createdAt: now, updatedAt: now,
    });
  });
  const approval = {
    status: "APPROVED", adminNote: "Reviewed", adminUid: ADMIN_UID, updatedAt: serverTimestamp(),
  };
  await assertFails(request.update(approval));
  assert.equal((await request.get()).data().status, "PENDING_ADMIN");
  const commitApproval = () => {
    const batch = adminDb.batch();
    batch.update(duty, {
      date: "2026-11-25", shiftCode: "E", shiftType: "EVENING",
      startTime: "13:00", endTime: "19:00", durationHours: 6, updatedAt: serverTimestamp(),
    });
    batch.update(request, approval);
    return batch.commit();
  };
  const outcomes = await Promise.allSettled([commitApproval(), commitApproval()]);
  assert.equal(outcomes.filter(x => x.status === "fulfilled").length, 1);
  assert.equal((await request.get()).data().status, "APPROVED");
  assert.equal((await duty.get()).data().shiftType, "EVENING");
});

test("Peer exchanges require peer and supervisor review and cannot finalize a partial swap", async () => {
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

  // The legacy peer request lacks a second official assignment.
  await assertFails(
    adminDb.collection("shift_exchanges").doc("ex_1").update({
      status: "APPROVED",
      adminNote: "Approved and roster updated.",
      adminUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(adminDb.collection("shift_exchanges").doc("ex_1").update({
    status: "REJECTED",
    adminNote: "Second official assignment is missing.",
    adminUid: ADMIN_UID,
    updatedAt: serverTimestamp(),
  }));
  await assertFails(nurseADb.collection("shift_exchanges").doc("ex_1").update({
    status: "CANCELLED",
    updatedAt: serverTimestamp(),
  }));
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
      published: false,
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
      published: false,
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

test("Task 01: Personal Paint Mode (no hospital membership, no email claim), batch writes, subcollection list queries, and cross-user privacy", async () => {
  // Personal user with no email claim in token and no hospital membership/profile doc
  const personalUid = "personal_nurse_solo";
  const personalDb = testEnv.authenticatedContext(personalUid).firestore();
  const otherDb = testEnv.authenticatedContext(NURSE_B_UID, {
    email: "nurseb@hospital.org",
    email_verified: true,
  }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  // 1. Personal Paint Mode create (Morning -> M) succeeds without hospital membership or email claim
  await assertSucceeds(
    personalDb.collection("duty_entries").doc("duty_paint_m1").set({
      rosterId: "personal_paint_2026-12",
      nurseId: personalUid,
      nurseName: "Solo Nurse",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-12-03",
      monthKey: "2026-12",
      shiftCode: "M",
      shiftType: "MORNING",
      combinedShiftCodes: ["M"],
      dayStatus: "WORKING",
      customLeaveCode: "",
      customColorHex: "",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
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
      published: false,
      uploadedByUid: personalUid,
      reviewerUids: [personalUid],
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Paint Mode combined-shift update: M + E -> FD -> FD+N succeeds while keeping originalShiftCode immutable
  await assertSucceeds(
    personalDb.collection("duty_entries").doc("duty_paint_m1").update({
      shiftCode: "FD",
      shiftType: "FULL_DAY",
      combinedShiftCodes: ["M", "E"],
      dayStatus: "WORKING",
      customLeaveCode: "",
      customColorHex: "",
      startTime: "07:00",
      endTime: "19:00",
      durationHours: 12.0,
      confirmationStatus: "CHANGED",
      changeHistoryCount: 1,
      lastChangedSummary: "2026-12-03 M -> FD (Paint Mode)",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    personalDb.collection("duty_entries").doc("duty_paint_m1").update({
      shiftCode: "FD+N",
      shiftType: "NIGHT",
      combinedShiftCodes: ["M", "E", "N"],
      dayStatus: "WORKING",
      startTime: "07:00",
      endTime: "07:00",
      durationHours: 24.0,
      confirmationStatus: "CHANGED",
      changeHistoryCount: 2,
      lastChangedSummary: "2026-12-03 FD -> FD+N (Paint Mode)",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // 3. Cross-user privacy: Nurse B cannot read, update, or delete personal user's painted duty
  await assertFails(otherDb.collection("duty_entries").doc("duty_paint_m1").get());
  await assertFails(
    otherDb.collection("duty_entries").doc("duty_paint_m1").update({
      shiftCode: "OFF",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(otherDb.collection("duty_entries").doc("duty_paint_m1").delete());

  // Non-admin cannot forge a hospital-wide published duty visible to other users
  await assertFails(
    personalDb.collection("duty_entries").doc("duty_forged_pub").set({
      rosterId: "personal_paint_2026-12",
      nurseId: personalUid,
      nurseName: "Solo Nurse",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-12-04",
      monthKey: "2026-12",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
      confirmationStatus: "CONFIRMED",
      isPersonalEdit: true,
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
      uploadedByUid: personalUid,
      reviewerUids: [personalUid],
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Personal calendar batch write (multiple duty_entries + users/{uid}/duty_days) succeeds atomically
  const batch = personalDb.batch();
  batch.set(personalDb.collection("duty_entries").doc("duty_batch_1"), {
    rosterId: "personal_paint_2026-12",
    nurseId: personalUid,
    nurseName: "Solo Nurse",
    departmentId: "std_other",
    departmentName: "Personal",
    date: "2026-12-05",
    monthKey: "2026-12",
    shiftCode: "E",
    shiftType: "EVENING",
    combinedShiftCodes: ["E"],
    dayStatus: "WORKING",
    customLeaveCode: "",
    customColorHex: "",
    startTime: "13:00",
    endTime: "19:00",
    durationHours: 6.0,
    confirmationStatus: "CONFIRMED",
    actualDutyStatus: "PLANNED",
    isPersonalEdit: true,
    deleted: false,
    originalShiftCode: "E",
    originalShiftType: "EVENING",
    originalStartTime: "13:00",
    originalEndTime: "19:00",
    originalRosterRef: "Paint Mode",
    extractionConfidence: 1.0,
    sourceCellHint: "Paint Mode",
    notes: "",
    changeHistoryCount: 0,
    lastChangedSummary: "",
    published: false,
    uploadedByUid: personalUid,
    reviewerUids: [personalUid],
    createdAt: now,
    updatedAt: now,
  });
  batch.set(
    personalDb.collection("users").doc(personalUid).collection("duty_days").doc("2026-12-05"),
    {
      date: "2026-12-05",
      monthKey: "2026-12",
      dayStatus: "WORKING",
      shiftCodes: ["E"],
      normalizedCode: "E",
      totalHours: 6.0,
      updatedAt: now,
    }
  );
  await assertSucceeds(batch.commit());

  // 5. Personal erase (hard delete of own personal duty) succeeds
  await assertSucceeds(personalDb.collection("duty_entries").doc("duty_paint_m1").delete());

  // 6. Subcollection LIST queries (observeCustomLeaves, observeCustomDepartments, observeBackupManifests) succeed for owner and fail for others/unauth
  await assertSucceeds(
    personalDb.collection("users").doc(personalUid).collection("custom_leaves").doc("leave_study").set({
      ownerUid: personalUid,
      shortCode: "STD",
      name: "Study Leave",
      colorHex: "#166534",
      description: "Clinical study day",
      affectsLeaveBalance: false,
      requiresOrgApproval: false,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    personalDb.collection("users").doc(personalUid).collection("custom_leaves").where("active", "==", true).get()
  );
  await assertSucceeds(
    personalDb.collection("users").doc(personalUid).collection("custom_departments").where("active", "==", true).get()
  );
  await assertSucceeds(
    personalDb.collection("users").doc(personalUid).collection("backup_manifests").get()
  );
  await assertFails(
    otherDb.collection("users").doc(personalUid).collection("custom_leaves").where("active", "==", true).get()
  );
  await assertFails(
    unauthDb.collection("users").doc(personalUid).collection("custom_leaves").where("active", "==", true).get()
  );
});

test("Task 01: Legacy v1 records remain editable by owner and official hospital roster baselines stay immutable and non-deletable", async () => {
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@hospital.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 5000);

  // Seed legacy v1 personal duty (no combinedShiftCodes/dayStatus/customLeaveCode/deleted, legacy published=true)
  // AND official hospital-published duty (uploadedByUid = ADMIN_UID, isPersonalEdit omitted)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("duty_entries").doc("legacy_v1_personal").set({
      rosterId: "personal_quick_2026-10",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "dept_icu",
      departmentName: "ICU",
      date: "2026-10-15",
      monthKey: "2026-10",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
      confirmationStatus: "CONFIRMED",
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "13:00",
      originalRosterRef: "Legacy v1 Quick Edit",
      extractionConfidence: 1.0,
      sourceCellHint: "Palette",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    });

    await ctx.firestore().collection("duty_entries").doc("official_hospital_duty").set({
      rosterId: "roster_2026-12_icu",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "dept_icu",
      departmentName: "ICU",
      date: "2026-12-10",
      monthKey: "2026-12",
      shiftCode: "N",
      shiftType: "NIGHT",
      startTime: "19:00",
      endTime: "07:00",
      durationHours: 12.0,
      confirmationStatus: "PUBLISHED",
      originalShiftCode: "N",
      originalShiftType: "NIGHT",
      originalStartTime: "19:00",
      originalEndTime: "07:00",
      originalRosterRef: "ICU Dec Roster Row 4",
      extractionConfidence: 0.98,
      sourceCellHint: "R4C10",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: ADMIN_UID,
      reviewerUids: [SUPERVISOR_UID, NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  const unrelated = testEnv.authenticatedContext(NURSE_B_UID).firestore();
  await assertFails(unrelated.collection("duty_entries").doc("legacy_v1_personal").get());
  await assertFails(unrelated.collection("duty_entries").doc("official_hospital_duty").get());
  await assertFails(unrelated.collection("duty_entries").where("published", "==", true).get());
  await assertFails(nurseADb.collection("duty_entries").doc("official_hospital_duty").update({
    date: "2026-12-06",
    updatedAt: serverTimestamp(),
  }));

  // Owner can read & Paint-Mode update legacy v1 record (adding v2 fields)
  await assertSucceeds(nurseADb.collection("duty_entries").doc("legacy_v1_personal").get());
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("legacy_v1_personal").update({
      shiftCode: "FD",
      shiftType: "FULL_DAY",
      combinedShiftCodes: ["M", "E"],
      dayStatus: "WORKING",
      startTime: "07:00",
      endTime: "19:00",
      durationHours: 12.0,
      confirmationStatus: "CHANGED",
      changeHistoryCount: 1,
      lastChangedSummary: "Updated legacy v1 duty via Paint Mode",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Official hospital duty: nurse CANNOT hard-delete it or mutate original* baseline fields
  await assertFails(nurseADb.collection("duty_entries").doc("official_hospital_duty").delete());
  await assertFails(
    nurseADb.collection("duty_entries").doc("official_hospital_duty").update({
      originalShiftCode: "M",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    nurseADb.collection("duty_entries").doc("official_hospital_duty").update({
      originalRosterRef: "Tampered Ref",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Security Audit: Personal record isolation across profile, duty_entries, and all 6 private subcollections", async () => {
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@personal.org",
    email_verified: true,
  }).firestore();
  const nurseBDb = testEnv.authenticatedContext(NURSE_B_UID, {
    email: "nurseb@otherhospital.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Seed Nurse A's private profile, personal duty, and all 6 personal subcollections
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).set({
      userId: NURSE_A_UID,
      displayName: "Nurse A",
      email: "nursea@personal.org",
      role: "NURSE",
      departmentId: "std_other",
      departmentName: "Personal",
      employeeCode: "NF-A01",
      title: "RN",
      operatingMode: "PERSONAL",
      mobileNumber: "+94770001111",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_priv_a1").set({
      rosterId: "personal_quick_2026-12",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-12-06",
      monthKey: "2026-12",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
      confirmationStatus: "CONFIRMED",
      actualDutyStatus: "PLANNED",
      isPersonalEdit: true,
      deleted: false,
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "13:00",
      originalRosterRef: "Quick Edit Palette",
      extractionConfidence: 1.0,
      sourceCellHint: "Quick Edit Palette",
      notes: "Private shift note",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: false,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  const privateSubcollections = [
    ["custom_shifts", "cs_1", { ownerUid: NURSE_A_UID, code: "S1", label: "Split", active: true }],
    ["custom_leaves", "cl_1", { ownerUid: NURSE_A_UID, shortCode: "STL", name: "Study", active: true }],
    ["duty_days", "2026-12-06", { date: "2026-12-06", monthKey: "2026-12", dayStatus: "WORKING", normalizedCode: "M" }],
    ["custom_departments", "cd_1", { ownerUid: NURSE_A_UID, name: "Day Surgery", code: "DSU", active: true }],
    ["backup_manifests", "bm_1", { ownerUid: NURSE_A_UID, label: "Manual", triggerType: "MANUAL", schemaVersion: 2 }],
    ["backups", "bm_1", { ownerUid: NURSE_A_UID, payload: "H4sIAAAAAAAAAw==", schemaVersion: 2 }],
  ];

  for (const [subcol, docId, data] of privateSubcollections) {
    await assertSucceeds(
      nurseADb.collection("users").doc(NURSE_A_UID).collection(subcol).doc(docId).set(data)
    );
    // Nurse B (different user / external org) is denied get, list, write, and delete
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).doc(docId).get()
    );
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).get()
    );
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).doc("injected_1").set(data)
    );
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).doc(docId).delete()
    );
  }

  // Nurse B cannot get, list, update, or delete Nurse A's private profile or personal duty
  await assertFails(nurseBDb.collection("users").doc(NURSE_A_UID).get());
  await assertFails(nurseBDb.collection("users").where("userId", "==", NURSE_A_UID).get());
  await assertFails(nurseBDb.collection("duty_entries").doc("duty_priv_a1").get());
  await assertFails(nurseBDb.collection("duty_entries").where("nurseId", "==", NURSE_A_UID).get());
  await assertFails(nurseBDb.collection("duty_entries").doc("duty_priv_a1").delete());
});

test("Security Audit: Cross-organization / non-participant access denial across hospital workflows", async () => {
  const adminDb = adminContext().firestore();
  const externalNurseDb = testEnv.authenticatedContext("org_b_nurse", {
    email: "external@hospitalb.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Seed Hospital A workflow documents (department, staff, draft roster, overtime, leave, reconciliation, exchange, notification)
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_hosp_a").set({
      name: "Hospital A ICU",
      code: "H_ICU",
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
    adminDb.collection("staff_directory").doc(NURSE_A_UID).set({
      staffUid: NURSE_A_UID,
      displayName: "Hospital A Nurse",
      employeeCode: "HA-100",
      role: "NURSE",
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      title: "RN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("rosters").doc("roster_draft_a").set({
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      monthKey: "2026-12",
      isPersonalRoster: false,
      title: "Hospital A Dec Draft",
      status: "EXTRACTED",
      sourceFileName: "dec.pdf",
      sourceMimeType: "application/pdf",
      aiConfidenceAvg: 0.95,
      uploadedByUid: ADMIN_UID,
      entryCount: 10,
      warningCount: 0,
      reviewerUids: [SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("overtime_records").doc("ot_a1").set({
      nurseId: NURSE_A_UID,
      nurseName: "Hospital A Nurse",
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      date: "2026-12-03",
      monthKey: "2026-12",
      startTime: "19:00",
      endTime: "23:00",
      durationHours: 4.0,
      reason: "Emergency ICU coverage",
      supportingNotes: "",
      attachmentName: "",
      status: "PENDING",
      approvingSupervisorUid: "",
      approvingSupervisorName: "",
      adminDecisionNote: "",
      overlapWarning: "",
      participantUids: [NURSE_A_UID, SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("leave_balances").doc("lb_a1").set({
      nurseId: NURSE_A_UID,
      nurseName: "Hospital A Nurse",
      departmentId: "dept_hosp_a",
      categoryCode: "AL",
      categoryName: "Annual Leave",
      year: 2026,
      openingBalance: 21,
      earned: 0,
      used: 2,
      adjustments: 0,
      remainingBalance: 19,
      reviewerUids: [SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("leave_requests").doc("lr_a1").set({
      nurseId: NURSE_A_UID,
      nurseName: "Hospital A Nurse",
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      categoryCode: "AL",
      categoryName: "Annual Leave",
      startDate: "2026-12-10",
      endDate: "2026-12-12",
      daysRequested: 3,
      reason: "Planned annual vacation",
      status: "PENDING",
      supervisorNote: "",
      adminNote: "",
      participantUids: [NURSE_A_UID, SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID).firestore();
  const roster = adminDb.collection("rosters").doc("roster_draft_a");
  await assertFails(nurseADb.collection("rosters").doc("roster_draft_a").update({
    status: "PUBLISHED", updatedAt: serverTimestamp(),
  }));
  await assertSucceeds(roster.update({ status: "PUBLISHED", updatedAt: serverTimestamp() }));
  await assertFails(externalNurseDb.collection("rosters").where("status", "==", "PUBLISHED").get());

  const overtime = adminDb.collection("overtime_records").doc("ot_a1");
  await assertFails(nurseADb.collection("overtime_records").doc("ot_a1").update({
    status: "APPROVED", updatedAt: serverTimestamp(),
  }));
  await assertSucceeds(overtime.update({ status: "APPROVED", updatedAt: serverTimestamp() }));
  await assertFails(overtime.update({ status: "REJECTED", updatedAt: serverTimestamp() }));

  const leave = adminDb.collection("leave_requests").doc("lr_a1");
  const anotherLeave = adminDb.collection("leave_requests").doc("lr_a2");
  const template = (await leave.get()).data();
  await assertSucceeds(anotherLeave.set({
    ...template, startDate: "2026-12-17", endDate: "2026-12-18", daysRequested: 2,
  }));
  await assertFails(nurseADb.collection("leave_requests").doc("lr_a1").update({
    status: "APPROVED", updatedAt: serverTimestamp(),
  }));
  const balance = adminDb.collection("leave_balances").doc("lb_a1");
  const approveLeave = ref => adminDb.runTransaction(async transaction => {
    const request = (await transaction.get(ref)).data();
    const current = (await transaction.get(balance)).data();
    if (request.status !== "PENDING") throw new Error("already decided");
    transaction.update(balance, {
      used: current.used + request.daysRequested,
      remainingBalance: current.remainingBalance - request.daysRequested,
      updatedAt: serverTimestamp(),
    });
    transaction.update(ref, {
      status: "APPROVED", adminNote: "Reviewed", updatedAt: serverTimestamp(),
    });
  });
  const leaveResults = await Promise.allSettled([approveLeave(leave), approveLeave(anotherLeave), approveLeave(leave)]);
  assert.equal(leaveResults.filter(result => result.status === "fulfilled").length, 2);
  assert.equal((await balance.get()).data().used, 7);

  // External Hospital B nurse cannot read private Hospital A draft rosters, overtime, leave balances, or leave requests
  await assertFails(externalNurseDb.collection("rosters").doc("roster_draft_a").get());
  await assertFails(externalNurseDb.collection("overtime_records").doc("ot_a1").get());
  await assertFails(externalNurseDb.collection("leave_balances").doc("lb_a1").get());
  await assertFails(externalNurseDb.collection("leave_requests").doc("lr_a1").get());

  // External Hospital B nurse cannot mutate/delete Hospital A departments, staff directory, rosters, or grant themselves admin
  await assertFails(externalNurseDb.collection("departments").doc("dept_hosp_a").update({ name: "Hijacked", updatedAt: now }));
  await assertFails(externalNurseDb.collection("departments").doc("dept_hosp_a").delete());
  await assertFails(externalNurseDb.collection("staff_directory").doc(NURSE_A_UID).update({ role: "ADMINISTRATOR", updatedAt: now }));
  await assertFails(externalNurseDb.collection("rosters").doc("roster_draft_a").update({ status: "PUBLISHED", updatedAt: now }));
  await assertFails(
    externalNurseDb.collection("admins").doc("org_b_nurse").set({
      userId: "org_b_nurse",
      grantedBy: "org_b_nurse",
      createdAt: now,
    })
  );
});

test("Security Audit: Valid QuickDutyRepositoryExt calendar writes, logAudit parity, and official deletion is denied", async () => {
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@personal.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // 1. Exact createQuickDuty payload (with deleted: false & published: false) + logAudit write both succeed
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_quick_1").set({
      rosterId: "personal_quick_2026-12",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-12-07",
      monthKey: "2026-12",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
      confirmationStatus: "CONFIRMED",
      actualDutyStatus: "PLANNED",
      isPersonalEdit: true,
      deleted: false,
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "13:00",
      originalRosterRef: "Paint Mode / Quick Edit",
      extractionConfidence: 1.0,
      sourceCellHint: "Paint Mode / Quick Edit",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: false,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("audit_logs").doc("log_quick_1").set({
      actorUid: NURSE_A_UID,
      actorName: "Nurse A",
      actorRole: "NURSE",
      action: "QUICK_DUTY_CREATED",
      entityType: "duty_entries",
      entityId: "duty_quick_1",
      previousState: "NONE",
      newState: "2026-12-07 Morning (M)",
      summary: "Added 2026-12-07 Morning via Paint Mode / Quick Edit",
      adminUids: [NURSE_A_UID],
      createdAt: now,
    })
  );

  // 2. applyQuickDutyChange update preserving originalShiftCode + bounded changeHistoryCount succeeds
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_quick_1").update({
      date: "2026-12-08",
      monthKey: "2026-12",
      shiftCode: "E",
      shiftType: "EVENING",
      startTime: "13:00",
      endTime: "19:00",
      durationHours: 6.0,
      confirmationStatus: "CHANGED",
      actualDutyStatus: "COMPLETED",
      changeHistoryCount: 1,
      lastChangedSummary: "2026-12-07 M -> 2026-12-08 E (Completed)",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // 3. Invalid empty shiftCode or out-of-range changeHistoryCount (> 500) is rejected by rules
  await assertFails(
    nurseADb.collection("duty_entries").doc("duty_quick_1").update({
      shiftCode: "",
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(
    nurseADb.collection("duty_entries").doc("duty_quick_1").update({
      changeHistoryCount: 501,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 4. Hard-delete of own isPersonalEdit duty succeeds
  await assertSucceeds(nurseADb.collection("duty_entries").doc("duty_quick_1").delete());

  // 5. Official hospital roster duty: deleting or hiding a shared assignment requires authority.
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("duty_entries").doc("official_dec_15").set({
      rosterId: "roster_hosp_2026-12",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "dept_icu",
      departmentName: "ICU",
      date: "2026-12-15",
      monthKey: "2026-12",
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
      originalRosterRef: "ICU Dec Roster Row 2",
      extractionConfidence: 0.99,
      sourceCellHint: "R2C15",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: ADMIN_UID,
      reviewerUids: [SUPERVISOR_UID, NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertFails(nurseADb.collection("duty_entries").doc("official_dec_15").delete());
  await assertFails(
    nurseADb.collection("duty_entries").doc("official_dec_15").update({
      originalStartTime: "08:00",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    nurseADb.collection("duty_entries").doc("official_dec_15").update({
      deleted: true,
      lastChangedSummary: "Removed planned duty 2026-12-15 (M)",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Security Audit: Personal record isolation across profile, duty_entries, and all 6 private subcollections", async () => {
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@personal.org",
    email_verified: true,
  }).firestore();
  const nurseBDb = testEnv.authenticatedContext(NURSE_B_UID, {
    email: "nurseb@otherhospital.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Seed Nurse A's private profile, personal duty, and all 6 personal subcollections
  await assertSucceeds(
    nurseADb.collection("users").doc(NURSE_A_UID).set({
      userId: NURSE_A_UID,
      displayName: "Nurse A",
      email: "nursea@personal.org",
      role: "NURSE",
      departmentId: "std_other",
      departmentName: "Personal",
      employeeCode: "NF-A01",
      title: "RN",
      operatingMode: "PERSONAL",
      mobileNumber: "+94770001111",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_priv_a1").set({
      rosterId: "personal_quick_2026-12",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-12-06",
      monthKey: "2026-12",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
      confirmationStatus: "CONFIRMED",
      actualDutyStatus: "PLANNED",
      isPersonalEdit: true,
      deleted: false,
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "13:00",
      originalRosterRef: "Quick Edit Palette",
      extractionConfidence: 1.0,
      sourceCellHint: "Quick Edit Palette",
      notes: "Private shift note",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: false,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  const privateSubcollections = [
    ["custom_shifts", "cs_1", { ownerUid: NURSE_A_UID, code: "S1", label: "Split", active: true }],
    ["custom_leaves", "cl_1", { ownerUid: NURSE_A_UID, shortCode: "STL", name: "Study", active: true }],
    ["duty_days", "2026-12-06", { date: "2026-12-06", monthKey: "2026-12", dayStatus: "WORKING", normalizedCode: "M" }],
    ["custom_departments", "cd_1", { ownerUid: NURSE_A_UID, name: "Day Surgery", code: "DSU", active: true }],
    ["backup_manifests", "bm_1", { ownerUid: NURSE_A_UID, label: "Manual", triggerType: "MANUAL", schemaVersion: 2 }],
    ["backups", "bm_1", { ownerUid: NURSE_A_UID, payload: "H4sIAAAAAAAAAw==", schemaVersion: 2 }],
  ];

  for (const [subcol, docId, data] of privateSubcollections) {
    await assertSucceeds(
      nurseADb.collection("users").doc(NURSE_A_UID).collection(subcol).doc(docId).set(data)
    );
    // Nurse B (different user / external org) is denied get, list, write, and delete
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).doc(docId).get()
    );
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).get()
    );
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).doc("injected_1").set(data)
    );
    await assertFails(
      nurseBDb.collection("users").doc(NURSE_A_UID).collection(subcol).doc(docId).delete()
    );
  }

  // Nurse B cannot get, list, update, or delete Nurse A's private profile or personal duty
  await assertFails(nurseBDb.collection("users").doc(NURSE_A_UID).get());
  await assertFails(nurseBDb.collection("users").where("userId", "==", NURSE_A_UID).get());
  await assertFails(nurseBDb.collection("duty_entries").doc("duty_priv_a1").get());
  await assertFails(nurseBDb.collection("duty_entries").where("nurseId", "==", NURSE_A_UID).get());
  await assertFails(nurseBDb.collection("duty_entries").doc("duty_priv_a1").delete());
});

test("Security Audit: Cross-organization / non-participant access denial across hospital workflows", async () => {
  const adminDb = adminContext().firestore();
  const externalNurseDb = testEnv.authenticatedContext("org_b_nurse", {
    email: "external@hospitalb.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Seed Hospital A workflow documents (department, staff, draft roster, overtime, leave, reconciliation, exchange, notification)
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_hosp_a").set({
      name: "Hospital A ICU",
      code: "H_ICU",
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
    adminDb.collection("staff_directory").doc(NURSE_A_UID).set({
      staffUid: NURSE_A_UID,
      displayName: "Hospital A Nurse",
      employeeCode: "HA-100",
      role: "NURSE",
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      title: "RN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("rosters").doc("roster_draft_a").set({
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      monthKey: "2026-12",
      isPersonalRoster: false,
      title: "Hospital A Dec Draft",
      status: "EXTRACTED",
      sourceFileName: "dec.pdf",
      sourceMimeType: "application/pdf",
      aiConfidenceAvg: 0.95,
      uploadedByUid: ADMIN_UID,
      entryCount: 10,
      warningCount: 0,
      reviewerUids: [SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("overtime_records").doc("ot_a1").set({
      nurseId: NURSE_A_UID,
      nurseName: "Hospital A Nurse",
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      date: "2026-12-03",
      monthKey: "2026-12",
      startTime: "19:00",
      endTime: "23:00",
      durationHours: 4.0,
      reason: "Emergency ICU coverage",
      supportingNotes: "",
      attachmentName: "",
      status: "PENDING",
      approvingSupervisorUid: "",
      approvingSupervisorName: "",
      adminDecisionNote: "",
      overlapWarning: "",
      participantUids: [NURSE_A_UID, SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("leave_balances").doc("lb_a1").set({
      nurseId: NURSE_A_UID,
      nurseName: "Hospital A Nurse",
      departmentId: "dept_hosp_a",
      categoryCode: "AL",
      categoryName: "Annual Leave",
      year: 2026,
      openingBalance: 21,
      earned: 0,
      used: 2,
      adjustments: 0,
      remainingBalance: 19,
      reviewerUids: [SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("leave_requests").doc("lr_a1").set({
      nurseId: NURSE_A_UID,
      nurseName: "Hospital A Nurse",
      departmentId: "dept_hosp_a",
      departmentName: "Hospital A ICU",
      categoryCode: "AL",
      categoryName: "Annual Leave",
      startDate: "2026-12-10",
      endDate: "2026-12-12",
      daysRequested: 3,
      reason: "Planned annual vacation",
      status: "PENDING",
      supervisorNote: "",
      adminNote: "",
      participantUids: [NURSE_A_UID, SUPERVISOR_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // External Hospital B nurse cannot read private Hospital A draft rosters, overtime, leave balances, or leave requests
  await assertFails(externalNurseDb.collection("rosters").doc("roster_draft_a").get());
  await assertFails(externalNurseDb.collection("overtime_records").doc("ot_a1").get());
  await assertFails(externalNurseDb.collection("leave_balances").doc("lb_a1").get());
  await assertFails(externalNurseDb.collection("leave_requests").doc("lr_a1").get());

  // External Hospital B nurse cannot mutate/delete Hospital A departments, staff directory, rosters, or grant themselves admin
  await assertFails(externalNurseDb.collection("departments").doc("dept_hosp_a").update({ name: "Hijacked", updatedAt: now }));
  await assertFails(externalNurseDb.collection("departments").doc("dept_hosp_a").delete());
  await assertFails(externalNurseDb.collection("staff_directory").doc(NURSE_A_UID).update({ role: "ADMINISTRATOR", updatedAt: now }));
  await assertFails(externalNurseDb.collection("rosters").doc("roster_draft_a").update({ status: "PUBLISHED", updatedAt: now }));
  await assertFails(
    externalNurseDb.collection("admins").doc("org_b_nurse").set({
      userId: "org_b_nurse",
      grantedBy: "org_b_nurse",
      createdAt: now,
    })
  );
});

test("Security Audit: Valid QuickDutyRepositoryExt calendar writes, logAudit parity, and official deletion is denied", async () => {
  const nurseADb = testEnv.authenticatedContext(NURSE_A_UID, {
    email: "nursea@personal.org",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // 1. Exact createQuickDuty payload (with deleted: false & published: false) + logAudit write both succeed
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_quick_1").set({
      rosterId: "personal_quick_2026-12",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "std_other",
      departmentName: "Personal",
      date: "2026-12-07",
      monthKey: "2026-12",
      shiftCode: "M",
      shiftType: "MORNING",
      startTime: "07:00",
      endTime: "13:00",
      durationHours: 6.0,
      confirmationStatus: "CONFIRMED",
      actualDutyStatus: "PLANNED",
      isPersonalEdit: true,
      deleted: false,
      originalShiftCode: "M",
      originalShiftType: "MORNING",
      originalStartTime: "07:00",
      originalEndTime: "13:00",
      originalRosterRef: "Paint Mode / Quick Edit",
      extractionConfidence: 1.0,
      sourceCellHint: "Paint Mode / Quick Edit",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: false,
      uploadedByUid: NURSE_A_UID,
      reviewerUids: [NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    nurseADb.collection("audit_logs").doc("log_quick_1").set({
      actorUid: NURSE_A_UID,
      actorName: "Nurse A",
      actorRole: "NURSE",
      action: "QUICK_DUTY_CREATED",
      entityType: "duty_entries",
      entityId: "duty_quick_1",
      previousState: "NONE",
      newState: "2026-12-07 Morning (M)",
      summary: "Added 2026-12-07 Morning via Paint Mode / Quick Edit",
      adminUids: [NURSE_A_UID],
      createdAt: now,
    })
  );

  // 2. applyQuickDutyChange update preserving originalShiftCode + bounded changeHistoryCount succeeds
  await assertSucceeds(
    nurseADb.collection("duty_entries").doc("duty_quick_1").update({
      date: "2026-12-08",
      monthKey: "2026-12",
      shiftCode: "E",
      shiftType: "EVENING",
      startTime: "13:00",
      endTime: "19:00",
      durationHours: 6.0,
      confirmationStatus: "CHANGED",
      actualDutyStatus: "COMPLETED",
      changeHistoryCount: 1,
      lastChangedSummary: "2026-12-07 M -> 2026-12-08 E (Completed)",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // 3. Invalid empty shiftCode or out-of-range changeHistoryCount (> 500) is rejected by rules
  await assertFails(
    nurseADb.collection("duty_entries").doc("duty_quick_1").update({
      shiftCode: "",
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(
    nurseADb.collection("duty_entries").doc("duty_quick_1").update({
      changeHistoryCount: 501,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 4. Hard-delete of own isPersonalEdit duty succeeds
  await assertSucceeds(nurseADb.collection("duty_entries").doc("duty_quick_1").delete());

  // 5. Official hospital roster duty: deleting or hiding a shared assignment requires authority.
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("duty_entries").doc("official_dec_15").set({
      rosterId: "roster_hosp_2026-12",
      nurseId: NURSE_A_UID,
      nurseName: "Nurse A",
      departmentId: "dept_icu",
      departmentName: "ICU",
      date: "2026-12-15",
      monthKey: "2026-12",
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
      originalRosterRef: "ICU Dec Roster Row 2",
      extractionConfidence: 0.99,
      sourceCellHint: "R2C15",
      notes: "",
      changeHistoryCount: 0,
      lastChangedSummary: "",
      published: true,
      uploadedByUid: ADMIN_UID,
      reviewerUids: [SUPERVISOR_UID, NURSE_A_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertFails(nurseADb.collection("duty_entries").doc("official_dec_15").delete());
  await assertFails(
    nurseADb.collection("duty_entries").doc("official_dec_15").update({
      originalStartTime: "08:00",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    nurseADb.collection("duty_entries").doc("official_dec_15").update({
      deleted: true,
      lastChangedSummary: "Removed planned duty 2026-12-15 (M)",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});




test("Connected workspace access can be read only by the account owner and authorized administrators", async () => {
  const account = testEnv.authenticatedContext(NURSE_A_UID).firestore();
  const other = testEnv.authenticatedContext(NURSE_B_UID).firestore();
  const admin = adminContext().firestore();
  const unauthenticated = testEnv.unauthenticatedContext().firestore();
  const path = db => db.collection("workspace_access").doc(NURSE_A_UID);
  const membership = { active: true, teamId: "test-team" };

  await assertFails(path(account).set(membership));
  await assertFails(path(admin).set(membership));
  await testEnv.withSecurityRulesDisabled(context => path(context.firestore()).set(membership));

  const stored = await assertSucceeds(path(account).get());
  assert.deepEqual(stored.data(), membership);
  await assertSucceeds(path(admin).get());
  await assertFails(path(other).get());
  await assertFails(path(unauthenticated).get());
  await assertFails(account.collection("workspace_access").get());
  await assertFails(path(account).update({ active: false }));
  await assertFails(path(admin).delete());
});
