package com.example.domain

import com.example.model.CustomLeaveType
import com.example.model.DayStatus
import com.example.model.DutyEntry
import com.example.model.MonthlySummaryMetrics
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

data class NormalizedDayShift(
    val componentCodes: List<String>,
    val displayCode: String,
    val displayLabel: String,
    val primaryShiftType: ShiftType,
    val startTime: String,
    val endTime: String,
    val durationHours: Double,
    val crossesMidnight: Boolean
)

object ShiftCombinationEngine {

    private val canonicalOrder = listOf("M", "E", "N", "FD")

    fun defaultStartEndHoursForCode(
        code: String,
        customShifts: List<ShiftDictionaryItem> = emptyList()
    ): Triple<String, String, Double> {
        val clean = code.trim().uppercase()
        val match = customShifts.firstOrNull { it.active && it.code.equals(clean, ignoreCase = true) }
        if (match != null) {
            val dur = if (match.durationHours > 0.0) match.durationHours else computeDurationHours(match.startTime, match.endTime, match.crossesMidnight)
            return Triple(match.startTime, match.endTime, dur)
        }
        return when (clean) {
            "M" -> Triple(ShiftType.MORNING.defaultStart, ShiftType.MORNING.defaultEnd, ShiftType.MORNING.defaultHours)
            "E" -> Triple(ShiftType.EVENING.defaultStart, ShiftType.EVENING.defaultEnd, ShiftType.EVENING.defaultHours)
            "N" -> Triple(ShiftType.NIGHT.defaultStart, ShiftType.NIGHT.defaultEnd, ShiftType.NIGHT.defaultHours)
            "FD" -> Triple(ShiftType.FULL_DAY.defaultStart, ShiftType.FULL_DAY.defaultEnd, ShiftType.FULL_DAY.defaultHours)
            "PH" -> Triple(ShiftType.PUBLIC_HOLIDAY.defaultStart, ShiftType.PUBLIC_HOLIDAY.defaultEnd, ShiftType.PUBLIC_HOLIDAY.defaultHours)
            else -> Triple("00:00", "00:00", 0.0)
        }
    }

    fun normalizeWorkingCodes(
        rawCodes: List<String>,
        customShifts: List<ShiftDictionaryItem> = emptyList()
    ): NormalizedDayShift {
        val expanded = mutableListOf<String>()
        rawCodes.forEach { raw ->
            val clean = raw.trim().uppercase()
            when {
                clean.isBlank() -> Unit
                clean == "FD+N" || clean == "M+E+N" -> {
                    expanded.addAll(listOf("M", "E", "N"))
                }
                clean == "E+N" -> {
                    expanded.addAll(listOf("E", "N"))
                }
                clean == "M+N" -> {
                    expanded.addAll(listOf("M", "N"))
                }
                clean == "M+E" -> {
                    expanded.addAll(listOf("M", "E"))
                }
                clean.contains("+") -> {
                    clean.split("+").map { it.trim() }.filter { it.isNotEmpty() }.forEach { expanded.add(it) }
                }
                else -> expanded.add(clean)
            }
        }

        // If user added both M and E along with FD, treat FD as M+E cleanly
        val distinct = expanded.distinct()
        val hasFD = distinct.contains("FD")
        val normalizedComponents = if (hasFD && (distinct.contains("M") || distinct.contains("E"))) {
            (distinct - "FD" + listOf("M", "E")).distinct()
        } else {
            distinct
        }.sortedWith(compareBy<String> {
            val idx = canonicalOrder.indexOf(it)
            if (idx >= 0) idx else 100
        }.thenBy { it })

        val codeSet = normalizedComponents.toSet()
        val mInfo = defaultStartEndHoursForCode("M", customShifts)
        val eInfo = defaultStartEndHoursForCode("E", customShifts)
        val nInfo = defaultStartEndHoursForCode("N", customShifts)
        val fdInfo = defaultStartEndHoursForCode("FD", customShifts)

        return when {
            codeSet == setOf("M", "E", "N") || codeSet == setOf("FD", "N") -> {
                val hrs = if (codeSet.contains("FD")) {
                    roundHours(fdInfo.third + nInfo.third)
                } else {
                    roundHours(mInfo.third + eInfo.third + nInfo.third)
                }
                NormalizedDayShift(
                    componentCodes = listOf("M", "E", "N"),
                    displayCode = "FD+N",
                    displayLabel = "Full Day + Night",
                    primaryShiftType = ShiftType.NIGHT,
                    startTime = mInfo.first,
                    endTime = nInfo.second,
                    durationHours = hrs,
                    crossesMidnight = true
                )
            }
            codeSet == setOf("M", "E") -> NormalizedDayShift(
                componentCodes = listOf("M", "E"),
                displayCode = "FD",
                displayLabel = "Full Day",
                primaryShiftType = ShiftType.FULL_DAY,
                startTime = mInfo.first,
                endTime = eInfo.second,
                durationHours = roundHours(mInfo.third + eInfo.third),
                crossesMidnight = false
            )
            codeSet == setOf("FD") -> NormalizedDayShift(
                componentCodes = listOf("M", "E"),
                displayCode = "FD",
                displayLabel = "Full Day",
                primaryShiftType = ShiftType.FULL_DAY,
                startTime = fdInfo.first,
                endTime = fdInfo.second,
                durationHours = fdInfo.third,
                crossesMidnight = false
            )
            codeSet == setOf("E", "N") -> NormalizedDayShift(
                componentCodes = listOf("E", "N"),
                displayCode = "E+N",
                displayLabel = "Evening + Night",
                primaryShiftType = ShiftType.NIGHT,
                startTime = eInfo.first,
                endTime = nInfo.second,
                durationHours = roundHours(eInfo.third + nInfo.third),
                crossesMidnight = true
            )
            codeSet == setOf("M", "N") -> NormalizedDayShift(
                componentCodes = listOf("M", "N"),
                displayCode = "M+N",
                displayLabel = "Morning + Night",
                primaryShiftType = ShiftType.NIGHT,
                startTime = mInfo.first,
                endTime = nInfo.second,
                durationHours = roundHours(mInfo.third + nInfo.third),
                crossesMidnight = true
            )
            normalizedComponents.size == 1 -> {
                val single = normalizedComponents.first()
                val info = defaultStartEndHoursForCode(single, customShifts)
                val shiftType = mapCodeToShiftType(single, customShifts)
                val crosses = info.second <= info.first && info.third > 0.0
                NormalizedDayShift(
                    componentCodes = listOf(single),
                    displayCode = single,
                    displayLabel = shiftType.displayLabel,
                    primaryShiftType = shiftType,
                    startTime = info.first,
                    endTime = info.second,
                    durationHours = info.third,
                    crossesMidnight = crosses
                )
            }
            normalizedComponents.isEmpty() -> NormalizedDayShift(
                componentCodes = listOf("M"),
                displayCode = "M",
                displayLabel = ShiftType.MORNING.displayLabel,
                primaryShiftType = ShiftType.MORNING,
                startTime = mInfo.first,
                endTime = mInfo.second,
                durationHours = mInfo.third,
                crossesMidnight = false
            )
            else -> {
                val infos = normalizedComponents.map { defaultStartEndHoursForCode(it, customShifts) }
                val total = roundHours(infos.sumOf { it.third })
                val first = infos.first()
                val last = infos.last()
                NormalizedDayShift(
                    componentCodes = normalizedComponents,
                    displayCode = normalizedComponents.joinToString("+"),
                    displayLabel = normalizedComponents.joinToString(" + "),
                    primaryShiftType = mapCodeToShiftType(normalizedComponents.first(), customShifts),
                    startTime = first.first,
                    endTime = last.second,
                    durationHours = total,
                    crossesMidnight = normalizedComponents.contains("N")
                )
            }
        }
    }

