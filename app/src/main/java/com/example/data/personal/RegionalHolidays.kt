package com.example.data.personal

import android.content.Context
import java.time.LocalDate

internal data class RegionalHoliday(val date: LocalDate, val category: String, val name: String)
internal data class HolidayRegion(val code: String, val name: String, val source: String, val revision: String)

internal val sriLankaHolidays = HolidayRegion(
    "LK", "Sri Lanka",
    "https://github.com/vacanza/holidays/blob/8a4d61ca997e726b32792df6184362ae2f600dba/holidays/countries/sri_lanka.py",
    "2026-12-06",
)

internal fun readRegionalHolidays(context: Context, region: HolidayRegion): List<RegionalHoliday> =
    context.assets.open("holidays/${region.code}.tsv").bufferedReader().use { reader ->
        parseHolidayRows(reader.lineSequence())
    }

internal fun parseHolidayRows(rows: Sequence<String>): List<RegionalHoliday> = rows.map { row ->
    val (date, category, name) = row.split('	', limit = 3)
    RegionalHoliday(LocalDate.parse(date), category, name)
}.toList()
