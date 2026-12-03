package com.example

import com.example.domain.ConflictDetector
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.LeaveRequest
import com.example.model.LeaveRequestStatus
import com.example.model.OvertimeRecord
import com.example.model.ShiftType
import org.junit.Assert.assertTrue
import org.junit.Test

class ConflictDetectorTest {

    private val icu = Department(
        id = "dept_icu",
        name = "Intensive Care Unit",
        code = "ICU",
        minRestHoursBetweenShifts = 11L,
        maxWeeklyHours = 48L,
        maxConsecutiveNightShifts = 3L
    )

    @Test
    fun `detects duplicate duty and insufficient rest`() {
        val duties = listOf(
            DutyEntry(
                id = "d1",
                nurseId = "n1",
                nurseName = "Nurse Clara",
                departmentId = "dept_icu",
                date = "2026-11-10",
                monthKey = "2026-11",
                shiftCode = "E",
                shiftType = ShiftType.EVENING.name,
                startTime = "14:00",
                endTime = "22:00",
                durationHours = 8.0
            ),
            DutyEntry(
                id = "d2",
                nurseId = "n1",
                nurseName = "Nurse Clara",
                departmentId = "dept_icu",
                date = "2026-11-11",
                monthKey = "2026-11",
                shiftCode = "M",
                shiftType = ShiftType.MORNING.name,
                startTime = "07:00",
                endTime = "15:00",
                durationHours = 8.0
            ),
            DutyEntry(
                id = "d3",
                nurseId = "n1",
                nurseName = "Nurse Clara",
                departmentId = "dept_icu",
                date = "2026-11-11",
                monthKey = "2026-11",
                shiftCode = "FD",
                shiftType = ShiftType.FULL_DAY.name,
                startTime = "07:00",
                endTime = "19:00",
                durationHours = 12.0
            )
        )

        val warnings = ConflictDetector.detectAll(
            duties = duties,
            departments = listOf(icu),
            leaveRequests = emptyList(),
            overtimeRecords = emptyList(),
            exchanges = emptyList()
        )

        assertTrue(warnings.any { it.category == "Duplicate Assignment" })
        assertTrue(warnings.any { it.category == "Insufficient Rest" })
    }

    @Test
    fun `detects duty during approved leave and overtime overlap`() {
        val duties = listOf(
            DutyEntry(
                id = "d1",
                nurseId = "n2",
                nurseName = "Nurse Leo",
                departmentId = "dept_icu",
                date = "2026-11-12",
                monthKey = "2026-11",
                shiftCode = "M",
                shiftType = ShiftType.MORNING.name,
                startTime = "07:00",
                endTime = "15:00",
                durationHours = 8.0
            )
        )
        val leaves = listOf(
            LeaveRequest(
                id = "lr1",
                nurseId = "n2",
                nurseName = "Nurse Leo",
                categoryName = "Annual Leave",
                startDate = "2026-11-11",
                endDate = "2026-11-13",
                status = LeaveRequestStatus.APPROVED.name
            )
        )
        val overtime = listOf(
            OvertimeRecord(
                id = "ot1",
                nurseId = "n2",
                nurseName = "Nurse Leo",
                date = "2026-11-12",
                startTime = "13:00",
                endTime = "17:00",
                durationHours = 4.0
            )
        )

        val warnings = ConflictDetector.detectAll(
            duties = duties,
            departments = listOf(icu),
            leaveRequests = leaves,
            overtimeRecords = overtime,
            exchanges = emptyList()
        )

        assertTrue(warnings.any { it.category == "Duty During Approved Leave" })
        assertTrue(warnings.any { it.category == "Overtime Overlaps Duty" })
    }
}
