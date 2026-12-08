package com.example.domain.personal

import java.util.Locale

internal sealed interface ShiftMeaning {
    data class Work(val components: List<Shift>) : ShiftMeaning
    data class LeaveDay(val category: String) : ShiftMeaning
    data object Off : ShiftMeaning
    data object PublicHoliday : ShiftMeaning
}

internal fun normalizedShiftCode(value: String): String =
    value.trim().uppercase(Locale.ROOT).replace(Regex("\\s+"), " ")

private val shiftAliases = mapOf(
    "MORNING" to listOf("M"), "EVENING" to listOf("E"), "NIGHT" to listOf("N"),
    "ME" to listOf("M", "E"), "FD" to listOf("M", "E"), "FULL DAY" to listOf("M", "E"),
    "MN" to listOf("M", "N"), "EN" to listOf("E", "N"), "MEN" to listOf("M", "E", "N"),
)
private val separators = Regex("\\s*(?:[+/,&|;–—-]|\\bAND\\b)\\s*")

internal class ShiftInterpreter(
    shifts: List<Shift>,
    private val categories: List<LeaveCategory> = emptyList(),
    aliases: Map<String, String> = emptyMap(),
) {
    private val definitions = shifts.associateBy { normalizedShiftCode(it.code) }
    private val names = shifts.groupBy { normalizedShiftCode(it.name) }
    private val mappings = aliases.mapKeys { normalizedShiftCode(it.key) }

    fun selected(codes: Iterable<String>): List<Shift>? {
        val snapshots = codes.map { definitions[normalizedShiftCode(it)] ?: return null }
        return snapshots.takeIf { it.isNotEmpty() && it.size <= 12 && it.distinctBy(Shift::code).size == it.size }
    }

    fun resolve(input: String): ShiftMeaning? {
        val raw = normalizedShiftCode(input)
        val value = normalizedShiftCode(mappings[raw] ?: raw)
        if (value in setOf("OFF", "DO", "DAY OFF")) return ShiftMeaning.Off
        if (value in setOf("PH", "HOL", "HOLIDAY", "PUBLIC HOLIDAY")) return ShiftMeaning.PublicHoliday
        if (value.startsWith("LEAVE:")) {
            val category = categories.singleOrNull {
                normalizedShiftCode(it.name) == value.substringAfter(':').trim()
            } ?: return null
            return ShiftMeaning.LeaveDay(category.name)
        }
        val compact = value.replace(" ", "")
        val parts = if (compact.length in 2..3 && compact.all { it in "MEN" } && value != compact) {
            compact.map(Char::toString)
        } else if (value in definitions || value in names || value in shiftAliases) listOf(value)
        else value.split(separators)
        val codes = parts.flatMap { part ->
            val exact = definitions[part] ?: names[part]?.singleOrNull()
            if (exact != null) listOf(exact.code) else shiftAliases[part] ?: return null
        }
        return selected(codes)?.let(ShiftMeaning::Work)
    }

    fun record(day: String, code: String): PersonalRecord? = when (val meaning = resolve(code)) {
        is ShiftMeaning.Work -> Duty(day, meaning.components)
        is ShiftMeaning.LeaveDay -> Leave("scan:$day:${meaning.category}", day, day, meaning.category, false, "")
        ShiftMeaning.Off -> Duty(day, emptyList(), DutyKind.OFF)
        ShiftMeaning.PublicHoliday -> Holiday(day, "Holiday marked on roster")
        null -> null
    }
}
