package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.personal.PersonalDatabase
import com.example.data.personal.RoomPersonalRepository
import com.example.data.personal.monthlyReport
import com.example.data.personal.readRosterCsv
import com.example.domain.personal.*
import com.example.domain.scan.ScanCell
import com.example.domain.scan.resolveScanCell
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class Part3bRecordsTest {
    @Test fun eightHourOvertimeOnPeriodBoundaryCountsOnItsStartDate() {
        val days = rosterDays(YearMonth.of(2026, 11), 21)
        val eight = Overtime("1", "2026-12-20", "Ward", "18:00", "02:00", "", null)
        val partial = eight.copy(id = "2", date = "2026-12-21", start = "10:00", end = "11:15")
        val overlapping = eight.copy(id = "3", start = "20:00", end = "21:30")
        val records = listOf(eight, partial, overlapping)
        assertEquals(480L, eight.minutes)
        assertEquals(480L, monthlyReport(listOf(eight), days).overtime)
        assertEquals(records.overtimeIn(days).sumOf { it.minutes }, monthlyReport(records, days).overtime)
        assertEquals(570L, monthlyReport(records, days).rows.sumOf { it.minutes ?: 0 })
        assertEquals(75L, monthlyReport(records, rosterDays(YearMonth.of(2026, 12), 21)).overtime)
    }

    @Test fun combinedImportAliasesAndUnknownsUseTheSameParser() {
        val date = LocalDate.parse("2026-11-29")
        val decoders = mapOf(
            "e n" to "E+N", "EN" to "E+N", "E/N" to "E+N", "E+N" to "E+N",
            "Full Day + Night" to "M+E+N", "FD+N" to "M+E+N", "fd/n" to "M+E+N",
            "M/E/N" to "M+E+N", "MEN" to "M+E+N", "MN" to "M+N", "ME" to "M+E",
            "Evening" to "E", "Day Off" to "OFF", "DO" to "OFF",
        )
        for ((code, label) in decoders) {
            val duty = resolveScanCell(ScanCell(date, code), defaultShifts, emptyList()) as Duty
            assertEquals(code, label, duty.label)
            assertEquals(duty, readRosterCsv("date,shift\n$date,\"$code\"", defaultShifts).records.single())
        }
        val custom = Shift("CLN", "Clinic", "07:00", "16:00", "123456")
        val parser = ShiftInterpreter(defaultShifts + custom, listOf(LeaveCategory("Annual")), mapOf("7/4" to "CLN"))
        assertEquals(listOf(custom), (parser.resolve(" 7/4 ") as ShiftMeaning.Work).components)
        assertNull(parser.resolve("L"))
        assertNull(parser.resolve("7/7"))
        assertNull(parser.resolve("N?"))
        assertEquals(ShiftMeaning.LeaveDay("Annual"), parser.resolve("leave:annual"))
        val overlap = parser.record(date.toString(), "CLN+M") as Duty
        assertEquals(540L, unionMinutes(overlap.intervals()))
        assertNull(resolveScanCell(ScanCell(date, "EN", true), defaultShifts, emptyList()))
    }

    @Test fun dutyTransfersAndUndoKeepOriginalTimesAndHolidayOnItsDate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        try {
            val repo = RoomPersonalRepository(db, "owner")
            val other = RoomPersonalRepository(db, "other")
            val night = defaultShifts.last().copy(end = "07:30")
            val duty = Duty("2026-11-29", listOf(defaultShifts[1], night), note = "Original", sourceId = "row1")
            val holiday = Holiday("2026-11-29", "Test holiday")
            val next = "2026-12-01"
            repo.save(duty)
            repo.save(holiday)
            other.save(duty.copy(note = "Other owner"))
            for (action in listOf(DutyTransferAction.Move, DutyTransferAction.Copy)) {
                val transfer = planDutyTransfer(duty, next, null, action)
                repo.transfer(transfer)
                val current = repo.records.first()
                assertEquals(holiday, current.filterIsInstance<Holiday>().single())
                assertEquals(duty.shifts, current.filterIsInstance<Duty>().single { it.date == next }.shifts)
                repo.transfer(DutyTransfer(transfer.after, transfer.before))
                assertEquals(duty, repo.records.first().filterIsInstance<Duty>().single())
            }
            val destination = Duty(next, listOf(defaultShifts.first()))
            repo.save(destination)
            val swap = planDutyTransfer(duty, next, destination, DutyTransferAction.Swap)
            repo.transfer(swap)
            assertEquals(swap.after.values.toSet(), repo.records.first().filterIsInstance<Duty>().toSet())
            assertEquals("Other owner", other.records.first().filterIsInstance<Duty>().single().note)
        } finally { db.close() }
    }
}
