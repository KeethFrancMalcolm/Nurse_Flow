package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.ui.theme.LocalDarkAppearance
import com.example.data.personal.RegionalHoliday
import java.time.YearMonth
import java.time.Month
import java.time.format.TextStyle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
internal fun CalendarPage(
    period: List<LocalDate>, data: List<PersonalRecord>, selected: String, regional: List<RegionalHoliday>,
    onDate: (String) -> Unit, onStep: (Long) -> Unit, onPaint: () -> Unit,
    onEdit: (String, PersonalRecord?) -> Unit,
) {
    val duties = data.filterIsInstance<Duty>()
    val leave = data.filterIsInstance<Leave>()
    val holidays = data.filterIsInstance<Holiday>()
    val report = monthlySummary(data, period)
    Page(title = "Calendar") {
        PeriodHeader(period, onStep)
        CalendarGrid(period, duties, leave, holidays, regional, setOf(selected), onDate)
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
            regional.filter { it.date.toString() == selected }.forEach {
                Text("${it.name} · ${it.category}", style = MaterialTheme.typography.labelLarge)
            }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeriodHeader(period: List<LocalDate>, step: (Long) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = YearMonth.from(period.first())
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = { step(-1) }) { Icon(Icons.Rounded.ChevronLeft, "Previous period") }
        TextButton(onClick = { open = true }) {
            Text("${formattedDate(period.first())} – ${formattedDate(period.last())} ${period.last().year}",
                style = MaterialTheme.typography.titleMedium)
        }
        IconButton(onClick = { step(1) }) { Icon(Icons.Rounded.ChevronRight, "Next period") }
    }
    if (open) {
        var year by rememberSaveable { mutableStateOf(current.year.toString()) }
        val chosenYear = year.toIntOrNull()?.takeIf { it in 1900..2200 }
        val today = LocalDate.now()
        val thisMonth = YearMonth.from(today)
        val jump: (YearMonth) -> Unit = { target ->
            step(java.time.temporal.ChronoUnit.MONTHS.between(current, target))
            open = false
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Jump to roster period") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { year = ((chosenYear ?: current.year) - 1).coerceAtLeast(1900).toString() }) {
                            Icon(Icons.Rounded.ChevronLeft, "Previous year")
                        }
                        OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) },
                            Modifier.weight(1f), singleLine = true, label = { Text("Year") },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        IconButton(onClick = { year = ((chosenYear ?: current.year) + 1).coerceAtMost(2200).toString() }) {
                            Icon(Icons.Rounded.ChevronRight, "Next year")
                        }
                    }
                    Month.entries.chunked(3).forEach { row ->
                        Row {
                            row.forEach { month ->
                                val selected = month == current.month && chosenYear == current.year
                                val now = month == thisMonth.month && chosenYear == thisMonth.year
                                val name = month.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + if (now) " •" else ""
                                if (selected) FilledTonalButton({ chosenYear?.let { jump(YearMonth.of(it, month)) } },
                                    Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text(name) }
                                else TextButton({ chosenYear?.let { jump(YearMonth.of(it, month)) } }, Modifier.weight(1f),
                                    enabled = chosenYear != null, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(name) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                jump(thisMonth.minusMonths(if (today.dayOfMonth < period.first().dayOfMonth) 1 else 0))
            }) { Text("Today") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun RosterCell(
    day: LocalDate, duty: List<Duty>, leave: Leave?, holidayNames: List<String>,
    selected: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val dark = LocalDarkAppearance.current
    val colors = MaterialTheme.colorScheme
    val segments = dutySegments(duty, leave, holidayNames.isNotEmpty(), dark)
    val label = duty.joinToString("+") { it.label }.ifBlank { leave?.category?.take(3).orEmpty() }
    val today = day == LocalDate.now()
    val details = (listOf(day.toString(), label) + holidayNames).filter(String::isNotBlank).joinToString(", ")
    Surface(
        modifier = modifier, shape = RoundedCornerShape(11.dp),
        color = colors.surfaceContainerLow,
        contentColor = if (segments.isEmpty()) colors.onSurface else dutyForeground(dark),
        border = if (selected || today) BorderStroke(if (selected) 2.dp else 1.dp, colors.primary) else null,
    ) {
        Box(Modifier.fillMaxSize().clickable(onClick = onClick).semantics { contentDescription = details }) {
            if (segments.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
                val width = size.width / segments.size
                segments.forEachIndexed { index, color ->
                    drawRect(color, Offset(index * width, 0f), Size(width + 0.5f, size.height))
                }
            }
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day.dayOfMonth.toString() + if (holidayNames.isEmpty()) "" else "•",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected || today) FontWeight.Bold else FontWeight.Normal)
                if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CalendarGrid(
    period: List<LocalDate>, duties: List<Duty>, leaves: List<Leave>, holidays: List<Holiday>, regional: List<RegionalHoliday>,
    selected: Set<String>, onTap: (String) -> Unit, onStroke: ((Set<String>) -> Unit)? = null,
) {
    val cells = List(period.first().dayOfWeek.value - 1) { null } + period
    val weeks = cells.chunked(7)
    val dutiesByDate = remember(duties) { duties.groupBy { it.date } }
    val holidaysByDate = remember(holidays) { holidays.groupBy({ it.date }, { it.name }) }
    val regionalByDate = remember(regional) { regional.groupBy({ it.date }, { it.name }) }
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
                            val duty = dutiesByDate[date].orEmpty()
                            val leave = leaves.firstOrNull { it.includes(date) }
                            val names = holidaysByDate[date].orEmpty() + regionalByDate[day].orEmpty()
                            RosterCell(day, duty, leave, names, date in selected || date in brushPreview,
                                Modifier.weight(1f).height(cellHeight).padding(2.dp)) { onTap(date) }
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
    period: List<LocalDate>, onStep: (Long) -> Unit, data: List<PersonalRecord>, regional: List<RegionalHoliday>,
    motion: Boolean,
    busy: Boolean, close: () -> Unit, feedback: () -> Unit,
    update: ((PaintDraft) -> PaintDraft) -> Unit, save: () -> Unit,
) {
    val shifts = data.shiftDefinitions()
    val categories = data.leaveCategories()
    val draft = data.filterIsInstance<PaintDraft>().firstOrNull() ?: PaintDraft()
    var mode by rememberSaveable { mutableStateOf("Duty") }
    var advanced by rememberSaveable { mutableStateOf(false) }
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
        CalendarGrid(period, duties, leave, data.filterIsInstance<Holiday>(), regional, selection.toSet(), {
            if (mode == "Select" && it in selection) selection = selection - it else applyStroke(setOf(it))
        }, onStroke = applyStroke)
        Text("${minutesInDays(duties.flatMap(Duty::intervals), period).asHours()} scheduled · ${draft.edits.size} draft dates")
        Text(if (mode == "Select") "Selection tool · choose dates" else "Brush · tap a day or drag across the grid",
            style = MaterialTheme.typography.labelLarge)
        val tools = listOf("Morning", "Evening", "Night", "Full Day", "OFF", "Leave", "Erase")
        val tool = if (mode != "Duty") mode else when (codes.toSet()) {
            setOf("M") -> "Morning"; setOf("E") -> "Evening"; setOf("N") -> "Night"; setOf("M", "E") -> "Full Day"
            else -> ""
        }
        ExpressiveChoices(tools, tool, { choice ->
            feedback()
            when (choice) {
                "Morning", "Evening", "Night", "Full Day" -> {
                    mode = "Duty"
                    codes = when (choice) {
                        "Morning" -> listOf("M"); "Evening" -> listOf("E"); "Night" -> listOf("N"); else -> listOf("M", "E")
                    }
                }
                else -> mode = choice
            }
        }, motion = motion)
        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced tools" else "Combined shifts and selection") }
        if (advanced) {
            ExpressiveChoices(listOf("Combine shifts", "Select"), if (mode == "Duty") "Combine shifts" else mode,
                { mode = if (it == "Select") "Select" else "Duty"; feedback() }, motion = motion)
            if (mode == "Duty") FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shifts.forEach { shift ->
                    FilterChip(shift.code in codes, {
                        codes = if (shift.code in codes) codes - shift.code else codes + shift.code
                        feedback()
                    }, label = { Text(shift.code) }, leadingIcon = {
                        Box(Modifier.size(12.dp).background(semanticShift(shift, LocalDarkAppearance.current), RoundedCornerShape(4.dp)))
                    })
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
