package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.personal.loadHolidayCalendar
import com.example.data.personal.parseOfficialSriLankaCalendar
import com.example.data.personal.sriLankaHolidays
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class RegionalHolidayTest {
    @Test
    fun bundledSriLankanEditionIncludesSeparateHolidaysOnTheSameDate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val edition = loadHolidayCalendar(context, sriLankaHolidays)
        val vesak = edition.entries.filter { it.date == LocalDate.parse("2026-05-01") }
        assertEquals(setOf("Poya", "Public"), vesak.map { it.category }.toSet())
        assertTrue(edition.refreshed.isEmpty())
    }

    @Test
    fun officialTableCategoryMarkersRemainIndependent() {
        val rows = Month.entries.joinToString("") { month ->
            "<tr><td>${month.name} 15</td><td>Full Moon Poya Day</td><td>B. P.</td></tr>"
        }
        val edition = parseOfficialSriLankaCalendar(
            """<html><title>Bank Holidays 2027</title><table>$rows
                <tr><td>February 04, Thursday</td><td>Independence Day</td><td>B. P. M.</td></tr>
                <tr><td>25 December</td><td>Christmas Day</td><td>B. P. M.</td></tr>
            </table></html>""", 2027)
        assertEquals(setOf("Bank", "Public", "Mercantile"), edition.filter {
            it.date == LocalDate.parse("2027-02-04")
        }.map { it.category }.toSet())
        assertEquals(12, edition.count { it.category == "Poya" })
    }

    @Test
    fun unavailableOrPartialSourceCannotReplaceTheBundle() {
        assertTrue(runCatching { parseOfficialSriLankaCalendar("<html>Service unavailable</html>", 2027) }.isFailure)
        assertTrue(runCatching {
            parseOfficialSriLankaCalendar("<title>Bank Holidays 2027</title><table><tr><td>January 12</td><td>Holiday P.</td></tr></table>", 2027)
        }.isFailure)
    }
}
