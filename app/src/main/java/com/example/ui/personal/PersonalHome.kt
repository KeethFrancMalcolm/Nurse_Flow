package com.example.ui.personal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.personal.monthlyReport
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import kotlin.math.sin
import com.example.data.personal.RegionalHoliday
import com.example.domain.personal.*
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

@Composable
internal fun HomePage(
    prefs: PersonalPreferences, data: List<PersonalRecord>, hasDraft: Boolean,
    owner: String, regional: List<RegionalHoliday>, onDate: (String) -> Unit, onProfile: () -> Unit,
    onPaint: () -> Unit, onOvertime: () -> Unit, onLeave: () -> Unit, onImport: () -> Unit,
) {
    val feedback = LocalHapticFeedback.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = LocalDateTime.now()
                delay(30_000)
            }
        }
    }
    val today = now.toLocalDate()
    val date = today.toString()
    val duties = data.filterIsInstance<Duty>()
    val leaves = data.filterIsInstance<Leave>()
    val holidays = data.filterIsInstance<Holiday>()
    val current = duties.filter { it.date == date }
    val intervals = duties.filter { it.date >= today.minusDays(1).toString() }.flatMap { duty ->
        duty.shifts.map { shift -> shift to interval(duty.date, shift.start, shift.end) }
    }.sortedBy { it.second.start }
    val active = intervals.firstOrNull { (_, interval) -> now >= interval.start && now < interval.end }
    val next = intervals.firstOrNull { it.second.start > now }
    val conflict = intervals.map { it.second }.zipWithNext().firstOrNull { (first, second) ->
        second.start > now && ChronoUnit.MINUTES.between(first.end, second.start) < prefs.restHours * 60
    }
    val month = YearMonth.from(today).minusMonths(if (today.dayOfMonth < prefs.cycleDay) 1 else 0)
    val period = rosterDays(month, prefs.cycleDay)
    val report = remember(data, period) { monthlyReport(data, period) }
    val periodDuties = duties.filter { it.date in period.first().toString()..period.last().toString() }
    val leaveDays = period.count { day -> leaves.any { it.includes(day.toString()) } }
    Page(title = "NurseFlow", expressive = prefs.motion, supporting = "Self-managed workspace") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Self-managed · ${formattedDate(today)}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                if (prefs.name.isNotBlank()) Text("Hello, ${prefs.name}", style = MaterialTheme.typography.headlineSmall)
                else Text("Your shift overview", style = MaterialTheme.typography.headlineSmall)
            }
            IconButton(
                onClick = onProfile,
                modifier = Modifier.size(52.dp).semantics { contentDescription = "Open profile" },
            ) { PersonalAvatar(owner, prefs.photoVersion, 48) }
        }
        ToneCard(MaterialTheme.colorScheme.primaryContainer, Modifier.clickable { onDate(date) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.CalendarMonth, MaterialTheme.colorScheme.surface, 46)
                Column {
                    Text("Today’s duty", style = MaterialTheme.typography.labelLarge)
                    Text(active?.first?.name ?: current.joinToString(" · ") { it.label }.ifBlank {
                        leaves.firstOrNull { it.includes(date) }?.category ?: "No duty planned"
                    }, style = MaterialTheme.typography.headlineMedium)
                }
            }
            current.flatMap { it.shifts }.forEach { Text("${it.name}  ${it.start}–${it.end}") }
            if (active != null) {
                if (active.second.start.toLocalDate() != today) {
                    Text("${active.first.name}  ${active.first.start}–${active.first.end} · started yesterday")
                }
                val elapsed = ChronoUnit.MINUTES.between(active.second.start, now)
                val progress = (elapsed.toFloat() / active.second.minutes).coerceIn(0f, 1f)
                if (prefs.waveProgress) WavyDutyProgress(progress)
                else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text("${(active.second.minutes - elapsed).asHours()} remaining", style = MaterialTheme.typography.bodySmall)
            }
            Text(if (next == null) "Open the calendar to plan your next duty"
                else "Next · ${next.first.name} in ${ChronoUnit.MINUTES.between(now, next.second.start).asHours()}")
            (holidays.filter { it.date == date }.map { it.name } + regional.filter { it.date == today }.map { it.name })
                .forEach { Text(it, style = MaterialTheme.typography.labelLarge) }
        }
        Text("Current roster period: ${report.period}", style = MaterialTheme.typography.titleMedium)
        Text("This week", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            repeat(7) { offset ->
                val day = monday.plusDays(offset.toLong())
                val key = day.toString()
                RosterCell(day, duties.filter { it.date == key }, leaves.firstOrNull { it.includes(key) },
                    holidays.filter { it.date == key }.map { it.name } + regional.filter { it.date == day }.map { it.name },
                    day == today, Modifier.weight(1f).height(51.dp)) { onDate(key) }
            }
        }
        ActionTile("AI roster scanner", Icons.Rounded.AutoAwesome, Modifier.fillMaxWidth(), "Recognize and review duties on this device",
            motion = prefs.motion, featured = true) {
            when (prefs.haptics) {
                "Subtle" -> feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                "Expressive" -> feedback.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            onImport()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTile(if (hasDraft) "Resume painting" else "Paint duties", Icons.Rounded.Brush, Modifier.weight(1f),
                motion = prefs.motion, onClick = onPaint)
            ActionTile("Log overtime", Icons.Rounded.Schedule, Modifier.weight(1f), motion = prefs.motion, onClick = onOvertime)
        }
        ActionTile("Record leave", Icons.Rounded.EventAvailable, Modifier.fillMaxWidth(), motion = prefs.motion, onClick = onLeave)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToneCard(MaterialTheme.colorScheme.surfaceContainerHigh, Modifier.weight(1f)) {
                Text(report.scheduled.asHours(), style = MaterialTheme.typography.headlineSmall)
                Text("Scheduled")
                if (report.actual > 0) Text("Actual · ${report.actual.asHours()}")
            }
            ToneCard(MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f)) {
                Text(report.overtime.asHours(), style = MaterialTheme.typography.headlineSmall)
                Text("Personal overtime · logged start dates")
            }
        }
        Text("${periodDuties.count { it.kind != DutyKind.OFF }} duties · $leaveDays leave days · ${periodDuties.count { it.kind == DutyKind.OFF }} off",
            style = MaterialTheme.typography.bodyMedium)
        if (conflict != null) ToneCard(MaterialTheme.colorScheme.errorContainer) {
            Text(if (conflict.second.start < conflict.first.end) "Upcoming duties overlap" else "Short rest between duties")
            Text("Review duties around ${formattedDate(conflict.second.start.toLocalDate())}.")
        }
    }
}


@Composable
private fun WavyDutyProgress(progress: Float) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(14.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }) {
        val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        val inset = stroke.width / 2
        val trackWidth = (size.width - 2 * inset).coerceAtLeast(0f)
        fun segment(fraction: Float): Path = Path().apply {
            moveTo(inset, size.height / 2)
            val width = trackWidth * fraction
            val steps = (width / 2).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val x = width * i / steps
                val y = (sin(x.toDouble() / 4.dp.toPx()) * 2.6.dp.toPx()).toFloat()
                lineTo(inset + x, size.height / 2 + y)
            }
        }
        drawPath(segment(1f), colors.surfaceContainerHighest, style = stroke)
        if (progress > 0f) drawPath(segment(progress), colors.primary, style = stroke)
    }
}
