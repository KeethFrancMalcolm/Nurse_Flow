package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ActualDutyStatus
import com.example.model.DutyEntry
import com.example.model.ShiftType
import com.example.ui.components.SemanticStatusChip
import com.example.ui.components.ShiftPillBadge

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickChangeBottomSheet(
    duty: DutyEntry,
    isOwnDuty: Boolean,
    paletteItems: List<PaletteShiftItem>,
    onMarkCompleted: (String, Boolean) -> Unit,
    onChangeShift: (PaletteShiftItem, String, Boolean, String) -> Unit,
    onDuplicateToDate: (String, String) -> Unit,
    onRemovePlanned: () -> Unit,
    onProposeExchange: () -> Unit,
    onQuickRecordOvertime: (DutyEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var activeSubMode by remember(duty.id) { mutableStateOf("OVERVIEW") } // OVERVIEW, CHANGE, MOVE, DUPLICATE, NOTES, ORIGINAL
    var notesInput by remember(duty.id) { mutableStateOf(duty.notes) }
    var targetDateInput by remember(duty.id) { mutableStateOf(duty.date) }
    var reasonInput by remember(duty.id) { mutableStateOf("") }
    var selectedPalette by remember(duty.id) {
        mutableStateOf(
            paletteItems.firstOrNull { it.code.equals(duty.shiftCode, ignoreCase = true) }
                ?: paletteItems.first()
        )
    }
    var isCompletedActual by remember(duty.id) {
        mutableStateOf(duty.actualStatusEnum == ActualDutyStatus.COMPLETED)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = duty.date, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "${duty.nurseName} • ${duty.departmentName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ShiftPillBadge(shiftType = duty.shiftTypeEnum)
                    SemanticStatusChip(
                        label = duty.actualStatusEnum.label,
                        containerColor = if (duty.actualStatusEnum == ActualDutyStatus.COMPLETED) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (duty.actualStatusEnum == ActualDutyStatus.COMPLETED) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Side-by-side Original vs Actual notice when changed
            if (duty.changeHistoryCount > 0L || duty.shiftCode != duty.originalShiftCode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Original Roster: ${duty.originalShiftTypeEnum.displayLabel} (${duty.originalShiftCode}) ${duty.originalStartTime}–${duty.originalEndTime}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Current Actual: ${duty.shiftTypeEnum.displayLabel} (${duty.shiftCode}) ${duty.startTime}–${duty.endTime}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            when (activeSubMode) {
                "OVERVIEW" -> {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            QuickDetailRow("Time Window", "${duty.startTime} – ${duty.endTime} (${duty.durationHours}h)")
                            QuickDetailRow("Status", "${duty.confirmationStatus} • ${duty.actualStatusEnum.label}")
                            QuickDetailRow("Shift Code", duty.shiftCode)
                            QuickDetailRow("Original Source", duty.originalRosterRef.ifBlank { "Master Roster" })
                            if (duty.notes.isNotBlank()) {
                                QuickDetailRow("Notes", duty.notes)
                            }
                        }
                    }

                    if (isOwnDuty) {
                        Text("Quick Actions", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = { activeSubMode = "CHANGE" },
                                modifier = Modifier.testTag("sheet_change_duty_btn")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Change Duty")
                            }
                            FilledTonalButton(
                                onClick = { activeSubMode = "MOVE" },
                                modifier = Modifier.testTag("sheet_move_duty_btn")
                            ) {
                                Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Move Date")
                            }
                            FilledTonalButton(
                                onClick = onProposeExchange,
                                modifier = Modifier.testTag("sheet_swap_duty_btn")
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Swap Duty")
                            }
                            FilledTonalButton(
                                onClick = {
                                    onMarkCompleted(notesInput, duty.actualStatusEnum != ActualDutyStatus.COMPLETED)
                                },
                                modifier = Modifier.testTag("sheet_complete_duty_btn")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (duty.actualStatusEnum == ActualDutyStatus.COMPLETED) "Mark Planned" else "Mark Completed")
                            }
                            OutlinedButton(
                                onClick = { activeSubMode = "DUPLICATE" },
                                modifier = Modifier.testTag("sheet_duplicate_duty_btn")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Duplicate")
                            }
                            OutlinedButton(
                                onClick = { onQuickRecordOvertime(duty) },
                                modifier = Modifier.testTag("sheet_overtime_btn")
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Record Overtime")
                            }
                            OutlinedButton(
                                onClick = { activeSubMode = "NOTES" },
                                modifier = Modifier.testTag("sheet_notes_btn")
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Notes")
                            }
                            OutlinedButton(
                                onClick = { activeSubMode = "ORIGINAL" },
                                modifier = Modifier.testTag("sheet_history_btn")
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Original & History")
                            }
                            if (duty.isPersonalEdit) {
                                OutlinedButton(
                                    onClick = onRemovePlanned,
                                    modifier = Modifier.testTag("sheet_remove_duty_btn")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Remove Duty")
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { activeSubMode = "ORIGINAL" },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View Original Duty & Change History")
                        }
                    }
                }

                "CHANGE", "MOVE" -> {
                    Text(
                        text = if (activeSubMode == "CHANGE") "Select New Shift Type (Original Preserved)" else "Move Duty to Another Date (Original Preserved)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (activeSubMode == "MOVE") {
                        OutlinedTextField(
                            value = targetDateInput,
                            onValueChange = { targetDateInput = it },
                            label = { Text("New Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            paletteItems.forEach { item ->
                                val selected = selectedPalette.code == item.code
                                Button(
                                    onClick = { selectedPalette = item },
                                    colors = if (selected) {
                                        androidx.compose.material3.ButtonDefaults.buttonColors()
                                    } else {
                                        androidx.compose.material3.ButtonDefaults.outlinedButtonColors()
                                    }
                                ) {
                                    Text("${item.code} (${item.label})")
                                }
                            }
                        }
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !isCompletedActual,
                            onClick = { isCompletedActual = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("Planned") }
                        SegmentedButton(
                            selected = isCompletedActual,
                            onClick = { isCompletedActual = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("Completed") }
                    }
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Reason for Change") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { activeSubMode = "OVERVIEW" }, modifier = Modifier.weight(1f)) {
                            Text("Back")
                        }
                        Button(
                            onClick = {
                                onChangeShift(
                                    selectedPalette,
                                    if (activeSubMode == "MOVE") targetDateInput.trim() else duty.date,
                                    isCompletedActual,
                                    reasonInput
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("apply_sheet_change_btn")
                        ) {
                            Text("Save Change")
                        }
                    }
                }

                "DUPLICATE" -> {
                    Text("Duplicate Shift to Another Date", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = targetDateInput,
                        onValueChange = { targetDateInput = it },
                        label = { Text("Target Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { reasonInput = it },
                        label = { Text("Note (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { activeSubMode = "OVERVIEW" }, modifier = Modifier.weight(1f)) { Text("Back") }
                        Button(
                            onClick = { onDuplicateToDate(targetDateInput.trim(), reasonInput) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Duplicate") }
                    }
                }

                "NOTES" -> {
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Personal Duty Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { activeSubMode = "OVERVIEW" }, modifier = Modifier.weight(1f)) { Text("Back") }
                        Button(
                            onClick = { onMarkCompleted(notesInput, duty.actualStatusEnum == ActualDutyStatus.COMPLETED) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Save Notes") }
                    }
                }

                "ORIGINAL" -> {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Immutable Original Roster Duty", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            QuickDetailRow("Original Shift", "${duty.originalShiftTypeEnum.displayLabel} (${duty.originalShiftCode})")
                            QuickDetailRow("Original Time", "${duty.originalStartTime} – ${duty.originalEndTime}")
                            QuickDetailRow("Source Reference", duty.originalRosterRef.ifBlank { "Master Roster" })
                            HorizontalDivider()
                            Text("Change History (${duty.changeHistoryCount} edits)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = duty.lastChangedSummary.ifBlank { "No edits recorded — matches original roster." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(onClick = { activeSubMode = "OVERVIEW" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Back to Actions")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickDetailRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun QuickOvertimeFromDutyDialog(
    duty: DutyEntry,
    onSubmit: (String, String, String, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var startTime by remember { mutableStateOf(duty.endTime.ifBlank { "15:00" }) }
    var endTime by remember { mutableStateOf("18:00") }
    var hoursText by remember { mutableStateOf("3.0") }
    var reason by remember { mutableStateOf("Extended clinical handover following ${duty.shiftCode} shift") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Overtime (${duty.date})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startTime, onValueChange = { startTime = it }, label = { Text("Start") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endTime, onValueChange = { endTime = it }, label = { Text("End") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = hoursText, onValueChange = { hoursText = it }, label = { Text("Duration (Hours)") })
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, minLines = 2)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hrs = hoursText.toDoubleOrNull()?.coerceIn(0.25, 24.0) ?: 1.0
                    onSubmit(duty.date, startTime.trim(), endTime.trim(), hrs, reason.trim())
                },
                enabled = reason.trim().length >= 3
            ) { Text("Submit OT") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
