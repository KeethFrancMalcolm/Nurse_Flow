package com.example.domain.scan

import java.time.LocalDate
import java.util.Locale

internal data class RosterTable(val label: String, val rows: List<List<String>>)

internal fun readDelimitedRoster(text: String): RosterTable {
    val contents = text.trimStart('\uFEFF')
    val separator = if (contents.lineSequence().firstOrNull { it.isNotBlank() }?.contains('\t') == true) '\t' else ','
    val rows = mutableListOf<List<String>>()
    val cells = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var closedQuote = false
    var at = 0
    fun finishField() {
        require(cells.size < 128) { "Too many columns" }
        cells.add(field.toString().trim())
        field.clear()
        closedQuote = false
    }
    fun finishRow() {
        finishField()
        if (cells.any(String::isNotBlank)) {
            require(rows.size < 5000) { "Too many rows" }
            rows.add(cells.toList())
        }
        cells.clear()
    }

    while (at < contents.length) {
        val char = contents[at++]
        if (quoted) {
            when {
                char != '"' -> field.append(char)
                at < contents.length && contents[at] == '"' -> { field.append('"'); at++ }
                else -> { quoted = false; closedQuote = true }
            }
        } else when (char) {
            separator -> finishField()
            '\r', '\n' -> {
                if (char == '\r' && at < contents.length && contents[at] == '\n') at++
                finishRow()
            }
            '"' -> {
                require(field.isEmpty() && !closedQuote) { "Unexpected quote" }
                quoted = true
            }
            else -> if (!closedQuote) field.append(char) else require(char == ' ') { "Unexpected text after quote" }
        }
        require(field.length < 512) { "A roster cell is too long" }
    }
    require(!quoted) { "An open quote was not closed" }
    if (cells.isNotEmpty() || field.isNotEmpty() || closedQuote) finishRow()
    return RosterTable("Document", rows)
}

/** Parses the bounded cell grid emitted by the existing XLSX loader, retaining sheet boundaries. */
internal fun readRosterWorksheets(grid: String): List<RosterTable> {
    val sheetPrefix = "=== SHEET: "
    val addressed = Regex("(?:^| \\| )([A-Z]{1,3})(\\d+)=")
    val tables = mutableListOf<RosterTable>()
    var label = "Worksheet"
    val rows = mutableListOf<List<String>>()
    for (line in grid.lineSequence()) {
        if (line.startsWith(sheetPrefix)) {
            if (rows.isNotEmpty()) {
                tables.add(RosterTable(label, rows.toList()))
                rows.clear()
            }
            label = line.removePrefix(sheetPrefix).removeSuffix(" ===").take(80)
            continue
        }
        if (!line.startsWith("Row ") || ": " !in line) continue
        val body = line.substringAfter(": ")
        val cells = addressed.findAll(body).toList()
        val result = mutableListOf<String>()
        for ((index, cell) in cells.withIndex()) {
            val column = cell.groupValues[1].fold(0) { value, letter -> value * 26 + (letter - 'A' + 1) } - 1
            if (column >= 128) continue
            while (result.size <= column) result.add("")
            val end = cells.getOrNull(index + 1)?.range?.first ?: body.length
            result[column] = body.substring(cell.range.last + 1, end).trim().take(512)
        }
        if (result.any(String::isNotBlank)) {
            require(rows.size < 5000) { "Too many worksheet rows" }
            rows.add(result)
        }
    }
    if (rows.isNotEmpty()) tables.add(RosterTable(label, rows.toList()))
    return tables
}

internal fun interpretRosterTables(
    tables: List<RosterTable>,
    period: List<LocalDate>,
    orientation: ScanOrientation,
): List<ScanEmployee> = tables.flatMapIndexed { page, table ->
    val direct = table.readDirectRows(page, period)
    if (direct != null) direct else table.readGrid(page, period, orientation)
}

private fun RosterTable.readDirectRows(page: Int, period: List<LocalDate>): List<ScanEmployee>? {
    val header = rows.firstOrNull()?.map { it.trim().lowercase(Locale.ROOT) } ?: return null
    val date = header.indexOf("date")
    val shift = header.indexOf("shift")
    if (date < 0 || shift < 0) return null
    val employee = header.indexOfFirst { it in setOf("name", "employee", "nurse", "employee name") }
    val id = header.indexOfFirst { it in setOf("id", "employee id", "staff id", "employee number") }
    val grouped = linkedMapOf<String, MutableList<ScanCell>>()
    for (row in rows.drop(1)) {
        val day = structuredDate(row.getOrNull(date).orEmpty(), period, allowOutsidePeriod = true) ?: continue
        val label = listOfNotNull(row.getOrNull(employee), row.getOrNull(id))
            .filter(String::isNotBlank).joinToString(" · ").ifBlank { "Roster rows" }
        grouped.getOrPut(label) { mutableListOf() }.add(ScanCell(day, row.getOrNull(shift).orEmpty()))
    }
    return grouped.map { (label, cells) -> ScanEmployee(page, "${this.label} · $label", cells.sortedBy { it.day }) }
}


private fun RosterTable.readGrid(page: Int, period: List<LocalDate>, orientation: ScanOrientation): List<ScanEmployee> {
    val grid = if (orientation == ScanOrientation.HORIZONTAL) rows else {
        val width = rows.maxOfOrNull { it.size } ?: return emptyList()
        List(width) { column -> rows.map { it.getOrNull(column).orEmpty() } }
    }
    val headerIndex = grid.indexOfFirst { row ->
        val days = row.mapNotNull { structuredDate(it, period, allowOutsidePeriod = false) }
        days.size >= 2 && days.zipWithNext().all { (a, b) -> a < b }
    }
    if (headerIndex < 0) return emptyList()
    val dates = grid[headerIndex].mapIndexedNotNull { index, value ->
        structuredDate(value, period, allowOutsidePeriod = false)?.let { index to it }
    }
    return grid.drop(headerIndex + 1).mapNotNull { row ->
        val employee = row.take(dates.first().first).filter(String::isNotBlank).joinToString(" ")
        if (employee.isBlank()) null else {
            val cells = dates.map { (column, date) -> ScanCell(date, row.getOrNull(column).orEmpty()) }
            if (cells.all { it.raw.isBlank() }) null else ScanEmployee(page, "$label · $employee", cells)
        }
    }
}

private fun structuredDate(value: String, period: List<LocalDate>, allowOutsidePeriod: Boolean): LocalDate? {
    val date = runCatching { LocalDate.parse(value.trim()) }.getOrNull()
        ?: value.trim().toLongOrNull()?.takeIf { it in 36526..73415 }?.let { LocalDate.of(1899, 12, 30).plusDays(it) }
    if (date != null) return date.takeIf { allowOutsidePeriod || it in period }
    return parseHeaderDate(value, period)
}
