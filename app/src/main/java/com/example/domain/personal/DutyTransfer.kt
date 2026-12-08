package com.example.domain.personal

import java.time.LocalDate

internal enum class DutyTransferAction { Move, Copy, Swap }

internal data class DutyTransfer(
    val before: Map<String, Duty?>,
    val after: Map<String, Duty?>,
)

internal fun planDutyTransfer(from: Duty, to: String, destination: Duty?, action: DutyTransferAction): DutyTransfer {
    LocalDate.parse(to)
    require(from.slot.isEmpty() && from.kind != DutyKind.OFF && from.date != to)
    require(destination == null || destination.date == to && destination.slot.isEmpty())
    require((action == DutyTransferAction.Swap) == (destination != null))
    val moved = from.copy(date = to, sourceId = if (action == DutyTransferAction.Copy) "" else from.sourceId)
    val origin = when (action) {
        DutyTransferAction.Copy -> from
        DutyTransferAction.Move -> null
        DutyTransferAction.Swap -> requireNotNull(destination).copy(date = from.date)
    }
    return DutyTransfer(mapOf(from.date to from, to to destination), mapOf(from.date to origin, to to moved))
}
