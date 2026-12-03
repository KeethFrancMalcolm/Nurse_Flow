package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ClinicalDepartmentOption
import com.example.model.CustomLeaveType
import com.example.model.Department
import com.example.model.LeaveBalance
import com.example.model.LeaveCategory
import com.example.model.LeaveRequest
import com.example.model.LeaveRequestStatus
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.OvertimeStatus
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveStatCard
import com.example.ui.components.SemanticStatusChip
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OvertimeAndLeaveScreen(
    currentUserId: String,
    profile: UserProfile,
    effectiveRole: UserRole,
    selectedMonthKey: String,
    departments: List<Department>,
    clinicalDepartments: List<ClinicalDepartmentOption>,
    customLeaves: List<CustomLeaveType>,
    cachedOvertimeDeptId: String,
    overtimeRecords: List<OvertimeRecord>,
    leaveCategories: List<LeaveCategory>,
    leaveBalances: List<LeaveBalance>,
    leaveRequests: List<LeaveRequest>,
    onSelectOvertimeDept: (ClinicalDepartmentOption) -> Unit,
    onAddCustomDepartment: (String, String) -> Unit,
    onSubmitOvertime: (String, String, String, Double, String, String, String, Department) -> Unit,
    onVerifyOvertimeAsSupervisor: (String, Boolean) -> Unit,
    onDecideOvertimeAsAdmin: (OvertimeRecord, Boolean, String) -> Unit,
    onSubmitLeaveRequest: (LeaveCategory, String, String, Double, String, Department) -> Unit,
    onVerifyLeaveAsSupervisor: (String, Boolean, String) -> Unit,
    onDecideLeaveAsAdmin: (LeaveRequest, Boolean, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showLogOvertimeDialog by remember { mutableStateOf(false) }
    var showApplyLeaveDialog by remember { mutableStateOf(false) }

    val activeOvertimeOption = remember(clinicalDepartments, cachedOvertimeDeptId, profile.departmentId, profile.departmentName) {
        clinicalDepartments.firstOrNull { it.id == cachedOvertimeDeptId }
            ?: clinicalDepartments.firstOrNull { it.id == profile.departmentId }
            ?: clinicalDepartments.firstOrNull { profile.departmentName.isNotBlank() && it.name.equals(profile.departmentName, ignoreCase = true) }
            ?: clinicalDepartments.firstOrNull { it.id == "std_other" }
            ?: clinicalDepartments.firstOrNull()
            ?: ClinicalDepartmentOption("std_other", "Other", "OTH")
    }

    val myDept = remember(departments, profile.departmentId, activeOvertimeOption, profile.operatingModeEnum) {
        departments.firstOrNull { it.id == profile.departmentId }
            ?: Department(
                id = activeOvertimeOption.id,
                name = if (profile.operatingModeEnum == OperatingMode.PERSONAL && profile.departmentName.isBlank()) activeOvertimeOption.name else profile.departmentName.ifBlank { activeOvertimeOption.name },
                code = activeOvertimeOption.code
            )
    }

    val myOvertime = remember(overtimeRecords, currentUserId, effectiveRole) {
        if (effectiveRole == UserRole.NURSE) {
            overtimeRecords.filter { it.nurseId == currentUserId }
        } else {
            overtimeRecords
        }.sortedByDescending { it.date }
    }

    val myLeaveBalances = remember(leaveBalances, currentUserId, effectiveRole) {
        if (effectiveRole == UserRole.NURSE) {
            leaveBalances.filter { it.nurseId == currentUserId }
        } else {
            leaveBalances
        }
    }

    val visibleLeaveRequests = remember(leaveRequests, currentUserId, effectiveRole) {
        if (effectiveRole == UserRole.NURSE) {
            leaveRequests.filter { it.nurseId == currentUserId }
        } else {
            leaveRequests
        }.sortedByDescending { it.startDate }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Overtime") },
                modifier = Modifier.testTag("tab_overtime")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Leave & Balances") },
                modifier = Modifier.testTag("tab_leave")
            )
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (selectedTab == 0) {
                    val monthPersonalOt = overtimeRecords.filter {
                        it.nurseId == currentUserId && it.monthKey == selectedMonthKey
                    }
                    val approvedPersonalHours = monthPersonalOt
                        .filter { it.statusEnum == OvertimeStatus.APPROVED }
                        .sumOf { it.durationHours }
                    val pendingDeptHours = myOvertime
                        .filter { it.statusEnum == OvertimeStatus.PENDING || it.statusEnum == OvertimeStatus.VERIFIED_BY_SUPERVISOR }
                        .sumOf { it.durationHours }

                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExpressiveStatCard(
                                title = "My Approved OT",
                                value = "${"%.1f".format(approvedPersonalHours)}h",
                                subtitle = selectedMonthKey,
                                icon = Icons.Rounded.CheckCircle,
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveStatCard(
                                title = if (effectiveRole == UserRole.NURSE) "My Pending OT" else "Pending Queue",
                                value = "${"%.1f".format(pendingDeptHours)}h",
                                subtitle = "${myOvertime.count { it.statusEnum == OvertimeStatus.PENDING || it.statusEnum == OvertimeStatus.VERIFIED_BY_SUPERVISOR }} records",
                                icon = Icons.Rounded.Schedule,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Button(
                            onClick = { showLogOvertimeDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_log_overtime_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Record Overtime Claim")
                        }
                    }

                    if (myOvertime.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Schedule,
                                title = "No overtime records",
                                subtitle = "Submit extra clinical hours worked beyond your rostered shift for supervisor verification and admin approval."
                            )
                        }
                    } else {
                        items(myOvertime, key = { it.id }) { ot ->
                            OvertimeRecordCard(
                                record = ot,
                                effectiveRole = effectiveRole,
                                onSupervisorVerify = { verify -> onVerifyOvertimeAsSupervisor(ot.id, verify) },
                                onAdminDecide = { approve ->
                                    val note = if (approve) "Approved for payroll" else "Declined by Admin"
                                    onDecideOvertimeAsAdmin(ot, approve, note)
                                }
                            )
                        }
                    }
                } else {
                    item {
                        Button(
                            onClick = { showApplyLeaveDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_apply_leave_btn")
                        ) {
                            Icon(Icons.Rounded.BeachAccess, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Apply for Leave")
                        }
                    }

                    item {
                        Text(
                            text = if (effectiveRole == UserRole.NURSE) "My Leave Balances" else "Staff Leave Ledger",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (myLeaveBalances.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.BeachAccess,
                                title = "No leave balances assigned yet",
                                subtitle = "Leave category allocations appear here once configured by an administrator."
                            )
                        }
                    } else {
                        items(myLeaveBalances, key = { it.id }) { balance ->
                            LeaveBalanceLedgerCard(balance = balance)
                        }
                    }

                    item {
                        Text(
                            text = "Leave Requests (${visibleLeaveRequests.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (visibleLeaveRequests.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.BeachAccess,
                                title = "No leave applications",
                                subtitle = "Submitted annual, casual, lieu, or special leave applications appear here."
                            )
                        }
                    } else {
                        items(visibleLeaveRequests, key = { it.id }) { req ->
                            LeaveRequestCard(
                                request = req,
                                effectiveRole = effectiveRole,
                                onSupervisorVerify = { verify ->
                                    onVerifyLeaveAsSupervisor(
                                        req.id,
                                        verify,
                                        if (verify) "Unit coverage verified" else "Insufficient unit staffing"
                                    )
                                },
                                onAdminDecide = { approve ->
                                    onDecideLeaveAsAdmin(
                                        req,
                                        approve,
                                        if (approve) "Leave approved" else "Leave declined"
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLogOvertimeDialog) {
        LogOvertimeDialog(
            clinicalDepartments = clinicalDepartments.ifEmpty { listOf(activeOvertimeOption) },
            defaultOption = activeOvertimeOption,
            onSelectDepartment = onSelectOvertimeDept,
            onAddCustomDepartment = onAddCustomDepartment,
            onSubmit = { date, start, end, duration, reason, notes, attachment, opt ->
                onSelectOvertimeDept(opt)
                onSubmitOvertime(
                    date,
                    start,
                    end,
                    duration,
                    reason,
                    notes,
                    attachment,
                    Department(id = opt.id, name = opt.name, code = opt.code)
                )
                showLogOvertimeDialog = false
            },
            onDismiss = { showLogOvertimeDialog = false }
        )
    }

    if (showApplyLeaveDialog) {
        val mergedLeaveCategories = remember(leaveCategories, customLeaves) {
            val existing = leaveCategories.filter { it.active }
            val extraCustom = customLeaves
                .filter { cl -> cl.active && existing.none { it.code.equals(cl.shortCode, ignoreCase = true) } }
                .map { cl ->
                    LeaveCategory(
                        id = cl.id,
                        code = cl.shortCode.uppercase(),
                        name = cl.name,
                        defaultAnnualAllocation = 0.0,
                        requiresApproval = cl.requiresOrgApproval,
                        paidLeave = true,
                        colorHex = cl.colorHex,
                        active = true
                    )
                }
            existing + extraCustom
        }
        val deptOptionsForLeave = remember(departments, clinicalDepartments, myDept) {
            if (departments.isNotEmpty()) departments
            else clinicalDepartments.map { Department(id = it.id, name = it.name, code = it.code) }.ifEmpty { listOf(myDept) }
        }
        ApplyLeaveDialog(
            categories = mergedLeaveCategories,
            departments = deptOptionsForLeave,
            defaultDepartment = myDept,
            onSubmit = { cat, startDate, endDate, days, reason, dept ->
                onSubmitLeaveRequest(cat, startDate, endDate, days, reason, dept)
                showApplyLeaveDialog = false
            },
            onDismiss = { showApplyLeaveDialog = false }
        )
    }
}

@Composable
private fun OvertimeRecordCard(
    record: OvertimeRecord,
    effectiveRole: UserRole,
    onSupervisorVerify: (Boolean) -> Unit,
    onAdminDecide: (Boolean) -> Unit
) {
    val chipColors = when (record.statusEnum) {
        OvertimeStatus.APPROVED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        OvertimeStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${record.nurseName} • ${record.departmentName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${record.date} • ${record.startTime}–${record.endTime} (${"%.1f".format(record.durationHours)}h)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                SemanticStatusChip(
                    label = record.statusEnum.label,
                    containerColor = chipColors.first,
                    contentColor = chipColors.second
                )
            }

            Text(
                text = "Reason: ${record.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (record.supportingNotes.isNotBlank()) {
                Text(
                    text = "Notes: ${record.supportingNotes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (record.attachmentName.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = "Supporting doc: ${record.attachmentName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (record.overlapWarning.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = "Overlap hint", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(
                            text = record.overlapWarning,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (record.approvingSupervisorName.isNotBlank()) {
                Text(
                    text = "Supervisor: ${record.approvingSupervisorName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (record.statusEnum == OvertimeStatus.PENDING &&
                    (effectiveRole == UserRole.SUPERVISOR || effectiveRole == UserRole.ADMINISTRATOR)
                ) {
                    FilledTonalButton(
                        onClick = { onSupervisorVerify(true) },
                        modifier = Modifier.testTag("verify_ot_${record.id}")
                    ) {
                        Text("Verify")
                    }
                    OutlinedButton(onClick = { onSupervisorVerify(false) }) {
                        Text("Reject")
                    }
                }
                if ((record.statusEnum == OvertimeStatus.VERIFIED_BY_SUPERVISOR || record.statusEnum == OvertimeStatus.PENDING) &&
                    effectiveRole == UserRole.ADMINISTRATOR
                ) {
                    Button(
                        onClick = { onAdminDecide(true) },
                        modifier = Modifier.testTag("approve_ot_${record.id}")
                    ) {
                        Text("Approve")
                    }
                    OutlinedButton(onClick = { onAdminDecide(false) }) {
                        Text("Decline")
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaveBalanceLedgerCard(balance: LeaveBalance) {
    val totalAvailable = (balance.openingBalance + balance.earned + balance.adjustments).coerceAtLeast(1.0)
    val progress = (balance.remainingBalance / totalAvailable).toFloat().coerceIn(0f, 1f)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "${balance.categoryName} (${balance.categoryCode})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${balance.nurseName} • ${balance.year}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${"%.1f".format(balance.remainingBalance)} days left",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Opening: ${"%.1f".format(balance.openingBalance)}", style = MaterialTheme.typography.labelSmall)
                Text("Earned: +${"%.1f".format(balance.earned)}", style = MaterialTheme.typography.labelSmall)
                Text("Used: -${"%.1f".format(balance.used)}", style = MaterialTheme.typography.labelSmall)
                Text("Adj: ${"%.1f".format(balance.adjustments)}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun LeaveRequestCard(
    request: LeaveRequest,
    effectiveRole: UserRole,
    onSupervisorVerify: (Boolean) -> Unit,
    onAdminDecide: (Boolean) -> Unit
) {
    val chipColors = when (request.statusEnum) {
        LeaveRequestStatus.APPROVED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        LeaveRequestStatus.REJECTED, LeaveRequestStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${request.nurseName} • ${request.categoryName}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "${request.startDate} to ${request.endDate} (${"%.1f".format(request.daysRequested)} days)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                SemanticStatusChip(
                    label = request.statusEnum.label,
                    containerColor = chipColors.first,
                    contentColor = chipColors.second
                )
            }

            Text(
                text = "Reason: ${request.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (request.statusEnum == LeaveRequestStatus.PENDING &&
                    (effectiveRole == UserRole.SUPERVISOR || effectiveRole == UserRole.ADMINISTRATOR)
                ) {
                    FilledTonalButton(onClick = { onSupervisorVerify(true) }) { Text("Verify") }
                    OutlinedButton(onClick = { onSupervisorVerify(false) }) { Text("Decline") }
                }
                if ((request.statusEnum == LeaveRequestStatus.SUPERVISOR_VERIFIED || request.statusEnum == LeaveRequestStatus.PENDING) &&
                    effectiveRole == UserRole.ADMINISTRATOR
                ) {
                    Button(onClick = { onAdminDecide(true) }) { Text("Approve") }
                    OutlinedButton(onClick = { onAdminDecide(false) }) { Text("Reject") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogOvertimeDialog(
    clinicalDepartments: List<ClinicalDepartmentOption>,
    defaultOption: ClinicalDepartmentOption,
    onSelectDepartment: (ClinicalDepartmentOption) -> Unit,
    onAddCustomDepartment: (String, String) -> Unit,
    onSubmit: (String, String, String, Double, String, String, String, ClinicalDepartmentOption) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedOption by remember(defaultOption) { mutableStateOf(defaultOption) }
    var deptExpanded by remember { mutableStateOf(false) }
    var showAddCustomDept by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var startTime by remember { mutableStateOf("15:00") }
    var endTime by remember { mutableStateOf("18:00") }
    var reason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var attachmentName by remember { mutableStateOf("") }

    val computedDuration = remember(startTime, endTime) {
        try {
            val s = LocalTime.parse(startTime.trim())
            val e = LocalTime.parse(endTime.trim())
            var mins = ChronoUnit.MINUTES.between(s, e)
            if (mins <= 0) mins += 24 * 60
            (mins / 60.0)
        } catch (_: Exception) {
            0.0
        }
    }

    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            attachmentName = queryDisplayName(context, uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Overtime") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                ExposedDropdownMenuBox(expanded = deptExpanded, onExpandedChange = { deptExpanded = it }) {
                    OutlinedTextField(
                        value = "${selectedOption.name} (${selectedOption.code})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Clinical Department") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(deptExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("ot_department_dropdown")
                    )
                    ExposedDropdownMenu(expanded = deptExpanded, onDismissRequest = { deptExpanded = false }) {
                        clinicalDepartments.forEach { d ->
                            DropdownMenuItem(
                                text = { Text("${d.name} (${d.code})${if (d.isCustomUserDept) " • Custom" else ""}") },
                                onClick = {
                                    selectedOption = d
                                    deptExpanded = false
                                    onSelectDepartment(d)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("+ Add Custom Department", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) },
                            onClick = {
                                deptExpanded = false
                                showAddCustomDept = true
                            }
                        )
                    }
                }

                TextButton(
                    onClick = { showAddCustomDept = true },
                    modifier = Modifier.testTag("ot_add_custom_dept_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Custom Dept")
                }

                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ot_date_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text("Start (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ot_start_input")
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("End (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ot_end_input")
                    )
                }

                Text(
                    text = "Calculated duration: ${"%.2f".format(computedDuration)} hours",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Clinical Reason") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("ot_reason_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Supporting Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { attachmentPicker.launch(arrayOf("application/pdf", "image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachmentName.isBlank()) "Attach Supporting File" else attachmentName)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        date.trim(),
                        startTime.trim(),
                        endTime.trim(),
                        computedDuration,
                        reason.trim(),
                        notes.trim(),
                        attachmentName,
                        selectedOption
                    )
                },
                enabled = computedDuration > 0.0 && reason.trim().length >= 3 && date.trim().length >= 8,
                modifier = Modifier.testTag("submit_overtime_btn")
            ) {
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showAddCustomDept) {
        var customName by remember { mutableStateOf("") }
        var customCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomDept = false },
            title = { Text("Add Custom Department") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Department / Unit Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_dept_name_input")
                    )
                    OutlinedTextField(
                        value = customCode,
                        onValueChange = { customCode = it },
                        label = { Text("Short Code (e.g., PICU)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_dept_code_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmedName = customName.trim()
                        val trimmedCode = customCode.trim().uppercase().ifBlank { trimmedName.take(4).uppercase() }
                        onAddCustomDepartment(trimmedName, trimmedCode)
                        selectedOption = ClinicalDepartmentOption(
                            id = "custom_${trimmedCode.lowercase()}",
                            name = trimmedName,
                            code = trimmedCode,
                            isOfficialCatalog = false,
                            isCustomUserDept = true
                        )
                        showAddCustomDept = false
                    },
                    enabled = customName.isNotBlank(),
                    modifier = Modifier.testTag("save_custom_dept_btn")
                ) { Text("Save Dept") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomDept = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ApplyLeaveDialog(
    categories: List<LeaveCategory>,
    departments: List<Department>,
    defaultDepartment: Department,
    onSubmit: (LeaveCategory, String, String, Double, String, Department) -> Unit,
    onDismiss: () -> Unit
) {
    val fallbackCategories = remember {
        listOf(
            LeaveCategory(id = "cat_al", code = "AL", name = "Annual Leave", defaultAnnualAllocation = 21.0),
            LeaveCategory(id = "cat_cl", code = "CL", name = "Casual Leave", defaultAnnualAllocation = 7.0),
            LeaveCategory(id = "cat_ll", code = "LL", name = "Lieu Leave", defaultAnnualAllocation = 0.0)
        )
    }
    val activeCats = categories.ifEmpty { fallbackCategories }
    var selectedCategory by remember(activeCats) { mutableStateOf(activeCats.first()) }
    var catExpanded by remember { mutableStateOf(false) }
    var selectedDept by remember { mutableStateOf(defaultDepartment) }
    var deptExpanded by remember { mutableStateOf(false) }
    var startDate by remember { mutableStateOf(LocalDate.now().plusDays(3).toString()) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusDays(3).toString()) }
    var reason by remember { mutableStateOf("") }

    val computedDays = remember(startDate, endDate) {
        try {
            val s = LocalDate.parse(startDate.trim())
            val e = LocalDate.parse(endDate.trim())
            (ChronoUnit.DAYS.between(s, e) + 1).coerceAtLeast(1L).toDouble()
        } catch (_: Exception) {
            1.0
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apply for Leave") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = "${selectedCategory.name} (${selectedCategory.code})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Leave Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        activeCats.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text("${cat.name} (${cat.code})") },
                                onClick = { selectedCategory = cat; catExpanded = false }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = deptExpanded, onExpandedChange = { deptExpanded = it }) {
                    OutlinedTextField(
                        value = selectedDept.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Department") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(deptExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = deptExpanded, onDismissRequest = { deptExpanded = false }) {
                        departments.forEach { d ->
                            DropdownMenuItem(text = { Text(d.name) }, onClick = { selectedDept = d; deptExpanded = false })
                        }
                    }
                }

                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text("Start Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it },
                    label = { Text("End Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Total Days Requested: ${"%.1f".format(computedDays)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("leave_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        selectedCategory,
                        startDate.trim(),
                        endDate.trim(),
                        computedDays,
                        reason.trim(),
                        selectedDept
                    )
                },
                enabled = reason.trim().length >= 3,
                modifier = Modifier.testTag("submit_leave_btn")
            ) {
                Text("Submit Leave")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) {
            return cursor.getString(idx) ?: "attachment"
        }
    }
    return uri.lastPathSegment ?: "attachment"
}
