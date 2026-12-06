package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.personal.PersonalReport
import com.example.domain.personal.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun formattedDate(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

@Composable
internal fun HomePage(
    prefs: PersonalPreferences, data: List<PersonalRecord>, report: PersonalReport, hasDraft: Boolean,
    onPaint: () -> Unit, onOvertime: () -> Unit, onLeave: () -> Unit, onImport: () -> Unit,
) {
    val today = LocalDate.now()
    val duties = data.filterIsInstance<Duty>()
    val current = duties.filter { it.date == today.toString() }
    val leave = data.filterIsInstance<Leave>().firstOrNull { it.includes(today.toString()) }
    val holiday = data.filterIsInstance<Holiday>().firstOrNull { it.date == today.toString() }
    val upcoming = duties.filter { it.date > today.toString() && it.kind != DutyKind.OFF }.minByOrNull { it.date }
    val upcomingIntervals = duties.filter { it.date >= today.minusDays(1).toString() }
        .flatMap(Duty::intervals).sortedBy { it.start }
    val conflict = upcomingIntervals.zipWithNext().firstOrNull { (first, second) ->
        second.start.toLocalDate() >= today &&
            java.time.temporal.ChronoUnit.MINUTES.between(first.end, second.start) < prefs.restHours * 60
    }
    Page(title = "NurseFlow") {
        Text(stringResource(R.string.personal_self_managed), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        ToneCard(MaterialTheme.colorScheme.primaryContainer) {
            IconTile(Icons.Rounded.CalendarMonth, MaterialTheme.colorScheme.surface, 50)
            Text("Today · ${formattedDate(today)}", style = MaterialTheme.typography.titleMedium)
            Text(
                current.joinToString(" · ") { it.label }.ifBlank { leave?.category ?: "No duty planned" },
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold,
            )
            current.flatMap { it.shifts }.forEach { Text("${it.name} · ${it.start}–${it.end}") }
            if (holiday != null) Text(holiday.name)
            Text(if (upcoming == null) "No upcoming duty" else "Next · ${upcoming.label} on ${formattedDate(LocalDate.parse(upcoming.date))}")
        }
        Text("Current roster period: ${report.period}", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToneCard(MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f)) {
                Text(report.scheduled.asHours(), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.personal_scheduled))
            }
            ToneCard(MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f)) {
                Text(report.overtime.asHours(), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.personal_personal_overtime))
            }
        }
        if (conflict != null) ToneCard(MaterialTheme.colorScheme.errorContainer) {
            val (first, second) = conflict
            Text(if (second.start < first.end) "Upcoming duties overlap" else "Short rest between duties")
            Text("Review duties around ${formattedDate(second.start.toLocalDate())}.")
        }
        Button(onClick = onPaint, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Brush, null)
            Spacer(Modifier.width(8.dp))
            Text(if (hasDraft) "Resume duty painting" else "Paint duties")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onOvertime, Modifier.weight(1f)) { Text(stringResource(R.string.personal_log_overtime)) }
            FilledTonalButton(onLeave, Modifier.weight(1f)) { Text(stringResource(R.string.personal_record_leave)) }
        }
        TextButton(onClick = onImport) { Text(stringResource(R.string.personal_import_a_roster)) }
    }
}

@Composable
internal fun CalendarPage(
    period: List<LocalDate>, data: List<PersonalRecord>, selected: String,
    onDate: (String) -> Unit, onStep: (Long) -> Unit, onPaint: () -> Unit,
    onEdit: (String, PersonalRecord?) -> Unit,
) {
    val duties = data.filterIsInstance<Duty>()
    val leave = data.filterIsInstance<Leave>()
    val holidays = data.filterIsInstance<Holiday>()
    val report = monthlySummary(data, period)
    Page(title = "Calendar") {
        PeriodHeader(period, onStep)
        CalendarGrid(period, duties, leave, holidays, setOf(selected), onDate)
        Text(report, style = MaterialTheme.typography.titleMedium)
        Button(onPaint, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Brush, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.personal_paint_duties))
        }
        ToneCard {
            Text(formattedDate(LocalDate.parse(selected)), style = MaterialTheme.typography.titleLarge)
            val current = duties.filter { it.date == selected }
            if (current.isEmpty()) Text(stringResource(R.string.personal_unassigned))
            current.forEach { duty ->
                ListItem(
                    headlineContent = { Text(duty.label) },
                    supportingContent = { Text(duty.shifts.joinToString(" · ") { "${it.start}–${it.end}" }.ifBlank { "Day off" }) },
                    modifier = Modifier.clickable { onEdit("duty", duty) },
                )
            }
            leave.filter { it.includes(selected) }.forEach {
                TextButton(onClick = { onEdit("leave", it) }) { Text("${it.category} leave") }
            }
            val holiday = holidays.find { it.date == selected }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current.none { it.slot.isEmpty() }) TextButton(onClick = { onEdit("duty", null) }) { Text(stringResource(R.string.personal_set_duty)) }
                TextButton(onClick = { onEdit("additional", null) }) { Text(stringResource(R.string.personal_additional_duty)) }
            }
            TextButton(onClick = { onEdit("holiday", holiday) }) { Text(holiday?.name ?: "Mark public holiday") }
        }
    }
}

