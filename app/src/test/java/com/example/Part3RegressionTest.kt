package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.ConnectedAccess
import com.example.data.combineConnectedAccess
import com.example.domain.personal.Duty
import com.example.domain.personal.DutyKind
import com.example.domain.personal.Leave
import com.example.domain.personal.Shift
import com.example.domain.personal.defaultShifts
import com.example.ui.personal.dutyContrast
import com.example.ui.personal.dutyForeground
import com.example.ui.personal.dutySegments
import com.example.ui.personal.semanticShift
import org.junit.Assert.*
import org.junit.Test

class Part3RegressionTest {
    @Test
    fun combinedDutyTextMeetsMinimumContrastAcrossCustomAndDefaultColors() {
        val custom = listOf("000000", "030303", "FFFFFF", "00FF00", "0000FF", "FF0000", "A800B8").mapIndexed { i, color ->
            Shift("X$i", "Custom", "07:00", "13:00", color)
        }
        val day = "2026-12-07"
        for (dark in listOf(false, true)) {
            val colors = defaultShifts.map { semanticShift(it, dark) }
            assertEquals(3, colors.distinct().size)
            val combined = dutySegments(listOf(Duty(day, defaultShifts)), null, true, dark)
            assertEquals(colors, combined)
            val other = listOf(
                dutySegments(listOf(Duty(day, emptyList(), DutyKind.OFF)), null, false, dark),
                dutySegments(emptyList(), Leave("annual", day, day, "Annual", false, ""), false, dark),
                dutySegments(emptyList(), Leave("casual", day, day, "Casual", false, ""), false, dark),
                dutySegments(emptyList(), null, true, dark),
            ).flatten()
            val all = combined + other + custom.map { semanticShift(it, dark) }
            all.forEach { color: Color ->
                assertTrue("Foreground contrast for $color in dark=$dark", dutyContrast(dutyForeground(dark), color) >= 4.5f)
            }
        }
    }

    @Test
    fun revokingTheLastServerGrantClosesConnectedAccess() {
        val approved = ConnectedAccess.APPROVED
        val absent = ConnectedAccess.NEEDS_APPROVAL
        val unavailable = ConnectedAccess.UNAVAILABLE
        assertEquals(approved, combineConnectedAccess(approved, absent))
        assertEquals(approved, combineConnectedAccess(absent, approved))
        assertEquals(absent, combineConnectedAccess(absent, absent))
        assertEquals(unavailable, combineConnectedAccess(unavailable, absent))
        assertEquals(ConnectedAccess.CHECKING, combineConnectedAccess(absent, ConnectedAccess.CHECKING))
    }
}
