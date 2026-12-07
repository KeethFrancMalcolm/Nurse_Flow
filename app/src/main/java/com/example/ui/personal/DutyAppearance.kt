package com.example.ui.personal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.example.domain.personal.Duty
import com.example.domain.personal.DutyKind
import com.example.domain.personal.Leave
import com.example.domain.personal.Shift

private val legacyColors = mapOf("M" to "F8CE83", "E" to "B8C8F8", "N" to "C9B8E8")
private val lightDuties = mapOf("M" to "BDE5C6", "E" to "FFD38B", "N" to "C4B9F5")
private val darkDuties = mapOf("M" to "23563D", "E" to "6B4519", "N" to "4A3C76")

private fun hexColor(hex: String) = Color(0xFF000000 or hex.toLong(16))

internal fun dutyForeground(dark: Boolean) = if (dark) Color.White else Color(0xFF17191A)

internal fun dutyContrast(foreground: Color, background: Color): Float {
    val first = foreground.luminance()
    val second = background.luminance()
    return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
}

internal fun semanticShift(shift: Shift, dark: Boolean): Color {
    val expected = lightDuties[shift.code]
    if (expected != null && (shift.color.equals(legacyColors[shift.code], true) || shift.color.equals(expected, true))) {
        return hexColor(if (dark) darkDuties.getValue(shift.code) else expected)
    }
    val base = hexColor(shift.color)
    val backdrop = if (dark) Color.Black else Color.White
    val toned = lerp(base, backdrop, if (dark) 0.66f else 0.46f)
    return if (dutyContrast(dutyForeground(dark), toned) >= 4.5f) toned else lerp(base, backdrop, 0.74f)
}

internal fun dutySegments(duty: List<Duty>, leave: Leave?, holiday: Boolean, dark: Boolean): List<Color> {
    val shifts = duty.flatMap { it.shifts }
    if (shifts.isNotEmpty()) return shifts.map { semanticShift(it, dark) }
    val palette = when {
        duty.any { it.kind == DutyKind.OFF } -> if (dark) "42474F" else "DFE2E6"
        leave?.category.equals("Annual", true) -> if (dark) "663549" else "F4B8CF"
        leave != null -> if (dark) "21554F" else "A9E5DD"
        holiday -> if (dark) "683B31" else "F6B5A6"
        else -> return emptyList()
    }
    return listOf(hexColor(palette))
}
