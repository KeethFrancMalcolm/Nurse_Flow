package com.example.domain.scan

import com.example.domain.personal.LeaveCategory
import com.example.domain.personal.Shift
import java.util.Locale
import kotlinx.serialization.Serializable

@Serializable
internal data class RosterTemplate(
    val name: String,
    val orientation: String,
    val cycleDay: Int,
    val employee: String,
    val originalPage: Int,
    val codes: Map<String, String>,
    val rowCorners: List<Float> = emptyList(),
    val rotation: Int = 0,
) {
    fun suggestRow(rows: List<ScanEmployee>): Int? {
        val matches = rows.indices.filter { rows[it].label.equals(employee, ignoreCase = true) }
        return matches.singleOrNull() ?: matches.singleOrNull { rows[it].page == originalPage }
    }

    fun apply(cell: ScanCell): ScanCell {
        if (cell.uncertain) return cell
        val replacement = codes[scanCode(cell.raw)] ?: return cell
        return cell.copy(raw = replacement)
    }
}

internal fun approvedRosterCodes(
    row: ScanEmployee, corrections: Map<Int, String>, shifts: List<Shift>, leave: List<LeaveCategory>,
): Map<String, String> {
    val changes = corrections.mapNotNull { (index, correctedCode) ->
        val cell = row.cells.getOrNull(index) ?: return@mapNotNull null
        val original = scanCode(cell.raw)
        val corrected = scanCode(correctedCode)
        if (cell.uncertain || original.isBlank() || original.length > 60 || corrected.isBlank()) return@mapNotNull null
        if (resolveScanCell(cell, shifts, leave) != null) return@mapNotNull null
        original.takeIf { resolveScanCell(cell.copy(raw = corrected), shifts, leave) != null }?.let { it to corrected }
    }.groupBy({ it.first }, { it.second })
    return changes.filterValues { it.distinct().size == 1 }.mapValues { (_, replacements) -> replacements.first() }
}

private fun scanCode(value: String) = value.trim().uppercase(Locale.ROOT)
