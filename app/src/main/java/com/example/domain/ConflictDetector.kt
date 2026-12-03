package com.example.domain

import com.example.model.ConflictSeverity
import com.example.model.ConflictWarning
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.LeaveRequest
import com.example.model.LeaveRequestStatus
import com.example.model.OvertimeRecord
import com.example.model.OvertimeStatus
import com.example.model.ShiftExchangeRequest
import com.example.model.ShiftType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale

object ConflictDetector {

    fun detectAll(
        duties: List<DutyEntry>,
        departments: List<Department>,
        leaveRequests: List<LeaveRequest>,
        overtimeRecords: List<OvertimeRecord>,
        exchanges: List<ShiftExchangeRequest>
    ): List<ConflictWarning> {
        val warnings = mutableListOf<ConflictWarning>()
        val deptMap = departments.associateBy { it.id }

        val activeDuties = duties.filter { !it.deleted }

        // 1. Missing or invalid duty times & duplicate assignments on same date
        val byNurseAndDate = activeDuties.groupBy { "${it.nurseId}|${it.date}" }
        byNurseAndDate.forEach { (_, entries) ->
            if (entries.size > 1) {
                val first = entries.first()
                warnings.add(
                    ConflictWarning(
                        id = "dup_${first.nurseId}_${first.date}",
                        severity = ConflictSeverity.HIGH,
                        category = "Duplicate Assignment",
                        nurseName = first.nurseName,
                        date = first.date,
                        message = "${first.nurseName} has ${entries.size} duties on ${first.date} (${entries.joinToString { it.shiftCode }})."
                    )
                )
            }
        }

        activeDuties.forEach { duty ->
            if (duty.shiftTypeEnum.countsAsWorkingShift) {
                val start = parseTimeOrNull(duty.startTime)
                val end = parseTimeOrNull(duty.endTime)
                if (start == null || end == null || duty.durationHours <= 0.0) {
                    warnings.add(
                        ConflictWarning(
                            id = "time_${duty.id}",
                            severity = ConflictSeverity.MEDIUM,
                            category = "Invalid Duty Times",
                            nurseName = duty.nurseName,
                            date = duty.date,
                            message = "Missing or invalid start/end time for ${duty.shiftCode} on ${duty.date}."
                        )
                    )
                }
            }
        }

        // 2. Duties assigned during approved leave
        val approvedLeaves = leaveRequests.filter { it.statusEnum == LeaveRequestStatus.APPROVED }
        activeDuties.filter { it.shiftTypeEnum.countsAsWorkingShift }.forEach { duty ->
            val dutyDate = parseDateOrNull(duty.date) ?: return@forEach
            val overlappingLeave = approvedLeaves.firstOrNull { lr ->
                if (lr.nurseId != duty.nurseId) return@firstOrNull false
                val start = parseDateOrNull(lr.startDate) ?: return@firstOrNull false
                val end = parseDateOrNull(lr.endDate) ?: return@firstOrNull false
                !dutyDate.isBefore(start) && !dutyDate.isAfter(end)
            }
            if (overlappingLeave != null) {
                warnings.add(
                    ConflictWarning(
                        id = "leave_${duty.id}",
                        severity = ConflictSeverity.HIGH,
                        category = "Duty During Approved Leave",
                        nurseName = duty.nurseName,
                        date = duty.date,
                        message = "${duty.nurseName} is scheduled for ${duty.shiftTypeEnum.displayLabel} on ${duty.date} during approved ${overlappingLeave.categoryName}."
                    )
                )
            }
        }

        // 3. Rest period, consecutive night shifts, and weekly hours rules (department-configurable)
        val workingByNurse = activeDuties.filter { it.shiftTypeEnum.countsAsWorkingShift }.groupBy { it.nurseId }
        workingByNurse.forEach { (_, nurseDuties) ->
            val sorted = nurseDuties.sortedBy { it.date }
            val dept = deptMap[sorted.firstOrNull()?.departmentId]
            val minRestHours = dept?.minRestHoursBetweenShifts ?: 11L
            val maxWeeklyHours = dept?.maxWeeklyHours ?: 48L
            val maxNights = dept?.maxConsecutiveNightShifts ?: 4L

            var consecutiveNights = 0
            for (i in sorted.indices) {
                val curr = sorted[i]
                val includesNight = curr.shiftTypeEnum == ShiftType.NIGHT ||
                    curr.effectiveComponentCodes().any { it.equals("N", ignoreCase = true) }
                if (includesNight) {
                    consecutiveNights++
                    if (consecutiveNights > maxNights) {
                        warnings.add(
                            ConflictWarning(
                                id = "nights_${curr.id}",
                                severity = ConflictSeverity.MEDIUM,
                                category = "Consecutive Night Limit",
                                nurseName = curr.nurseName,
                                date = curr.date,
                                message = "${curr.nurseName} has $consecutiveNights consecutive night shifts (limit: $maxNights)."
                            )
                        )
                    }
                } else {
                    consecutiveNights = 0
                }

                if (i > 0) {
                    val prev = sorted[i - 1]
                    val prevWindow = computeShiftWindow(prev)
                    val currWindow = computeShiftWindow(curr)
                    if (prevWindow != null && currWindow != null) {
                        if (currWindow.first.isBefore(prevWindow.second)) {
                            warnings.add(
                                ConflictWarning(
                                    id = "overlap_${prev.id}_${curr.id}",
                                    severity = ConflictSeverity.HIGH,
                                    category = "Overlapping Duties",
                                    nurseName = curr.nurseName,
                                    date = curr.date,
                                    message = "Shift on ${curr.date} (${curr.startTime}) overlaps previous shift ending ${prevWindow.second.toLocalTime()}."
                                )
                            )
                        } else {
                            val restHours = ChronoUnit.MINUTES.between(prevWindow.second, currWindow.first) / 60.0
                            if (restHours < minRestHours) {
                                warnings.add(
                                    ConflictWarning(
                                        id = "rest_${prev.id}_${curr.id}",
                                        severity = ConflictSeverity.HIGH,
                                        category = "Insufficient Rest",
                                        nurseName = curr.nurseName,
                                        date = curr.date,
                                        message = "Only ${"%.1f".format(restHours)}h rest before ${curr.shiftCode.ifBlank { curr.shiftTypeEnum.displayLabel }} on ${curr.date} (min: ${minRestHours}h)."
                                    )
                                )
                            }
                        }
                    }
                }
            }

            val weekFields = WeekFields.of(Locale.getDefault())
            val byWeek = sorted.groupBy { entry ->
                val d = parseDateOrNull(entry.date)
                if (d != null) "${d.year}-W${d.get(weekFields.weekOfWeekBasedYear())}" else entry.monthKey
            }
            byWeek.forEach { (weekKey, weekDuties) ->
                val totalHours = weekDuties.sumOf { it.durationHours }
                if (totalHours > maxWeeklyHours) {
                    val sample = weekDuties.first()
                    warnings.add(
                        ConflictWarning(
                            id = "weekly_${sample.nurseId}_$weekKey",
                            severity = ConflictSeverity.MEDIUM,
                            category = "Weekly Hours Exceeded",
                            nurseName = sample.nurseName,
                            date = sample.date,
                            message = "${sample.nurseName} has ${"%.1f".format(totalHours)}h in $weekKey (max: ${maxWeeklyHours}h)."
                        )
                    )
                }
            }
        }

        // 4. Unapproved pending shift changes
        exchanges.filter {
            it.statusEnum.name.startsWith("PENDING_")
        }.forEach { ex ->
            warnings.add(
                ConflictWarning(
                    id = "unapproved_ex_${ex.id}",
                    severity = ConflictSeverity.MEDIUM,
                    category = "Unapproved Shift Change",
                    nurseName = ex.requesterName,
                    date = ex.originalDate,
                    message = "${ex.requesterName}'s change for ${ex.originalDate} (${ex.originalShiftLabel}) is still ${ex.statusEnum.label}."
                )
            )
        }

        // 5. Duplicate overtime records & overtime overlapping scheduled duties
        val activeOt = overtimeRecords.filter { !it.deleted && it.statusEnum != OvertimeStatus.REJECTED }
        activeOt.groupBy { "${it.nurseId}|${it.date}|${it.startTime}|${it.endTime}" }
            .filter { it.value.size > 1 }
            .forEach { (_, list) ->
                val first = list.first()
                warnings.add(
                    ConflictWarning(
                        id = "dup_ot_${first.id}",
                        severity = ConflictSeverity.HIGH,
                        category = "Duplicate Overtime",
                        nurseName = first.nurseName,
                        date = first.date,
                        message = "Duplicate overtime entry for ${first.nurseName} on ${first.date} (${first.startTime}-${first.endTime})."
                    )
                )
            }

        activeOt.forEach { ot ->
            val otStart = parseDateTime(ot.date, ot.startTime) ?: return@forEach
            val otEndRaw = parseDateTime(ot.date, ot.endTime) ?: return@forEach
            val otEnd = if (otEndRaw.isAfter(otStart)) otEndRaw else otEndRaw.plusDays(1)

            val overlappingDuty = activeDuties.firstOrNull { d ->
                if (d.nurseId != ot.nurseId || !d.shiftTypeEnum.countsAsWorkingShift) return@firstOrNull false
                val win = computeShiftWindow(d) ?: return@firstOrNull false
                otStart.isBefore(win.second) && otEnd.isAfter(win.first)
            }
            if (overlappingDuty != null) {
                warnings.add(
                    ConflictWarning(
                        id = "ot_overlap_${ot.id}",
                        severity = ConflictSeverity.MEDIUM,
                        category = "Overtime Overlaps Duty",
                        nurseName = ot.nurseName,
                        date = ot.date,
                        message = "Overtime ${ot.startTime}-${ot.endTime} on ${ot.date} overlaps ${overlappingDuty.shiftTypeEnum.displayLabel} (${overlappingDuty.startTime}-${overlappingDuty.endTime})."
                    )
                )
            }
        }

        return warnings.sortedByDescending { it.severity == ConflictSeverity.HIGH }
    }