    fun combineWithExisting(
        existingEntry: DutyEntry?,
        paintedCode: String,
        customShifts: List<ShiftDictionaryItem> = emptyList(),
        customLeaves: List<CustomLeaveType> = emptyList()
    ): NormalizedDayShift? {
        val brush = paintedCode.trim().uppercase()
        if (brush in setOf("OFF", "PH", "AL", "CL", "SL", "LL", "OL") ||
            customLeaves.any { it.shortCode.equals(brush, ignoreCase = true) }
        ) {
            return null // Non-combination day status / leave replaces day directly
        }

        val brushAllowed = customShifts.firstOrNull { it.code.equals(brush, ignoreCase = true) }?.allowMultiplePerDay ?: true
        if (existingEntry == null || !existingEntry.shiftTypeEnum.countsAsWorkingShift || !brushAllowed) {
            return normalizeWorkingCodes(listOf(brush), customShifts)
        }

        val currentCodes = existingEntry.effectiveComponentCodes()
        if (currentCodes.contains(brush) ||
            (brush == "FD" && currentCodes.containsAll(listOf("M", "E")))
        ) {
            // Idempotent when already present so drag-painting doesn't create duplicate M+M
            return normalizeWorkingCodes(currentCodes, customShifts)
        }
        return normalizeWorkingCodes(currentCodes + brush, customShifts)
    }

    fun computeDurationHours(
        startTime: String,
        endTime: String,
        crossesMidnight: Boolean? = null
    ): Double {
        return try {
            val start = LocalTime.parse(startTime.trim())
            val end = LocalTime.parse(endTime.trim())
            val startDt = LocalDateTime.of(LocalDate.of(2026, 1, 1), start)
            val needsNextDay = crossesMidnight == true || !end.isAfter(start)
            val endDt = LocalDateTime.of(
                if (needsNextDay && end != start) LocalDate.of(2026, 1, 2) else LocalDate.of(2026, 1, 1),
                end
            )
            val mins = Duration.between(startDt, endDt).toMinutes()
            if (mins <= 0) 0.0 else roundHours(mins / 60.0)
        } catch (_: Exception) {
            0.0
        }
    }

