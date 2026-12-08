package com.example.ui.personal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.personal.*
import com.example.domain.scan.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SmartScanReview(
    row: ScanEmployee, cells: List<ScanCell>, parser: ShiftInterpreter, shifts: List<Shift>, categories: List<LeaveCategory>,
    stored: Map<String, PersonalRecord>, accepted: List<PersonalRecord>, excluded: Map<Int, Boolean>, selectedReplacements: Set<String>,
    initiallyUnresolved: Boolean, motion: Boolean, change: (Int, String) -> Unit, exclude: (Int, Boolean) -> Unit,
    replace: (String, Boolean) -> Unit,
) {
    var unresolvedOnly by rememberSaveable(row.label) { mutableStateOf(initiallyUnresolved) }
    var selected by rememberSaveable(row.label) { mutableIntStateOf(-1) }
    var raw by rememberSaveable { mutableStateOf(false) }
    val resolved = cells.map { if (it.uncertain) null else parser.record(it.day.toString(), it.raw) }
    val counts = accepted.groupingBy { it.key }.eachCount()
    val duplicate = counts.filterValues { it > 1 }.keys
    val pending = cells.indices.filter { resolved[it] == null || resolved[it]?.key in duplicate }
    val displayed = if (unresolvedOnly) pending else cells.indices.toList()

    Text(row.label, style = MaterialTheme.typography.titleLarge)
    Text("${cells.minOf { it.day }} to ${cells.maxOf { it.day }} · ${pending.size} to review")
    ToggleRow("Show unresolved only", unresolvedOnly) { unresolvedOnly = it }
    if (displayed.isEmpty()) Text("All dates reviewed")
    displayed.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            week.forEach { index ->
                val entry = resolved[index]
                val flagged = entry == null || entry.key in duplicate
                val state = when {
                    excluded[index] == true -> "Excluded"
                    flagged -> if (cells[index].raw.isBlank()) "Missing" else "Review"
                    entry?.key in selectedReplacements -> "Replace"
                    entry?.key in stored -> "Saved"
                    else -> "Ready"
                }
                val modifier = Modifier.weight(1f).height(58.dp)
                if (state == "Ready" && entry is Duty) {
                    RosterCell(cells[index].day, listOf(entry), null, emptyList(), false, modifier) {
                        selected = index
                        raw = false
                    }
                } else Surface(onClick = { selected = index; raw = false }, modifier = modifier,
                    shape = RoundedCornerShape(12.dp),
                    color = if (flagged) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (flagged) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                ) {
                    Column(verticalArrangement = Arrangement.Center, horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Text(cells[index].day.dayOfMonth.toString(), fontWeight = FontWeight.SemiBold)
                        Text(state, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    val cell = cells.getOrNull(selected) ?: return
    val entry = resolved[selected]
    val old = entry?.key?.let(stored::get)
    val allowReplacement = entry is Duty && old is Duty && counts[entry.key] == 1 && old != entry
    AlertDialog(
        onDismissRequest = { selected = -1 },
        title = { Text(formattedDate(cell.day)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                val source = row.cells[selected].raw
                Text(if (source.isBlank()) "No code read" else "Source · $source")
                when {
                    cell.uncertain -> Text("Needs confirmation")
                    entry == null -> Text("Choose a duty or leave to include this date.")
                    entry.key in duplicate -> Text("Competing entries share a date. Exclude the duplicate.")
                    old != null -> Text(if (old is Duty) "Saved duty · ${old.label}" else "A saved record already exists.")
                    entry is Duty -> Text("Selected duty · ${entry.label}")
                }
                val choices = listOf("M", "E", "N", "FD", "M+N", "E+N", "FD+N", "OFF", "PH") +
                    categories.map { "LEAVE:${it.name}" } + shifts.map { it.code }.filterNot { it in setOf("M", "E", "N", "FD") }
                ExpressiveChoices(choices, cell.raw, { value -> change(selected, value); exclude(selected, false); selected = -1 }, motion = motion)
                if (entry != null) ToggleRow("Include this date", excluded[selected] != true) { value -> exclude(selected, !value) }
                if (allowReplacement && entry != null) ToggleRow("Replace the saved duty", entry.key in selectedReplacements) {
                    replace(entry.key, it)
                }
                if (raw) {
                    var input by remember(selected) { mutableStateOf(cell.raw) }
                    Field(input, { input = it.take(60) }, "Roster code")
                    TextButton(enabled = parser.resolve(input) != null, onClick = {
                        change(selected, input); exclude(selected, false); selected = -1
                    }) { Text("Confirm code") }
                } else TextButton(onClick = { raw = true }) { Text("Enter code manually") }
                if (cell.uncertain && parser.resolve(cell.raw) != null) TextButton(onClick = {
                    change(selected, cell.raw); exclude(selected, false); selected = -1
                }) { Text("Confirm read code") }
            }
        },
        confirmButton = { TextButton(onClick = { selected = -1 }) { Text("Done") } },
    )
}
