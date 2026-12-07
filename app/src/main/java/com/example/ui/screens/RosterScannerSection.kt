package com.example.ui.screens

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.createScannerCameraCaptureUri
import com.example.domain.ConflictDetector
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.ExtractedRosterEntry
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.ui.ScannerUiState
import com.example.ui.components.ConflictWarningItemCard
import com.example.ui.components.SemanticStatusChip
import com.example.ui.components.ShiftPillBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RosterScannerSection(
    scannerState: ScannerUiState,
    isPersonalMode: Boolean,
    departments: List<Department>,
    staffList: List<StaffDirectoryMember>,
    selectedMonthKey: String,
    onLoadDocument: (ContentResolver, Uri) -> Unit,
    onAnalyzeWithGemini: (Department?, String) -> Unit,
    onSelectEmployeeRow: (Int) -> Unit,
    onSelectEntry: (String) -> Unit,
    onUpdateEntry: (ExtractedRosterEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onUpdateDraftPeriod: (String, String) -> Unit,
    onConfirmToggle: (Boolean) -> Unit,
    onSaveAndPublish: (Department?, Boolean) -> Unit,
    onDeleteRetainedFile: () -> Unit,
    onClear: () -> Unit,
    onNavigateToPaintCalendar: () -> Unit
) {
    val context = LocalContext.current
    var selectedDept by remember(departments) { mutableStateOf(departments.firstOrNull()) }
    var deptMenuExpanded by remember { mutableStateOf(false) }
    var monthInput by remember(selectedMonthKey) { mutableStateOf(selectedMonthKey) }
    var editingEntry by remember { mutableStateOf<ExtractedRosterEntry?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Option 1: Use Camera via system TakePicture + FileProvider
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onLoadDocument(context.contentResolver, uri)
        }
    }

    // Option 2: Upload a File (Images, PDF, Excel, CSV)
    val fileUploader = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onLoadDocument(context.contentResolver, uri)
    }

    var confirmUpload by remember { mutableStateOf(false) }
    if (confirmUpload) {
        AlertDialog(
            onDismissRequest = { confirmUpload = false },
            title = { Text("Send this roster for cloud recognition?") },
            text = {
                Text("Google’s cloud service will receive the selected document and relevant staff-directory details. " +
                    "Only continue with a roster you are authorized to share and that contains no patient information. " +
                    "You can cancel and use manual entry or Self-managed SmartScan.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmUpload = false
                    onAnalyzeWithGemini(if (isPersonalMode) null else selectedDept, monthInput.trim())
                }) { Text("Send roster") }
            },
            dismissButton = { TextButton(onClick = { confirmUpload = false }) { Text("Cancel") } },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Scanner Hero Banner & 2-Option Entry
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.img_scanner_banner),
                    contentDescription = "AI Roster Scanner illustration",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(MaterialTheme.shapes.large),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (isPersonalMode) "AI Personal Roster Importer" else "AI Duty Roster Scanner",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isPersonalMode) {
                        "Snap a photo with your camera or upload a printed/handwritten roster image, PDF, or Excel sheet. Gemini detects roster dates and highlights your row for one-tap import."
                    } else {
                        "Use Camera or Upload a File (images, PDF, Excel/CSV). Cloud recognition proposes staff rows, dates and shift codes for review."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                if (!isPersonalMode && departments.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = deptMenuExpanded,
                        onExpandedChange = { deptMenuExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedDept?.name ?: "Select Department",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Target Department") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(deptMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = deptMenuExpanded,
                            onDismissRequest = { deptMenuExpanded = false }
                        ) {
                            departments.forEach { dept ->
                                DropdownMenuItem(
                                    text = { Text("${dept.name} (${dept.code})") },
                                    onClick = { selectedDept = dept; deptMenuExpanded = false }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = monthInput,
                    onValueChange = { monthInput = it },
                    label = { Text("Reference Month (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val captureUri = createScannerCameraCaptureUri(context)
                            pendingCameraUri = captureUri
                            cameraLauncher.launch(captureUri)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("scan_use_camera_btn")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Camera")
                    }
                    FilledTonalButton(
                        onClick = {
                            fileUploader.launch(
                                arrayOf(
                                    "image/*",
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "text/csv",
                                    "text/comma-separated-values"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("scan_upload_file_btn")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload a File")
                    }
                }
            }
        }

        // Live Stage Progress Card
        if (scannerState.isLoadingDoc || scannerState.isAnalyzingAi) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("scanner_progress_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = scannerState.stage.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LinearProgressIndicator(
                        progress = { scannerState.stage.progress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )
                }
            }
        }

        // Honest Error Card + Retry + Switch to Paint Mode
        if (!scannerState.error.isNullOrBlank()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth().testTag("scanner_error_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = "Extraction error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = scannerState.error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (scannerState.loadedDocument != null) {
                            OutlinedButton(
                                onClick = {
                                    confirmUpload = true
                                },
                                modifier = Modifier.weight(1f).testTag("scanner_retry_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                        }
                        Button(
                            onClick = onNavigateToPaintCalendar,
                            modifier = Modifier.weight(1f).testTag("scanner_switch_to_paint_btn")
                        ) {
                            Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Switch to Paint Mode")
                        }
                    }
                }
            }
        }

        // Original Document Viewer + Delete Retained Photo/File + Source Cell Locator
        val loadedDoc = scannerState.loadedDocument
        if (loadedDoc != null) {
            val selectedEntry = scannerState.draft?.entries?.firstOrNull { it.localId == scannerState.selectedEntryId }
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Original Document", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${loadedDoc.fileName} • ${loadedDoc.mimeType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (scannerState.retainedSourceUri.isNotBlank()) {
                            IconButton(
                                onClick = onDeleteRetainedFile,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_retained_photo_btn")
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Delete retained photo or file")
                            }
                        }
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear scanned document")
                        }
                    }

                    if (selectedEntry != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Located Cell: ${selectedEntry.sourceCellHint} (Row ${selectedEntry.sourceRowIndex}, Col ${selectedEntry.sourceColIndex}) — ${selectedEntry.nurseName} on ${selectedEntry.date}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (loadedDoc.previewBitmaps.isNotEmpty()) {
                        loadedDoc.previewBitmaps.forEachIndexed { idx, bmp ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Uploaded roster page ${idx + 1}",
                                    modifier = Modifier.fillMaxWidth(),
                                    contentScale = ContentScale.FillWidth
                                )
                            }
                        }
                    } else if (!loadedDoc.tabularGridText.isNullOrBlank()) {
                        val lines = loadedDoc.tabularGridText.lines().take(25)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lines.forEachIndexed { i, line ->
                                    val highlighted = selectedEntry != null &&
                                        (selectedEntry.sourceRowIndex == i + 1 || line.contains(selectedEntry.nurseName, ignoreCase = true))
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                                        modifier = if (highlighted) {
                                            Modifier
                                                .fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                                .padding(4.dp)
                                        } else Modifier
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            confirmUpload = true
                        },
                        enabled = !scannerState.isAnalyzingAi && (isPersonalMode || selectedDept != null || departments.isEmpty()),
                        modifier = Modifier.fillMaxWidth().testTag("run_gemini_scan_btn")
                    ) {
                        if (scannerState.isAnalyzingAi) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(scannerState.stage.label)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Extract Structured Roster")
                        }
                    }
                }
            }
        }

        // Editable Review Table + Multi-Employee Row Picker + Confirmation
        val draft = scannerState.draft
        if (draft != null) {
            val visibleEntries = remember(draft.entries, draft.detectedEmployees, draft.selectedEmployeeRowIndex, isPersonalMode) {
                if (isPersonalMode && draft.detectedEmployees.size > 1 && draft.selectedEmployeeRowIndex != null) {
                    draft.entries.filter { it.sourceRowIndex == draft.selectedEmployeeRowIndex }
                        .ifEmpty { draft.entries }
                } else {
                    draft.entries
                }
            }
            val previewDept = if (isPersonalMode) {
                Department(id = "std_other", name = "Personal Roster", code = "PERS")
            } else selectedDept

            val liveConflicts = remember(visibleEntries, previewDept) {
                if (previewDept == null) emptyList() else {
                    ConflictDetector.detectAll(
                        duties = visibleEntries.map {
                            DutyEntry(
                                id = it.localId,
                                nurseId = it.matchedNurseId.ifBlank { it.nurseName },
                                nurseName = it.nurseName,
                                departmentId = previewDept.id,
                                date = it.date,
                                monthKey = draft.monthKey,
                                shiftCode = it.shiftCode,
                                shiftType = it.shiftType.name,
                                startTime = it.startTime,
                                endTime = it.endTime,
                                durationHours = it.durationHours
                            )
                        },
                        departments = listOf(previewDept),
                        leaveRequests = emptyList(),
                        overtimeRecords = emptyList(),
                        exchanges = emptyList()
                    )
                }
            }

            // "Is this your roster?" row selector for multi-staff sheets
            if (draft.detectedEmployees.isNotEmpty() && (isPersonalMode || draft.detectedEmployees.size > 1)) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("employee_row_confirmation_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PersonSearch, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Is this your roster?", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Multiple nurses were detected in this roster. Tap your name row to confirm which schedule belongs to you:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        draft.detectedEmployees.forEach { empRow ->
                            val isSelected = draft.selectedEmployeeRowIndex == empRow.rowIndex
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = MaterialTheme.shapes.medium
                                    )
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onSelectEmployeeRow(empRow.rowIndex) }
                                    .testTag("select_employee_row_${empRow.rowIndex}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(empRow.nurseName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = buildString {
                                                append("Row ${empRow.rowIndex} • ${empRow.shiftCount} shifts")
                                                if (empRow.employeeCode.isNotBlank()) append(" • ID ${empRow.employeeCode}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (empRow.matchedSelf) {
                                        SemanticStatusChip(
                                            label = if (isSelected) "Confirmed Match" else "Suggested Match",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    } else if (isSelected) {
                                        SemanticStatusChip(
                                            label = "Selected",
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(draft.title, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SemanticStatusChip(
                            label = "${visibleEntries.size} entries",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (draft.detectedUncertainCount > 0) {
                            SemanticStatusChip(
                                label = "${draft.detectedUncertainCount} uncertain",
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    if (draft.summaryNotes.isNotBlank()) {
                        Text(
                            text = draft.summaryNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Detected Roster Period (Editable cross-month cycle support e.g. 21st - 20th)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    ) {
                        var startEdit by remember(draft.periodStartDate) { mutableStateOf(draft.periodStartDate) }
                        var endEdit by remember(draft.periodEndDate) { mutableStateOf(draft.periodEndDate) }
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Detected Roster Period", style = MaterialTheme.typography.titleSmall)
                                if (draft.periodConfidence > 0.0) {
                                    SemanticStatusChip(
                                        label = "${(draft.periodConfidence * 100).toInt()}% period conf",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            if (draft.periodDetectionReason.isNotBlank()) {
                                Text(
                                    text = draft.periodDetectionReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = startEdit,
                                    onValueChange = {
                                        startEdit = it
                                        onUpdateDraftPeriod(it, endEdit)
                                    },
                                    label = { Text("Start Date") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("detected_period_start_input")
                                )
                                OutlinedTextField(
                                    value = endEdit,
                                    onValueChange = {
                                        endEdit = it
                                        onUpdateDraftPeriod(startEdit, it)
                                    },
                                    label = { Text("End Date") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("detected_period_end_input")
                                )
                            }
                        }
                    }

                    visibleEntries.forEach { entry ->
                        val isSelected = entry.localId == scannerState.selectedEntryId
                        val cardColor = when {
                            entry.uncertain -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Surface(
                            color = cardColor,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = MaterialTheme.shapes.medium
                                )
                                .clickable { onSelectEntry(entry.localId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(entry.nurseName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${(entry.confidence * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (entry.uncertain) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Text(
                                        text = "${entry.date} • ${entry.startTime}–${entry.endTime} • ${entry.sourceCellHint}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (entry.uncertain && entry.uncertaintyReason.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.WarningAmber,
                                                contentDescription = "Uncertain entry",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = entry.uncertaintyReason,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ShiftPillBadge(shiftType = entry.shiftType, compact = true)
                                    IconButton(onClick = { editingEntry = entry }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit extracted entry")
                                    }
                                    IconButton(onClick = { onDeleteEntry(entry.localId) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove extracted entry")
                                    }
                                }
                            }
                        }
                    }

                    if (liveConflicts.isNotEmpty()) {
                        Text(
                            text = "Validation Warnings (${liveConflicts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        liveConflicts.take(5).forEach { w -> ConflictWarningItemCard(w) }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConfirmToggle(!scannerState.adminConfirmedAccuracy) }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = scannerState.adminConfirmedAccuracy,
                            onCheckedChange = onConfirmToggle,
                            modifier = Modifier.testTag("admin_confirm_roster_checkbox")
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPersonalMode) {
                                "I have verified the period dates (${draft.periodStartDate} – ${draft.periodEndDate}) and duties for my personal calendar."
                            } else {
                                "I have reviewed uncertain cells and confirm these roster duties are accurate for nurse calendars."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onSaveAndPublish(if (isPersonalMode) null else selectedDept, false) },
                            enabled = !scannerState.isSavingRoster,
                            modifier = Modifier.weight(1f).testTag("save_draft_roster_btn")
                        ) {
                            Text("Save Draft")
                        }
                        Button(
                            onClick = { onSaveAndPublish(if (isPersonalMode) null else selectedDept, true) },
                            enabled = !scannerState.isSavingRoster && scannerState.adminConfirmedAccuracy,
                            modifier = Modifier.weight(1f).testTag("publish_roster_btn")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPersonalMode) "Import Schedule" else "Publish")
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        EditExtractedEntryDialog(
            entry = entry,
            isPersonalMode = isPersonalMode,
            staffList = staffList,
            onSave = { updated ->
                onUpdateEntry(updated)
                editingEntry = null
            },
            onDismiss = { editingEntry = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditExtractedEntryDialog(
    entry: ExtractedRosterEntry,
    isPersonalMode: Boolean,
    staffList: List<StaffDirectoryMember>,
    onSave: (ExtractedRosterEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var nurseName by remember { mutableStateOf(entry.nurseName) }
    var matchedUid by remember { mutableStateOf(entry.matchedNurseId) }
    var staffExpanded by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(entry.date) }
    var shiftCode by remember { mutableStateOf(entry.shiftCode) }
    var shiftType by remember { mutableStateOf(entry.shiftType) }
    var shiftExpanded by remember { mutableStateOf(false) }
    var startTime by remember { mutableStateOf(entry.startTime) }
    var endTime by remember { mutableStateOf(entry.endTime) }
    var notes by remember { mutableStateOf(entry.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Correct Extracted Entry") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (isPersonalMode || staffList.isEmpty()) {
                    OutlinedTextField(
                        value = nurseName,
                        onValueChange = { nurseName = it },
                        label = { Text("Name on Roster") },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ExposedDropdownMenuBox(expanded = staffExpanded, onExpandedChange = { staffExpanded = it }) {
                        OutlinedTextField(
                            value = nurseName,
                            onValueChange = { nurseName = it },
                            label = { Text("Match Staff Member") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(staffExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = staffExpanded, onDismissRequest = { staffExpanded = false }) {
                            staffList.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.displayName} (${m.employeeCode})") },
                                    onClick = {
                                        nurseName = m.displayName
                                        matchedUid = m.staffUid
                                        staffExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = shiftExpanded, onExpandedChange = { shiftExpanded = it }) {
                    OutlinedTextField(
                        value = shiftType.displayLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Shift / Leave Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(shiftExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = shiftExpanded, onDismissRequest = { shiftExpanded = false }) {
                        ShiftType.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.displayLabel} (${st.shortCode})") },
                                onClick = {
                                    shiftType = st
                                    shiftCode = st.shortCode
                                    startTime = st.defaultStart
                                    endTime = st.defaultEnd
                                    shiftExpanded = false
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startTime, onValueChange = { startTime = it }, label = { Text("Start") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endTime, onValueChange = { endTime = it }, label = { Text("End") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / Correction") })
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    entry.copy(
                        nurseName = nurseName.trim(),
                        matchedNurseId = matchedUid,
                        date = date.trim(),
                        shiftCode = shiftCode.trim().ifBlank { shiftType.shortCode },
                        shiftType = shiftType,
                        startTime = startTime.trim(),
                        endTime = endTime.trim(),
                        durationHours = shiftType.defaultHours,
                        uncertain = false,
                        uncertaintyReason = "",
                        confidence = 1.0,
                        notes = notes.trim()
                    )
                )
            }) {
                Text("Save Correction")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
