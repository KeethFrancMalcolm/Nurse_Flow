package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.personal.*
import com.example.domain.personal.*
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
@Config(sdk = [25, 36])
class PersonalWorkspaceTest {
    private val morning = defaultShifts.first()
    private val evening = defaultShifts[1]
    private val night = defaultShifts.last()

    private suspend fun withDatabase(db: PersonalDatabase, block: suspend (PersonalDatabase) -> Unit) {
        try {
            block(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun part1OvertimeKeepsItsRateWithoutAssumingCurrency() {
        val legacy = """{"id":"test","date":"2027-01-21","department":"Ward A","start":"19:00","end":"07:00","note":"","hourlyRate":250.0}"""
        val record = kotlinx.serialization.json.Json.decodeFromString<Overtime>(legacy)
        assertEquals(250.0, record.hourlyRate)
        assertEquals(720L, record.minutes)
        assertNull(record.currency)
    }

    @Test
    fun overnightAndOverlappingDutiesCountCorrectlyAcrossMonthBoundary() {
        val nightDuty = Duty("2026-01-31", listOf(night))
        val extra = Duty("2026-02-01", listOf(morning.copy(start = "06:00")), DutyKind.ADDITIONAL, slot = "extra")
        val intervals = nightDuty.intervals() + extra.intervals()
        assertEquals(1080L, unionMinutes(intervals))
        assertEquals(780L, minutesInDays(intervals, rosterDays(YearMonth.of(2026, 2), 1)))
        assertEquals(720L, Overtime("night", "2026-01-31", "Ward A", "19:00", "07:00", "", null).minutes)
        val cycle = rosterDays(YearMonth.of(2026, 1), 21)
        assertEquals(LocalDate.of(2026, 1, 21), cycle.first())
        assertEquals(LocalDate.of(2026, 2, 20), cycle.last())
    }

    @Test
    fun dirtyDraftReplaysStrokesAndCommitsWithoutCrossingOwners() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        withDatabase(Room.inMemoryDatabaseBuilder(ctx, PersonalDatabase::class.java).build()) { database ->
            val first = RoomPersonalRepository(database, "first")
            val other = RoomPersonalRepository(database, "other")
            val date = "2026-01-05"
            val next = "2026-01-06"
            val duty = Duty(date, listOf(morning, evening))
            val leave = Leave("paint:$next", next, next, "Annual", true, "")
            val stroke = mapOf(date to PaintChange(duty), next to PaintChange(null, leave))
            first.updateDraft { it.applyStroke(stroke) }
            assertEquals(1, first.records.first().filterIsInstance<PaintDraft>().single().undo.size)
            assertTrue(other.records.first().isEmpty())
            first.updateDraft(PaintDraft::undoStroke)
            assertTrue(first.records.first().filterIsInstance<PaintDraft>().single().edits.isEmpty())
            first.updateDraft(PaintDraft::redoStroke)
            first.commitDraft()
            assertEquals(setOf(duty, leave), first.records.first().toSet())
            assertTrue(other.records.first().isEmpty())
            first.save(duty.copy(kind = DutyKind.EXCHANGED, shifts = listOf(night), note = "Agreed exchange"))
            val revised = first.records.first().filterIsInstance<Duty>().single()
            assertEquals(listOf(morning, evening), revised.history.single().shifts)
            assertEquals(0, first.merge(listOf(duty)))
            first.remove(duty.key)
            assertEquals(listOf(leave), first.records.first())
        }
    }

    @Test
    fun roomReopensWithRecordsAndDraftIntact() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val path = ctx.noBackupFilesDir.resolve("personal-test.db").absolutePath
        val duty = Duty("2026-02-02", listOf(night))
        fun database() = Room.databaseBuilder(ctx, PersonalDatabase::class.java, path).build()
        withDatabase(database()) { db ->
            val repository = RoomPersonalRepository(db, "guest")
            repository.save(duty)
            repository.updateDraft { it.applyStroke(mapOf(duty.date to PaintChange(null, erase = true))) }
        }
        withDatabase(database()) { db ->
            val restored = RoomPersonalRepository(db, "guest").records.first()
            assertEquals(duty, restored.filterIsInstance<Duty>().single())
            assertTrue(restored.filterIsInstance<PaintDraft>().single().edits.getValue(duty.date).erase)
        }
        Unit
    }

    @Test
    fun preferencesPersistAndStayOwnerScoped() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = PersonalSettings.instance(ctx)
        settings.update("test-nurse") {
            it.copy(onboarded = true, name = "Test Nurse", theme = "AMOLED", cycleDay = 21)
        }
        assertEquals("AMOLED", settings.observe("test-nurse").first().theme)
        assertEquals(21, settings.observe("test-nurse").first().cycleDay)
        assertFalse(settings.observe("another-owner").first().onboarded)
        assertTrue(ctx.noBackupFilesDir.resolve("personal.preferences_pb").exists())
    }