private fun monthlySummary(data: List<PersonalRecord>, period: List<LocalDate>): String {
    val minutes = minutesInDays(data.filterIsInstance<Duty>().flatMap(Duty::intervals), period)
    return "${minutes.asHours()} scheduled this period"
}

@Composable
internal fun PeriodHeader(period: List<LocalDate>, step: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = { step(-1) }) { Icon(Icons.Rounded.ChevronLeft, "Previous period") }
        Text("${formattedDate(period.first())} – ${formattedDate(period.last())} ${period.last().year}", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { step(1) }) { Icon(Icons.Rounded.ChevronRight, "Next period") }
    }
}

@Composable
private fun CalendarGrid(
    period: List<LocalDate>, duties: List<Duty>, leaves: List<Leave>, holidays: List<Holiday>,
    selected: Set<String>, onTap: (String) -> Unit, onStroke: ((Set<String>) -> Unit)? = null,
) {
    val cells = List(period.first().dayOfWeek.value - 1) { null } + period
    val weeks = cells.chunked(7)
    val cellHeight = 54.dp
    val pxHeight = with(LocalDensity.current) { cellHeight.toPx() }
    val updatedStroke by rememberUpdatedState(onStroke)
    var brushPreview by remember { mutableStateOf(setOf<String>()) }
    Column {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Box(Modifier.weight(1f).height(28.dp), contentAlignment = Alignment.Center) {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val drag = if (onStroke == null) Modifier else Modifier.pointerInput(cells, pxHeight) {
            val path = linkedSetOf<String>()
            var last: Offset? = null
            val capture: (Offset) -> Unit = capture@{ position ->
                if (position.x < 0 || position.x >= size.width || position.y < 0) return@capture
                val index = (position.y / pxHeight).toInt() * 7 + (position.x / size.width * 7).toInt()
                cells.getOrNull(index)?.toString()?.let { path.add(it) }
            }
            detectDragGestures(
                onDragStart = { point -> path.clear(); last = point; capture(point); brushPreview = path.toSet() },
                onDrag = { change, _ ->
                    val point = change.position
                    val before = last ?: point
                    val distance = (point - before).getDistance()
                    val steps = (distance / (minOf(pxHeight, size.width / 7f) / 2)).toInt().coerceIn(1, 100)
                    for (index in 1..steps) capture(before + (point - before) * (index.toFloat() / steps))
                    last = point
                    brushPreview = path.toSet()
                    change.consume()
                },
                onDragEnd = { updatedStroke?.invoke(path.toSet()); brushPreview = emptySet() },
                onDragCancel = { brushPreview = emptySet() },
            )
        }
        Column(Modifier.fillMaxWidth().then(drag)) {
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    (0..6).forEach { index ->
                        val day = week.getOrNull(index)
                        if (day == null) Spacer(Modifier.weight(1f).height(cellHeight)) else {
                            val date = day.toString()
                            val duty = duties.filter { it.date == date }
                            val leave = leaves.firstOrNull { it.includes(date) }
                            val holiday = holidays.any { it.date == date }
                            val isSelected = date in selected || date in brushPreview
                            val colors = duty.flatMap(Duty::shifts).map { Color(0xFF000000 or it.color.toLong(16)) }
                            val label = duty.joinToString(" ") { it.label }.ifBlank { leave?.category?.take(3) ?: "" }
                            val details = listOfNotNull(date, label.ifBlank { null }, "Public holiday".takeIf { holiday }).joinToString(", ")
                            Surface(
                                modifier = Modifier.weight(1f).height(cellHeight).padding(2.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                                    day == LocalDate.now() -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                            ) {
                                Column(
                                    Modifier.clickable { onTap(date) }.semantics { contentDescription = details }.padding(vertical = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(if (holiday) "${day.dayOfMonth}•" else day.dayOfMonth.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected || day == LocalDate.now()) FontWeight.Bold else FontWeight.Normal)
                                    if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    if (colors.isNotEmpty()) Canvas(Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(3.dp)) {
                                        val span = size.width / colors.size
                                        colors.forEachIndexed { i, color ->
                                            drawRect(color, Offset(i * span, 0f), Size(span, size.height))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaintPage(
    period: List<LocalDate>, onStep: (Long) -> Unit, data: List<PersonalRecord>,
    busy: Boolean, close: () -> Unit, feedback: () -> Unit,
    update: ((PaintDraft) -> PaintDraft) -> Unit, save: () -> Unit,
) {
    val shifts = data.shiftDefinitions()
    val categories = data.leaveCategories()
    val draft = data.filterIsInstance<PaintDraft>().firstOrNull() ?: PaintDraft()
    var mode by rememberSaveable { mutableStateOf("Duty") }
    var codes by rememberSaveable { mutableStateOf(listOf("M")) }
    var category by rememberSaveable { mutableStateOf("Annual") }
    var selection by rememberSaveable { mutableStateOf(listOf<String>()) }
    var clipboard by remember { mutableStateOf<List<PaintChange?>>(emptyList()) }

    val changeFor: (String) -> PaintChange = { day -> when (mode) {
        "Erase" -> PaintChange(null, erase = true)
        "OFF" -> PaintChange(Duty(day, emptyList(), DutyKind.OFF))
        "Leave" -> PaintChange(null, Leave("paint:$day", day, day, category, false, ""))
        else -> PaintChange(Duty(day, shifts.filter { it.code in codes }))
    } }

    val applyStroke: (Set<String>) -> Unit = stroke@{ dates ->
        if (dates.isEmpty() || busy) return@stroke
        feedback()
        if (mode == "Select") selection = (selection + dates).distinct().sorted()
        else if (mode != "Duty" || codes.isNotEmpty()) update { it.applyStroke(dates.associateWith(changeFor)) }
    }

    val duties = data.filterIsInstance<Duty>().filter { it.slot.isNotEmpty() || it.date !in draft.edits } +
        draft.edits.values.mapNotNull { it.duty }
    val leave = data.filterIsInstance<Leave>().filter { !it.id.startsWith("paint:") || it.firstDay !in draft.edits } +
        draft.edits.values.mapNotNull { it.leave }
    Page(title = "Paint duties", back = close) {
        PeriodHeader(period, onStep)
        CalendarGrid(period, duties, leave, data.filterIsInstance<Holiday>(), selection.toSet(), {
            if (mode == "Select" && it in selection) selection = selection - it else applyStroke(setOf(it))
        }, onStroke = applyStroke)
        Text("${minutesInDays(duties.flatMap(Duty::intervals), period).asHours()} scheduled · ${draft.edits.size} draft dates")
        ChoiceRow(listOf("Duty", "OFF", "Leave", "Erase", "Select"), mode) { mode = it; feedback() }
        if (mode == "Duty") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shifts.forEach { shift ->
                    FilterChip(shift.code in codes, {
                        codes = if (shift.code in codes) codes - shift.code else codes + shift.code
                        feedback()
                    }, label = { Text(shift.code) })
                }
            }
        }
        if (mode == "Leave") ChoiceRow(categories.map { it.name }, category) { category = it }
        if (mode == "Select") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    clipboard = selection.map { day ->
                        draft.edits[day] ?: duties.firstOrNull { it.date == day && it.slot.isEmpty() }?.let { PaintChange(it) }
                            ?: leave.firstOrNull { it.includes(day) }?.let { PaintChange(null, it) }
                    }
                }, enabled = selection.isNotEmpty()) { Text(stringResource(R.string.personal_copy_pattern)) }
                TextButton(onClick = {
                    val edits = selection.mapIndexedNotNull { index, date ->
                        clipboard[index % clipboard.size]?.let { pattern ->
                            date to pattern.copy(
                                duty = pattern.duty?.copy(date = date, history = emptyList(), slot = "", sourceId = ""),
                                leave = pattern.leave?.copy(id = "paint:$date", firstDay = date, lastDay = date),
                            )
                        }
                    }.toMap()
                    update { it.applyStroke(edits) }
                }, enabled = clipboard.isNotEmpty() && selection.isNotEmpty() && !busy) { Text(stringResource(R.string.personal_repeat_pattern)) }
                TextButton(onClick = { selection = emptyList() }, enabled = selection.isNotEmpty()) { Text(stringResource(R.string.personal_clear_selection)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { update(PaintDraft::undoStroke) }, enabled = draft.undo.isNotEmpty() && !busy) { Text(stringResource(R.string.personal_undo)) }
            OutlinedButton(onClick = { update(PaintDraft::redoStroke) }, enabled = draft.redo.isNotEmpty() && !busy) { Text(stringResource(R.string.personal_redo)) }
            Button(onClick = save, enabled = draft.edits.isNotEmpty() && !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.personal_save_roster)) }
        }
        if (busy) Text(stringResource(R.string.personal_saving_on_this_device))
        else if (draft.edits.isNotEmpty()) Text(stringResource(R.string.personal_draft_kept_on_this_device_save_roster_to_appl))
    }
}
