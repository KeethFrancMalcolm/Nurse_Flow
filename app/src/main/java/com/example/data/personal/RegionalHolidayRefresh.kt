package com.example.data.personal

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

internal data class HolidayCalendar(val entries: List<RegionalHoliday>, val refreshed: Map<Int, Instant>)
internal data class HolidayEdition(val year: Int, val checkedAt: Instant, val holidays: List<RegionalHoliday>)

private fun officialCalendarUrl(year: Int) = "https://www.cbsl.gov.lk/en/about/about-the-bank/bank-holidays-$year"

private fun holidayCache(context: Context, region: HolidayRegion, year: Int) =
    AtomicFile(File(context.noBackupFilesDir, "holidays-${region.code}-$year.tsv"))

internal fun loadHolidayCalendar(context: Context, region: HolidayRegion): HolidayCalendar {
    val bundled = readRegionalHolidays(context, region)
    val editions = context.noBackupFilesDir.listFiles().orEmpty().mapNotNull { file ->
        val match = Regex("holidays-${region.code}-(\\d{4})\\.tsv(?:\\.bak)?").matchEntire(file.name)
            ?: return@mapNotNull null
        match.groupValues[1].toIntOrNull()
    }.distinct().mapNotNull { year ->
        runCatching {
            val lines = holidayCache(context, region, year).readFully().toString(Charsets.UTF_8).lineSequence()
                .filter { it.isNotBlank() }.toList()
            val date = Instant.parse(lines.first())
            val entries = parseHolidayRows(lines.drop(1).asSequence())
            requireCompleteEdition(year, entries)
            HolidayEdition(year, date, entries)
        }.getOrNull()
    }
    val replaced = editions.mapTo(hashSetOf()) { it.year }
    return HolidayCalendar(
        (bundled.filter { it.date.year !in replaced } + editions.flatMap { it.holidays }).sortedBy { it.date },
        editions.associate { it.year to it.checkedAt },
    )
}

internal suspend fun refreshHolidayCalendar(context: Context, region: HolidayRegion, year: Int): HolidayCalendar =
    withContext(Dispatchers.IO) {
        require(region.code == "LK" && year in 2000..2200)
        val connection = URL(officialCalendarUrl(year)).openConnection() as javax.net.ssl.HttpsURLConnection
        val text = try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            require(connection.responseCode == 200 &&
                connection.contentType.orEmpty().startsWith("text/html", ignoreCase = true)) { "Official calendar unavailable" }
            connection.inputStream.readPersonalDocument()
        } finally {
            connection.disconnect()
        }
        val holidays = parseOfficialSriLankaCalendar(text, year)
        val cache = holidayCache(context, region, year)
        val out = cache.startWrite()
        try {
            val edition = buildString {
                appendLine(Instant.now().toString())
                holidays.forEach { appendLine("${it.date}\t${it.category}\t${it.name}") }
            }
            out.write(edition.toByteArray(Charsets.UTF_8))
            cache.finishWrite(out)
        } catch (error: Exception) {
            cache.failWrite(out)
            throw error
        }
        loadHolidayCalendar(context, region)
    }

private val civilDate = Regex("""(?i)\b(January|February|March|April|May|June|July|August|September|October|November|December)\s+(\d{1,2})(?:st|nd|rd|th)?\b""")
private val dayFirst = Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)?\s+(January|February|March|April|May|June|July|August|September|October|November|December)\b""")
private val markers = Regex("""(?:^|\s)\(?((?:[BPM]\.?(?:\s*[,/;]\s*|\s*)){1,3})\)?$""")

internal fun parseOfficialSriLankaCalendar(html: String, year: Int): List<RegionalHoliday> {
    val document = Jsoup.parse(html)
    val titles = document.select("title, h1, h2, h3, caption").text()
    require(titles.contains("bank holidays", ignoreCase = true) && titles.contains(year.toString())) {
        "Unrecognized official calendar title"
    }
    val records = document.select("tr").flatMap { row ->
        val cols = row.select("td").map { it.text() }.filter(String::isNotBlank)
        val index = cols.indexOfFirst { civilDate.containsMatchIn(it) || dayFirst.containsMatchIn(it) }
        if (index < 0 || index >= cols.lastIndex) return@flatMap emptyList()
        val monthFirst = civilDate.find(cols[index])
        val alternate = dayFirst.find(cols[index])
        val day = if (monthFirst != null) monthFirst.groupValues[2] else requireNotNull(alternate).groupValues[1]
        val month = if (monthFirst != null) monthFirst.groupValues[1] else requireNotNull(alternate).groupValues[2]
        val date = LocalDate.of(year, Month.valueOf(month.uppercase(Locale.ROOT)), day.toInt())
        val detail = cols.drop(index + 1).filterNot { value -> value.lowercase(Locale.ROOT) in weekdayNames }.joinToString(" ")
        val suffix = markers.find(detail)
        val kinds = suffix?.groupValues?.get(1)?.let { letters ->
            letters.filter { it in "BPM" }.toSet()
        }.orEmpty()
        val name = (if (suffix == null) detail else detail.substring(0, suffix.range.first)).trim()
        if (name.isBlank() || name.length > 180 || name.any { it.isISOControl() }) return@flatMap emptyList()
        val poya = name.contains("Poya", ignoreCase = true) && !name.startsWith("Day Following", ignoreCase = true)
        buildList {
            if (poya) add(RegionalHoliday(date, "Poya", name))
            if ('P' in kinds && !poya) add(RegionalHoliday(date, if (name.contains("Special", true)) "Special public" else "Public", name))
            if ('B' in kinds) add(RegionalHoliday(date, "Bank", name))
            if ('M' in kinds) add(RegionalHoliday(date, "Mercantile", name))
        }
    }.distinct().sortedBy { it.date }
    requireCompleteEdition(year, records)
    return records
}

private val weekdayNames = setOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

private fun requireCompleteEdition(year: Int, entries: List<RegionalHoliday>) {
    require(entries.all { it.date.year == year } &&
        entries.map { it.date.monthValue }.toSet().size == 12 &&
        entries.count { it.category == "Poya" } >= 12 &&
        entries.any { it.date == LocalDate.of(year, 2, 4) && it.category == "Public" } &&
        entries.any { it.date == LocalDate.of(year, 12, 25) && it.category == "Public" }) {
        "Incomplete holiday edition"
    }
}
