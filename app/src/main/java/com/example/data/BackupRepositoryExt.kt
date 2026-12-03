package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.domain.CalendarMigrationEngine
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.BackupManifest
import com.example.model.BackupRestoreMode
import com.example.model.CustomDepartment
import com.example.model.CustomLeaveType
import com.example.model.DutyEntry
import com.example.model.LeaveRequest
import com.example.model.MonthlyReconciliation
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.ShiftDictionaryItem
import com.example.model.UserProfile
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

private const val MAX_CLOUD_BACKUP_BYTES = 900_000

fun NurseFlowRepository.observeBackupManifests(uid: String): Flow<List<BackupManifest>> = flow {
    require(uid.isNotBlank())
    emitAll(
        db.collection("users").document(uid).collection("backup_manifests")
            .snapshots()
            .map { snap ->
                snap.toObjects(BackupManifest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAtMillis }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
    )
}

suspend fun NurseFlowRepository.runV1ToV2MigrationIfNeeded(
    profile: UserProfile,
    duties: List<DutyEntry>,
    customShifts: List<ShiftDictionaryItem>,
    customLeaves: List<CustomLeaveType>,
    customDepts: List<CustomDepartment>,
    overtime: List<OvertimeRecord>,
    leaveRequests: List<LeaveRequest>,
    reconciliations: List<MonthlyReconciliation>
): Result<Boolean> {
    if (profile.schemaVersion >= CalendarMigrationEngine.TARGET_SCHEMA_VERSION) {
        return Result.success(false)
    }
    val uid = profile.userId.ifBlank { return Result.success(false) }
    val plan = CalendarMigrationEngine.planV1ToV2Migration(profile, duties)
    if (!plan.needsMigration) return Result.success(false)

    return try {
        // 1. Create and verify pre-migration snapshot BEFORE setting schemaVersion = 2
        val snapResult = createCloudBackupSnapshot(
            label = "Pre-v2 Upgrade Safety Snapshot",
            triggerType = "PRE_MIGRATION",
            pinned = true,
            actor = profile,
            customShifts = customShifts,
            customLeaves = customLeaves,
            customDepts = customDepts,
            duties = duties,
            overtime = overtime,
            leaveRequests = leaveRequests,
            reconciliations = reconciliations
        )
        val manifest = snapResult.getOrElse {
            return Result.failure(IllegalStateException("Pre-migration backup failed; leaving existing v1 records untouched: ${it.message}"))
        }

        // Verify snapshot document exists remotely before touching schemaVersion
        val verifySnap = db.collection("users").document(uid).collection("backups").document(manifest.id).get().await()
        if (!verifySnap.exists()) {
            return Result.failure(IllegalStateException("Pre-migration snapshot verification failed."))
        }

        // 2. Write non-destructive normalized duty_days view without touching existing duty_entries
        plan.dayRecords.chunked(250).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { rec ->
                batch.set(
                    db.collection("users").document(uid).collection("duty_days").document(rec.date),
                    mapOf(
                        "date" to rec.date,
                        "monthKey" to rec.monthKey,
                        "dayStatus" to rec.dayStatus,
                        "shiftCodes" to rec.shiftCodes,
                        "normalizedCode" to rec.normalizedCode,
                        "leaveCode" to rec.leaveCode,
                        "leaveName" to rec.leaveName,
                        "totalHours" to rec.totalHours,
                        "originalSnapshotSummary" to rec.originalSnapshotSummary,
                        "notes" to rec.notes,
                        "personalEdit" to rec.personalEdit,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

        // 3. Upgrade schemaVersion cleanly
        db.collection("users").document(uid).update(
            mapOf(
                "schemaVersion" to CalendarMigrationEngine.TARGET_SCHEMA_VERSION,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/migration")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.createCloudBackupSnapshot(
    label: String,
    triggerType: String,
    pinned: Boolean,
    actor: UserProfile,
    customShifts: List<ShiftDictionaryItem>,
    customLeaves: List<CustomLeaveType>,
    customDepts: List<CustomDepartment>,
    duties: List<DutyEntry>,
    overtime: List<OvertimeRecord>,
    leaveRequests: List<LeaveRequest>,
    reconciliations: List<MonthlyReconciliation>
): Result<BackupManifest> {
    val uid = requireUserId()
    val snapId = if (triggerType == "PRE_MIGRATION") {
        "pre_v2_${System.currentTimeMillis()}"
    } else {
        "bkp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    }
    return try {
        val rawJson = buildBackupEnvelopeJson(
            actor = actor,
            customShifts = customShifts,
            customLeaves = customLeaves,
            customDepts = customDepts,
            duties = duties,
            overtime = overtime,
            leaveRequests = leaveRequests,
            reconciliations = reconciliations
        )
        val compressedBytes = gzipCompress(rawJson.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
        if (encoded.length > MAX_CLOUD_BACKUP_BYTES) {
            return Result.failure(IllegalStateException("Backup payload (${encoded.length / 1024} KB) exceeds Firestore document safety limit; export as local .nfbackup file instead."))
        }
        val sha256 = sha256Hex(rawJson.toByteArray(Charsets.UTF_8))
        val nowMillis = System.currentTimeMillis()

        val countsJson = JSONObject().apply {
            put("duties", duties.count { it.nurseId == uid && !it.deleted })
            put("overtime", overtime.count { it.nurseId == uid && !it.deleted })
            put("customShifts", customShifts.count { it.ownerUid == uid })
            put("customLeaves", customLeaves.size)
            put("customDepartments", customDepts.size)
        }.toString()

        val backupDoc = mapOf(
            "ownerUid" to uid,
            "schemaVersion" to actor.schemaVersion.coerceAtLeast(2L),
            "encoding" to "GZIP_BASE64_JSON",
            "payload" to encoded,
            "checksumSha256" to sha256,
            "createdAtMillis" to nowMillis,
            "createdAt" to FieldValue.serverTimestamp()
        )
        val manifestDoc = mapOf(
            "ownerUid" to uid,
            "label" to label.trim().ifBlank { "NurseFlow Backup" }.take(90),
            "triggerType" to triggerType,
            "pinned" to pinned,
            "schemaVersion" to actor.schemaVersion.coerceAtLeast(2L),
            "recordCountsJson" to countsJson,
            "checksumSha256" to sha256,
            "byteSize" to encoded.length.toLong(),
            "encrypted" to false,
            "createdAtMillis" to nowMillis,
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("users").document(uid).collection("backups").document(snapId).set(backupDoc).await()
        db.collection("users").document(uid).collection("backup_manifests").document(snapId).set(manifestDoc).await()

        db.collection("users").document(uid).update(
            mapOf(
                "lastBackupAtMillis" to nowMillis,
                "lastBackupStatus" to "Success (${duties.count { it.nurseId == uid && !it.deleted }} duties)",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        pruneOldBackups(uid)

        val manifest = BackupManifest(
            id = snapId,
            ownerUid = uid,
            label = label.trim().ifBlank { "NurseFlow Backup" },
            triggerType = triggerType,
            pinned = pinned,
            schemaVersion = actor.schemaVersion.coerceAtLeast(2L),
            recordCountsJson = countsJson,
            checksumSha256 = sha256,
            byteSize = encoded.length.toLong(),
            encrypted = false,
            createdAtMillis = nowMillis
        )
        Result.success(manifest)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        runCatching {
            db.collection("users").document(uid).update(
                mapOf(
                    "lastBackupStatus" to "Failed: ${e.message?.take(80) ?: "Unknown error"}",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/backups/$snapId")
        Result.failure(e)
    }
}

private suspend fun NurseFlowRepository.pruneOldBackups(uid: String) {
    val snap = db.collection("users").document(uid).collection("backup_manifests").get().await()
    val all = snap.toObjects(BackupManifest::class.java)
    val unpinned = all.filter { !it.pinned && it.triggerType != "PRE_MIGRATION" }
        .sortedByDescending { it.createdAtMillis }
    val pinned = all.filter { it.pinned && it.triggerType != "PRE_MIGRATION" }
        .sortedByDescending { it.createdAtMillis }

    val toDelete = unpinned.drop(10) + pinned.drop(5)
    toDelete.forEach { m ->
        runCatching {
            db.collection("users").document(uid).collection("backup_manifests").document(m.id).delete().await()
            db.collection("users").document(uid).collection("backups").document(m.id).delete().await()
        }
    }
}

suspend fun NurseFlowRepository.togglePinBackup(snapshotId: String, pinned: Boolean): Result<Unit> {
    val uid = requireUserId()
    return try {
        db.collection("users").document(uid).collection("backup_manifests").document(snapshotId)
            .update("pinned", pinned).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.deleteBackupSnapshot(snapshotId: String): Result<Unit> {
    val uid = requireUserId()
    return try {
        db.collection("users").document(uid).collection("backup_manifests").document(snapshotId).delete().await()
        db.collection("users").document(uid).collection("backups").document(snapshotId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.restoreCloudBackup(
    snapshotId: String,
    mode: BackupRestoreMode,
    actor: UserProfile,
    currentDuties: List<DutyEntry>
): Result<String> {
    val uid = requireUserId()
    return try {
        val snap = db.collection("users").document(uid).collection("backups").document(snapshotId).get().await()
        if (!snap.exists()) {
            return Result.failure(IllegalStateException("Backup snapshot payload no longer exists."))
        }
        val encoded = snap.getString("payload") ?: return Result.failure(IllegalStateException("Backup payload missing."))
        val expectedSha = snap.getString("checksumSha256").orEmpty()
        val jsonBytes = gzipDecompress(Base64.decode(encoded, Base64.NO_WRAP))
        val actualSha = sha256Hex(jsonBytes)
        if (expectedSha.isNotBlank() && !expectedSha.equals(actualSha, ignoreCase = true)) {
            return Result.failure(IllegalStateException("Backup checksum verification failed; restore aborted cleanly."))
        }
        restoreFromBackupJson(
            rawJson = String(jsonBytes, Charsets.UTF_8),
            mode = mode,
            actor = actor,
            currentDuties = currentDuties
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/backups/$snapshotId")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.restoreFromBackupJson(
    rawJson: String,
    mode: BackupRestoreMode,
    actor: UserProfile,
    currentDuties: List<DutyEntry>
): Result<String> {
    val uid = requireUserId()
    return try {
        val root = JSONObject(rawJson)
        val profileObj = root.optJSONObject("profile")
        val dutiesArr = root.optJSONArray("duties") ?: JSONArray()
        val leavesArr = root.optJSONArray("customLeaves") ?: JSONArray()
        val deptsArr = root.optJSONArray("customDepartments") ?: JSONArray()
        val shiftsArr = root.optJSONArray("customShifts") ?: JSONArray()

        if (profileObj != null) {
            val prefs = mutableMapOf<String, Any>(
                "customColorPaletteJson" to profileObj.optString("customColorPaletteJson", actor.customColorPaletteJson),
                "defaultStartTime" to profileObj.optString("defaultStartTime", actor.defaultStartTime),
                "defaultEndTime" to profileObj.optString("defaultEndTime", actor.defaultEndTime),
                "hapticsEnabled" to profileObj.optBoolean("hapticsEnabled", actor.hapticsEnabled),
                "quietHoursEnabled" to profileObj.optBoolean("quietHoursEnabled", actor.quietHoursEnabled),
                "quietHoursStart" to profileObj.optString("quietHoursStart", actor.quietHoursStart),
                "quietHoursEnd" to profileObj.optString("quietHoursEnd", actor.quietHoursEnd),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(prefs).await()
        }

        val restoredIds = mutableSetOf<String>()
        for (i in 0 until dutiesArr.length()) {
            val obj = dutiesArr.getJSONObject(i)
            val id = obj.optString("id").ifBlank { "duty_bkp_${UUID.randomUUID().toString().take(8)}" }
            val isTombstone = obj.optBoolean("deleted", false)
            restoredIds.add(id)

            val docRef = db.collection("duty_entries").document(id)
            val existingSnap = docRef.get().await()
            val combinedArr = obj.optJSONArray("combinedShiftCodes") ?: JSONArray()
            val combinedList = List(combinedArr.length()) { idx -> combinedArr.getString(idx) }

            if (existingSnap.exists()) {
                // Respect immutability rules: never mutate original* baseline fields
                val upd = mapOf(
                    "date" to obj.optString("date"),
                    "monthKey" to obj.optString("monthKey"),
                    "shiftCode" to obj.optString("shiftCode"),
                    "shiftType" to obj.optString("shiftType"),
                    "combinedShiftCodes" to combinedList,
                    "dayStatus" to obj.optString("dayStatus", "WORKING"),
                    "customLeaveCode" to obj.optString("customLeaveCode", ""),
                    "startTime" to obj.optString("startTime"),
                    "endTime" to obj.optString("endTime"),
                    "durationHours" to obj.optDouble("durationHours", 0.0),
                    "notes" to obj.optString("notes", ""),
                    "deleted" to isTombstone,
                    "lastChangedSummary" to "Restored via Backup (${mode.name})",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(upd).await()
            } else if (!isTombstone) {
                val payload = mapOf(
                    "rosterId" to obj.optString("rosterId", "personal_backup"),
                    "nurseId" to uid,
                    "nurseName" to actor.displayName.ifBlank { "Nurse" },
                    "departmentId" to obj.optString("departmentId", actor.departmentId.ifBlank { "std_other" }),
                    "departmentName" to obj.optString("departmentName", actor.departmentName.ifBlank { "Personal" }),
                    "date" to obj.optString("date"),
                    "monthKey" to obj.optString("monthKey"),
                    "shiftCode" to obj.optString("shiftCode", "M"),
                    "shiftType" to obj.optString("shiftType", "MORNING"),
                    "combinedShiftCodes" to combinedList,
                    "dayStatus" to obj.optString("dayStatus", "WORKING"),
                    "customLeaveCode" to obj.optString("customLeaveCode", ""),
                    "startTime" to obj.optString("startTime", "07:00"),
                    "endTime" to obj.optString("endTime", "13:00"),
                    "durationHours" to obj.optDouble("durationHours", 6.0),
                    "confirmationStatus" to obj.optString("confirmationStatus", "CONFIRMED"),
                    "actualDutyStatus" to obj.optString("actualDutyStatus", "PLANNED"),
                    "isPersonalEdit" to true,
                    "deleted" to false,
                    "originalShiftCode" to obj.optString("originalShiftCode", obj.optString("shiftCode", "M")),
                    "originalShiftType" to obj.optString("originalShiftType", obj.optString("shiftType", "MORNING")),
                    "originalStartTime" to obj.optString("originalStartTime", obj.optString("startTime", "07:00")),
                    "originalEndTime" to obj.optString("originalEndTime", obj.optString("endTime", "13:00")),
                    "originalRosterRef" to obj.optString("originalRosterRef", "Restored Backup"),
                    "extractionConfidence" to 1.0,
                    "sourceCellHint" to "Backup Restore",
                    "notes" to obj.optString("notes", ""),
                    "changeHistoryCount" to obj.optLong("changeHistoryCount", 0L),
                    "lastChangedSummary" to "Restored from snapshot",
                    "published" to (actor.operatingModeEnum == OperatingMode.PERSONAL),
                    "uploadedByUid" to uid,
                    "reviewerUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
        }

        if (mode == BackupRestoreMode.REPLACE) {
            currentDuties.filter { it.nurseId == uid && !it.deleted && it.id !in restoredIds }.forEach { orphan ->
                if (orphan.isPersonalEdit && orphan.uploadedByUid == uid) {
                    db.collection("duty_entries").document(orphan.id).delete().await()
                } else {
                    db.collection("duty_entries").document(orphan.id).update(
                        mapOf("deleted" to true, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
        }

        for (i in 0 until leavesArr.length()) {
            val obj = leavesArr.getJSONObject(i)
            val id = obj.optString("id").ifBlank { "leave_${i}" }
            db.collection("users").document(uid).collection("custom_leaves").document(id).set(
                mapOf(
                    "ownerUid" to uid,
                    "shortCode" to obj.optString("shortCode"),
                    "name" to obj.optString("name"),
                    "colorHex" to obj.optString("colorHex", "#166534"),
                    "description" to obj.optString("description", ""),
                    "affectsLeaveBalance" to obj.optBoolean("affectsLeaveBalance", false),
                    "requiresOrgApproval" to obj.optBoolean("requiresOrgApproval", false),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }

        for (i in 0 until deptsArr.length()) {
            val obj = deptsArr.getJSONObject(i)
            val id = obj.optString("id").ifBlank { "cdept_$i" }
            db.collection("users").document(uid).collection("custom_departments").document(id).set(
                mapOf(
                    "ownerUid" to uid,
                    "name" to obj.optString("name"),
                    "code" to obj.optString("code"),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }

        for (i in 0 until shiftsArr.length()) {
            val obj = shiftsArr.getJSONObject(i)
            val id = obj.optString("id").ifBlank { continue }
            db.collection("shift_dictionaries").document(id).set(
                mapOf(
                    "code" to obj.optString("code"),
                    "label" to obj.optString("label"),
                    "category" to obj.optString("category", "MORNING"),
                    "startTime" to obj.optString("startTime", "07:00"),
                    "endTime" to obj.optString("endTime", "13:00"),
                    "durationHours" to obj.optDouble("durationHours", 6.0),
                    "crossesMidnight" to obj.optBoolean("crossesMidnight", false),
                    "allowMultiplePerDay" to obj.optBoolean("allowMultiplePerDay", true),
                    "colorHex" to obj.optString("colorHex", ""),
                    "ownerUid" to uid,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }

        logAudit(
            actor = actor,
            action = "BACKUP_RESTORED",
            entityType = "backups",
            entityId = uid,
            previousState = mode.name,
            newState = "Restored ${dutiesArr.length()} duty entries",
            summary = "Restored NurseFlow backup (${mode.label})"
        )
        Result.success("Restored ${dutiesArr.length()} duties, ${leavesArr.length()} custom leaves, and preferences.")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun buildBackupEnvelopeJson(
    actor: UserProfile,
    customShifts: List<ShiftDictionaryItem>,
    customLeaves: List<CustomLeaveType>,
    customDepts: List<CustomDepartment>,
    duties: List<DutyEntry>,
    overtime: List<OvertimeRecord>,
    leaveRequests: List<LeaveRequest>,
    reconciliations: List<MonthlyReconciliation>
): String {
    val uid = actor.userId
    val root = JSONObject()
    root.put("backupFormatVersion", 2)
    root.put("exportedAtMillis", System.currentTimeMillis())
    root.put(
        "profile",
        JSONObject().apply {
            put("userId", uid)
            put("displayName", actor.displayName)
            put("operatingMode", actor.operatingMode)
            put("schemaVersion", actor.schemaVersion)
            put("customColorPaletteJson", actor.customColorPaletteJson)
            put("defaultStartTime", actor.defaultStartTime)
            put("defaultEndTime", actor.defaultEndTime)
            put("hapticsEnabled", actor.hapticsEnabled)
            put("quietHoursEnabled", actor.quietHoursEnabled)
            put("quietHoursStart", actor.quietHoursStart)
            put("quietHoursEnd", actor.quietHoursEnd)
        }
    )
    root.put(
        "duties",
        JSONArray().apply {
            duties.filter { it.nurseId == uid }.forEach { d ->
                put(
                    JSONObject().apply {
                        put("id", d.id)
                        put("rosterId", d.rosterId)
                        put("departmentId", d.departmentId)
                        put("departmentName", d.departmentName)
                        put("date", d.date)
                        put("monthKey", d.monthKey)
                        put("shiftCode", d.shiftCode)
                        put("shiftType", d.shiftType)
                        put("combinedShiftCodes", JSONArray(d.combinedShiftCodes))
                        put("dayStatus", d.dayStatus)
                        put("customLeaveCode", d.customLeaveCode)
                        put("startTime", d.startTime)
                        put("endTime", d.endTime)
                        put("durationHours", d.durationHours)
                        put("confirmationStatus", d.confirmationStatus)
                        put("actualDutyStatus", d.actualDutyStatus)
                        put("originalShiftCode", d.originalShiftCode)
                        put("originalShiftType", d.originalShiftType)
                        put("originalStartTime", d.originalStartTime)
                        put("originalEndTime", d.originalEndTime)
                        put("originalRosterRef", d.originalRosterRef)
                        put("notes", d.notes)
                        put("changeHistoryCount", d.changeHistoryCount)
                        put("deleted", d.deleted)
                    }
                )
            }
        }
    )
    root.put(
        "customShifts",
        JSONArray().apply {
            customShifts.filter { it.ownerUid == uid }.forEach { s ->
                put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("code", s.code)
                        put("label", s.label)
                        put("category", s.category)
                        put("startTime", s.startTime)
                        put("endTime", s.endTime)
                        put("durationHours", s.durationHours)
                        put("crossesMidnight", s.crossesMidnight)
                        put("allowMultiplePerDay", s.allowMultiplePerDay)
                        put("colorHex", s.colorHex)
                    }
                )
            }
        }
    )
    root.put(
        "customLeaves",
        JSONArray().apply {
            customLeaves.forEach { l ->
                put(
                    JSONObject().apply {
                        put("id", l.id)
                        put("shortCode", l.shortCode)
                        put("name", l.name)
                        put("colorHex", l.colorHex)
                        put("description", l.description)
                        put("affectsLeaveBalance", l.affectsLeaveBalance)
                        put("requiresOrgApproval", l.requiresOrgApproval)
                    }
                )
            }
        }
    )
    root.put(
        "customDepartments",
        JSONArray().apply {
            customDepts.forEach { d ->
                put(
                    JSONObject().apply {
                        put("id", d.id)
                        put("name", d.name)
                        put("code", d.code)
                    }
                )
            }
        }
    )
    root.put(
        "overtime",
        JSONArray().apply {
            overtime.filter { it.nurseId == uid && !it.deleted }.forEach { o ->
                put(
                    JSONObject().apply {
                        put("id", o.id)
                        put("date", o.date)
                        put("departmentName", o.departmentName)
                        put("hours", o.durationHours)
                        put("status", o.status)
                        put("reason", o.reason)
                    }
                )
            }
        }
    )
    root.put("leaveRequestsCount", leaveRequests.count { it.nurseId == uid })
    root.put("reconciliationCount", reconciliations.count { it.nurseId == uid })
    return root.toString()
}

fun createLocalNfBackupFile(context: Context, backupJson: String): Uri {
    val dir = File(context.cacheDir, "backups").apply { mkdirs() }
    val outFile = File(dir, "nurseflow_backup_${System.currentTimeMillis()}.nfbackup")
    outFile.writeText(backupJson)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
}

private fun gzipCompress(input: ByteArray): ByteArray {
    val bos = ByteArrayOutputStream()
    GZIPOutputStream(bos).use { it.write(input) }
    return bos.toByteArray()
}

private fun gzipDecompress(input: ByteArray): ByteArray {
    return GZIPInputStream(ByteArrayInputStream(input)).use { it.readBytes() }
}

private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
}
