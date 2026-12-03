package com.example.domain

import com.example.model.Department
import com.example.model.OperatingMode
import com.example.model.RosterCycleType
import com.example.model.RosterPeriod
import com.example.model.UserProfile
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object RosterPeriodCalculator {

    private val shortFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

    fun resolveEffectiveCycle(profile: UserProfile, department: Department?): Pair<RosterCycleType, Int> {
        return if (profile.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL &&
            department != null &&
            profile.rosterCycleEnum == RosterCycleType.CALENDAR_MONTH &&
            department.rosterCycleEnum != RosterCycleType.CALENDAR_MONTH
        ) {
            department.rosterCycleEnum to department.rosterCycleStartDay.toInt().coerceIn(1, 28)
        } else {
            profile.rosterCycleEnum to profile.rosterCycleStartDay.toInt().coerceIn(1, 28)
        }
    }

    fun computePeriodForAnchor(
        anchorDate: LocalDate,
        cycleType: RosterCycleType,
        fixedStartDay: Int,
        customStart: String = "",
        customEnd: String = ""
    ): RosterPeriod {
        return when (cycleType) {
            RosterCycleType.CALENDAR_MONTH, RosterCycleType.AUTO_DETECT -> {
                val ym = YearMonth.from(anchorDate)
                val start = ym.atDay(1)
                val end = ym.atEndOfMonth()
                RosterPeriod(
                    startDate = start.toString(),
                    endDate = end.toString(),
                    label = "${start.format(shortFmt)} – ${end.format(shortFmt)}",
                    cycleType = cycleType
                )
            }
            RosterCycleType.FIXED_START_DAY -> {
                val safeStartDay = fixedStartDay.coerceIn(1, 28)
                if (safeStartDay == 1) {
                    val ym = YearMonth.from(anchorDate)
                    val start = ym.atDay(1)
                    val end = ym.atEndOfMonth()
                    return RosterPeriod(
                        startDate = start.toString(),
                        endDate = end.toString(),
                        label = "${start.format(shortFmt)} – ${end.format(shortFmt)}",
                        cycleType = cycleType
                    )
                }
                val startYm = if (anchorDate.dayOfMonth >= safeStartDay) {
                    YearMonth.from(anchorDate)
                } else {
                    YearMonth.from(anchorDate).minusMonths(1)
                }
                val start = startYm.atDay(safeStartDay.coerceAtMost(startYm.lengthOfMonth()))
                val nextYm = startYm.plusMonths(1)
                val nextCycleStart = nextYm.atDay(safeStartDay.coerceAtMost(nextYm.lengthOfMonth()))
                val end = nextCycleStart.minusDays(1)
                RosterPeriod(
                    startDate = start.toString(),
                    endDate = end.toString(),
                    label = "${start.format(shortFmt)} – ${end.format(shortFmt)}",
                    cycleType = cycleType
                )
            }
            RosterCycleType.CUSTOM_RANGE -> {
                val s = parseDate(customStart)
                val e = parseDate(customEnd)
                if (s != null && e != null && !e.isBefore(s)) {
                    RosterPeriod(
                        startDate = s.toString(),
                        endDate = e.toString(),
                        label = "${s.format(shortFmt)} – ${e.format(shortFmt)}",
                        cycleType = cycleType
                    )
                } else {
                    val ym = YearMonth.from(anchorDate)
                    RosterPeriod(
                        startDate = ym.atDay(1).toString(),
                        endDate = ym.atEndOfMonth().toString(),
                        label = "${ym.atDay(1).format(shortFmt)} – ${ym.atEndOfMonth().format(shortFmt)}",
                        cycleType = cycleType
                    )
                }
            }
        }
    }

    fun stepPeriod(current: RosterPeriod, deltaMonths: Long, fixedStartDay: Int): RosterPeriod {
        val start = parseDate(current.startDate) ?: LocalDate.now().withDayOfMonth(1)
        val newAnchor = start.plusMonths(deltaMonths)
        return computePeriodForAnchor(
            anchorDate = newAnchor,
            cycleType = if (current.cycleType == RosterCycleType.CUSTOM_RANGE) RosterCycleType.CALENDAR_MONTH else current.cycleType,
            fixedStartDay = fixedStartDay
        )
    }

    fun datesInRange(startDateStr: String, endDateStr: String): List<LocalDate> {
        val start = parseDate(startDateStr) ?: return emptyList()
        val end = parseDate(endDateStr) ?: return emptyList()
        if (end.isBefore(start)) return emptyList()
        val result = mutableListOf<LocalDate>()
        var cursor = start
        var guard = 0
        while (!cursor.isAfter(end) && guard < 65) {
            result.add(cursor)
            cursor = cursor.plusDays(1)
            guard++
        }
        return result
    }

    fun parseDate(raw: String): LocalDate? = try {
        LocalDate.parse(raw.trim())
    } catch (_: Exception) {
        null
    }
}
