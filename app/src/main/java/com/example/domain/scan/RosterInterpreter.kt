package com.example.domain.scan

import com.example.domain.personal.*
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

internal data class ScanToken(
    val text: String, val x: Float, val y: Float, val width: Float, val height: Float, val confidence: Float = 1f,
)
internal data class ScanCell(val day: LocalDate, val raw: String, val uncertain: Boolean = false)
internal data class ScanEmployee(val page: Int, val label: String, val cells: List<ScanCell>)
internal enum class ScanOrientation { HORIZONTAL, VERTICAL }

private const val MIN_CONFIDENCE = 0.72f

internal fun interpretRoster(
    tokens: List<ScanToken>,
    period: List<LocalDate>,
    page: Int,
    orientation: ScanOrientation,
): List<ScanEmployee> {
    if (tokens.size < 5 || period.isEmpty()) return emptyList()
    val transposed = if (orientation == ScanOrientation.HORIZONTAL) tokens else tokens.map {
        ScanToken(it.text, it.y, it.x, it.height, it.width, it.confidence)
    }
    val height = transposed.map { it.height }.filter { it > 0 }.sorted().let { it.getOrNull(it.size / 2) ?: 12f }
    val rows = mutableListOf<MutableList<ScanToken>>()
    for (token in transposed.sortedBy { it.y }) {
        val row = rows.lastOrNull()
        if (row != null && abs(token.y - row.first().y) <= height * 0.65f) row.add(token)
        else rows.add(mutableListOf(token))
    }
    val headers = rows.map { row -> row.sortedBy { it.x }.mapNotNull { token ->
        if (token.confidence < MIN_CONFIDENCE) null else parseHeaderDate(token.text, period)?.let { token to it }
    } }
    val headerIndex = headers.indices.firstOrNull {
        val dates = headers[it].map { header -> header.second }
        dates.size >= 3 && dates.zipWithNext().all { (a, b) -> b > a }
    } ?: return emptyList()
    val columns = headers[headerIndex]
    val gap = columns.zipWithNext().map { (a, b) -> b.first.x - a.first.x }
        .sorted().let { it[it.size / 2] }
    if (gap <= 0) return emptyList()

    return rows.drop(headerIndex + 1).mapNotNull { row ->
        val label = row.filter { it.x < columns.first().first.x - gap * 0.57f }
            .sortedBy { it.x }.joinToString(" ") { it.text }.trim()
        if (label.isBlank()) return@mapNotNull null
        val cells = columns.map { (token, day) ->
            val matches = row.filter { abs(it.x - token.x) <= gap * 0.46f }
            ScanCell(day, matches.sortedBy { it.x }.joinToString(" ") { it.text }.trim(),
                uncertain = matches.any { it.confidence < MIN_CONFIDENCE })
        }
        if (cells.all { it.raw.isBlank() }) null else ScanEmployee(page, label, cells)
    }
}

internal fun parseHeaderDate(text: String, period: List<LocalDate>): LocalDate? {
    val clean = text.trim().trimEnd('.', ',')
    runCatching { LocalDate.parse(clean) }.getOrNull()?.let { return it.takeIf { it in period } }
    clean.toIntOrNull()?.let { number -> return period.singleOrNull { it.dayOfMonth == number } }
    val parts = clean.split('/', '-')
    if (parts.size != 2) return null
    val day = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    return period.singleOrNull { it.dayOfMonth == day && it.monthValue == month }
}

private val holidayCodes = setOf("PH", "HOL", "HOLIDAY")

internal fun resolveScanCell(cell: ScanCell, shifts: List<Shift>, leave: List<LeaveCategory>): PersonalRecord? {
    if (cell.uncertain) return null
    val value = cell.raw.trim().uppercase(Locale.ROOT)
    val day = cell.day.toString()
    if (value == "OFF") return Duty(day, emptyList(), DutyKind.OFF)
    if (value in holidayCodes) return Holiday(day, "Holiday marked on roster")
    // Leave codes remain explicit review choices so a department's AL code can take precedence.
    if (value.startsWith("LEAVE:")) {
        val name = leave.firstOrNull { it.name.equals(value.substringAfter(':').trim(), ignoreCase = true) }?.name ?: return null
        return Leave("scan:$day:$name", day, day, name, false, "")
    }
    if (value.isEmpty()) return null
    val tokens = value.split('+', '/').map(String::trim)
    val selected = tokens.map { code -> shifts.find { it.code == code } ?: return null }
    if (selected.distinctBy { it.code }.size != selected.size) return null
    return Duty(day, selected)
}


internal data class ScanImportSelection(
    val available: List<PersonalRecord>, val conflicts: Set<String>, val existing: Int,
)

internal fun selectImportableRecords(records: List<PersonalRecord>, existingKeys: Set<String>): ScanImportSelection {
    val candidates = records.groupBy { it.key }
    val conflicts = candidates.filter { (key, values) -> key !in existingKeys && values.size > 1 }.keys
    return ScanImportSelection(
        available = candidates.filterKeys { it !in existingKeys && it !in conflicts }.values.map { it.single() },
        conflicts = conflicts,
        existing = records.count { it.key in existingKeys },
    )
}
