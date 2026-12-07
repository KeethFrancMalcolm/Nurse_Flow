package com.example

import com.example.domain.personal.PersonalPreferences
import com.example.domain.personal.defaultShifts
import com.example.domain.scan.RosterTemplate
import com.example.domain.scan.ScanCell
import com.example.domain.scan.ScanEmployee
import com.example.domain.scan.approvedRosterCodes
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RosterTemplateTest {
    private val day = LocalDate.of(2027, 2, 1)

    @Test
    fun approvedMappingsPersistAndNeverTranslateUncertainCells() {
        val cells = listOf(ScanCell(day, "early"), ScanCell(day.plusDays(1), "late", true), ScanCell(day.plusDays(2), "M"))
        val row = ScanEmployee(1, "Synthetic Employee A", cells)
        val codes = approvedRosterCodes(row, mapOf(0 to "M", 1 to "E", 2 to "N"), defaultShifts, emptyList())
        assertEquals(mapOf("EARLY" to "M"), codes)
        val prefs = PersonalPreferences(rosterTemplates = listOf(RosterTemplate("Ward", "HORIZONTAL", 21, row.label, 1, codes)))
        val layout = Json.decodeFromString<PersonalPreferences>(Json.encodeToString(prefs)).rosterTemplates.single()
        assertEquals("M", layout.apply(cells[0]).raw)
        val uncertain = cells[0].copy(uncertain = true)
        assertEquals(uncertain, layout.apply(uncertain))
        assertTrue(Json.decodeFromString<PersonalPreferences>("{}").rosterTemplates.isEmpty())
    }

    @Test
    fun duplicateRowsNeedAUniquePageAndConflictingMappingsAreIgnored() {
        val first = ScanEmployee(0, "Synthetic Employee A", listOf(ScanCell(day, "day"), ScanCell(day.plusDays(1), "day")))
        val second = first.copy(page = 1)
        val layout = RosterTemplate("Ward", "VERTICAL", 1, first.label, 1, emptyMap())
        assertEquals(1, layout.suggestRow(listOf(first, second)))
        assertNull(layout.suggestRow(listOf(first, second, second)))
        assertEquals(0, layout.suggestRow(listOf(first)))
        assertTrue(approvedRosterCodes(first, mapOf(0 to "M", 1 to "E"), defaultShifts, emptyList()).isEmpty())
    }
}
