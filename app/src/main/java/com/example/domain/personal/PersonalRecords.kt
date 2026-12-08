package com.example.domain.personal

import com.example.domain.scan.RosterTemplate
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
internal data class Shift(
    val code: String,
    val name: String,
    val start: String,
    val end: String,
    val color: String,
)

internal val defaultShifts = listOf(
    Shift("M", "Morning", "07:00", "13:00", "F8CE83"),
    Shift("E", "Evening", "13:00", "19:00", "B8C8F8"),
    Shift("N", "Night", "19:00", "07:00", "C9B8E8"),
)

@Serializable
internal sealed interface PersonalRecord {
    val key: String
}

@Serializable
internal enum class DutyKind { SCHEDULED, CHANGED, EXCHANGED, ADDITIONAL, OFF }

@Serializable
internal data class Duty(
    val date: String,
    val shifts: List<Shift>,
    val kind: DutyKind = DutyKind.SCHEDULED,
    val note: String = "",
    val actualMinutes: Long? = null,
    val history: List<DutyRevision> = emptyList(),
    val slot: String = "",
    val sourceId: String = "",
) : PersonalRecord {
    override val key get() = "duty:$date:$slot"
    val label get() = if (kind == DutyKind.OFF) "OFF" else shifts.joinToString("+") { it.code }
}

@Serializable
internal data class DutyRevision(
    val shifts: List<Shift>,
    val kind: DutyKind,
    val note: String,
    val recordedAt: Long,
    val actualMinutes: Long? = null,
)

@Serializable
internal data class Holiday(val date: String, val name: String) : PersonalRecord {
    override val key get() = "holiday:$date"
}

@Serializable
internal data class Overtime(
    val id: String,
    val date: String,
    val department: String,
    val start: String,
    val end: String,
    val note: String,
    val hourlyRate: Double?,
    val currency: String? = null,
) : PersonalRecord {
    override val key get() = "overtime:$id"
    val minutes get() = interval(date, start, end).minutes
}

@Serializable
internal data class Leave(
    val id: String, val firstDay: String, val lastDay: String, val category: String,
    val planned: Boolean, val note: String,
) : PersonalRecord {
    override val key get() = "leave:$id"
    fun includes(day: String) = day in firstDay..lastDay
}

@Serializable
internal data class ShiftDefinition(val shift: Shift) : PersonalRecord {
    override val key get() = "shift:${shift.code}"
}

@Serializable
internal data class LeaveCategory(val name: String, val balance: Int? = null) : PersonalRecord {
    override val key get() = "category:$name"
}

@Serializable
internal data class PaintChange(val duty: Duty?, val leave: Leave? = null, val erase: Boolean = false) {
    init { require(listOf(duty != null, leave != null, erase).count { it } == 1) }
}

@Serializable
internal data class PaintDraft(
    val edits: Map<String, PaintChange> = emptyMap(),
    val undo: List<Map<String, PaintChange>> = emptyList(),
    val redo: List<Map<String, PaintChange>> = emptyList(),
) : PersonalRecord {
    override val key get() = KEY

    fun applyStroke(stroke: Map<String, PaintChange>): PaintDraft {
        val next = edits + stroke
        return if (next == edits) this else PaintDraft(next, (undo + listOf(edits)).takeLast(30))
    }

    fun undoStroke() = undo.lastOrNull()?.let { PaintDraft(it, undo.dropLast(1), redo + listOf(edits)) } ?: this
    fun redoStroke() = redo.lastOrNull()?.let { PaintDraft(it, undo + listOf(edits), redo.dropLast(1)) } ?: this

    companion object { const val KEY = "paint:draft" }
}

@Serializable
internal data class PersonalPreferences(
    val onboarded: Boolean = false,
    val name: String = "",
    val designation: String = "",
    val details: String = "",
    val theme: String = "System",
    val dynamic: Boolean = false,
    val motion: Boolean = true,
    val haptics: String = "Subtle",
    val cycleDay: Int = 1,
    val restHours: Int = 11,
    val department: String = "",
    val reminders: Boolean = false,
    val reminderLead: Int = 60,
    val quietHours: Boolean = true,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
    val lastReminder: String = "",
    val connectedNoticeAccepted: Boolean = false,
    val estimateEarnings: Boolean = false,
    val defaultHourlyRate: Double? = null,
    val currency: String = "LKR",
    val clock24Hour: Boolean = true,
    val overtimeRates: Map<String, Double> = emptyMap(),
    val professional: Map<String, String> = emptyMap(),
    val photoVersion: String = "",
    val rosterTemplates: List<RosterTemplate> = emptyList(),
    val scanContrast: Boolean = true,
    val scanStartDay: Int? = null,
    val scanUnresolvedOnly: Boolean = false,
    val scanAliases: Map<String, String> = emptyMap(),
    val scanPreferredLayout: String = "",
    val scanOrientation: String = "HORIZONTAL",
    val scanMethod: String = "Offline",
    val geminiEnabled: Boolean = false,
    val geminiModel: String = "",
    val motionLevel: String = "",
    val waveProgress: Boolean = true,
)