    @Test
    fun workbookPreviewImportsRecognizedSheetsAndIgnoresOtherTabs() {
        val grid = """
            === SHEET: Personal ===
            Row 1: A1=date | B1=shift
            Row 2: A2=2026-02-02 | B2=M+E
            === SHEET: Notes ===
            Row 1: A1=2026-02-03 | B1=N
            === SHEET: March ===
            Row 1: A1=date | B1=shift
            Row 2: A2=2026-03-01 | B2=OFF
        """.trimIndent()
        val preview = readWorksheetGrid(grid, defaultShifts)
        assertEquals(2, preview.records.size)
        assertEquals(720L, preview.dutyMinutes)
    }

    @Test
    fun backupValidatesCountsContentsAndPreservesHistoricalIntervals() {
        val history = DutyRevision(listOf(evening), DutyKind.SCHEDULED, "", 1L)
        val duty = Duty("2026-02-02", listOf(night), DutyKind.CHANGED, history = listOf(history))
        val leave = Leave("annual", duty.date, duty.date, "Annual", false, "")
        val archive = backupText("guest", listOf(duty, leave, PaintDraft()))
        val preview = readBackup(archive)
        assertEquals(listOf(duty, leave), preview.records)
        assertEquals(720L, preview.dutyMinutes)
        assertTrue(runCatching { readBackup(archive.replace("2026-02-02", "2026-02-03")) }.isFailure)
        val report = monthlyReport(preview.records, rosterDays(YearMonth.of(2026, 2), 1))
        assertEquals(720L, report.scheduled)
        assertTrue(reportCsv(report).contains("Scheduled total"))
    }

    @Test
    fun conservativeLegacyImportOrCsvRejectsAmbiguousEntries() {
        val legacy = """{"backupFormatVersion":2,"profile":{"userId":"source","operatingMode":"PERSONAL"},"duties":[
            {"id":"personal","rosterId":"personal_quick_2026","date":"2026-02-02","shiftCode":"N","startTime":"19:00","endTime":"07:00","durationHours":12},
            {"id":"team","rosterId":"official","date":"2026-02-03","shiftCode":"M","startTime":"07:00","endTime":"13:00","durationHours":6},
            {"id":"incorrect","rosterId":"personal_quick_2026","date":"2026-02-04","shiftCode":"M","startTime":"07:00","endTime":"13:00","durationHours":9}
        ]}"""
        val preview = readBackup(legacy)
        assertEquals(1, preview.records.size)
        assertEquals(2, preview.skipped)
        assertEquals(720L, preview.dutyMinutes)
        val csv = readRosterCsv("date,shift\n2026-02-01,M+E\n2026-02-01,N\n2026-02-02,INVALID\n2026-02-03,OFF", defaultShifts)
        assertEquals(2, csv.records.size)
        assertEquals(2, csv.skipped)
        assertEquals(720L, csv.dutyMinutes)
    }
}
