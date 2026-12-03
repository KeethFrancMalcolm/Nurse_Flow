package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.DutyEntry
import com.example.model.LeaveRequest
import com.example.model.MonthlyReconciliation
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.ShiftType
import com.example.model.SupportConfig
import com.example.model.SupportFeedbackCategory
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

suspend fun NurseFlowRepository.updateUserProfileSettings(
    updated: UserProfile,
    actor: UserProfile
): Result<Unit> {
    val uid = actor.userId.ifBlank { requireUserId() }
    return try {
        requireUserId()
        val isHospitalLocked = actor.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL &&
            actor.roleEnum != UserRole.ADMINISTRATOR &&
            updated.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL

        val payload = mutableMapOf<String, Any>(
            "displayName" to updated.displayName.trim().ifBlank { actor.displayName }.take(95),
            "title" to updated.title.trim().take(75),
            "operatingMode" to updated.operatingModeEnum.name,
            "schemaVersion" to updated.schemaVersion.coerceAtLeast(2L),
            "onboardingCompleted" to updated.onboardingCompleted,
            "fullName" to updated.fullName.trim().take(115),
            "preferredName" to updated.preferredName.trim().take(75),
            "photoUriOrUrl" to updated.photoUriOrUrl.trim().take(390),
            "mobileNumber" to updated.mobileNumber.trim().take(28),
            "preferredLanguage" to updated.preferredLanguage.trim().take(38),
            "country" to updated.country.trim().take(75),
            "timeZone" to updated.timeZone.trim().take(75),
            "nursingRegNumber" to updated.nursingRegNumber.trim().take(55),
            "hospitalName" to updated.hospitalName.trim().take(115),
            "additionalDepartments" to updated.additionalDepartments.trim().take(190),
            "employmentType" to updated.employmentType.trim().take(38),
            "joiningDate" to updated.joiningDate.trim().take(18),
            "emergencyContactName" to updated.emergencyContactName.trim().take(95),
            "emergencyContactPhone" to updated.emergencyContactPhone.trim().take(28),
            "preferredShiftTypes" to updated.preferredShiftTypes.take(10),
            "rosterCycleType" to updated.rosterCycleEnum.name,
            "rosterCycleStartDay" to updated.rosterCycleStartDay.coerceIn(1L, 28L),
            "customPeriodStart" to updated.customPeriodStart.trim().take(12),
            "customPeriodEnd" to updated.customPeriodEnd.trim().take(12),
            "defaultStartTime" to updated.defaultStartTime.trim().take(8),
            "defaultEndTime" to updated.defaultEndTime.trim().take(8),
            "defaultBreakMinutes" to updated.defaultBreakMinutes.coerceIn(0L, 180L),
            "preferredCalendarView" to updated.preferredCalendarView,
            "firstDayOfWeek" to updated.firstDayOfWeek,
            "timeFormat24h" to updated.timeFormat24h,
            "hapticsEnabled" to updated.hapticsEnabled,
            "customColorPaletteJson" to updated.customColorPaletteJson.take(980),
            "lastSelectedOvertimeDeptId" to updated.lastSelectedOvertimeDeptId.take(120),
            "lastSelectedOvertimeDeptName" to updated.lastSelectedOvertimeDeptName.take(95),
            "remindUpcomingDuties" to updated.remindUpcomingDuties,
            "remindUpcomingLeadMinutes" to updated.remindUpcomingLeadMinutes.coerceIn(5L, 1440L),
            "remindLeaveUpdates" to updated.remindLeaveUpdates,
            "remindShiftChanges" to updated.remindShiftChanges,
            "remindOvertimeUpdates" to updated.remindOvertimeUpdates,
            "remindMonthEndReconciliation" to updated.remindMonthEndReconciliation,
            "quietHoursEnabled" to updated.quietHoursEnabled,
            "quietHoursStart" to updated.quietHoursStart.trim().take(8),
            "quietHoursEnd" to updated.quietHoursEnd.trim().take(8),
            "autoBackupEnabled" to updated.autoBackupEnabled,
            "autoBackupFrequency" to updated.autoBackupFrequency.take(20),
            "deletionRequested" to updated.deletionRequested,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!isHospitalLocked) {
            payload["employeeCode"] = updated.employeeCode.trim().take(38)
            payload["departmentId"] = updated.departmentId.trim().take(120)
            payload["departmentName"] = updated.departmentName.trim().take(95)
            payload["nursingGrade"] = updated.nursingGrade.trim().take(55)
            payload["employmentStatus"] = updated.employmentStatus.trim().take(38)
        }

        db.collection("users").document(uid).update(payload).await()

        val staffRef = db.collection("staff_directory").document(uid)
        val staffSnap = staffRef.get().await()
        if (staffSnap.exists()) {
            staffRef.update(
                mapOf(
                    "displayName" to updated.displayName.trim().ifBlank { actor.displayName }.take(95),
                    "title" to updated.title.trim().take(75),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        logAudit(
            actor = actor,
            action = "PROFILE_UPDATED",
            entityType = "users",
            entityId = uid,
            previousState = actor.operatingMode,
            newState = "${updated.operatingModeEnum.name} • ${updated.rosterCycleEnum.name}",
            summary = "Updated NurseFlow profile & preferences"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.completeOnboardingChoice(
    mode: OperatingMode,
    actor: UserProfile,
    hospitalName: String = "",
    departmentId: String = "",
    departmentName: String = ""
): Result<Unit> {
    val uid = actor.userId.ifBlank { requireUserId() }
    return try {
        requireUserId()
        val updates = mutableMapOf<String, Any>(
            "operatingMode" to mode.name,
            "onboardingCompleted" to true,
            "schemaVersion" to 2L,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (mode == OperatingMode.CONNECTED_HOSPITAL) {
            if (hospitalName.isNotBlank()) updates["hospitalName"] = hospitalName.trim().take(115)
            if (departmentId.isNotBlank()) updates["departmentId"] = departmentId.trim().take(120)
            if (departmentName.isNotBlank()) updates["departmentName"] = departmentName.trim().take(95)
        }
        db.collection("users").document(uid).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }
}

fun NurseFlowRepository.observeCustomLeaves(uid: String): Flow<List<com.example.model.CustomLeaveType>> = flow {
    require(uid.isNotBlank())
    emitAll(
        db.collection("users").document(uid).collection("custom_leaves")
            .whereEqualTo("active", true)
            .snapshots()
            .map { it.toObjects(com.example.model.CustomLeaveType::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
    )
}

suspend fun NurseFlowRepository.saveCustomLeaveType(
    shortCode: String,
    name: String,
    colorHex: String,
    description: String,
    affectsLeaveBalance: Boolean,
    requiresOrgApproval: Boolean,
    actor: UserProfile
): Result<Unit> {
    val uid = requireUserId()
    val cleanCode = shortCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(8)
    val docId = "leave_${cleanCode.lowercase()}"
    return try {
        require(cleanCode.isNotBlank() && name.isNotBlank()) { "Leave short code and name are required." }
        db.collection("users").document(uid).collection("custom_leaves").document(docId).set(
            mapOf(
                "ownerUid" to uid,
                "shortCode" to cleanCode,
                "name" to name.trim().take(60),
                "colorHex" to colorHex.trim().ifBlank { "#166534" }.take(12),
                "description" to description.trim().take(180),
                "affectsLeaveBalance" to affectsLeaveBalance,
                "requiresOrgApproval" to requiresOrgApproval,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/custom_leaves/$docId")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.deleteCustomLeaveType(leaveId: String): Result<Unit> {
    val uid = requireUserId()
    return try {
        db.collection("users").document(uid).collection("custom_leaves").document(leaveId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/$uid/custom_leaves/$leaveId")
        Result.failure(e)
    }
}

fun NurseFlowRepository.observeCustomDepartments(uid: String): Flow<List<com.example.model.CustomDepartment>> = flow {
    require(uid.isNotBlank())
    emitAll(
        db.collection("users").document(uid).collection("custom_departments")
            .whereEqualTo("active", true)
            .snapshots()
            .map { it.toObjects(com.example.model.CustomDepartment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
    )
}

suspend fun NurseFlowRepository.saveCustomDepartment(
    name: String,
    code: String
): Result<com.example.model.ClinicalDepartmentOption> {
    val uid = requireUserId()
    val cleanName = name.trim().take(80)
    val cleanCode = code.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").ifBlank {
        cleanName.replace(Regex("[^A-Za-z0-9]"), "").uppercase().take(6).ifBlank { "CUST" }
    }
    val docId = "cdept_${cleanName.lowercase().replace(Regex("[^a-z0-9]"), "_").take(32)}"
    return try {
        require(cleanName.length >= 2) { "Department name must be at least 2 characters." }
        db.collection("users").document(uid).collection("custom_departments").document(docId).set(
            mapOf(
                "ownerUid" to uid,
                "name" to cleanName,
                "code" to cleanCode,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(
            com.example.model.ClinicalDepartmentOption(
                id = docId,
                name = cleanName,
                code = cleanCode,
                isOfficialCatalog = false,
                isCustomUserDept = true
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/custom_departments/$docId")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.persistLastOvertimeDepartment(
    deptId: String,
    deptName: String
): Result<Unit> {
    val uid = requireUserId()
    return try {
        db.collection("users").document(uid).update(
            mapOf(
                "lastSelectedOvertimeDeptId" to deptId.take(120),
                "lastSelectedOvertimeDeptName" to deptName.take(95),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.savePersonalShiftCode(
    code: String,
    label: String,
    category: ShiftType,
    startTime: String,
    endTime: String,
    durationHours: Double,
    actor: UserProfile,
    crossesMidnight: Boolean = false,
    allowMultiplePerDay: Boolean = true,
    colorHex: String = ""
): Result<Unit> {
    val uid = requireUserId()
    val cleanCode = code.trim().uppercase().replace(Regex("[^A-Z0-9_]"), "").take(16)
    val docId = "personal_${uid.take(8)}_${cleanCode.lowercase()}"
    return try {
        require(cleanCode.isNotBlank()) { "Shift code is required." }
        val ref = db.collection("shift_dictionaries").document(docId)
        if (ref.get().await().exists()) {
            ref.update(
                mapOf(
                    "code" to cleanCode,
                    "label" to label.trim().ifBlank { category.displayLabel }.take(75),
                    "category" to category.name,
                    "startTime" to startTime.trim().take(8),
                    "endTime" to endTime.trim().take(8),
                    "durationHours" to durationHours.coerceIn(0.0, 24.0),
                    "crossesMidnight" to crossesMidnight,
                    "allowMultiplePerDay" to allowMultiplePerDay,
                    "colorHex" to colorHex.trim().take(12),
                    "ownerUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "code" to cleanCode,
                    "label" to label.trim().ifBlank { category.displayLabel }.take(75),
                    "category" to category.name,
                    "startTime" to startTime.trim().take(8),
                    "endTime" to endTime.trim().take(8),
                    "durationHours" to durationHours.coerceIn(0.0, 24.0),
                    "crossesMidnight" to crossesMidnight,
                    "allowMultiplePerDay" to allowMultiplePerDay,
                    "colorHex" to colorHex.trim().take(12),
                    "ownerUid" to uid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        logAudit(
            actor = actor,
            action = "PERSONAL_SHIFT_CODE_SAVED",
            entityType = "shift_dictionaries",
            entityId = docId,
            previousState = "",
            newState = "$cleanCode (${category.name})",
            summary = "Saved personal custom shift code $cleanCode ($label)"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "shift_dictionaries/$docId")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.deletePersonalShiftCode(codeId: String, actor: UserProfile): Result<Unit> {
    return try {
        requireUserId()
        db.collection("shift_dictionaries").document(codeId).delete().await()
        logAudit(
            actor = actor,
            action = "PERSONAL_SHIFT_CODE_DELETED",
            entityType = "shift_dictionaries",
            entityId = codeId,
            previousState = codeId,
            newState = "DELETED",
            summary = "Removed personal custom shift code $codeId"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "shift_dictionaries/$codeId")
        Result.failure(e)
    }
}

fun NurseFlowRepository.observeSupportConfig(): Flow<SupportConfig> = flow {
    val uid = requireUserId()
    val path = "app_config/support"
    emitAll(
        db.collection("app_config").document("support").snapshots()
            .map { snap ->
                snap.toObject(SupportConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: SupportConfig(id = "support")
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    emit(SupportConfig(id = "support"))
                } else {
                    throw error
                }
            }
    )
}

suspend fun NurseFlowRepository.saveSupportConfig(config: SupportConfig, actor: UserProfile): Result<Unit> {
    return try {
        val uid = requireUserId()
        db.collection("app_config").document("support").set(
            mapOf(
                "supportWhatsAppNumber" to config.supportWhatsAppNumber.trim().take(28),
                "supportEmail" to config.supportEmail.trim().take(140),
                "buyMeACoffeeUrl" to config.buyMeACoffeeUrl.trim().take(280),
                "appWebsiteUrl" to config.appWebsiteUrl.trim().take(280),
                "privacyPolicyUrl" to config.privacyPolicyUrl.trim().take(280),
                "termsUrl" to config.termsUrl.trim().take(280),
                "updatedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actor = actor,
            action = "SUPPORT_CONFIG_UPDATED",
            entityType = "app_config",
            entityId = "support",
            previousState = "",
            newState = "Email=${config.supportEmail.isNotBlank()}, WA=${config.supportWhatsAppNumber.isNotBlank()}",
            summary = "Updated NurseFlow support & platform contact settings"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "app_config/support")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.submitSupportFeedback(
    category: SupportFeedbackCategory,
    message: String,
    screenshotHint: String,
    channel: String,
    actor: UserProfile
): Result<Unit> {
    val fbId = "fb_${UUID.randomUUID().toString().take(12)}"
    return try {
        val uid = requireUserId()
        require(message.trim().length >= 3) { "Please describe your suggestion or issue (min 3 characters)." }
        db.collection("support_feedback").document(fbId).set(
            mapOf(
                "userId" to uid,
                "userName" to actor.displayName.ifBlank { "NurseFlow Staff" }.take(95),
                "category" to category.name,
                "message" to message.trim().take(1950),
                "screenshotHint" to screenshotHint.trim().take(280),
                "channel" to channel,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "support_feedback/$fbId")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.requestAccountDeletion(actor: UserProfile): Result<Unit> {
    val uid = actor.userId.ifBlank { requireUserId() }
    return try {
        requireUserId()
        db.collection("users").document(uid).update(
            mapOf(
                "deletionRequested" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actor = actor,
            action = "ACCOUNT_DELETION_REQUESTED",
            entityType = "users",
            entityId = uid,
            previousState = "ACTIVE",
            newState = "DELETION_REQUESTED",
            summary = "${actor.displayName} submitted an account deletion request"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }
}

fun buildPersonalDataJson(
    profile: UserProfile,
    duties: List<DutyEntry>,
    overtime: List<OvertimeRecord>,
    leaveRequests: List<LeaveRequest>,
    reconciliations: List<MonthlyReconciliation>
): String {
    val root = JSONObject()
    root.put(
        "profile",
        JSONObject().apply {
            put("userId", profile.userId)
            put("displayName", profile.displayName)
            put("fullName", profile.fullName)
            put("email", profile.email)
            put("role", profile.role)
            put("operatingMode", profile.operatingMode)
            put("departmentName", profile.departmentName)
            put("hospitalName", profile.hospitalName)
            put("nursingGrade", profile.nursingGrade)
            put("nursingRegNumber", profile.nursingRegNumber)
            put("rosterCycleType", profile.rosterCycleType)
            put("rosterCycleStartDay", profile.rosterCycleStartDay)
        }
    )
    root.put(
        "duties",
        JSONArray().apply {
            duties.filter { it.nurseId == profile.userId }.forEach { d ->
                put(
                    JSONObject().apply {
                        put("date", d.date)
                        put("shiftCode", d.shiftCode)
                        put("shiftType", d.shiftType)
                        put("startTime", d.startTime)
                        put("endTime", d.endTime)
                        put("durationHours", d.durationHours)
                        put("actualStatus", d.actualDutyStatus)
                        put("originalShiftCode", d.originalShiftCode)
                        put("originalRosterRef", d.originalRosterRef)
                        put("notes", d.notes)
                    }
                )
            }
        }
    )
    root.put(
        "overtime",
        JSONArray().apply {
            overtime.filter { it.nurseId == profile.userId }.forEach { o ->
                put(
                    JSONObject().apply {
                        put("date", o.date)
                        put("hours", o.durationHours)
                        put("status", o.status)
                        put("reason", o.reason)
                    }
                )
            }
        }
    )
    root.put(
        "leaveRequests",
        JSONArray().apply {
            leaveRequests.filter { it.nurseId == profile.userId }.forEach { l ->
                put(
                    JSONObject().apply {
                        put("category", l.categoryName)
                        put("startDate", l.startDate)
                        put("endDate", l.endDate)
                        put("days", l.daysRequested)
                        put("status", l.status)
                    }
                )
            }
        }
    )
    root.put("reconciliationCount", reconciliations.count { it.nurseId == profile.userId })
    return root.toString(2)
}
