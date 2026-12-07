package com.example

import com.example.domain.personal.*
import com.example.domain.scan.*
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class SmartScanTest {
    private val jan = rosterDays(YearMonth.of(2027, 1), 21)
    private fun token(text: String, x: Int, y: Int, confidence: Float = 1f) =
        ScanToken(text, x.toFloat(), y.toFloat(), 12f, 10f, confidence)

    @Test
    fun crossMonthHeaderKeepsMissingAndLowConfidenceCellsForReview() {
        val tokens = listOf(
            token("31", 60, 10), token("1", 95, 10), token("2", 130, 10),
            token("Nurse A", 15, 38), token("M+N", 60, 38, .92f), token("E", 130, 38, .45f),
            token("Nurse B", 15, 66), token("OFF", 60, 66, .99f), token("Q", 95, 66), token("M", 130, 66),
        )
        val rows = interpretRoster(tokens, jan, 0, ScanOrientation.HORIZONTAL)
        assertEquals(listOf("Nurse A", "Nurse B"), rows.map { it.label })
        val first = rows.first().cells
        assertEquals(listOf("2027-01-31", "2027-02-01", "2027-02-02"), first.map { it.day.toString() })
        assertEquals("M+N", (resolveScanCell(first[0], defaultShifts, emptyList()) as Duty).label)
        assertEquals("", first[1].raw)
        assertNull(resolveScanCell(first[1], defaultShifts, emptyList()))
        assertNull(resolveScanCell(first[2], defaultShifts, emptyList()))
        assertEquals("E", (resolveScanCell(first[2].copy(raw = "E", uncertain = false), defaultShifts, emptyList()) as Duty).label)
        assertNull(resolveScanCell(rows.last().cells[1], defaultShifts, emptyList()))
    }

    @Test
    fun verticalRosterInterpretsEmployeeColumns() {
        val tokens = listOf(
            token("N1", 45, 10), token("N2", 90, 10),
            token("31", 12, 40), token("M", 45, 40), token("N", 90, 40),
            token("1", 12, 70), token("E", 45, 70), token("OFF", 90, 70),
            token("2", 12, 100), token("OFF", 45, 100), token("M+E", 90, 100),
        )
        assertEquals(listOf(listOf("M", "E", "OFF"), listOf("N", "OFF", "M+E")),
            interpretRoster(tokens, jan, 1, ScanOrientation.VERTICAL).map { row -> row.cells.map { it.raw } })
    }

    @Test
    fun quotedCsvAndTsvUnderstandEmployeeIdentityAndKeepUnknownCodes() {
        val csv = readDelimitedRoster(
            "date,shift,employee,id\r\n2027-01-31,M+E,\"Nurse, A\",A-1\r\n2027-02-01,??,\"Nurse, A\",A-1\r\n2027-02-01,N,Nurse B,B-2",
        )
        val employees = interpretRosterTables(listOf(csv), jan, ScanOrientation.HORIZONTAL)
        assertEquals(listOf("Document · Nurse, A · A-1", "Document · Nurse B · B-2"), employees.map { it.label })
        assertEquals("??", employees.first().cells.last().raw)
        val tsv = readDelimitedRoster("date\tshift\n2027-02-01\tOFF")
        assertEquals("OFF", tsv.rows.last()[1])
        assertTrue(runCatching { readDelimitedRoster("date,shift\n\"broken") }.isFailure)
    }

    @Test
    fun multiSheetAndVerticalStructuredGridPreserveBlanks() {
        val grid = """=== SHEET: Day shift ===
Row 1: A1=Employee | B1=31 | C1=1 | D1=2
Row 2: A2=Ward A | B2=PH | D2=OFF
=== SHEET: Night shift ===
Row 1: A1=Employee | B1=31 | C1=1 | D1=2
Row 2: A2=Ward B | B2=N | C2=LEAVE:Annual"""
        val table = readRosterWorksheets(grid)
        val rows = interpretRosterTables(table, jan, ScanOrientation.HORIZONTAL)
        assertEquals(listOf(0, 1), rows.map { it.page })
        assertEquals(listOf("PH", "", "OFF"), rows.first().cells.map { it.raw })
        assertTrue(resolveScanCell(rows.first().cells.first(), defaultShifts, emptyList()) is Holiday)
        assertTrue(resolveScanCell(rows.last().cells[1], defaultShifts, listOf(LeaveCategory("Annual"))) is Leave)
        val vertical = readDelimitedRoster("date,N1,N2\n31,M,N\n1,OFF,E")
        assertEquals(2, interpretRosterTables(listOf(vertical), jan, ScanOrientation.VERTICAL).size)
    }

    @Test
    fun duplicateAndExistingKeysNeverPickAnArbitraryResult() {
        val day = LocalDate.parse("2027-02-01").toString()
        val duplicate = Duty(day, listOf(defaultShifts[0]))
        val other = Duty("2027-02-02", listOf(defaultShifts[1]))
        val holiday = Holiday(day, "Poya")
        val result = selectImportableRecords(listOf(duplicate, duplicate, other, holiday), setOf(other.key))
        assertEquals(listOf(holiday), result.available)
        assertEquals(setOf(duplicate.key), result.conflicts)
        assertEquals(1, result.existing)
    }
}
