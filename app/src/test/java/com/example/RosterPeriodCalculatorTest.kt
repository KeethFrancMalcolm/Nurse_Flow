package com.example

import com.example.domain.RosterPeriodCalculator
import com.example.model.RosterCycleType
import com.example.notifications.ReminderEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RosterPeriodCalculatorTest {

    @Test
    fun `fixed start day 21 produces cross-month 21st to 20th period across Nov and Dec`() {
        val periodFromNov25 = RosterPeriodCalculator.computePeriodForAnchor(
            anchorDate = LocalDate.of(2026, 11, 25),
            cycleType = RosterCycleType.FIXED_START_DAY,
            fixedStartDay = 21
        )
        assertEquals("2026-11-21", periodFromNov25.startDate)
        assertEquals("2026-12-20", periodFromNov25.endDate)

        val periodFromDec10 = RosterPeriodCalculator.computePeriodForAnchor(
            anchorDate = LocalDate.of(2026, 12, 10),
            cycleType = RosterCycleType.FIXED_START_DAY,
            fixedStartDay = 21
        )
        assertEquals("2026-11-21", periodFromDec10.startDate)
        assertEquals("2026-12-20", periodFromDec10.endDate)
    }

    @Test
    fun `fixed start day handles February and leap year cleanly`() {
        val feb2024Leap = RosterPeriodCalculator.computePeriodForAnchor(
            anchorDate = LocalDate.of(2024, 2, 10),
            cycleType = RosterCycleType.FIXED_START_DAY,
            fixedStartDay = 26
        )
        assertEquals("2024-01-26", feb2024Leap.startDate)
        assertEquals("2024-02-25", feb2024Leap.endDate)
        assertEquals(31, RosterPeriodCalculator.datesInRange(feb2024Leap.startDate, feb2024Leap.endDate).size)

        val mar2025NonLeap = RosterPeriodCalculator.computePeriodForAnchor(
            anchorDate = LocalDate.of(2025, 3, 5),
            cycleType = RosterCycleType.FIXED_START_DAY,
            fixedStartDay = 26
        )
        assertEquals("2025-02-26", mar2025NonLeap.startDate)
        assertEquals("2025-03-25", mar2025NonLeap.endDate)
        assertEquals(28, RosterPeriodCalculator.datesInRange(mar2025NonLeap.startDate, mar2025NonLeap.endDate).size)
    }

    @Test
    fun `stepPeriod advances and rewinds cross-month cycles accurately`() {
        val base = RosterPeriodCalculator.computePeriodForAnchor(
            anchorDate = LocalDate.of(2026, 11, 21),
            cycleType = RosterCycleType.FIXED_START_DAY,
            fixedStartDay = 21
        )
        val next = RosterPeriodCalculator.stepPeriod(base, 1L, 21)
        assertEquals("2026-12-21", next.startDate)
        assertEquals("2027-01-20", next.endDate)

        val prev = RosterPeriodCalculator.stepPeriod(next, -1L, 21)
        assertEquals("2026-11-21", prev.startDate)
        assertEquals("2026-12-20", prev.endDate)
    }

    @Test
    fun `quiet hours handles overnight window correctly`() {
        assertTrue(ReminderEngine.isCurrentlyInQuietHours("22:00", "07:00", LocalTime.of(23, 30)))
        assertTrue(ReminderEngine.isCurrentlyInQuietHours("22:00", "07:00", LocalTime.of(5, 15)))
        assertFalse(ReminderEngine.isCurrentlyInQuietHours("22:00", "07:00", LocalTime.of(14, 0)))
        assertFalse(ReminderEngine.isCurrentlyInQuietHours("22:00", "07:00", LocalTime.of(7, 0)))
    }
}
