package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.personal.PersonalDatabase
import com.example.data.personal.RoomPersonalRepository
import com.example.data.scan.reviewedGeminiCells
import com.example.domain.personal.*
import com.example.domain.scan.resolveScanCell
import com.example.ui.personal.SMARTSCAN_SETTINGS
import com.example.ui.personal.settingsDestination
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class Part3bScannerTest {
    @Test fun scannerCategoryResolvesToSettings() {
        assertEquals(SMARTSCAN_SETTINGS, settingsDestination("Smart scanner"))
        assertEquals("Appearance", settingsDestination("Appearance"))
    }

    @Test fun cloudAnswersAreBoundToConfirmedDatesAndRequireReview() {
        val dates = listOf("2026-11-30", "2026-12-01", "2026-12-02").map(LocalDate::parse)
        val source = JSONObject("""{"cells":[
            {"date":"2026-11-30","code":"EN","uncertain":false},
            {"date":"2026-12-01","code":"N"},
            {"date":"2026-12-01","code":"M"},
            {"date":"2027-01-01","code":"M"}
        ]}""")
        val rows = reviewedGeminiCells(source, dates)
        assertEquals(listOf("EN", "", ""), rows.map { it.raw })
        assertEquals(dates, rows.map { it.day })
        assertTrue(rows[0].uncertain)
        assertNull(resolveScanCell(rows[0], defaultShifts, emptyList()))
        val confirmed = resolveScanCell(rows[0].copy(uncertain = false), defaultShifts, emptyList()) as Duty
        assertEquals("E+N", confirmed.label)
    }

    @Test fun reviewedReplacementIsExplicitAndPreservesStoredMetadata() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        try {
            val repo = RoomPersonalRepository(db, "owner")
            val day = "2026-11-30"
            val original = Duty(day, listOf(defaultShifts.first()), note = "Keep me", actualMinutes = 300, sourceId = "existing")
            val holiday = Holiday(day, "Independent")
            val incoming = ShiftInterpreter(defaultShifts).record(day, "EN") as Duty
            repo.save(original)
            repo.save(holiday)
            assertEquals(0, repo.importReviewed(listOf(incoming), emptyList()))
            assertEquals(original, repo.records.first().filterIsInstance<Duty>().single())
            assertEquals(1, repo.importReviewed(emptyList(), listOf(original to incoming)))
            val records = repo.records.first()
            val changed = records.filterIsInstance<Duty>().single()
            assertEquals("E+N", changed.label)
            assertEquals(original.note, changed.note)
            assertEquals(original.actualMinutes, changed.actualMinutes)
            assertEquals(original.sourceId, changed.sourceId)
            assertEquals(original.shifts, changed.history.single().shifts)
            assertEquals(holiday, records.filterIsInstance<Holiday>().single())
            assertTrue(runCatching { repo.importReviewed(emptyList(), listOf(original to incoming)) }.isFailure)
        } finally { db.close() }
    }
}