    fun computeMonthlySummary(
        duties: List<DutyEntry>,
        unitBreakdownMode: Boolean
    ): MonthlySummaryMetrics {
        val activeDuties = duties.filter { !it.deleted }
        var morning = 0
        var evening = 0
        var night = 0
        var fullDay = 0
        var fullDayNight = 0
        var morningNight = 0
        var eveningNight = 0
        var daysOff = 0
        var publicHolidays = 0
        var leaveDays = 0
        var totalHours = 0.0

        activeDuties.forEach { duty ->
            val cleanCode = duty.shiftCode.trim().uppercase()
            val st = duty.shiftTypeEnum
            when {
                duty.dayStatusEnum == DayStatus.DAY_OFF || st == ShiftType.DAY_OFF || cleanCode == "OFF" -> {
                    daysOff++
                }
                duty.dayStatusEnum == DayStatus.PUBLIC_HOLIDAY || st == ShiftType.PUBLIC_HOLIDAY || cleanCode == "PH" -> {
                    publicHolidays++
                    if (st.countsAsWorkingShift && duty.durationHours > 0.0) {
                        totalHours += duty.durationHours
                    }
                }
                duty.customLeaveCode.isNotBlank() || st.isLeaveType() || cleanCode in setOf("AL", "CL", "SL", "LL", "OL") -> {
                    leaveDays++
                }
                else -> {
                    totalHours += duty.durationHours
                    val codes = duty.effectiveComponentCodes().map { it.uppercase() }.toSet()
                    if (unitBreakdownMode) {
                        if (codes.contains("M")) morning++
                        if (codes.contains("E")) evening++
                        if (codes.contains("N")) night++
                        if (codes.contains("FD")) {
                            morning++
                            evening++
                        }
                        if (codes.none { it in setOf("M", "E", "N", "FD") }) {
                            when (st) {
                                ShiftType.MORNING -> morning++
                                ShiftType.EVENING -> evening++
                                ShiftType.NIGHT -> night++
                                ShiftType.FULL_DAY -> {
                                    morning++
                                    evening++
                                }
                                else -> Unit
                            }
                        }
                    } else {
                        when {
                            codes == setOf("M", "E", "N") || codes == setOf("FD", "N") || cleanCode == "FD+N" -> {
                                fullDayNight++
                            }
                            codes == setOf("M", "E") || codes == setOf("FD") || cleanCode == "FD" || st == ShiftType.FULL_DAY -> {
                                fullDay++
                            }
                            codes == setOf("M", "N") || cleanCode == "M+N" -> {
                                morningNight++
                            }
                            codes == setOf("E", "N") || cleanCode == "E+N" -> {
                                eveningNight++
                            }
                            codes == setOf("M") || st == ShiftType.MORNING -> morning++
                            codes == setOf("E") || st == ShiftType.EVENING -> evening++
                            codes == setOf("N") || st == ShiftType.NIGHT -> night++
                            else -> Unit
                        }
                    }
                }
            }
        }

        return MonthlySummaryMetrics(
            morningCount = morning,
            eveningCount = evening,
            nightCount = night,
            fullDayCount = fullDay,
            fullDayNightCount = fullDayNight,
            morningNightCount = morningNight,
            eveningNightCount = eveningNight,
            daysOffCount = daysOff,
            publicHolidayCount = publicHolidays,
            leaveDaysCount = leaveDays,
            totalScheduledHours = roundHours(totalHours),
            isUnitBreakdown = unitBreakdownMode
        )
    }

    fun shiftStartEpochMillis(
        dateStr: String,
        startTime: String,
        timeZoneId: String
    ): Long {
        val date = LocalDate.parse(dateStr.trim())
        val time = LocalTime.parse(startTime.trim())
        val zone = try {
            if (timeZoneId.isBlank()) ZoneId.systemDefault() else ZoneId.of(timeZoneId.trim())
        } catch (_: Exception) {
            ZoneId.systemDefault()
        }
        return LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
    }

    fun mapCodeToShiftType(
        code: String,
        customShifts: List<ShiftDictionaryItem> = emptyList()
    ): ShiftType {
        val clean = code.trim().uppercase()
        customShifts.firstOrNull { it.code.equals(clean, ignoreCase = true) }?.let {
            return it.shiftCategory
        }
        return when (clean) {
            "M" -> ShiftType.MORNING
            "E" -> ShiftType.EVENING
            "N" -> ShiftType.NIGHT
            "FD" -> ShiftType.FULL_DAY
            "PH" -> ShiftType.PUBLIC_HOLIDAY
            "AL" -> ShiftType.ANNUAL_LEAVE
            "CL" -> ShiftType.CASUAL_LEAVE
            "SL" -> ShiftType.SICK_LEAVE
            "LL" -> ShiftType.LIEU_LEAVE
            "OL" -> ShiftType.OTHER_LEAVE
            "OFF" -> ShiftType.DAY_OFF
            else -> ShiftType.MORNING
        }
    }

    private fun roundHours(raw: Double): Double = (raw * 100.0).roundToInt() / 100.0
}
