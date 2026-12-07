package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ActualDutyStatus
import com.example.model.AppNotification
import com.example.model.AuditLog
import com.example.model.ConfirmationStatus
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.ExchangeStatus
import com.example.model.ExtractedRosterDraft
import com.example.model.LeaveBalance
import com.example.model.LeaveCategory
import com.example.model.LeaveRequest
import com.example.model.LeaveRequestStatus
import com.example.model.MonthlyReconciliation
import com.example.model.MonthlyRoster
import com.example.model.NotificationCategory
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.OvertimeStatus
import com.example.model.ReconciliationDiscrepancy
import com.example.model.ReconciliationStatus
import com.example.model.RosterCycleType
import com.example.model.RosterStatus
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftExchangeRequest
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class NurseFlowRepository(
    internal val db: FirebaseFirestore,
    internal val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    internal fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    internal fun isBootstrappedAdminUser(user: FirebaseUser? = auth.currentUser): Boolean {
        val email = user?.email ?: return false
        return email.equals("kfmalcolm2@gmail.com", ignoreCase = true) && user.isEmailVerified
    }

    private fun <T> observeQuery(
        path: String,
        queryFlow: () -> Flow<List<T>>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            queryFlow().catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "User ID required" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeStaffDirectory(): Flow<List<StaffDirectoryMember>> =
        observeQuery("staff_directory") {
            db.collection("staff_directory")
                .whereEqualTo("active", true)
                .snapshots()
                .map { it.toObjects(StaffDirectoryMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeDepartments(): Flow<List<Department>> =
        observeQuery("departments") {
            db.collection("departments")
                .whereEqualTo("active", true)
                .snapshots()
                .map { it.toObjects(Department::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeShiftDictionary(): Flow<List<ShiftDictionaryItem>> =
        observeQuery("shift_dictionaries") {
            db.collection("shift_dictionaries")
                .whereEqualTo("active", true)
                .snapshots()
                .map { it.toObjects(ShiftDictionaryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeLeaveCategories(): Flow<List<LeaveCategory>> =
        observeQuery("leave_categories") {
            db.collection("leave_categories")
                .whereEqualTo("active", true)
                .snapshots()
                .map { it.toObjects(LeaveCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeRosters(uid: String): Flow<List<MonthlyRoster>> =
        observeQuery("rosters") {
            if (isBootstrappedAdminUser()) {
                db.collection("rosters")
                    .snapshots()
                    .map { it.toObjects(MonthlyRoster::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            } else {
                db.collection("rosters")
                    .whereEqualTo("uploadedByUid", uid)
                    .snapshots()
                    .map { it.toObjects(MonthlyRoster::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            }
        }

    fun observeDutyEntries(uid: String): Flow<List<DutyEntry>> =
        observeQuery("duty_entries") {
            if (isBootstrappedAdminUser()) {
                db.collection("duty_entries")
                    .snapshots()
                    .map { it.toObjects(DutyEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            } else {
                db.collection("duty_entries")
                    .whereEqualTo("nurseId", uid)
                    .snapshots()
                    .map { it.toObjects(DutyEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            }
        }

    fun observeShiftExchanges(uid: String): Flow<List<ShiftExchangeRequest>> =
        observeQuery("shift_exchanges") {
            val q = if (isBootstrappedAdminUser()) {
                db.collection("shift_exchanges")
            } else {
                db.collection("shift_exchanges").whereArrayContains("participantUids", uid)
            }
            q.snapshots().map { it.toObjects(ShiftExchangeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeOvertimeRecords(uid: String): Flow<List<OvertimeRecord>> =
        observeQuery("overtime_records") {
            val q = if (isBootstrappedAdminUser()) {
                db.collection("overtime_records")
            } else {
                db.collection("overtime_records").whereArrayContains("participantUids", uid)
            }
            q.snapshots().map { it.toObjects(OvertimeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeLeaveBalances(uid: String): Flow<List<LeaveBalance>> =
        observeQuery("leave_balances") {
            val q = if (isBootstrappedAdminUser()) {
                db.collection("leave_balances")
            } else {
                db.collection("leave_balances").whereEqualTo("nurseId", uid)
            }
            q.snapshots().map { it.toObjects(LeaveBalance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeLeaveRequests(uid: String): Flow<List<LeaveRequest>> =
        observeQuery("leave_requests") {
            val q = if (isBootstrappedAdminUser()) {
                db.collection("leave_requests")
            } else {
                db.collection("leave_requests").whereArrayContains("participantUids", uid)
            }
            q.snapshots().map { it.toObjects(LeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeReconciliations(uid: String): Flow<List<MonthlyReconciliation>> =
        observeQuery("reconciliations") {
            val q = if (isBootstrappedAdminUser()) {
                db.collection("reconciliations")
            } else {
                db.collection("reconciliations").whereArrayContains("participantUids", uid)
            }
            q.snapshots().map { it.toObjects(MonthlyReconciliation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        observeQuery("notifications") {
            db.collection("notifications")
                .whereEqualTo("recipientUid", uid)
                .snapshots()
                .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeAuditLogs(uid: String, isAdmin: Boolean): Flow<List<AuditLog>> = flow {
        if (!isAdmin) {
            emit(emptyList())
            return@flow
        }
        val path = "audit_logs"
        val q = if (isBootstrappedAdminUser()) {
            db.collection(path)
        } else {
            db.collection(path).whereArrayContains("adminUids", uid)
        }
        emitAll(
            q.snapshots()
                .map { it.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureSessionInitialized(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        return try {
            val userDocRef = db.collection("users").document(uid)
            val snap = userDocRef.get().await()
            val isBootAdmin = isBootstrappedAdminUser(user)
            val assignedRole = if (isBootAdmin) UserRole.ADMINISTRATOR else UserRole.NURSE

            if (!snap.exists()) {
                val displayName = user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")
                    ?: "NurseFlow User"
                val email = user.email ?: "$uid@nurseflow.local"
                val empCode = "NF-${uid.take(4).uppercase()}"

                val initialMode = if (isBootAdmin) OperatingMode.CONNECTED_HOSPITAL.name else OperatingMode.PERSONAL.name
                val initialDeptId = if (isBootAdmin) "dept_icu" else ""
                val initialDeptName = if (isBootAdmin) "Intensive Care Unit (ICU)" else ""

                val userPayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "role" to assignedRole.name,
                    "departmentId" to initialDeptId,
                    "departmentName" to initialDeptName,
                    "employeeCode" to empCode,
                    "title" to if (isBootAdmin) "Director of Nursing" else "Registered Nurse",
                    "operatingMode" to initialMode,
                    "schemaVersion" to 2L,
                    "onboardingCompleted" to isBootAdmin,
                    "rosterCycleType" to RosterCycleType.CALENDAR_MONTH.name,
                    "rosterCycleStartDay" to 1L,
                    "defaultStartTime" to "07:00",
                    "defaultEndTime" to "13:00",
                    "timeFormat24h" to true,
                    "hapticsEnabled" to true,
                    "remindUpcomingDuties" to true,
                    "remindUpcomingLeadMinutes" to 120L,
                    "quietHoursEnabled" to true,
                    "quietHoursStart" to "22:00",
                    "quietHoursEnd" to "07:00",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDocRef.set(userPayload).await()

                val staffPayload = mapOf(
                    "staffUid" to uid,
                    "displayName" to displayName,
                    "employeeCode" to empCode,
                    "role" to assignedRole.name,
                    "departmentId" to initialDeptId,
                    "departmentName" to initialDeptName,
                    "title" to if (isBootAdmin) "Director of Nursing" else "Registered Nurse",
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("staff_directory").document(uid).set(staffPayload).await()
            }

            if (isBootAdmin) {
                val adminRef = db.collection("admins").document(uid)
                if (!adminRef.get().await().exists()) {
                    adminRef.set(
                        mapOf(
                            "userId" to uid,
                            "grantedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                seedCoreReferenceDataIfNeeded(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun seedCoreReferenceDataIfNeeded(adminUid: String) {
        val deptSnap = db.collection("departments").whereEqualTo("active", true).limit(1).get().await()
        if (deptSnap.isEmpty) {
            val batch = db.batch()
            val depts = listOf(
                Triple("dept_icu", "ICU", "ICU"),
                Triple("dept_er", "Emergency", "ED"),
                Triple("dept_card", "Cardiology", "CARD"),
                Triple("dept_peds", "Paediatric", "PAED")
            )
            depts.forEach { (id, name, code) ->
                batch.set(
                    db.collection("departments").document(id),
                    mapOf(
                        "name" to name,
                        "code" to code,
                        "supervisorId" to adminUid,
                        "minRestHoursBetweenShifts" to 11L,
                        "maxWeeklyHours" to 48L,
                        "maxConsecutiveNightShifts" to 4L,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

        val dictSnap = db.collection("shift_dictionaries").whereEqualTo("active", true).limit(1).get().await()
        if (dictSnap.isEmpty) {
            val batch = db.batch()
            val defaults = listOf(
                Triple("code_m", "M", ShiftType.MORNING),
                Triple("code_am", "AM", ShiftType.MORNING),
                Triple("code_e", "E", ShiftType.EVENING),
                Triple("code_pm", "PM", ShiftType.EVENING),
                Triple("code_n", "N", ShiftType.NIGHT),
                Triple("code_fd", "FD", ShiftType.FULL_DAY),
                Triple("code_ph", "PH", ShiftType.PUBLIC_HOLIDAY),
                Triple("code_al", "AL", ShiftType.ANNUAL_LEAVE),
                Triple("code_cl", "CL", ShiftType.CASUAL_LEAVE),
                Triple("code_sl", "SL", ShiftType.SICK_LEAVE),
                Triple("code_ll", "LL", ShiftType.LIEU_LEAVE),
                Triple("code_ol", "OL", ShiftType.OTHER_LEAVE),
                Triple("code_off", "OFF", ShiftType.DAY_OFF)
            )
            defaults.forEach { (id, code, type) ->
                batch.set(
                    db.collection("shift_dictionaries").document(id),
                    mapOf(
                        "code" to code,
                        "label" to type.displayLabel,
                        "category" to type.name,
                        "startTime" to type.defaultStart,
                        "endTime" to type.defaultEnd,
                        "durationHours" to type.defaultHours,
                        "crossesMidnight" to (type == ShiftType.NIGHT),
                        "allowMultiplePerDay" to (type.countsAsWorkingShift),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

        val leaveCatSnap = db.collection("leave_categories").whereEqualTo("active", true).limit(1).get().await()
        if (leaveCatSnap.isEmpty) {
            val batch = db.batch()
            val cats = listOf(
                listOf("cat_al", "AL", "Annual Leave", 21.0, true, true, "#166534"),
                listOf("cat_cl", "CL", "Casual Leave", 7.0, true, true, "#9A3412"),
                listOf("cat_sl", "SL", "Sick Leave", 10.0, true, true, "#991B1B"),
                listOf("cat_ll", "LL", "Lieu Leave", 5.0, true, true, "#075985"),
                listOf("cat_ol", "OL", "Other Leave", 5.0, true, true, "#9D174D")
            )
            cats.forEach { item ->
                batch.set(
                    db.collection("leave_categories").document(item[0] as String),
                    mapOf(
                        "code" to item[1],
                        "name" to item[2],
                        "defaultAnnualAllocation" to item[3],
                        "requiresApproval" to item[4],
                        "paidLeave" to item[5],
                        "colorHex" to item[6],
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun seedRealisticSampleHospitalData(actor: UserProfile): Result<Unit> {
        return try {
            val uid = requireUserId()
            seedCoreReferenceDataIfNeeded(uid)
            val batch = db.batch()
            val monthKey = YearMonth.now().toString()
            val today = LocalDate.now()

            // Sample nursing team members
            val sampleNurses = listOf(
                Triple("sample_nurse_elena", "Elena Rostova, RN", "NF-204"),
                Triple("sample_nurse_marcus", "Marcus Chen, RN", "NF-208"),
                Triple("sample_nurse_priya", "Priya Nair, RN", "NF-215"),
                Triple("sample_sup_sara", "Sara Al-Mansoor, Charge RN", "NF-102")
            )
            sampleNurses.forEachIndexed { idx, (sId, name, code) ->
                val role = if (sId.contains("sup")) UserRole.SUPERVISOR.name else UserRole.NURSE.name
                val deptId = if (idx < 2 || idx == 3) "dept_icu" else "dept_er"
                val deptName = if (deptId == "dept_icu") "Intensive Care Unit (ICU)" else "Emergency Room (ER)"
                batch.set(
                    db.collection("staff_directory").document(sId),
                    mapOf(
                        "staffUid" to sId,
                        "displayName" to name,
                        "employeeCode" to code,
                        "role" to role,
                        "departmentId" to deptId,
                        "departmentName" to deptName,
                        "title" to if (role == "SUPERVISOR") "Charge Nurse" else "Registered Nurse",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Sample Published Monthly Roster
            val rosterId = "roster_${monthKey}_icu"
            batch.set(
                db.collection("rosters").document(rosterId),
                mapOf(
                    "departmentId" to "dept_icu",
                    "departmentName" to "Intensive Care Unit (ICU)",
                    "monthKey" to monthKey,
                    "title" to "ICU $monthKey Master Duty Roster",
                    "status" to RosterStatus.PUBLISHED.name,
                    "sourceFileName" to "ICU_${monthKey}_Roster.xlsx",
                    "sourceMimeType" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "aiConfidenceAvg" to 0.96,
                    "uploadedByUid" to uid,
                    "publishedByUid" to uid,
                    "entryCount" to 20L,
                    "warningCount" to 1L,
                    "reviewerUids" to listOf(uid, "sample_sup_sara"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Sample duties for current user + team across days around today
            val shiftCycle = listOf(
                ShiftType.MORNING, ShiftType.MORNING, ShiftType.EVENING,
                ShiftType.NIGHT, ShiftType.DAY_OFF, ShiftType.FULL_DAY,
                ShiftType.MORNING, ShiftType.ANNUAL_LEAVE, ShiftType.PUBLIC_HOLIDAY,
                ShiftType.EVENING, ShiftType.DAY_OFF, ShiftType.MORNING
            )
            val startOfMonth = today.withDayOfMonth(1)
            for (dayOffset in 0 until 14) {
                val date = startOfMonth.plusDays(dayOffset.toLong())
                val st = shiftCycle[dayOffset % shiftCycle.size]
                val entryId = "duty_${uid}_$date"
                batch.set(
                    db.collection("duty_entries").document(entryId),
                    mapOf(
                        "rosterId" to rosterId,
                        "nurseId" to uid,
                        "nurseName" to actor.displayName.ifBlank { "NurseFlow Staff" },
                        "departmentId" to "dept_icu",
                        "departmentName" to "Intensive Care Unit (ICU)",
                        "date" to date.toString(),
                        "monthKey" to monthKey,
                        "shiftCode" to st.shortCode,
                        "shiftType" to st.name,
                        "startTime" to st.defaultStart,
                        "endTime" to st.defaultEnd,
                        "durationHours" to st.defaultHours,
                        "confirmationStatus" to if (dayOffset < 3) ConfirmationStatus.CONFIRMED.name else ConfirmationStatus.PUBLISHED.name,
                        "originalShiftCode" to st.shortCode,
                        "originalShiftType" to st.name,
                        "originalStartTime" to st.defaultStart,
                        "originalEndTime" to st.defaultEnd,
                        "originalRosterRef" to "Row 1, Col ${dayOffset + 2} • ICU_$monthKey",
                        "extractionConfidence" to 0.97,
                        "sourceCellHint" to "Row 1, Col ${dayOffset + 2}",
                        "notes" to if (st == ShiftType.PUBLIC_HOLIDAY) "Holiday staffing coverage" else "",
                        "changeHistoryCount" to 0L,
                        "lastChangedSummary" to "",
                        "published" to true,
                        "uploadedByUid" to uid,
                        "reviewerUids" to listOf(uid, "sample_sup_sara"),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Sample colleague duties (including today + next few days for swaps)
            sampleNurses.take(3).forEachIndexed { nIdx, (nUid, nName, _) ->
                for (d in 0 until 6) {
                    val date = today.plusDays(d.toLong())
                    val st = shiftCycle[(d + nIdx + 1) % shiftCycle.size]
                    val eId = "duty_${nUid}_$date"
                    batch.set(
                        db.collection("duty_entries").document(eId),
                        mapOf(
                            "rosterId" to rosterId,
                            "nurseId" to nUid,
                            "nurseName" to nName,
                            "departmentId" to "dept_icu",
                            "departmentName" to "Intensive Care Unit (ICU)",
                            "date" to date.toString(),
                            "monthKey" to YearMonth.from(date).toString(),
                            "shiftCode" to st.shortCode,
                            "shiftType" to st.name,
                            "startTime" to st.defaultStart,
                            "endTime" to st.defaultEnd,
                            "durationHours" to st.defaultHours,
                            "confirmationStatus" to ConfirmationStatus.PUBLISHED.name,
                            "originalShiftCode" to st.shortCode,
                            "originalShiftType" to st.name,
                            "originalStartTime" to st.defaultStart,
                            "originalEndTime" to st.defaultEnd,
                            "originalRosterRef" to "Row ${nIdx + 2}, Col ${d + 2}",
                            "extractionConfidence" to 0.95,
                            "sourceCellHint" to "Row ${nIdx + 2}, Col ${d + 2}",
                            "notes" to "",
                            "changeHistoryCount" to 0L,
                            "lastChangedSummary" to "",
                            "published" to true,
                            "uploadedByUid" to uid,
                            "reviewerUids" to listOf(uid, "sample_sup_sara"),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // Sample Leave Balances for current user
            val year = today.year.toLong()
            val sampleBalances = listOf(
                Triple("AL", "Annual Leave", listOf(21.0, 2.0, 4.0, 0.0, 19.0)),
                Triple("CL", "Casual Leave", listOf(7.0, 0.0, 1.0, 0.0, 6.0)),
                Triple("LL", "Lieu Leave", listOf(3.0, 2.0, 1.0, 0.0, 4.0))
            )
            sampleBalances.forEach { (code, name, nums) ->
                batch.set(
                    db.collection("leave_balances").document("${uid}_${code}_$year"),
                    mapOf(
                        "nurseId" to uid,
                        "nurseName" to actor.displayName.ifBlank { "NurseFlow Staff" },
                        "departmentId" to "dept_icu",
                        "categoryCode" to code,
                        "categoryName" to name,
                        "year" to year,
                        "openingBalance" to nums[0],
                        "earned" to nums[1],
                        "used" to nums[2],
                        "adjustments" to nums[3],
                        "remainingBalance" to nums[4],
                        "reviewerUids" to listOf(uid, "sample_sup_sara"),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Sample Shift Exchange Request
            batch.set(
                db.collection("shift_exchanges").document("sample_ex_1"),
                mapOf(
                    "requesterId" to uid,
                    "requesterName" to actor.displayName.ifBlank { "NurseFlow Staff" },
                    "targetNurseId" to "sample_nurse_elena",
                    "targetNurseName" to "Elena Rostova, RN",
                    "departmentId" to "dept_icu",
                    "departmentName" to "Intensive Care Unit (ICU)",
                    "originalDutyId" to "duty_${uid}_${startOfMonth.plusDays(2)}",
                    "originalDate" to startOfMonth.plusDays(2).toString(),
                    "originalShiftType" to ShiftType.EVENING.name,
                    "originalShiftLabel" to "Evening (14:00-22:00)",
                    "proposedDate" to startOfMonth.plusDays(6).toString(),
                    "proposedShiftType" to ShiftType.MORNING.name,
                    "proposedShiftLabel" to "Morning (07:00-15:00)",
                    "reason" to "Continuing clinical education workshop",
                    "status" to ExchangeStatus.PENDING_SUPERVISOR.name,
                    "peerDecisionNote" to "Elena accepted swap coverage.",
                    "supervisorNote" to "",
                    "supervisorUid" to "",
                    "adminNote" to "",
                    "adminUid" to "",
                    "participantUids" to listOf(uid, "sample_nurse_elena", "sample_sup_sara"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Sample Overtime Record
            batch.set(
                db.collection("overtime_records").document("sample_ot_1"),
                mapOf(
                    "nurseId" to uid,
                    "nurseName" to actor.displayName.ifBlank { "NurseFlow Staff" },
                    "departmentId" to "dept_icu",
                    "departmentName" to "Intensive Care Unit (ICU)",
                    "date" to today.minusDays(2).toString(),
                    "monthKey" to monthKey,
                    "startTime" to "15:15",
                    "endTime" to "18:45",
                    "durationHours" to 3.5,
                    "reason" to "Extended post-op ICU patient stabilization handover",
                    "supportingNotes" to "Approved by charge nurse during shift change",
                    "attachmentName" to "",
                    "status" to OvertimeStatus.VERIFIED_BY_SUPERVISOR.name,
                    "approvingSupervisorUid" to "sample_sup_sara",
                    "approvingSupervisorName" to "Sara Al-Mansoor, Charge RN",
                    "adminDecisionNote" to "",
                    "overlapWarning" to "",
                    "participantUids" to listOf(uid, "sample_sup_sara"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Sample Notifications
            batch.set(
                db.collection("notifications").document("notif_roster_$uid"),
                mapOf(
                    "recipientUid" to uid,
                    "title" to "ICU $monthKey Roster Published",
                    "body" to "Your monthly duty schedule is ready. Review shifts and complete month-end reconciliation by month close.",
                    "category" to NotificationCategory.ROSTER_PUBLISHED.name,
                    "relatedEntityId" to rosterId,
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("notif_recon_$uid"),
                mapOf(
                    "recipientUid" to uid,
                    "title" to "Month-End Duty Reconciliation Due",
                    "body" to "Verify your $monthKey actual shifts, exchanges, and overtime before payroll lock.",
                    "category" to NotificationCategory.RECONCILIATION.name,
                    "relatedEntityId" to monthKey,
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            logAudit(
                actor = actor,
                action = "SAMPLE_DATA_LOADED",
                entityType = "rosters",
                entityId = rosterId,
                previousState = "EMPTY",
                newState = "SEEDED",
                summary = "Loaded realistic ICU & ER hospital sample roster, staff, leave balances, and requests"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "seedRealisticSampleHospitalData")
            Result.failure(e)
        }
    }

    suspend fun confirmDutyEntry(entryId: String, notes: String): Result<Unit> {
        val path = "duty_entries/$entryId"
        return try {
            requireUserId()
            require(entryId.isNotBlank()) { "Duty entry ID required" }
            db.collection("duty_entries").document(entryId).update(
                mapOf(
                    "confirmationStatus" to ConfirmationStatus.CONFIRMED.name,
                    "notes" to notes.take(450),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAndPublishRoster(
        draft: ExtractedRosterDraft,
        department: Department,
        publishImmediately: Boolean,
        warningCount: Int,
        actor: UserProfile,
        isPersonalRoster: Boolean = false
    ): Result<String> {
        val rosterId = "roster_${UUID.randomUUID().toString().take(12)}"
        return try {
            val uid = requireUserId()
            require(draft.entries.isNotEmpty() && draft.entries.none { it.uncertain }) {
                "Correct or remove uncertain entries before saving the roster."
            }
            require(isPersonalRoster || draft.entries.all { it.matchedNurseId.isNotBlank() }) {
                "Match each official assignment to an employee before saving."
            }
            val distinctAssignments = draft.entries.distinctBy {
                Triple(if (isPersonalRoster) uid else it.matchedNurseId, it.date, it.shiftCode.trim().uppercase())
            }
            require(distinctAssignments.size == draft.entries.size) { "Resolve duplicate assignments before saving." }
            val reviewerUids = if (isPersonalRoster) {
                listOf(uid)
            } else {
                listOfNotNull(uid, department.supervisorId.takeIf { it.isNotBlank() }).distinct()
            }
            val avgConf = if (draft.entries.isEmpty()) 1.0 else draft.entries.map { it.confidence }.average()
            val status = if (publishImmediately) RosterStatus.PUBLISHED.name else RosterStatus.EXTRACTED.name

            val batch = db.batch()
            batch.set(
                db.collection("rosters").document(rosterId),
                mapOf(
                    "departmentId" to department.id,
                    "departmentName" to department.name,
                    "monthKey" to draft.monthKey,
                    "periodStartDate" to draft.periodStartDate.take(12),
                    "periodEndDate" to draft.periodEndDate.take(12),
                    "periodDetectionReason" to draft.periodDetectionReason.take(280),
                    "isPersonalRoster" to isPersonalRoster,
                    "title" to draft.title.take(150),
                    "status" to status,
                    "sourceFileName" to draft.sourceFileName.take(190),
                    "sourceMimeType" to draft.sourceMimeType.take(95),
                    "aiConfidenceAvg" to avgConf,
                    "uploadedByUid" to uid,
                    "publishedByUid" to if (publishImmediately) uid else "",
                    "entryCount" to draft.entries.size.toLong(),
                    "warningCount" to warningCount.toLong(),
                    "reviewerUids" to reviewerUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val notifiedNurses = mutableSetOf<String>()
            draft.entries.forEach { item ->
                val nurseUid = if (isPersonalRoster) {
                    uid
                } else {
                    item.matchedNurseId.ifBlank {
                        "unlinked_${item.nurseName.lowercase().replace(Regex("[^a-z0-9]"), "_").take(24)}"
                    }
                }
                val entryId = "duty_${UUID.randomUUID().toString().take(12)}"
                batch.set(
                    db.collection("duty_entries").document(entryId),
                    mapOf(
                        "rosterId" to rosterId,
                        "nurseId" to nurseUid,
                        "nurseName" to item.nurseName.take(95),
                        "departmentId" to department.id,
                        "departmentName" to department.name,
                        "date" to item.date,
                        "monthKey" to item.date.take(7).ifBlank { draft.monthKey },
                        "shiftCode" to item.shiftCode.take(18),
                        "shiftType" to item.shiftType.name,
                        "startTime" to item.startTime,
                        "endTime" to item.endTime,
                        "durationHours" to item.durationHours,
                        "confirmationStatus" to ConfirmationStatus.PUBLISHED.name,
                        "actualDutyStatus" to ActualDutyStatus.PLANNED.name,
                        "isPersonalEdit" to isPersonalRoster,
                        "originalShiftCode" to item.shiftCode.take(18),
                        "originalShiftType" to item.shiftType.name,
                        "originalStartTime" to item.startTime,
                        "originalEndTime" to item.endTime,
                        "originalRosterRef" to "${item.sourceCellHint} • ${draft.sourceFileName}".take(190),
                        "extractionConfidence" to item.confidence,
                        "sourceCellHint" to item.sourceCellHint.take(150),
                        "notes" to item.notes.take(450),
                        "changeHistoryCount" to 0L,
                        "lastChangedSummary" to "",
                        "published" to (publishImmediately && !isPersonalRoster),
                        "uploadedByUid" to uid,
                        "reviewerUids" to (reviewerUids + nurseUid).distinct().take(28),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (publishImmediately && !isPersonalRoster && item.matchedNurseId.isNotBlank() && notifiedNurses.add(item.matchedNurseId)) {
                    val notifId = "notif_${UUID.randomUUID().toString().take(12)}"
                    batch.set(
                        db.collection("notifications").document(notifId),
                        mapOf(
                            "recipientUid" to item.matchedNurseId,
                            "title" to "${department.code} ${draft.monthKey} Roster Published",
                            "body" to "Your schedule from ${draft.title} is live in your NurseFlow calendar.",
                            "category" to NotificationCategory.ROSTER_PUBLISHED.name,
                            "relatedEntityId" to rosterId,
                            "readFlag" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            logAudit(
                actor = actor,
                action = if (publishImmediately) "ROSTER_PUBLISHED" else "ROSTER_DRAFT_SAVED",
                entityType = "rosters",
                entityId = rosterId,
                previousState = "EXTRACTED",
                newState = status,
                summary = "${if (publishImmediately) "Published" else "Saved"} ${draft.title} (${draft.periodStartDate}..${draft.periodEndDate}, ${draft.entries.size} entries, $warningCount warnings)"
            )
            Result.success(rosterId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rosters/$rosterId")
            Result.failure(e)
        }
    }

    suspend fun publishExistingDraftRoster(roster: MonthlyRoster, actor: UserProfile): Result<Unit> {
        return try {
            val uid = requireUserId()
            val dutiesSnap = db.collection("duty_entries")
                .whereEqualTo("rosterId", roster.id)
                .get()
                .await()

            val batch = db.batch()
            batch.update(
                db.collection("rosters").document(roster.id),
                mapOf(
                    "status" to RosterStatus.PUBLISHED.name,
                    "publishedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            dutiesSnap.documents.forEach { doc ->
                batch.update(
                    doc.reference,
                    mapOf(
                        "published" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            logAudit(
                actor = actor,
                action = "ROSTER_PUBLISHED",
                entityType = "rosters",
                entityId = roster.id,
                previousState = roster.status,
                newState = RosterStatus.PUBLISHED.name,
                summary = "Published roster ${roster.title}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rosters/${roster.id}")
            Result.failure(e)
        }
    }

    suspend fun submitShiftExchange(
        duty: DutyEntry,
        targetNurse: StaffDirectoryMember?,
        proposedDate: String,
        proposedShiftType: ShiftType,
        reason: String,
        supervisorUid: String,
        actor: UserProfile
    ): Result<Unit> {
        val exchangeId = "ex_${UUID.randomUUID().toString().take(12)}"
        return try {
            val uid = requireUserId()
            require(reason.trim().length >= 3) { "Please provide a brief reason (min 3 characters)." }
            val hasPeer = targetNurse != null && targetNurse.staffUid.isNotBlank() && targetNurse.staffUid != uid
            val initialStatus = if (hasPeer) ExchangeStatus.PENDING_PEER.name else ExchangeStatus.PENDING_SUPERVISOR.name
            val participants = listOfNotNull(
                uid,
                targetNurse?.staffUid?.takeIf { it.isNotBlank() },
                supervisorUid.takeIf { it.isNotBlank() }
            ).distinct()

            db.collection("shift_exchanges").document(exchangeId).set(
                mapOf(
                    "requesterId" to uid,
                    "requesterName" to actor.displayName.ifBlank { duty.nurseName },
                    "targetNurseId" to (targetNurse?.staffUid ?: ""),
                    "targetNurseName" to (targetNurse?.displayName ?: ""),
                    "departmentId" to duty.departmentId,
                    "departmentName" to duty.departmentName,
                    "originalDutyId" to duty.id,
                    "originalDate" to duty.date,
                    "originalShiftType" to duty.shiftType,
                    "originalShiftLabel" to "${duty.shiftTypeEnum.displayLabel} (${duty.startTime}-${duty.endTime})",
                    "proposedDate" to proposedDate,
                    "proposedShiftType" to proposedShiftType.name,
                    "proposedShiftLabel" to "${proposedShiftType.displayLabel} (${proposedShiftType.defaultStart}-${proposedShiftType.defaultEnd})",
                    "reason" to reason.trim().take(480),
                    "status" to initialStatus,
                    "peerDecisionNote" to "",
                    "supervisorNote" to "",
                    "supervisorUid" to "",
                    "adminNote" to "",
                    "adminUid" to "",
                    "participantUids" to participants,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val notifyUid = if (hasPeer) targetNurse.staffUid else supervisorUid
            if (notifyUid.isNotBlank() && notifyUid != uid) {
                createNotification(
                    recipientUid = notifyUid,
                    title = if (hasPeer) "Shift Exchange Invitation" else "Shift Change Review Needed",
                    body = "${actor.displayName} requested to change ${duty.date} (${duty.shiftTypeEnum.displayLabel}) to $proposedDate (${proposedShiftType.displayLabel}).",
                    category = NotificationCategory.SHIFT_EXCHANGE,
                    relatedEntityId = exchangeId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "shift_exchanges/$exchangeId")
            Result.failure(e)
        }
    }

    suspend fun respondToShiftExchangeAsPeer(exchangeId: String, accept: Boolean, note: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("shift_exchanges").document(exchangeId).update(
                mapOf(
                    "status" to if (accept) ExchangeStatus.PENDING_SUPERVISOR.name else ExchangeStatus.REJECTED.name,
                    "peerDecisionNote" to note.trim().take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shift_exchanges/$exchangeId")
            Result.failure(e)
        }
    }

    suspend fun reviewShiftExchangeAsSupervisor(exchangeId: String, recommend: Boolean, note: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("shift_exchanges").document(exchangeId).update(
                mapOf(
                    "status" to if (recommend) ExchangeStatus.PENDING_ADMIN.name else ExchangeStatus.REJECTED.name,
                    "supervisorNote" to note.trim().take(280),
                    "supervisorUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shift_exchanges/$exchangeId")
            Result.failure(e)
        }
    }

    suspend fun decideShiftExchangeAsAdmin(
        exchange: ShiftExchangeRequest,
        approve: Boolean,
        note: String,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val requestRef = db.collection("shift_exchanges").document(exchange.id)
            val newStatus = if (approve) ExchangeStatus.APPROVED.name else ExchangeStatus.REJECTED.name
            db.runTransaction { transaction ->
                val request = transaction.get(requestRef).toObject(ShiftExchangeRequest::class.java)
                    ?: error("This request is no longer available.")
                check(request.status == ExchangeStatus.PENDING_ADMIN.name) { "This request is no longer awaiting approval." }
                if (approve) {
                    check(request.targetNurseId.isBlank()) { "Peer exchanges need both official assignments before approval." }
                    check(request.originalDutyId.isNotBlank()) { "The official assignment is missing." }
                    val dutyRef = db.collection("duty_entries").document(request.originalDutyId)
                    val assignment = transaction.get(dutyRef).toObject(DutyEntry::class.java)
                        ?: error("The official assignment no longer exists.")
                    check(assignment.nurseId == request.requesterId && assignment.published &&
                        !assignment.isPersonalEdit && !assignment.rosterId.startsWith("personal_") &&
                        !assignment.deleted && assignment.date == request.originalDate &&
                        assignment.shiftType == request.originalShiftType) {
                        "The official assignment changed after this request was submitted."
                    }
                    val proposed = ShiftType.valueOf(request.proposedShiftType)
                    val summary = "Approved ${request.originalDate} ${request.originalShiftLabel} -> ${request.proposedDate} ${request.proposedShiftLabel}"
                    transaction.update(dutyRef, mapOf(
                        "date" to request.proposedDate,
                        "monthKey" to request.proposedDate.take(7),
                        "shiftCode" to proposed.shortCode,
                        "shiftType" to proposed.name,
                        "combinedShiftCodes" to emptyList<String>(),
                        "startTime" to proposed.defaultStart,
                        "endTime" to proposed.defaultEnd,
                        "durationHours" to proposed.defaultHours,
                        "confirmationStatus" to ConfirmationStatus.CHANGED.name,
                        "changeHistoryCount" to (assignment.changeHistoryCount + 1).coerceAtMost(500),
                        "lastChangedSummary" to summary.take(280),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ))
                }
                transaction.update(requestRef, mapOf(
                    "status" to newStatus,
                    "adminNote" to note.trim().take(280),
                    "adminUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ))
            }.await()
            createNotification(
                recipientUid = exchange.requesterId,
                title = if (approve) "Shift Exchange Approved" else "Shift Exchange Rejected",
                body = "Your shift change (${exchange.originalDate} -> ${exchange.proposedDate}) was ${if (approve) "approved" else "rejected"}.",
                category = NotificationCategory.SHIFT_EXCHANGE,
                relatedEntityId = exchange.id
            )
            logAudit(
                actor = actor,
                action = if (approve) "SHIFT_EXCHANGE_APPROVED" else "SHIFT_EXCHANGE_REJECTED",
                entityType = "shift_exchanges",
                entityId = exchange.id,
                previousState = exchange.status,
                newState = newStatus,
                summary = "${actor.displayName} ${if (approve) "approved" else "rejected"} exchange for ${exchange.requesterName} (${exchange.originalDate} -> ${exchange.proposedDate})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shift_exchanges/${exchange.id}")
            Result.failure(e)
        }
    }

    suspend fun cancelShiftExchange(exchangeId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("shift_exchanges").document(exchangeId).update(
                mapOf(
                    "status" to ExchangeStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shift_exchanges/$exchangeId")
            Result.failure(e)
        }
    }

    suspend fun submitOvertime(
        date: String,
        startTime: String,
        endTime: String,
        durationHours: Double,
        reason: String,
        supportingNotes: String,
        attachmentName: String,
        overlapWarning: String,
        department: Department,
        actor: UserProfile
    ): Result<Unit> {
        val otId = "ot_${UUID.randomUUID().toString().take(12)}"
        return try {
            val uid = requireUserId()
            require(durationHours > 0.0 && durationHours <= 24.0) { "Duration must be between 0.1 and 24 hours." }
            require(reason.trim().length >= 3) { "Please provide a reason (min 3 characters)." }

            val participants = listOfNotNull(uid, department.supervisorId.takeIf { it.isNotBlank() }).distinct()
            db.collection("overtime_records").document(otId).set(
                mapOf(
                    "nurseId" to uid,
                    "nurseName" to actor.displayName.ifBlank { "Nurse" },
                    "departmentId" to department.id,
                    "departmentName" to department.name,
                    "date" to date,
                    "monthKey" to date.take(7),
                    "startTime" to startTime,
                    "endTime" to endTime,
                    "durationHours" to durationHours,
                    "reason" to reason.trim().take(480),
                    "supportingNotes" to supportingNotes.trim().take(480),
                    "attachmentName" to attachmentName.take(180),
                    "status" to OvertimeStatus.PENDING.name,
                    "approvingSupervisorUid" to "",
                    "approvingSupervisorName" to "",
                    "adminDecisionNote" to "",
                    "overlapWarning" to overlapWarning.take(280),
                    "participantUids" to participants,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "overtime_records/$otId")
            Result.failure(e)
        }
    }

    suspend fun verifyOvertimeAsSupervisor(overtimeId: String, verify: Boolean, supervisor: UserProfile): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("overtime_records").document(overtimeId).update(
                mapOf(
                    "status" to if (verify) OvertimeStatus.VERIFIED_BY_SUPERVISOR.name else OvertimeStatus.REJECTED.name,
                    "approvingSupervisorUid" to uid,
                    "approvingSupervisorName" to supervisor.displayName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "overtime_records/$overtimeId")
            Result.failure(e)
        }
    }

    suspend fun decideOvertimeAsAdmin(overtime: OvertimeRecord, approve: Boolean, note: String, actor: UserProfile): Result<Unit> {
        return try {
            requireUserId()
            val newStatus = if (approve) OvertimeStatus.APPROVED.name else OvertimeStatus.REJECTED.name
            db.collection("overtime_records").document(overtime.id).update(
                mapOf(
                    "status" to newStatus,
                    "adminDecisionNote" to note.trim().take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            createNotification(
                recipientUid = overtime.nurseId,
                title = if (approve) "Overtime Approved" else "Overtime Rejected",
                body = "${overtime.durationHours}h overtime on ${overtime.date} was ${if (approve) "approved" else "rejected"}.",
                category = NotificationCategory.OVERTIME,
                relatedEntityId = overtime.id
            )
            logAudit(
                actor = actor,
                action = if (approve) "OVERTIME_APPROVED" else "OVERTIME_REJECTED",
                entityType = "overtime_records",
                entityId = overtime.id,
                previousState = overtime.status,
                newState = newStatus,
                summary = "${actor.displayName} ${if (approve) "approved" else "rejected"} ${overtime.durationHours}h overtime for ${overtime.nurseName}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "overtime_records/${overtime.id}")
            Result.failure(e)
        }
    }

    suspend fun submitLeaveRequest(
        category: LeaveCategory,
        startDate: String,
        endDate: String,
        daysRequested: Double,
        reason: String,
        department: Department,
        actor: UserProfile
    ): Result<Unit> {
        val reqId = "lv_${UUID.randomUUID().toString().take(12)}"
        return try {
            val uid = requireUserId()
            require(daysRequested > 0.0) { "Requested leave days must be > 0." }
            require(reason.trim().length >= 3) { "Please provide a reason (min 3 characters)." }
            val participants = listOfNotNull(uid, department.supervisorId.takeIf { it.isNotBlank() }).distinct()
            db.collection("leave_requests").document(reqId).set(
                mapOf(
                    "nurseId" to uid,
                    "nurseName" to actor.displayName.ifBlank { "Nurse" },
                    "departmentId" to department.id,
                    "departmentName" to department.name,
                    "categoryCode" to category.code,
                    "categoryName" to category.name,
                    "startDate" to startDate,
                    "endDate" to endDate,
                    "daysRequested" to daysRequested,
                    "reason" to reason.trim().take(480),
                    "status" to LeaveRequestStatus.PENDING.name,
                    "supervisorNote" to "",
                    "adminNote" to "",
                    "participantUids" to participants,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "leave_requests/$reqId")
            Result.failure(e)
        }
    }

    suspend fun verifyLeaveAsSupervisor(requestId: String, verify: Boolean, note: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("leave_requests").document(requestId).update(
                mapOf(
                    "status" to if (verify) LeaveRequestStatus.SUPERVISOR_VERIFIED.name else LeaveRequestStatus.REJECTED.name,
                    "supervisorNote" to note.trim().take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "leave_requests/$requestId")
            Result.failure(e)
        }
    }

    suspend fun decideLeaveAsAdmin(request: LeaveRequest, approve: Boolean, note: String, actor: UserProfile): Result<Unit> {
        return try {
            requireUserId()
            val newStatus = if (approve) LeaveRequestStatus.APPROVED.name else LeaveRequestStatus.REJECTED.name
            val requestRef = db.collection("leave_requests").document(request.id)
            db.runTransaction { transaction ->
                val current = transaction.get(requestRef).toObject(LeaveRequest::class.java)
                    ?: error("This leave request is no longer available.")
                check(current.status in setOf(LeaveRequestStatus.PENDING.name, LeaveRequestStatus.SUPERVISOR_VERIFIED.name)) {
                    "This leave request has already been decided."
                }
                if (approve) {
                    val year = LocalDate.parse(current.startDate).year
                    val balance = db.collection("leave_balances").document("${current.nurseId}_${current.categoryCode}_$year")
                    val snapshot = transaction.get(balance)
                    if (snapshot.exists()) {
                        val used = (snapshot.getDouble("used") ?: 0.0) + current.daysRequested
                        val opening = snapshot.getDouble("openingBalance") ?: 0.0
                        val earned = snapshot.getDouble("earned") ?: 0.0
                        val adjustments = snapshot.getDouble("adjustments") ?: 0.0
                        transaction.update(balance, mapOf(
                            "used" to used,
                            "remainingBalance" to (opening + earned + adjustments - used),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ))
                    }
                }
                transaction.update(requestRef, mapOf(
                    "status" to newStatus,
                    "adminNote" to note.trim().take(280),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ))
            }.await()
            createNotification(
                recipientUid = request.nurseId,
                title = if (approve) "Leave Request Approved" else "Leave Request Declined",
                body = "${request.categoryName} (${request.startDate} to ${request.endDate}) was ${if (approve) "approved" else "declined"}.",
                category = NotificationCategory.LEAVE,
                relatedEntityId = request.id
            )
            logAudit(
                actor = actor,
                action = if (approve) "LEAVE_APPROVED" else "LEAVE_REJECTED",
                entityType = "leave_requests",
                entityId = request.id,
                previousState = request.status,
                newState = newStatus,
                summary = "${actor.displayName} ${if (approve) "approved" else "rejected"} ${request.daysRequested}d ${request.categoryName} for ${request.nurseName}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "leave_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun submitReconciliation(
        monthKey: String,
        discrepancies: List<ReconciliationDiscrepancy>,
        summaryNote: String,
        department: Department,
        actor: UserProfile
    ): Result<Unit> {
        val recId = "rec_${actor.userId}_$monthKey"
        return try {
            val uid = requireUserId()
            val ref = db.collection("reconciliations").document(recId)
            val existing = ref.get().await()
            val mappedDiscrepancies = discrepancies.take(31).map {
                mapOf(
                    "date" to it.date,
                    "type" to it.type,
                    "publishedShift" to it.publishedShift,
                    "reportedActual" to it.reportedActual,
                    "notes" to it.notes
                )
            }
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "discrepancies" to mappedDiscrepancies,
                        "nurseSummaryNote" to summaryNote.trim().take(550),
                        "status" to ReconciliationStatus.SUBMITTED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val participants = listOfNotNull(uid, department.supervisorId.takeIf { it.isNotBlank() }).distinct()
                ref.set(
                    mapOf(
                        "nurseId" to uid,
                        "nurseName" to actor.displayName.ifBlank { "Nurse" },
                        "departmentId" to department.id,
                        "departmentName" to department.name,
                        "monthKey" to monthKey,
                        "status" to ReconciliationStatus.SUBMITTED.name,
                        "discrepancies" to mappedDiscrepancies,
                        "nurseSummaryNote" to summaryNote.trim().take(550),
                        "adminReviewNote" to "",
                        "participantUids" to participants,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "reconciliations/$recId")
            Result.failure(e)
        }
    }

    suspend fun reviewReconciliationAsAdmin(
        rec: MonthlyReconciliation,
        approve: Boolean,
        note: String,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            requireUserId()
            val newStatus = if (approve) ReconciliationStatus.APPROVED.name else ReconciliationStatus.CHANGES_REQUESTED.name
            db.collection("reconciliations").document(rec.id).update(
                mapOf(
                    "status" to newStatus,
                    "adminReviewNote" to note.trim().take(550),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            createNotification(
                recipientUid = rec.nurseId,
                title = if (approve) "Monthly Reconciliation Approved" else "Reconciliation Corrections Needed",
                body = "${rec.monthKey} duty reconciliation: ${if (approve) "Approved for payroll" else note}",
                category = NotificationCategory.RECONCILIATION,
                relatedEntityId = rec.id
            )
            logAudit(
                actor = actor,
                action = if (approve) "RECONCILIATION_APPROVED" else "RECONCILIATION_RETURNED",
                entityType = "reconciliations",
                entityId = rec.id,
                previousState = rec.status,
                newState = newStatus,
                summary = "${actor.displayName} marked ${rec.nurseName} (${rec.monthKey}) as $newStatus"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reconciliations/${rec.id}")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
            Result.failure(e)
        }
    }

    // --- ADMIN CONFIG & STAFF MANAGEMENT ---

    suspend fun saveStaffMember(
        existingId: String?,
        displayName: String,
        employeeCode: String,
        role: UserRole,
        department: Department,
        title: String,
        actor: UserProfile
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "staff_${UUID.randomUUID().toString().take(10)}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("staff_directory").document(docId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "displayName" to displayName.trim().take(95),
                        "employeeCode" to employeeCode.trim().take(38),
                        "role" to role.name,
                        "departmentId" to department.id,
                        "departmentName" to department.name,
                        "title" to title.trim().take(75),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val staffUid = snap.getString("staffUid") ?: docId
                val userRef = db.collection("users").document(staffUid)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "displayName" to displayName.trim().take(95),
                            "employeeCode" to employeeCode.trim().take(38),
                            "role" to role.name,
                            "departmentId" to department.id,
                            "departmentName" to department.name,
                            "title" to title.trim().take(75),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    if (role == UserRole.ADMINISTRATOR) {
                        db.collection("admins").document(staffUid).set(
                            mapOf(
                                "userId" to staffUid,
                                "grantedBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            } else {
                ref.set(
                    mapOf(
                        "staffUid" to docId,
                        "displayName" to displayName.trim().take(95),
                        "employeeCode" to employeeCode.trim().take(38),
                        "role" to role.name,
                        "departmentId" to department.id,
                        "departmentName" to department.name,
                        "title" to title.trim().take(75),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit(
                actor = actor,
                action = "STAFF_UPDATED",
                entityType = "staff_directory",
                entityId = docId,
                previousState = "",
                newState = "${role.name} • ${department.code}",
                summary = "Updated staff member $displayName ($role)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "staff_directory/$docId")
            Result.failure(e)
        }
    }

    suspend fun saveDepartment(
        existingId: String?,
        name: String,
        code: String,
        supervisorId: String,
        minRestHours: Long,
        maxWeeklyHours: Long,
        maxNights: Long,
        rosterCycleType: RosterCycleType = RosterCycleType.CALENDAR_MONTH,
        rosterCycleStartDay: Long = 1L,
        actor: UserProfile
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() } ?: "dept_${code.lowercase().replace(Regex("[^a-z0-9]"), "")}_${UUID.randomUUID().toString().take(4)}"
        return try {
            requireUserId()
            val ref = db.collection("departments").document(docId)
            val safeStartDay = rosterCycleStartDay.coerceIn(1L, 28L)
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "name" to name.trim().take(95),
                        "code" to code.trim().uppercase().take(18),
                        "supervisorId" to supervisorId,
                        "minRestHoursBetweenShifts" to minRestHours.coerceIn(4L, 48L),
                        "maxWeeklyHours" to maxWeeklyHours.coerceIn(12L, 84L),
                        "maxConsecutiveNightShifts" to maxNights.coerceIn(1L, 14L),
                        "rosterCycleType" to rosterCycleType.name,
                        "rosterCycleStartDay" to safeStartDay,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "name" to name.trim().take(95),
                        "code" to code.trim().uppercase().take(18),
                        "supervisorId" to supervisorId,
                        "minRestHoursBetweenShifts" to minRestHours.coerceIn(4L, 48L),
                        "maxWeeklyHours" to maxWeeklyHours.coerceIn(12L, 84L),
                        "maxConsecutiveNightShifts" to maxNights.coerceIn(1L, 14L),
                        "rosterCycleType" to rosterCycleType.name,
                        "rosterCycleStartDay" to safeStartDay,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit(
                actor = actor,
                action = "DEPARTMENT_CONFIGURED",
                entityType = "departments",
                entityId = docId,
                previousState = "",
                newState = "Rest=${minRestHours}h, Weekly=${maxWeeklyHours}h, Cycle=${rosterCycleType.name}($safeStartDay)",
                summary = "Configured department $name ($code)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "departments/$docId")
            Result.failure(e)
        }
    }

    suspend fun saveShiftDictionaryItem(
        code: String,
        label: String,
        category: ShiftType,
        startTime: String,
        endTime: String,
        durationHours: Double,
        actor: UserProfile
    ): Result<Unit> {
        val docId = "code_${code.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
        return try {
            requireUserId()
            val ref = db.collection("shift_dictionaries").document(docId)
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(
                    mapOf(
                        "code" to code.trim().uppercase().take(18),
                        "label" to label.trim().take(75),
                        "category" to category.name,
                        "startTime" to startTime.trim().take(8),
                        "endTime" to endTime.trim().take(8),
                        "durationHours" to durationHours.coerceIn(0.0, 24.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "code" to code.trim().uppercase().take(18),
                        "label" to label.trim().take(75),
                        "category" to category.name,
                        "startTime" to startTime.trim().take(8),
                        "endTime" to endTime.trim().take(8),
                        "durationHours" to durationHours.coerceIn(0.0, 24.0),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit(
                actor = actor,
                action = "SHIFT_DICTIONARY_UPDATED",
                entityType = "shift_dictionaries",
                entityId = docId,
                previousState = "",
                newState = "$code -> ${category.name}",
                summary = "Updated shift dictionary code $code ($label)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shift_dictionaries/$docId")
            Result.failure(e)
        }
    }

    suspend fun saveLeaveCategory(
        code: String,
        name: String,
        defaultAnnualAllocation: Double,
        paidLeave: Boolean,
        actor: UserProfile
    ): Result<Unit> {
        val docId = "cat_${code.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
        return try {
            requireUserId()
            val ref = db.collection("leave_categories").document(docId)
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "code" to code.trim().uppercase().take(18),
                        "name" to name.trim().take(75),
                        "defaultAnnualAllocation" to defaultAnnualAllocation.coerceIn(0.0, 365.0),
                        "paidLeave" to paidLeave,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "code" to code.trim().uppercase().take(18),
                        "name" to name.trim().take(75),
                        "defaultAnnualAllocation" to defaultAnnualAllocation.coerceIn(0.0, 365.0),
                        "requiresApproval" to true,
                        "paidLeave" to paidLeave,
                        "colorHex" to "#166534",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit(
                actor = actor,
                action = "LEAVE_CATEGORY_UPDATED",
                entityType = "leave_categories",
                entityId = docId,
                previousState = "",
                newState = "$code (${defaultAnnualAllocation}d)",
                summary = "Saved leave category $name ($code)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "leave_categories/$docId")
            Result.failure(e)
        }
    }

    suspend fun upsertLeaveBalance(
        nurse: StaffDirectoryMember,
        category: LeaveCategory,
        openingBalance: Double,
        earned: Double,
        used: Double,
        adjustments: Double,
        actor: UserProfile
    ): Result<Unit> {
        val year = LocalDate.now().year.toLong()
        val balId = "${nurse.staffUid}_${category.code}_$year"
        return try {
            val uid = requireUserId()
            val remaining = openingBalance + earned + adjustments - used
            val ref = db.collection("leave_balances").document(balId)
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "openingBalance" to openingBalance,
                        "earned" to earned,
                        "used" to used,
                        "adjustments" to adjustments,
                        "remainingBalance" to remaining,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "nurseId" to nurse.staffUid,
                        "nurseName" to nurse.displayName,
                        "departmentId" to nurse.departmentId.ifBlank { "dept_icu" },
                        "categoryCode" to category.code,
                        "categoryName" to category.name,
                        "year" to year,
                        "openingBalance" to openingBalance,
                        "earned" to earned,
                        "used" to used,
                        "adjustments" to adjustments,
                        "remainingBalance" to remaining,
                        "reviewerUids" to listOf(uid, nurse.staffUid).distinct(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit(
                actor = actor,
                action = "LEAVE_BALANCE_ADJUSTED",
                entityType = "leave_balances",
                entityId = balId,
                previousState = "",
                newState = "Remaining=$remaining",
                summary = "Adjusted ${category.name} balance for ${nurse.displayName} to ${remaining}d"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "leave_balances/$balId")
            Result.failure(e)
        }
    }

    internal suspend fun createNotification(
        recipientUid: String,
        title: String,
        body: String,
        category: NotificationCategory,
        relatedEntityId: String
    ) {
        if (recipientUid.isBlank()) return
        val notifId = "notif_${UUID.randomUUID().toString().take(12)}"
        db.collection("notifications").document(notifId).set(
            mapOf(
                "recipientUid" to recipientUid,
                "title" to title.take(135),
                "body" to body.take(480),
                "category" to category.name,
                "relatedEntityId" to relatedEntityId,
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    internal suspend fun logAudit(
        actor: UserProfile,
        action: String,
        entityType: String,
        entityId: String,
        previousState: String,
        newState: String,
        summary: String
    ) {
        val uid = auth.currentUser?.uid ?: actor.userId
        if (uid.isBlank()) return
        val logId = "log_${UUID.randomUUID().toString().take(12)}"
        val safeAction = action.trim().take(75).let { if (it.length >= 2) it else "ACTION" }
        val safeEntityType = entityType.trim().take(55).let { if (it.length >= 2) it else "record" }
        val safeEntityId = entityId.trim().take(120).ifBlank { uid.take(120) }
        val safeSummary = summary.trim().take(480).let { if (it.length >= 2) it else "Updated" }
        try {
            db.collection("audit_logs").document(logId).set(
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actor.displayName.trim().ifBlank { "Staff" }.take(95),
                    "actorRole" to actor.roleEnum.name,
                    "action" to safeAction,
                    "entityType" to safeEntityType,
                    "entityId" to safeEntityId,
                    "previousState" to previousState.take(380),
                    "newState" to newState.take(380),
                    "summary" to safeSummary,
                    "adminUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Non-fatal: primary mutation already succeeded; log cleanly against audit_logs without failing caller
            handleFirestoreError(e, OperationType.CREATE, "audit_logs/$logId")
        }
    }
}
