package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CalendarColorConfig
import com.example.model.CustomLeaveType
import com.example.model.DutyEntry
import com.example.model.OperatingMode
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import com.example.model.UndoableDutyAction
import com.example.ui.theme.contrastingForegroundFor
import com.example.ui.theme.parseHexColor

data class PaletteShiftItem(
    val code: String,
    val label: String,
    val shiftType: ShiftType,
    val startTime: String,
    val endTime: String,
    val durationHours: Double,
    val customColorHex: String = "",
    val isEraser: Boolean = false
)

sealed interface ActiveCalendarDrag {
    val label: String
    val shiftType: ShiftType
    val pointerRootOffset: Offset

    data class FromPalette(
        val item: PaletteShiftItem,
        override val pointerRootOffset: Offset
    ) : ActiveCalendarDrag {
        override val label: String = "${item.code} • ${item.label}"
        override val shiftType: ShiftType = item.shiftType
    }

    data class FromDuty(
        val duty: DutyEntry,
        val duplicateMode: Boolean,
        override val pointerRootOffset: Offset
    ) : ActiveCalendarDrag {
        override val label: String = "${if (duplicateMode) "Copy" else "Move"} ${duty.shiftCode}"
        override val shiftType: ShiftType = duty.shiftTypeEnum
    }
}

sealed interface PendingQuickDropAction {
    data class PaletteOntoDate(
        val paletteItem: PaletteShiftItem,
        val targetDate: String,
        val existingDuty: DutyEntry?
    ) : PendingQuickDropAction

    data class DutyOntoDate(
        val sourceDuty: DutyEntry,
        val targetDate: String,
        val targetExistingDuty: DutyEntry?,
        val duplicate: Boolean
    ) : PendingQuickDropAction
}

fun buildPaletteItems(
    dictionary: List<ShiftDictionaryItem>,
    customLeaves: List<CustomLeaveType> = emptyList()
): List<PaletteShiftItem> {
    val core = listOf(
        PaletteShiftItem("M", "Morning", ShiftType.MORNING, ShiftType.MORNING.defaultStart, ShiftType.MORNING.defaultEnd, ShiftType.MORNING.defaultHours),
        PaletteShiftItem("E", "Evening", ShiftType.EVENING, ShiftType.EVENING.defaultStart, ShiftType.EVENING.defaultEnd, ShiftType.EVENING.defaultHours),
        PaletteShiftItem("N", "Night", ShiftType.NIGHT, ShiftType.NIGHT.defaultStart, ShiftType.NIGHT.defaultEnd, ShiftType.NIGHT.defaultHours),
        PaletteShiftItem("FD", "Full Day", ShiftType.FULL_DAY, ShiftType.FULL_DAY.defaultStart, ShiftType.FULL_DAY.defaultEnd, ShiftType.FULL_DAY.defaultHours),
        PaletteShiftItem("OFF", "Day Off", ShiftType.DAY_OFF, "00:00", "00:00", 0.0),
        PaletteShiftItem("PH", "Holiday", ShiftType.PUBLIC_HOLIDAY, ShiftType.PUBLIC_HOLIDAY.defaultStart, ShiftType.PUBLIC_HOLIDAY.defaultEnd, ShiftType.PUBLIC_HOLIDAY.defaultHours),
        PaletteShiftItem("AL", "Annual Leave", ShiftType.ANNUAL_LEAVE, "00:00", "00:00", 0.0),
        PaletteShiftItem("CL", "Casual Leave", ShiftType.CASUAL_LEAVE, "00:00", "00:00", 0.0),
        PaletteShiftItem("SL", "Sick Leave", ShiftType.SICK_LEAVE, "00:00", "00:00", 0.0),
        PaletteShiftItem("LL", "Lieu Leave", ShiftType.LIEU_LEAVE, "00:00", "00:00", 0.0),
        PaletteShiftItem("OL", "Other Leave", ShiftType.OTHER_LEAVE, "00:00", "00:00", 0.0)
    )
    val customShifts = dictionary
        .filter { item -> item.active && core.none { it.code.equals(item.code, ignoreCase = true) } }
        .map {
            PaletteShiftItem(
                code = it.code,
                label = it.label,
                shiftType = it.shiftCategory,
                startTime = it.startTime,
                endTime = it.endTime,
                durationHours = it.durationHours,
                customColorHex = it.colorHex
            )
        }
    val customLeaveItems = customLeaves
        .filter { item ->
            item.active &&
                core.none { it.code.equals(item.shortCode, ignoreCase = true) } &&
                customShifts.none { it.code.equals(item.shortCode, ignoreCase = true) }
        }
        .map {
            PaletteShiftItem(
                code = it.shortCode.uppercase(),
                label = it.name,
                shiftType = ShiftType.OTHER_LEAVE,
                startTime = "00:00",
                endTime = "00:00",
                durationHours = 0.0,
                customColorHex = it.colorHex
            )
        }
    val eraser = PaletteShiftItem(
        code = "ERASE",
        label = "Eraser",
        shiftType = ShiftType.DAY_OFF,
        startTime = "00:00",
        endTime = "00:00",
        durationHours = 0.0,
        isEraser = true
    )
    return core + customShifts + customLeaveItems + eraser
}

