package com.example.domain

import com.example.model.CalendarDayRecord
import com.example.model.DayStatus
import com.example.model.DutyEntry
import com.example.model.ShiftType
import com.example.model.UserProfile

data class MigrationPlan(
    val needsMigration: Boolean,
    val currentSchemaVersion: Long,
    val targetSchemaVersion: Long = 2L,
    val dayRecords: List<CalendarDayRecord>,
    val untouchedDutyCount: Int
)

object CalendarMigrationEngine {

    const val TARGET_SCHEMA_VERSION = 2L

    fun planV1ToV2Migration(
        profile: UserProfile,
        duties: List<DutyEntry>
    ): MigrationPlan {
        if (profile.schemaVersion >= TARGET_SCHEMA_VERSION) {
            return MigrationPlan(
                needsMigration = false,
                currentSchemaVersion = profile.schemaVersion,
                targetSchemaVersion = TARGET_SCHEMA_VERSION,
                dayRecords = emptyList(),
                untouchedDutyCount = duties.size
            )
        }

        val myDuties = duties.filter { !it.deleted && (it.nurseId == profile.userId || it.nurseId.isBlank()) }
        val byDate = myDuties.groupBy { it.date }.filterKeys { it.isNotBlank() }

        val dayRecords = byDate.map { (date, entries) ->
            val first = entries.first()
            val primaryType = first.shiftTypeEnum
            val status = when {
                primaryType == ShiftType.DAY_OFF -> DayStatus.DAY_OFF
                primaryType == ShiftType.PUBLIC_HOLIDAY -> DayStatus.PUBLIC_HOLIDAY
                else -> DayStatus.WORKING
            }
            val codes = entries.flatMap { it.effectiveComponentCodes() }.distinct()
            val normalizedCode = when {
                status == DayStatus.DAY_OFF -> "OFF"
                status == DayStatus.PUBLIC_HOLIDAY -> "PH"
                primaryType.isLeaveType() -> primaryType.shortCode
                else -> ShiftCombinationEngine.normalizeWorkingCodes(codes).displayCode
            }
            val originalSnapshot = if (first.originalShiftCode.isNotBlank() || first.originalStartTime.isNotBlank()) {
                "${first.originalShiftCode}:${first.originalStartTime}-${first.originalEndTime}"
            } else ""

            CalendarDayRecord(
                id = date,
                date = date,
                monthKey = first.monthKey.ifBlank { date.take(7) },
                dayStatus = status.name,
                shiftCodes = if (status == DayStatus.WORKING && !primaryType.isLeaveType()) codes else emptyList(),
                normalizedCode = normalizedCode,
                leaveCode = if (primaryType.isLeaveType()) primaryType.shortCode else "",
                leaveName = if (primaryType.isLeaveType()) primaryType.displayLabel else "",
                totalHours = entries.sumOf { it.durationHours },
                originalSnapshotSummary = originalSnapshot,
                notes = entries.mapNotNull { it.notes.takeIf(String::isNotBlank) }.joinToString(" | "),
                personalEdit = entries.any { it.isPersonalEdit }
            )
        }.sortedBy { it.date }

        return MigrationPlan(
            needsMigration = true,
            currentSchemaVersion = profile.schemaVersion,
            targetSchemaVersion = TARGET_SCHEMA_VERSION,
            dayRecords = dayRecords,
            untouchedDutyCount = duties.size
        )
    }
}