    fun checkOvertimeOverlapHint(
        nurseId: String,
        date: String,
        startTime: String,
        endTime: String,
        duties: List<DutyEntry>,
        existingOt: List<OvertimeRecord>
    ): String {
        val dup = existingOt.any {
            !it.deleted &&
                it.nurseId == nurseId && it.date == date &&
                it.startTime == startTime && it.endTime == endTime &&
                it.statusEnum != OvertimeStatus.REJECTED
        }
        if (dup) return "Duplicate overtime entry already exists for $date ($startTime-$endTime)."

        val otStart = parseDateTime(date, startTime) ?: return ""
        val otEndRaw = parseDateTime(date, endTime) ?: return ""
        val otEnd = if (otEndRaw.isAfter(otStart)) otEndRaw else otEndRaw.plusDays(1)

        val overlap = duties.filter { !it.deleted }.firstOrNull { d ->
            if (d.nurseId != nurseId || !d.shiftTypeEnum.countsAsWorkingShift) return@firstOrNull false
            val win = computeShiftWindow(d) ?: return@firstOrNull false
            otStart.isBefore(win.second) && otEnd.isAfter(win.first)
        }
        return if (overlap != null) {
            "Overlaps ${overlap.shiftTypeEnum.displayLabel} (${overlap.startTime}-${overlap.endTime})"
        } else ""
    }

    fun parseDateOrNull(raw: String): LocalDate? = try {
        LocalDate.parse(raw.trim())
    } catch (_: Exception) {
        null
    }

    fun parseTimeOrNull(raw: String): LocalTime? = try {
        LocalTime.parse(raw.trim())
    } catch (_: Exception) {
        null
    }

    private fun parseDateTime(dateStr: String, timeStr: String): LocalDateTime? {
        val d = parseDateOrNull(dateStr) ?: return null
        val t = parseTimeOrNull(timeStr) ?: return null
        return LocalDateTime.of(d, t)
    }

    private fun computeShiftWindow(entry: DutyEntry): Pair<LocalDateTime, LocalDateTime>? {
        val start = parseDateTime(entry.date, entry.startTime) ?: return null
        val endRaw = parseDateTime(entry.date, entry.endTime) ?: return null
        val end = if (endRaw.isAfter(start)) endRaw else endRaw.plusDays(1)
        return start to end
    }
}