@Composable
fun QuickEditToolbarAndPalette(
    paintModeEnabled: Boolean,
    duplicateDragMode: Boolean,
    selectedPaletteItem: PaletteShiftItem?,
    paletteItems: List<PaletteShiftItem>,
    colorConfig: CalendarColorConfig,
    undoStack: List<UndoableDutyAction>,
    redoStack: List<UndoableDutyAction>,
    onTogglePaintMode: (Boolean) -> Unit,
    onToggleDuplicateDragMode: (Boolean) -> Unit,
    onSelectPaletteItem: (PaletteShiftItem?) -> Unit,
    onStartPaletteDrag: (PaletteShiftItem, Offset) -> Unit,
    onUpdateDragOffset: (Offset) -> Unit,
    onFinishDrag: () -> Unit,
    onCancelDrag: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    val darkTheme = isSystemInDarkTheme()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = paintModeEnabled,
                onClick = { onTogglePaintMode(!paintModeEnabled) },
                leadingIcon = {
                    Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                label = { Text(if (paintModeEnabled) "Paint Mode ON" else "Paint Mode") },
                modifier = Modifier.testTag("calendar_quick_edit_toggle")
            )

            if (paintModeEnabled && selectedPaletteItem == null) {
                FilterChip(
                    selected = duplicateDragMode,
                    onClick = { onToggleDuplicateDragMode(!duplicateDragMode) },
                    leadingIcon = {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(if (duplicateDragMode) "Copy Drag" else "Move Drag") },
                    modifier = Modifier.testTag("calendar_duplicate_mode_chip")
                )
            }

            Spacer(Modifier.weight(1f))

            if (undoStack.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onUndo() }
                        .testTag("calendar_undo_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo last duty edit",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${undoStack.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (redoStack.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onRedo() }
                        .testTag("calendar_redo_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "Redo last undone edit",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${redoStack.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (paintModeEnabled) {
                FilledTonalButton(
                    onClick = { onTogglePaintMode(false) },
                    modifier = Modifier.testTag("calendar_paint_done_btn")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Done")
                }
            }
        }

        if (paintModeEnabled) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (selectedPaletteItem != null) {
                                if (selectedPaletteItem.isEraser) {
                                    "Eraser active — tap or drag across dates to clear personal shifts"
                                } else {
                                    "Tap or drag across dates to paint ${selectedPaletteItem.label} (${selectedPaletteItem.code}). M+E combines to FD."
                                }
                            } else {
                                "Select a brush to tap/drag paint, or long-press an existing cell to move/copy"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (selectedPaletteItem != null) {
                            IconButtonClear(onClick = { onSelectPaletteItem(null) })
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(paletteItems, key = { it.code }) { item ->
                            val (bg, fg) = when {
                                item.isEraser -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                                item.customColorHex.isNotBlank() -> {
                                    val c = parseHexColor(item.customColorHex, item.shiftType.colors(darkTheme, colorConfig).first)
                                    c to contrastingForegroundFor(c)
                                }
                                else -> item.shiftType.colors(darkTheme, colorConfig)
                            }
                            val isSelected = selectedPaletteItem?.code == item.code
                            var itemBounds by remember { mutableStateOf(Rect.Zero) }

                            Surface(
                                color = bg,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .onGloballyPositioned { itemBounds = it.boundsInRoot() }
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else fg.copy(alpha = 0.25f),
                                        shape = MaterialTheme.shapes.medium
                                    )
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        onSelectPaletteItem(if (isSelected) null else item)
                                    }
                                    .then(
                                        if (!item.isEraser) {
                                            Modifier.pointerInput(item.code) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { localOffset ->
                                                        val rootPos = itemBounds.topLeft + localOffset
                                                        onStartPaletteDrag(item, rootPos)
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        onUpdateDragOffset(itemBounds.topLeft + change.position)
                                                    },
                                                    onDragEnd = { onFinishDrag() },
                                                    onDragCancel = { onCancelDrag() }
                                                )
                                            }
                                        } else Modifier
                                    )
                                    .testTag("palette_chip_${item.code.lowercase()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        if (item.isEraser) Icons.Rounded.AutoFixHigh else Icons.Rounded.DragIndicator,
                                        contentDescription = null,
                                        tint = fg.copy(alpha = 0.8f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Column {
                                        Text(
                                            text = if (item.isEraser) "ERASE" else item.code,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = fg
                                        )
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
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

@Composable
private fun IconButtonClear(onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
    ) {
        Icon(
            Icons.Rounded.Close,
            contentDescription = "Clear selected palette item",
            modifier = Modifier.padding(4.dp).size(16.dp)
        )
    }
}

@Composable
fun QuickDutyConfirmDialog(
    pendingAction: PendingQuickDropAction,
    operatingMode: OperatingMode,
    onConfirmPaletteNew: (PaletteShiftItem, String, Boolean, String) -> Unit,
    onConfirmPaletteReplace: (DutyEntry, PaletteShiftItem, String, Boolean, String) -> Unit,
    onConfirmMoveDuty: (DutyEntry, String, Boolean, String) -> Unit,
    onConfirmDuplicateDuty: (DutyEntry, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var isCompletedActual by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (pendingAction) {
                    is PendingQuickDropAction.PaletteOntoDate ->
                        if (pendingAction.existingDuty != null) "Update Duty on ${pendingAction.targetDate}"
                        else "Add Shift on ${pendingAction.targetDate}"
                    is PendingQuickDropAction.DutyOntoDate ->
                        if (pendingAction.duplicate) "Duplicate Shift to ${pendingAction.targetDate}"
                        else "Move Duty to ${pendingAction.targetDate}"
                }
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                when (pendingAction) {
                    is PendingQuickDropAction.PaletteOntoDate -> {
                        val existing = pendingAction.existingDuty
                        if (existing != null) {
                            DiffComparisonCard(
                                originalLabel = "${existing.date} • ${existing.originalShiftCode} (${existing.originalShiftTypeEnum.displayLabel})",
                                currentLabel = "${existing.date} • ${existing.shiftCode} (${existing.shiftTypeEnum.displayLabel})",
                                proposedLabel = "${pendingAction.targetDate} • ${pendingAction.paletteItem.code} (${pendingAction.paletteItem.label})"
                            )
                        } else {
                            Text(
                                text = "New duty: ${pendingAction.paletteItem.label} (${pendingAction.paletteItem.code}) ${pendingAction.paletteItem.startTime}–${pendingAction.paletteItem.endTime}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    is PendingQuickDropAction.DutyOntoDate -> {
                        val src = pendingAction.sourceDuty
                        if (pendingAction.duplicate) {
                            Text(
                                text = "Copy ${src.shiftCode} (${src.shiftTypeEnum.displayLabel}) from ${src.date} to ${pendingAction.targetDate}. Original duty stays intact.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            DiffComparisonCard(
                                originalLabel = "${src.date} • ${src.originalShiftCode} (${src.originalShiftTypeEnum.displayLabel})",
                                currentLabel = "${src.date} • ${src.shiftCode} (${src.shiftTypeEnum.displayLabel})",
                                proposedLabel = "${pendingAction.targetDate} • ${src.shiftCode} (${src.shiftTypeEnum.displayLabel})"
                            )
                            if (operatingMode == OperatingMode.CONNECTED_HOSPITAL && !src.isPersonalEdit) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = "Connected Hospital Mode: Original roster remains locked, personal actual view updates now, and a supervisor approval request is queued.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (pendingAction !is PendingQuickDropAction.DutyOntoDate || !pendingAction.duplicate) {
                    Text("Change Status", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !isCompletedActual,
                            onClick = { isCompletedActual = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("Planned Change") }
                        SegmentedButton(
                            selected = isCompletedActual,
                            onClick = { isCompletedActual = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("Completed Shift") }
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Note (Optional)") },
                    placeholder = { Text("e.g. Ward swap, handover coverage") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("quick_drop_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (pendingAction) {
                        is PendingQuickDropAction.PaletteOntoDate -> {
                            if (pendingAction.existingDuty != null) {
                                onConfirmPaletteReplace(
                                    pendingAction.existingDuty,
                                    pendingAction.paletteItem,
                                    pendingAction.targetDate,
                                    isCompletedActual,
                                    reason
                                )
                            } else {
                                onConfirmPaletteNew(
                                    pendingAction.paletteItem,
                                    pendingAction.targetDate,
                                    isCompletedActual,
                                    reason
                                )
                            }
                        }
                        is PendingQuickDropAction.DutyOntoDate -> {
                            if (pendingAction.duplicate) {
                                onConfirmDuplicateDuty(pendingAction.sourceDuty, pendingAction.targetDate, reason)
                            } else {
                                onConfirmMoveDuty(pendingAction.sourceDuty, pendingAction.targetDate, isCompletedActual, reason)
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("confirm_quick_drop_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Apply Change")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DiffComparisonCard(
    originalLabel: String,
    currentLabel: String,
    proposedLabel: String
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Original Roster (Preserved)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(originalLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            if (currentLabel != originalLabel) {
                Spacer(Modifier.height(2.dp))
                Text("Current View", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(currentLabel, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(2.dp))
            Text("New Personal Actual View", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(proposedLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
