package com.example.ui.screens

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ConflictWarning
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.ExchangeStatus
import com.example.model.ExtractedRosterEntry
import com.example.model.MonthlyReconciliation
import com.example.model.MonthlyRoster
import com.example.model.ReconciliationDiscrepancy
import com.example.model.ReconciliationStatus
import com.example.model.RosterStatus
import com.example.model.ShiftExchangeRequest
import com.example.model.StaffDirectoryMember
import com.example.model.UserRole
import com.example.ui.ScannerUiState
import com.example.ui.components.ConflictWarningItemCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SemanticStatusChip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RosterScreen(
    currentUserId: String,
    effectiveRole: UserRole,
    operatingMode: com.example.model.OperatingMode,
    activePeriod: com.example.model.RosterPeriod,
    scannerState: ScannerUiState,
    rosters: List<MonthlyRoster>,
    duties: List<DutyEntry>,
    exchanges: List<ShiftExchangeRequest>,
    reconciliations: List<MonthlyReconciliation>,
    conflicts: List<ConflictWarning>,
    departments: List<Department>,
    staffList: List<StaffDirectoryMember>,
    selectedMonthKey: String,
    onLoadDocument: (ContentResolver, Uri) -> Unit,
    onAnalyzeWithGemini: (Department?, String) -> Unit,
    onSelectScannedEmployeeRow: (Int) -> Unit,
    onSelectScannedEntry: (String) -> Unit,
    onUpdateScannedEntry: (ExtractedRosterEntry) -> Unit,
    onDeleteScannedEntry: (String) -> Unit,
    onUpdateDraftPeriod: (String, String) -> Unit,
    onConfirmScannerToggle: (Boolean) -> Unit,
    onSaveAndPublishScanner: (Department?, Boolean) -> Unit,
    onDeleteRetainedScannerFile: () -> Unit,
    onClearScanner: () -> Unit,
    onNavigateToPaintCalendar: () -> Unit,
    onPublishDraftRoster: (MonthlyRoster) -> Unit,
    onRespondAsPeer: (String, Boolean, String) -> Unit,
    onReviewExchangeAsSupervisor: (String, Boolean, String) -> Unit,
    onDecideExchangeAsAdmin: (ShiftExchangeRequest, Boolean, String) -> Unit,
    onCancelExchange: (String) -> Unit,
    onSubmitReconciliation: (String, List<ReconciliationDiscrepancy>, String, Department) -> Unit,
    onReviewReconciliation: (MonthlyReconciliation, Boolean, String) -> Unit
) {
    val canScanRosters = effectiveRole == UserRole.ADMINISTRATOR || operatingMode == com.example.model.OperatingMode.PERSONAL
    val tabs = remember(canScanRosters) {
        if (canScanRosters) {
            listOf("AI Scanner", "Rosters", "Exchanges", "Reconcile", "Conflicts")
        } else {
            listOf("Exchanges", "Reconcile", "Rosters", "Conflicts")
        }
    }
    var selectedTab by remember(canScanRosters) { mutableIntStateOf(0) }
    val activeTabName = tabs.getOrElse(selectedTab) { tabs.first() }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
            edgePadding = 16.dp
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) },
                    modifier = Modifier.testTag("roster_tab_${title.lowercase().replace(" ", "_")}")
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTabName) {
                    "AI Scanner" -> {
                        item {
                            RosterScannerSection(
                                scannerState = scannerState,
                                isPersonalMode = operatingMode == com.example.model.OperatingMode.PERSONAL || effectiveRole != UserRole.ADMINISTRATOR,
                                departments = departments,
                                staffList = staffList,
                                selectedMonthKey = selectedMonthKey,
                                onLoadDocument = onLoadDocument,
                                onAnalyzeWithGemini = onAnalyzeWithGemini,
                                onSelectEmployeeRow = onSelectScannedEmployeeRow,
                                onSelectEntry = onSelectScannedEntry,
                                onUpdateEntry = onUpdateScannedEntry,
                                onDeleteEntry = onDeleteScannedEntry,
                                onUpdateDraftPeriod = onUpdateDraftPeriod,
                                onConfirmToggle = onConfirmScannerToggle,
                                onSaveAndPublish = onSaveAndPublishScanner,
                                onDeleteRetainedFile = onDeleteRetainedScannerFile,
                                onClear = onClearScanner,
                                onNavigateToPaintCalendar = onNavigateToPaintCalendar
                            )
                        }
                    }

                    "Rosters" -> {
                        if (rosters.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Description,
                                    title = "No rosters imported yet",
                                    subtitle = "Upload a roster photo, PDF, or Excel file in AI Scanner to import or publish schedules."
                                )
                            }
                        } else {
                            items(rosters.sortedByDescending { it.monthKey }, key = { it.id }) { roster ->
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(roster.title, style = MaterialTheme.typography.titleMedium)
                                                val cycleSubtitle = if (roster.periodStartDate.isNotBlank() && roster.periodEndDate.isNotBlank()) {
                                                    "${roster.periodStartDate} – ${roster.periodEndDate}"
                                                } else roster.monthKey
                                                Text(
                                                    text = "${roster.departmentName} • $cycleSubtitle${if (roster.isPersonalRoster) " (Personal)" else ""}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            SemanticStatusChip(
                                                label = roster.status,
                                                containerColor = if (roster.statusEnum == RosterStatus.PUBLISHED) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = if (roster.statusEnum == RosterStatus.PUBLISHED) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Text(
                                            text = "${roster.entryCount} duty entries • AI confidence ${(roster.aiConfidenceAvg * 100).toInt()}% • ${roster.warningCount} warnings",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (effectiveRole == UserRole.ADMINISTRATOR && roster.statusEnum != RosterStatus.PUBLISHED) {
                                            Button(onClick = { onPublishDraftRoster(roster) }) {
                                                Text("Publish Roster")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Exchanges" -> {
                        if (exchanges.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.SwapHoriz,
                                    title = "No shift exchanges",
                                    subtitle = "Tap any of your shifts in Calendar to propose a date change or swap with a colleague."
                                )
                            }
                        } else {
                            items(exchanges.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { ex ->
                                ShiftExchangeCard(
                                    exchange = ex,
                                    currentUserId = currentUserId,
                                    effectiveRole = effectiveRole,
                                    onRespondPeer = { accept, note -> onRespondAsPeer(ex.id, accept, note) },
                                    onSupervisorReview = { rec, note -> onReviewExchangeAsSupervisor(ex.id, rec, note) },
                                    onAdminDecide = { app, note -> onDecideExchangeAsAdmin(ex, app, note) },
                                    onCancel = { onCancelExchange(ex.id) }
                                )
                            }
                        }
                    }

                    "Reconcile" -> {
                        item {
                            ReconciliationSection(
                                currentUserId = currentUserId,
                                effectiveRole = effectiveRole,
                                selectedMonthKey = selectedMonthKey,
                                activePeriod = activePeriod,
                                duties = duties,
                                departments = departments,
                                reconciliations = reconciliations,
                                onSubmitReconciliation = onSubmitReconciliation,
                                onReviewReconciliation = onReviewReconciliation
                            )
                        }
                    }

                    "Conflicts" -> {
                        if (conflicts.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.CheckCircle,
                                    title = "No rule conflicts detected",
                                    subtitle = "All scheduled duties satisfy department rest periods, weekly hour caps, and leave policies."
                                )
                            }
                        } else {
                            items(conflicts, key = { it.id }) { warning ->
                                ConflictWarningItemCard(warning = warning)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftExchangeCard(
    exchange: ShiftExchangeRequest,
    currentUserId: String,
    effectiveRole: UserRole,
    onRespondPeer: (Boolean, String) -> Unit,
    onSupervisorReview: (Boolean, String) -> Unit,
    onAdminDecide: (Boolean, String) -> Unit,
    onCancel: () -> Unit
) {
    val statusColor = when (exchange.statusEnum) {
        ExchangeStatus.APPROVED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        ExchangeStatus.REJECTED, ExchangeStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${exchange.requesterName} • ${exchange.departmentName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (exchange.targetNurseName.isNotBlank()) {
                        Text(
                            text = "Swap with ${exchange.targetNurseName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                SemanticStatusChip(
                    label = exchange.statusEnum.label,
                    containerColor = statusColor.first,
                    contentColor = statusColor.second
                )
            }

            Text(
                text = "Original: ${exchange.originalDate} (${exchange.originalShiftLabel})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Proposed: ${exchange.proposedDate} (${exchange.proposedShiftLabel})",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Reason: ${exchange.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Role-based actionable stage buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (exchange.statusEnum == ExchangeStatus.PENDING_PEER && exchange.targetNurseId == currentUserId) {
                    Button(onClick = { onRespondPeer(true, "Accepted swap") }) { Text("Accept Swap") }
                    OutlinedButton(onClick = { onRespondPeer(false, "Unable to swap") }) { Text("Decline") }
                }
                if (exchange.statusEnum == ExchangeStatus.PENDING_SUPERVISOR &&
                    (effectiveRole == UserRole.SUPERVISOR || effectiveRole == UserRole.ADMINISTRATOR)
                ) {
                    FilledTonalButton(onClick = { onSupervisorReview(true, "Recommended for approval") }) {
                        Text("Recommend")
                    }
                    OutlinedButton(onClick = { onSupervisorReview(false, "Coverage insufficient") }) {
                        Text("Reject")
                    }
                }
                if ((exchange.statusEnum == ExchangeStatus.PENDING_ADMIN || exchange.statusEnum == ExchangeStatus.PENDING_SUPERVISOR) &&
                    effectiveRole == UserRole.ADMINISTRATOR
                ) {
                    Button(onClick = { onAdminDecide(true, "Approved by Admin") }) { Text("Approve") }
                    OutlinedButton(onClick = { onAdminDecide(false, "Rejected by Admin") }) { Text("Reject") }
                }
                if (exchange.requesterId == currentUserId &&
                    exchange.statusEnum.name.startsWith("PENDING_")
                ) {
                    TextButton(onClick = onCancel) { Text("Cancel Request") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReconciliationSection(
    currentUserId: String,
    effectiveRole: UserRole,
    selectedMonthKey: String,
    activePeriod: com.example.model.RosterPeriod,
    duties: List<DutyEntry>,
    departments: List<Department>,
    reconciliations: List<MonthlyReconciliation>,
    onSubmitReconciliation: (String, List<ReconciliationDiscrepancy>, String, Department) -> Unit,
    onReviewReconciliation: (MonthlyReconciliation, Boolean, String) -> Unit
) {
    val myPublished = remember(duties, currentUserId, selectedMonthKey, activePeriod) {
        duties.filter {
            it.nurseId == currentUserId &&
                (it.monthKey == selectedMonthKey ||
                    (it.date >= activePeriod.startDate && it.date <= activePeriod.endDate))
        }.sortedBy { it.date }
    }
    val discrepancies = remember { mutableStateListOf<ReconciliationDiscrepancy>() }
    var summaryNote by remember { mutableStateOf("") }
    var showAddDiscrepancy by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Roster Period Reconciliation (${activePeriod.label})", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Compare your published roster (${myPublished.size} shifts) with actual duties worked. Report any exchanges, extra duties, missing overtime, or leave adjustments before final payroll approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = { showAddDiscrepancy = true },
                        modifier = Modifier.testTag("add_discrepancy_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Report Discrepancy")
                    }
                }

                discrepancies.forEachIndexed { idx, item ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${item.date} • ${item.type}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Published: ${item.publishedShift} -> Actual: ${item.reportedActual}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (item.notes.isNotBlank()) {
                                    Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(onClick = { discrepancies.removeAt(idx) }) { Text("Remove") }
                        }
                    }
                }

                OutlinedTextField(
                    value = summaryNote,
                    onValueChange = { summaryNote = it },
                    label = { Text("Month-End Sign-off Note") },
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val dept = departments.firstOrNull() ?: Department(id = "std_other", name = "Personal")
                        onSubmitReconciliation(selectedMonthKey, discrepancies.toList(), summaryNote, dept)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("submit_reconciliation_btn")
                ) {
                    Text("Submit Monthly Reconciliation")
                }
            }
        }

        if (reconciliations.isNotEmpty()) {
            Text("Submitted Reconciliations", style = MaterialTheme.typography.titleMedium)
            reconciliations.forEach { rec ->
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${rec.nurseName} • ${rec.monthKey}", style = MaterialTheme.typography.titleSmall)
                            SemanticStatusChip(
                                label = rec.statusEnum.label,
                                containerColor = if (rec.statusEnum == ReconciliationStatus.APPROVED) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else MaterialTheme.colorScheme.primaryContainer,
                                contentColor = if (rec.statusEnum == ReconciliationStatus.APPROVED) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        val parsed = rec.parsedDiscrepancies()
                        Text(
                            text = "${parsed.size} discrepancies reported. ${rec.nurseSummaryNote}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        parsed.forEach { d ->
                            Text(
                                text = "• ${d.date} [${d.type}]: ${d.publishedShift} -> ${d.reportedActual}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (effectiveRole == UserRole.ADMINISTRATOR && rec.statusEnum != ReconciliationStatus.APPROVED) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onReviewReconciliation(rec, true, "Approved for payroll") }) {
                                    Text("Approve Final")
                                }
                                OutlinedButton(onClick = { onReviewReconciliation(rec, false, "Please clarify shift hours") }) {
                                    Text("Request Correction")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDiscrepancy) {
        var date by remember { mutableStateOf("$selectedMonthKey-15") }
        var type by remember { mutableStateOf("Actual Shift Exchange") }
        var typeExpanded by remember { mutableStateOf(false) }
        var published by remember { mutableStateOf("Morning (07:00-15:00)") }
        var actual by remember { mutableStateOf("Evening (14:00-22:00)") }
        var notes by remember { mutableStateOf("") }

        val discrepancyTypes = listOf(
            "Actual Shift Exchange", "Changed Duty", "Additional Duty",
            "Missing Overtime", "Incorrect Shift Entry", "Leave Correction", "Other Discrepancy"
        )

        AlertDialog(
            onDismissRequest = { showAddDiscrepancy = false },
            title = { Text("Report Roster Discrepancy") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                        OutlinedTextField(
                            value = type,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Discrepancy Type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                            discrepancyTypes.forEach { t ->
                                DropdownMenuItem(text = { Text(t) }, onClick = { type = t; typeExpanded = false })
                            }
                        }
                    }
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") })
                    OutlinedTextField(value = published, onValueChange = { published = it }, label = { Text("Published Roster") })
                    OutlinedTextField(value = actual, onValueChange = { actual = it }, label = { Text("Actual Worked / Correction") })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    discrepancies.add(ReconciliationDiscrepancy(date, type, published, actual, notes))
                    showAddDiscrepancy = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDiscrepancy = false }) { Text("Cancel") } }
        )
    }
}