internal interface PersonalRepository {
    val records: Flow<List<PersonalRecord>>
    suspend fun save(record: PersonalRecord)
    suspend fun remove(key: String)
    suspend fun updateDraft(transform: (PaintDraft) -> PaintDraft)
    suspend fun commitDraft()
    suspend fun merge(records: List<PersonalRecord>): Int
    suspend fun transfer(change: DutyTransfer)
    suspend fun importReviewed(additions: List<PersonalRecord>, replacements: List<Pair<Duty, Duty>>): Int
}

internal data class DutyInterval(val start: LocalDateTime, val end: LocalDateTime) {
    val minutes get() = ChronoUnit.MINUTES.between(start, end)
}

internal fun interval(date: String, start: String, end: String): DutyInterval {
    val day = LocalDate.parse(date)
    val startTime = LocalTime.parse(start)
    val endTime = LocalTime.parse(end)
    require(startTime != endTime) { "Start and end must differ." }
    return DutyInterval(day.atTime(startTime), (if (endTime < startTime) day.plusDays(1) else day).atTime(endTime))
}

internal fun List<PersonalRecord>.overtimeIn(days: List<LocalDate>): List<Overtime> =
    if (days.isEmpty()) emptyList() else filterIsInstance<Overtime>()
        .filter { it.date in days.first().toString()..days.last().toString() }

internal fun Duty.intervals() = shifts.map { interval(date, it.start, it.end) }

internal fun rosterDays(month: YearMonth, cycleDay: Int): List<LocalDate> {
    val start = month.atDay(cycleDay.coerceIn(1, 28))
    val end = start.plusMonths(1)
    return List(ChronoUnit.DAYS.between(start, end).toInt()) { start.plusDays(it.toLong()) }
}

internal fun unionMinutes(intervals: List<DutyInterval>): Long {
    var minutes = 0L
    var active: DutyInterval? = null
    for (next in intervals.sortedBy { it.start }) {
        val previous = active
        active = if (previous == null || next.start > previous.end) {
            minutes += previous?.minutes ?: 0
            next
        } else DutyInterval(previous.start, maxOf(previous.end, next.end))
    }
    return minutes + (active?.minutes ?: 0)
}

internal fun minutesInDays(intervals: List<DutyInterval>, days: List<LocalDate>): Long {
    if (days.isEmpty()) return 0
    val start = days.first().atStartOfDay()
    val end = days.last().plusDays(1).atStartOfDay()
    return unionMinutes(intervals.mapNotNull {
        val from = maxOf(start, it.start)
        val until = minOf(end, it.end)
        if (from < until) DutyInterval(from, until) else null
    })
}

internal fun List<PersonalRecord>.shiftDefinitions(): List<Shift> {
    val byCode = filterIsInstance<ShiftDefinition>().associateBy { it.shift.code }
    return (defaultShifts.map { byCode[it.code]?.shift ?: it } + byCode.values.map { it.shift }).distinctBy { it.code }
}

internal fun List<PersonalRecord>.leaveCategories(): List<LeaveCategory> =
    (filterIsInstance<LeaveCategory>() + listOf(LeaveCategory("Annual"), LeaveCategory("Casual"))).distinctBy { it.name }

internal fun PersonalRecord.validate() {
    when (this) {
        is Duty -> {
            LocalDate.parse(date)
            require((kind == DutyKind.OFF) == shifts.isEmpty() && shifts.size <= 12)
            require(shifts.distinctBy { it.code }.size == shifts.size)
            require(actualMinutes == null || actualMinutes in 0..1440)
            require((kind == DutyKind.ADDITIONAL) == slot.isNotEmpty())
            shifts.forEach(Shift::validate)
            history.forEach { revision -> revision.shifts.forEach(Shift::validate) }
        }
        is Overtime -> {
            require(department.isNotBlank() && id.isNotBlank())
            require(minutes > 0)
            require(hourlyRate == null || hourlyRate.isFinite() && hourlyRate >= 0)
        }
        is Leave -> {
            require(id.isNotBlank() && category.isNotBlank())
            require(!LocalDate.parse(lastDay).isBefore(LocalDate.parse(firstDay)))
        }
        is Holiday -> {
            LocalDate.parse(date)
            require(name.isNotBlank())
        }
        is ShiftDefinition -> shift.validate()
        is LeaveCategory -> require(name.isNotBlank() && (balance == null || balance >= 0))
        is PaintDraft -> {
            (listOf(edits) + undo + redo).forEach { changes ->
                changes.forEach { (day, change) ->
                    LocalDate.parse(day)
                    change.duty?.let { require(it.date == day && it.slot.isEmpty()); it.validate() }
                    change.leave?.let { require(it.firstDay == day && it.lastDay == day); it.validate() }
                }
            }
        }
    }
}

private fun Shift.validate() {
    require(code.matches(Regex("[A-Z0-9]{1,8}")) && code != "OFF")
    require(name.isNotBlank() && color.matches(Regex("[0-9a-fA-F]{6}")))
    interval("2000-01-01", start, end)
}
