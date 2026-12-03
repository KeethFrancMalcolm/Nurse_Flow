package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ActualDutyStatus
import com.example.model.ConfirmationStatus
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.ExchangeStatus
import com.example.model.OperatingMode
import com.example.model.QuickDutyOperation
import com.example.model.ShiftType
import com.example.model.UndoableDutyAction
import com.example.model.UserProfile
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

suspend fun NurseFlowRepository.createQuickDuty(
    date: String,
    shiftCode: String,
    shiftType: ShiftType,
    startTime: String,
    endTime: String,
    durationHours: Double,
    department: Department,
    actualStatus: ActualDutyStatus,
    notes: String,
    sourceLabel: String,
    actor: UserProfile
): Result<DutyEntry> {
    val dutyId = "duty_${UUID.randomUUID().toString().take(12)}"
    return try {
        val uid = requireUserId()
        val monthKey = date.take(7)
        val nurseName = actor.preferredName.ifBlank { actor.displayName }.ifBlank { "Nurse" }
        val payload = mapOf(
            "rosterId" to "personal_quick_$monthKey",
            "nurseId" to uid,
            "nurseName" to nurseName.take(95),
            "departmentId" to department.id.ifBlank { actor.departmentId.ifBlank { "std_other" } },
            "departmentName" to department.name.ifBlank { actor.departmentName.ifBlank { if (actor.operatingModeEnum == OperatingMode.PERSONAL) "Personal" else "Unit" } },
            "date" to date,
            "monthKey" to monthKey,
            "shiftCode" to shiftCode.take(18),
            "shiftType" to shiftType.name,
            "startTime" to startTime.take(8),
            "endTime" to endTime.take(8),
            "durationHours" to durationHours.coerceIn(0.0, 24.0),
            "confirmationStatus" to ConfirmationStatus.CONFIRMED.name,
            "actualDutyStatus" to actualStatus.name,
            "isPersonalEdit" to true,
            "originalShiftCode" to shiftCode.take(18),
            "originalShiftType" to shiftType.name,
            "originalStartTime" to startTime.take(8),
            "originalEndTime" to endTime.take(8),
            "originalRosterRef" to sourceLabel.take(180),
            "extractionConfidence" to 1.0,
            "sourceCellHint" to sourceLabel.take(140),
            "notes" to notes.take(450),
            "changeHistoryCount" to 0L,
            "lastChangedSummary" to "",
            "published" to (actor.operatingModeEnum == OperatingMode.PERSONAL),
            "uploadedByUid" to uid,
            "reviewerUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("duty_entries").document(dutyId).set(payload).await()
        logAudit(
            actor = actor,
            action = "QUICK_DUTY_CREATED",
            entityType = "duty_entries",
            entityId = dutyId,
            previousState = "NONE",
            newState = "$date ${shiftType.displayLabel} ($shiftCode)",
            summary = "Added $date ${shiftType.displayLabel} via $sourceLabel"
        )
        val created = DutyEntry(
            id = dutyId,
            rosterId = "personal_quick_$monthKey",
            nurseId = uid,
            nurseName = nurseName,
            departmentId = department.id.ifBlank { actor.departmentId.ifBlank { "std_other" } },
            departmentName = department.name.ifBlank { actor.departmentName.ifBlank { if (actor.operatingModeEnum == OperatingMode.PERSONAL) "Personal" else "Unit" } },
            date = date,
            monthKey = monthKey,
            shiftCode = shiftCode,
            shiftType = shiftType.name,
            startTime = startTime,
            endTime = endTime,
            durationHours = durationHours,
            confirmationStatus = ConfirmationStatus.CONFIRMED.name,
            actualDutyStatus = actualStatus.name,
            isPersonalEdit = true,
            originalShiftCode = shiftCode,
            originalShiftType = shiftType.name,
            originalStartTime = startTime,
            originalEndTime = endTime,
            originalRosterRef = sourceLabel,
            notes = notes,
            published = actor.operatingModeEnum == OperatingMode.PERSONAL,
            uploadedByUid = uid,
            reviewerUids = listOf(uid)
        )
        Result.success(created)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "duty_entries/$dutyId")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.applyQuickDutyChange(
    duty: DutyEntry,
    newDate: String,
    newShiftCode: String,
    newShiftType: ShiftType,
    newStartTime: String,
    newEndTime: String,
    newDurationHours: Double,
    isCompletedActual: Boolean,
    reason: String,
    supervisorUid: String,
    actor: UserProfile
): Result<UndoableDutyAction> {
    return try {
        val uid = requireUserId()
        val requiresApproval = actor.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL &&
            !duty.isPersonalEdit &&
            duty.nurseId == uid &&
            (newDate != duty.date || newShiftCode != duty.shiftCode || newShiftType != duty.shiftTypeEnum)

        val actualStatus = when {
            isCompletedActual -> ActualDutyStatus.COMPLETED
            requiresApproval -> ActualDutyStatus.PENDING_APPROVAL
            else -> ActualDutyStatus.PLANNED
        }
        val confirmStatus = if (requiresApproval) ConfirmationStatus.PENDING_CHANGE else ConfirmationStatus.CHANGED
        val summary = buildString {
            append("${duty.date} ${duty.shiftCode} -> $newDate $newShiftCode (${actualStatus.label})")
            if (reason.isNotBlank()) append(" | ${reason.trim()}")
        }.take(280)

        // CRITICAL: Never mutate originalShiftCode, originalShiftType, originalStartTime, originalEndTime, or originalRosterRef!
        val updates = mutableMapOf<String, Any>(
            "date" to newDate,
            "monthKey" to newDate.take(7),
            "shiftCode" to newShiftCode.take(18),
            "shiftType" to newShiftType.name,
            "startTime" to newStartTime.take(8),
            "endTime" to newEndTime.take(8),
            "durationHours" to newDurationHours.coerceIn(0.0, 24.0),
            "confirmationStatus" to confirmStatus.name,
            "actualDutyStatus" to actualStatus.name,
            "changeHistoryCount" to (duty.changeHistoryCount + 1L),
            "lastChangedSummary" to summary,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (reason.isNotBlank()) {
            val combinedNote = if (duty.notes.isBlank()) reason.trim() else "${duty.notes} • ${reason.trim()}"
            updates["notes"] = combinedNote.take(480)
        }
        db.collection("duty_entries").document(duty.id).update(updates).await()

        if (requiresApproval) {
            val exchangeId = "ex_${UUID.randomUUID().toString().take(12)}"
            val participants = listOfNotNull(uid, supervisorUid.takeIf { it.isNotBlank() }).distinct()
            db.collection("shift_exchanges").document(exchangeId).set(
                mapOf(
                    "requesterId" to uid,
                    "requesterName" to actor.displayName.ifBlank { duty.nurseName },
                    "targetNurseId" to "",
                    "targetNurseName" to "",
                    "departmentId" to duty.departmentId,
                    "departmentName" to duty.departmentName,
                    "originalDutyId" to duty.id,
                    "originalDate" to duty.date,
                    "originalShiftType" to duty.shiftType,
                    "originalShiftLabel" to "${duty.shiftTypeEnum.displayLabel} (${duty.startTime}-${duty.endTime})",
                    "proposedDate" to newDate,
                    "proposedShiftType" to newShiftType.name,
                    "proposedShiftLabel" to "${newShiftType.displayLabel} ($newStartTime-$newEndTime)",
                    "reason" to reason.trim().ifBlank { "Quick calendar duty change" }.take(480),
                    "status" to ExchangeStatus.PENDING_SUPERVISOR.name,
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
        }

        logAudit(
            actor = actor,
            action = if (isCompletedActual) "ACTUAL_DUTY_UPDATED" else "QUICK_DUTY_CHANGED",
            entityType = "duty_entries",
            entityId = duty.id,
            previousState = "${duty.date} ${duty.shiftCode} (${duty.shiftType})",
            newState = "$newDate $newShiftCode (${actualStatus.name})",
            summary = summary
        )

        val undoAction = UndoableDutyAction(
            id = UUID.randomUUID().toString().take(8),
            summary = "Updated ${duty.date} ${duty.shiftCode} -> $newDate $newShiftCode",
            operation = if (newDate != duty.date) QuickDutyOperation.MOVE else QuickDutyOperation.CHANGE,
            affectedDutyId = duty.id,
            previousDuty = duty
        )
        Result.success(undoAction)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "duty_entries/${duty.id}")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.updateDutyNoteOrStatus(
    duty: DutyEntry,
    notes: String,
    actualStatus: ActualDutyStatus,
    actor: UserProfile
): Result<UndoableDutyAction> {
    return try {
        requireUserId()
        val summary = "Marked ${duty.date} ${duty.shiftCode} as ${actualStatus.label}"
        db.collection("duty_entries").document(duty.id).update(
            mapOf(
                "notes" to notes.trim().take(480),
                "actualDutyStatus" to actualStatus.name,
                "confirmationStatus" to ConfirmationStatus.CONFIRMED.name,
                "changeHistoryCount" to (duty.changeHistoryCount + 1L),
                "lastChangedSummary" to summary,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actor = actor,
            action = "DUTY_STATUS_UPDATED",
            entityType = "duty_entries",
            entityId = duty.id,
            previousState = duty.actualDutyStatus,
            newState = actualStatus.name,
            summary = summary
        )
        Result.success(
            UndoableDutyAction(
                id = UUID.randomUUID().toString().take(8),
                summary = summary,
                operation = QuickDutyOperation.COMPLETE,
                affectedDutyId = duty.id,
                previousDuty = duty
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "duty_entries/${duty.id}")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.deletePlannedPersonalDuty(
    duty: DutyEntry,
    actor: UserProfile
): Result<UndoableDutyAction> {
    return try {
        requireUserId()
        db.collection("duty_entries").document(duty.id).delete().await()
        logAudit(
            actor = actor,
            action = "QUICK_DUTY_REMOVED",
            entityType = "duty_entries",
            entityId = duty.id,
            previousState = "${duty.date} ${duty.shiftCode}",
            newState = "DELETED",
            summary = "Removed planned duty ${duty.date} (${duty.shiftCode})"
        )
        Result.success(
            UndoableDutyAction(
                id = UUID.randomUUID().toString().take(8),
                summary = "Removed ${duty.date} ${duty.shiftCode}",
                operation = QuickDutyOperation.REMOVE,
                affectedDutyId = duty.id,
                previousDuty = duty
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "duty_entries/${duty.id}")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.undoQuickDutyAction(
    action: UndoableDutyAction,
    actor: UserProfile
): Result<Unit> {
    return try {
        val uid = requireUserId()
        when (action.operation) {
            QuickDutyOperation.ADD, QuickDutyOperation.DUPLICATE -> {
                val createdId = action.createdDutyId ?: action.affectedDutyId
                db.collection("duty_entries").document(createdId).delete().await()
                logAudit(
                    actor = actor,
                    action = "UNDO_QUICK_CHANGE",
                    entityType = "duty_entries",
                    entityId = createdId,
                    previousState = action.summary,
                    newState = "REVERTED_DELETE",
                    summary = "Undid quick duty addition: ${action.summary}"
                )
            }
            QuickDutyOperation.REMOVE -> {
                val prev = action.previousDuty
                if (prev != null) {
                    db.collection("duty_entries").document(prev.id).set(
                        mapOf(
                            "rosterId" to prev.rosterId.ifBlank { "personal_quick_${prev.monthKey}" },
                            "nurseId" to uid,
                            "nurseName" to prev.nurseName.ifBlank { actor.displayName },
                            "departmentId" to prev.departmentId.ifBlank { "std_other" },
                            "departmentName" to prev.departmentName.ifBlank { if (actor.operatingModeEnum == OperatingMode.PERSONAL) "Personal" else "Unit" },
                            "date" to prev.date,
                            "monthKey" to prev.monthKey,
                            "shiftCode" to prev.shiftCode,
                            "shiftType" to prev.shiftType,
                            "startTime" to prev.startTime,
                            "endTime" to prev.endTime,
                            "durationHours" to prev.durationHours,
                            "confirmationStatus" to prev.confirmationStatus,
                            "actualDutyStatus" to prev.actualDutyStatus,
                            "isPersonalEdit" to true,
                            "originalShiftCode" to prev.originalShiftCode.ifBlank { prev.shiftCode },
                            "originalShiftType" to prev.originalShiftType.ifBlank { prev.shiftType },
                            "originalStartTime" to prev.originalStartTime,
                            "originalEndTime" to prev.originalEndTime,
                            "originalRosterRef" to prev.originalRosterRef,
                            "extractionConfidence" to 1.0,
                            "sourceCellHint" to prev.sourceCellHint,
                            "notes" to prev.notes,
                            "changeHistoryCount" to (prev.changeHistoryCount + 1L),
                            "lastChangedSummary" to "Restored via Undo",
                            "published" to prev.published,
                            "uploadedByUid" to uid,
                            "reviewerUids" to listOf(uid),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    logAudit(
                        actor = actor,
                        action = "UNDO_QUICK_CHANGE",
                        entityType = "duty_entries",
                        entityId = prev.id,
                        previousState = "DELETED",
                        newState = "${prev.date} ${prev.shiftCode}",
                        summary = "Restored removed duty via Undo: ${prev.date} ${prev.shiftCode}"
                    )
                }
            }
            else -> {
                val prev = action.previousDuty
                if (prev != null) {
                    db.collection("duty_entries").document(prev.id).update(
                        mapOf(
                            "date" to prev.date,
                            "monthKey" to prev.monthKey,
                            "shiftCode" to prev.shiftCode,
                            "shiftType" to prev.shiftType,
                            "startTime" to prev.startTime,
                            "endTime" to prev.endTime,
                            "durationHours" to prev.durationHours,
                            "confirmationStatus" to prev.confirmationStatus,
                            "actualDutyStatus" to prev.actualDutyStatus,
                            "notes" to prev.notes,
                            "changeHistoryCount" to (prev.changeHistoryCount + 2L),
                            "lastChangedSummary" to "Reverted via Undo to ${prev.date} ${prev.shiftCode}",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    logAudit(
                        actor = actor,
                        action = "UNDO_QUICK_CHANGE",
                        entityType = "duty_entries",
                        entityId = prev.id,
                        previousState = action.summary,
                        newState = "${prev.date} ${prev.shiftCode}",
                        summary = "Undid duty change (history preserved): ${action.summary}"
                    )
                }
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "duty_entries/${action.affectedDutyId}")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.paintDateCell(
    date: String,
    brushCode: String,
    existingDutiesOnDate: List<DutyEntry>,
    customShifts: List<com.example.model.ShiftDictionaryItem>,
    customLeaves: List<com.example.model.CustomLeaveType>,
    actor: UserProfile
): Result<UndoableDutyAction> {
    val uid = requireUserId()
    val cleanBrush = brushCode.trim().uppercase()
    val primaryExisting = existingDutiesOnDate.firstOrNull { !it.deleted }
    val nurseName = actor.preferredName.ifBlank { actor.displayName }.ifBlank { "Nurse" }
    val monthKey = date.take(7)
    val deptId = actor.departmentId.ifBlank { "std_other" }
    val deptName = actor.departmentName.ifBlank { if (actor.operatingModeEnum == OperatingMode.PERSONAL) "Personal" else "Unit" }

    return try {
        val normalized = com.example.domain.ShiftCombinationEngine.combineWithExisting(
            existingEntry = primaryExisting,
            paintedCode = cleanBrush,
            customShifts = customShifts,
            customLeaves = customLeaves
        )

        val customLeave = customLeaves.firstOrNull { it.shortCode.equals(cleanBrush, ignoreCase = true) }
        val newShiftCode: String
        val newShiftType: ShiftType
        val newCombined: List<String>
        val newDayStatus: com.example.model.DayStatus
        val newStart: String
        val newEnd: String
        val newHours: Double
        val newLeaveCode: String
        val newColorHex: String

        if (normalized != null) {
            newShiftCode = normalized.displayCode
            newShiftType = normalized.primaryShiftType
            newCombined = normalized.componentCodes
            newDayStatus = com.example.model.DayStatus.WORKING
            newStart = normalized.startTime
            newEnd = normalized.endTime
            newHours = normalized.durationHours
            newLeaveCode = ""
            newColorHex = customShifts.firstOrNull { it.code.equals(cleanBrush, ignoreCase = true) }?.colorHex.orEmpty()
        } else {
            newCombined = emptyList()
            newLeaveCode = if (customLeave != null) customLeave.shortCode else if (cleanBrush in setOf("AL", "CL", "SL", "LL", "OL")) cleanBrush else ""
            newColorHex = customLeave?.colorHex.orEmpty()
            newShiftType = when {
                cleanBrush == "OFF" -> ShiftType.DAY_OFF
                cleanBrush == "PH" -> ShiftType.PUBLIC_HOLIDAY
                cleanBrush == "AL" -> ShiftType.ANNUAL_LEAVE
                cleanBrush == "CL" -> ShiftType.CASUAL_LEAVE
                cleanBrush == "SL" -> ShiftType.SICK_LEAVE
                cleanBrush == "LL" -> ShiftType.LIEU_LEAVE
                else -> ShiftType.OTHER_LEAVE
            }
            newShiftCode = cleanBrush
            newDayStatus = when (cleanBrush) {
                "OFF" -> com.example.model.DayStatus.DAY_OFF
                "PH" -> com.example.model.DayStatus.PUBLIC_HOLIDAY
                else -> com.example.model.DayStatus.WORKING
            }
            newStart = newShiftType.defaultStart
            newEnd = newShiftType.defaultEnd
            newHours = newShiftType.defaultHours
        }

        if (primaryExisting == null) {
            val dutyId = "duty_${UUID.randomUUID().toString().take(12)}"
            val payload = mapOf(
                "rosterId" to "personal_paint_$monthKey",
                "nurseId" to uid,
                "nurseName" to nurseName.take(95),
                "departmentId" to deptId,
                "departmentName" to deptName,
                "date" to date,
                "monthKey" to monthKey,
                "shiftCode" to newShiftCode.take(22),
                "shiftType" to newShiftType.name,
                "combinedShiftCodes" to newCombined,
                "dayStatus" to newDayStatus.name,
                "customLeaveCode" to newLeaveCode,
                "customColorHex" to newColorHex,
                "startTime" to newStart,
                "endTime" to newEnd,
                "durationHours" to newHours,
                "confirmationStatus" to ConfirmationStatus.CONFIRMED.name,
                "actualDutyStatus" to ActualDutyStatus.PLANNED.name,
                "isPersonalEdit" to true,
                "deleted" to false,
                "originalShiftCode" to newShiftCode.take(22),
                "originalShiftType" to newShiftType.name,
                "originalStartTime" to newStart,
                "originalEndTime" to newEnd,
                "originalRosterRef" to "Paint Mode",
                "extractionConfidence" to 1.0,
                "sourceCellHint" to "Paint Mode",
                "notes" to if (customLeave != null) customLeave.name else "",
                "changeHistoryCount" to 0L,
                "lastChangedSummary" to "",
                "published" to (actor.operatingModeEnum == OperatingMode.PERSONAL),
                "uploadedByUid" to uid,
                "reviewerUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("duty_entries").document(dutyId).set(payload).await()
            val created = DutyEntry(
                id = dutyId,
                rosterId = "personal_paint_$monthKey",
                nurseId = uid,
                nurseName = nurseName,
                departmentId = deptId,
                departmentName = deptName,
                date = date,
                monthKey = monthKey,
                shiftCode = newShiftCode,
                shiftType = newShiftType.name,
                combinedShiftCodes = newCombined,
                dayStatus = newDayStatus.name,
                customLeaveCode = newLeaveCode,
                customColorHex = newColorHex,
                startTime = newStart,
                endTime = newEnd,
                durationHours = newHours,
                confirmationStatus = ConfirmationStatus.CONFIRMED.name,
                actualDutyStatus = ActualDutyStatus.PLANNED.name,
                isPersonalEdit = true,
                originalShiftCode = newShiftCode,
                originalShiftType = newShiftType.name,
                originalStartTime = newStart,
                originalEndTime = newEnd,
                originalRosterRef = "Paint Mode",
                published = actor.operatingModeEnum == OperatingMode.PERSONAL,
                uploadedByUid = uid,
                reviewerUids = listOf(uid)
            )
            Result.success(
                UndoableDutyAction(
                    id = UUID.randomUUID().toString().take(8),
                    summary = "Painted $date -> $newShiftCode",
                    operation = QuickDutyOperation.PAINT,
                    affectedDutyId = dutyId,
                    previousDuty = null,
                    createdDutyId = dutyId,
                    newDutyState = created
                )
            )
        } else {
            val summary = "$date ${primaryExisting.shiftCode} -> $newShiftCode (Paint Mode)"
            db.collection("duty_entries").document(primaryExisting.id).update(
                mapOf(
                    "shiftCode" to newShiftCode.take(22),
                    "shiftType" to newShiftType.name,
                    "combinedShiftCodes" to newCombined,
                    "dayStatus" to newDayStatus.name,
                    "customLeaveCode" to newLeaveCode,
                    "customColorHex" to newColorHex,
                    "startTime" to newStart,
                    "endTime" to newEnd,
                    "durationHours" to newHours,
                    "confirmationStatus" to ConfirmationStatus.CHANGED.name,
                    "changeHistoryCount" to (primaryExisting.changeHistoryCount + 1L),
                    "lastChangedSummary" to summary.take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val updatedEntry = primaryExisting.copy(
                shiftCode = newShiftCode,
                shiftType = newShiftType.name,
                combinedShiftCodes = newCombined,
                dayStatus = newDayStatus.name,
                customLeaveCode = newLeaveCode,
                customColorHex = newColorHex,
                startTime = newStart,
                endTime = newEnd,
                durationHours = newHours,
                confirmationStatus = ConfirmationStatus.CHANGED.name,
                changeHistoryCount = primaryExisting.changeHistoryCount + 1L,
                lastChangedSummary = summary
            )
            Result.success(
                UndoableDutyAction(
                    id = UUID.randomUUID().toString().take(8),
                    summary = "Painted $date -> $newShiftCode",
                    operation = QuickDutyOperation.PAINT,
                    affectedDutyId = primaryExisting.id,
                    previousDuty = primaryExisting,
                    createdDutyId = null,
                    newDutyState = updatedEntry
                )
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "duty_entries/paint_$date")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.eraseDateCell(
    duty: DutyEntry,
    actor: UserProfile
): Result<UndoableDutyAction> {
    return try {
        requireUserId()
        if (duty.isPersonalEdit && duty.uploadedByUid == actor.userId) {
            db.collection("duty_entries").document(duty.id).delete().await()
        } else {
            db.collection("duty_entries").document(duty.id).update(
                mapOf(
                    "deleted" to true,
                    "lastChangedSummary" to "Cleared in Paint Mode",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(
            UndoableDutyAction(
                id = UUID.randomUUID().toString().take(8),
                summary = "Erased ${duty.date} (${duty.shiftCode})",
                operation = QuickDutyOperation.ERASE,
                affectedDutyId = duty.id,
                previousDuty = duty,
                newDutyState = null
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "duty_entries/${duty.id}")
        Result.failure(e)
    }
}

suspend fun NurseFlowRepository.redoQuickDutyAction(
    action: UndoableDutyAction,
    actor: UserProfile
): Result<Unit> {
    val uid = requireUserId()
    return try {
        val next = action.newDutyState
        when {
            action.operation == QuickDutyOperation.ERASE -> {
                val prev = action.previousDuty
                if (prev != null) {
                    if (prev.isPersonalEdit && prev.uploadedByUid == uid) {
                        db.collection("duty_entries").document(prev.id).delete().await()
                    } else {
                        db.collection("duty_entries").document(prev.id).update(
                            mapOf("deleted" to true, "updatedAt" to FieldValue.serverTimestamp())
                        ).await()
                    }
                }
            }
            next != null && action.createdDutyId != null -> {
                db.collection("duty_entries").document(next.id).set(
                    mapOf(
                        "rosterId" to next.rosterId.ifBlank { "personal_paint_${next.monthKey}" },
                        "nurseId" to uid,
                        "nurseName" to next.nurseName.ifBlank { actor.displayName },
                        "departmentId" to next.departmentId.ifBlank { "std_other" },
                        "departmentName" to next.departmentName.ifBlank { "Personal" },
                        "date" to next.date,
                        "monthKey" to next.monthKey,
                        "shiftCode" to next.shiftCode,
                        "shiftType" to next.shiftType,
                        "combinedShiftCodes" to next.combinedShiftCodes,
                        "dayStatus" to next.dayStatus,
                        "customLeaveCode" to next.customLeaveCode,
                        "customColorHex" to next.customColorHex,
                        "startTime" to next.startTime,
                        "endTime" to next.endTime,
                        "durationHours" to next.durationHours,
                        "confirmationStatus" to next.confirmationStatus,
                        "actualDutyStatus" to next.actualDutyStatus,
                        "isPersonalEdit" to true,
                        "deleted" to false,
                        "originalShiftCode" to next.originalShiftCode.ifBlank { next.shiftCode },
                        "originalShiftType" to next.originalShiftType.ifBlank { next.shiftType },
                        "originalStartTime" to next.originalStartTime,
                        "originalEndTime" to next.originalEndTime,
                        "originalRosterRef" to next.originalRosterRef.ifBlank { "Paint Mode" },
                        "extractionConfidence" to 1.0,
                        "sourceCellHint" to "Paint Mode",
                        "notes" to next.notes,
                        "changeHistoryCount" to next.changeHistoryCount,
                        "lastChangedSummary" to "Re-applied via Redo",
                        "published" to next.published,
                        "uploadedByUid" to uid,
                        "reviewerUids" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            next != null -> {
                db.collection("duty_entries").document(next.id).update(
                    mapOf(
                        "date" to next.date,
                        "monthKey" to next.monthKey,
                        "shiftCode" to next.shiftCode,
                        "shiftType" to next.shiftType,
                        "combinedShiftCodes" to next.combinedShiftCodes,
                        "dayStatus" to next.dayStatus,
                        "customLeaveCode" to next.customLeaveCode,
                        "customColorHex" to next.customColorHex,
                        "startTime" to next.startTime,
                        "endTime" to next.endTime,
                        "durationHours" to next.durationHours,
                        "deleted" to false,
                        "lastChangedSummary" to "Re-applied via Redo",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
