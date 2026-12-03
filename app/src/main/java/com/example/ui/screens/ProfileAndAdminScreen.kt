package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.model.AuditLog
import com.example.model.Department
import com.example.model.DutyEntry
import com.example.model.DutyStatistics
import com.example.model.LeaveCategory
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.RosterCycleType
import com.example.model.RosterPeriod
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.model.SupportConfig
import com.example.model.SupportFeedbackCategory
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.notifications.ReminderEngine
import com.example.ui.auth.signOutUser
import com.example.ui.components.DutyDistributionDonutCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SemanticStatusChip
import com.example.ui.components.ShiftPillBadge

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileAndAdminScreen(
    profile: UserProfile,
    effectiveRole: UserRole,
    previewRoleOverride: UserRole?,
    darkThemeOverride: Boolean?,
    selectedMonthKey: String,
    activePeriod: RosterPeriod,
    supportConfig: SupportConfig,
    departments: List<Department>,
    staffList: List<StaffDirectoryMember>,
    shiftDictionary: List<ShiftDictionaryItem>,
    leaveCategories: List<LeaveCategory>,
    duties: List<DutyEntry>,
    overtimeRecords: List<OvertimeRecord>,
    auditLogs: List<AuditLog>,
    personalStats: DutyStatistics,
    onSetPreviewRole: (UserRole?) -> Unit,
    onSetDarkTheme: (Boolean?) -> Unit,
    onLoadSampleHospitalData: () -> Unit,
    onUpdateProfileSettings: (UserProfile) -> Unit,
    onSavePersonalShiftCode: (String, String, ShiftType, String, String, Double) -> Unit,
    onDeletePersonalShiftCode: (String) -> Unit,
    onSaveStaffMember: (String?, String, String, UserRole, Department, String) -> Unit,
    onSaveDepartment: (String?, String, String, String, Long, Long, Long, RosterCycleType, Long) -> Unit,
    onSaveShiftCode: (String, String, ShiftType, String, String, Double) -> Unit,
    onSaveLeaveCategory: (String, String, Double, Boolean) -> Unit,
    onAdjustLeaveBalance: (StaffDirectoryMember, LeaveCategory, Double, Double, Double, Double) -> Unit,
    onSaveSupportConfig: (SupportConfig) -> Unit,
    onSubmitSupportFeedback: (SupportFeedbackCategory, String, String, String) -> Unit,
    onSendPasswordReset: () -> Unit,
    onRequestAccountDeletion: () -> Unit,
    onExportPersonalDataJson: () -> Unit,
    onComputeStats: (List<DutyEntry>, List<OvertimeRecord>) -> DutyStatistics,
    onExportReport: (Boolean, String, List<DutyEntry>, List<OvertimeRecord>, String) -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isActualAdmin = profile.roleEnum == UserRole.ADMINISTRATOR
    val canManageAdminConsole = effectiveRole == UserRole.ADMINISTRATOR
    val canSeeTeamReports = effectiveRole == UserRole.ADMINISTRATOR || effectiveRole == UserRole.SUPERVISOR

    val tabs = remember(canManageAdminConsole, canSeeTeamReports) {
        buildList {
            add("Profile & Settings")
            if (canSeeTeamReports) add("Reports")
            if (canManageAdminConsole) {
                add("Staff")
                add("Departments")
                add("Codes & Leave")
                add("Audit Logs")
            }
        }
    }
    var selectedTab by remember(tabs) { mutableIntStateOf(0) }
    val activeTab = tabs.getOrElse(selectedTab) { tabs.first() }

    var showEditProfile by remember { mutableStateOf(false) }
    var showDutyPrefs by remember { mutableStateOf(false) }
    var showPersonalCodes by remember { mutableStateOf(false) }
    var showAdminSupportConfig by remember { mutableStateOf(false) }

    var editingStaff by remember { mutableStateOf<StaffDirectoryMember?>(null) }
    var showAddStaff by remember { mutableStateOf(false) }
    var editingDepartment by remember { mutableStateOf<Department?>(null) }
    var showAddDepartment by remember { mutableStateOf(false) }
    var showAddShiftCode by remember { mutableStateOf(false) }
    var showAddLeaveCat by remember { mutableStateOf(false) }
    var showAdjustLeaveBalance by remember { mutableStateOf(false) }

    // Report scope selector state
    var reportScope by remember { mutableIntStateOf(1) } // 0=Calendar Month, 1=Roster Period, 2=Custom Range
    var customReportStart by remember(activePeriod) { mutableStateOf(activePeriod.startDate) }
    var customReportEnd by remember(activePeriod) { mutableStateOf(activePeriod.endDate) }

    val (scopedDuties, scopedOt, scopeLabel) = remember(
        reportScope, duties, overtimeRecords, selectedMonthKey, activePeriod, customReportStart, customReportEnd
    ) {
        when (reportScope) {
            0 -> Triple(
                duties.filter { it.monthKey == selectedMonthKey || it.date.startsWith(selectedMonthKey) },
                overtimeRecords.filter { it.monthKey == selectedMonthKey || it.date.startsWith(selectedMonthKey) },
                selectedMonthKey
            )
            1 -> Triple(
                duties.filter { it.date >= activePeriod.startDate && it.date <= activePeriod.endDate },
                overtimeRecords.filter { it.date >= activePeriod.startDate && it.date <= activePeriod.endDate },
                activePeriod.label
            )
            else -> Triple(
                duties.filter { it.date >= customReportStart && it.date <= customReportEnd },
                overtimeRecords.filter { it.date >= customReportStart && it.date <= customReportEnd },
                "$customReportStart – $customReportEnd"
            )
        }
    }
    val scopedStats = remember(scopedDuties, scopedOt) { onComputeStats(scopedDuties, scopedOt) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val sent = ReminderEngine.sendImmediateTestReminder(context, profile)
            onShowMessage(
                if (sent) "Notification permission granted & test reminder sent."
                else "Quiet Hours active — reminder suppressed during quiet hours."
            )
        } else {
            onShowMessage("Notification permission denied. In-app feed remains active.")
        }
    }

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (tabs.size > 1) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title) },
                        modifier = Modifier.testTag("admin_tab_${title.lowercase().replace(" ", "_")}")
                    )
                }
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
                when (activeTab) {
                    "Profile & Settings" -> {
                        // 1. MY PROFILE
                        item {
                            SectionHeader("MY PROFILE")
                        }
                        item {
                            MyProfileSectionCard(
                                profile = profile,
                                effectiveRole = effectiveRole,
                                onEditProfile = { showEditProfile = true },
                                onOpenSettings = onOpenSettings,
                                onToggleOperatingMode = { newMode ->
                                    onUpdateProfileSettings(profile.copy(operatingMode = newMode.name))
                                },
                                onPasswordReset = onSendPasswordReset,
                                onExportJson = onExportPersonalDataJson,
                                onRequestDeletion = onRequestAccountDeletion
                            )
                        }

                        item {
                            FilledTonalButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("profile_open_settings_btn")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Open Full Settings (Colors, Custom Leaves & Backups)")
                            }
                        }

                        // 2. DUTY PREFERENCES
                        item {
                            SectionHeader("DUTY PREFERENCES")
                        }
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Roster Cycle & Shift Defaults", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        text = "Cycle: ${profile.rosterCycleEnum.label}" +
                                            if (profile.rosterCycleEnum == RosterCycleType.FIXED_START_DAY) " (Day ${profile.rosterCycleStartDay})" else "",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = "Active Period: ${activePeriod.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Default Shift: ${profile.defaultStartTime}–${profile.defaultEndTime} • Break ${profile.defaultBreakMinutes}m • View ${profile.preferredCalendarView}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        FilledTonalButton(
                                            onClick = { showDutyPrefs = true },
                                            modifier = Modifier.weight(1f).testTag("edit_duty_prefs_btn")
                                        ) { Text("Duty & Cycle Prefs") }
                                        OutlinedButton(
                                            onClick = { showPersonalCodes = true },
                                            modifier = Modifier.weight(1f).testTag("manage_personal_codes_btn")
                                        ) { Text("Custom Shift Codes") }
                                    }
                                }
                            }
                        }

                        item {
                            DutyDistributionDonutCard(
                                stats = personalStats,
                                title = "My Period Working-Hour Summary (${activePeriod.label})"
                            )
                        }
                        item {
                            val myPeriodDuties = duties.filter {
                                it.nurseId == profile.userId && it.date >= activePeriod.startDate && it.date <= activePeriod.endDate
                            }
                            val myPeriodOt = overtimeRecords.filter {
                                it.nurseId == profile.userId && it.date >= activePeriod.startDate && it.date <= activePeriod.endDate
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = {
                                        onExportReport(true, "${profile.displayName} Duty Summary", myPeriodDuties, myPeriodOt, activePeriod.label)
                                    },
                                    modifier = Modifier.weight(1f).testTag("export_personal_pdf_btn")
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export PDF")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onExportReport(false, "${profile.displayName} Duty Summary", myPeriodDuties, myPeriodOt, activePeriod.label)
                                    },
                                    modifier = Modifier.weight(1f).testTag("export_personal_excel_btn")
                                ) {
                                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Excel CSV")
                                }
                            }
                        }

                        // 3. REMINDERS
                        item {
                            SectionHeader("REMINDERS")
                        }
                        item {
                            RemindersSettingsCard(
                                profile = profile,
                                onUpdateProfile = onUpdateProfileSettings,
                                onSendTestReminder = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val sent = ReminderEngine.sendImmediateTestReminder(context, profile)
                                        onShowMessage(
                                            if (sent) "Test shift reminder notification sent."
                                            else "Quiet Hours (${profile.quietHoursStart}–${profile.quietHoursEnd}) active — reminder muted."
                                        )
                                    }
                                }
                            )
                        }

                        // 4. APP PREFERENCES
                        item {
                            SectionHeader("APP PREFERENCES")
                        }
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text("Theme & Display", style = MaterialTheme.typography.titleMedium)
                                    }
                                    val themeOptions = listOf(null to "System", false to "Light", true to "Dark")
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        themeOptions.forEachIndexed { idx, (value, label) ->
                                            SegmentedButton(
                                                selected = darkThemeOverride == value,
                                                onClick = { onSetDarkTheme(value) },
                                                shape = SegmentedButtonDefaults.itemShape(idx, themeOptions.size),
                                                modifier = Modifier.testTag("theme_${label.lowercase()}")
                                            ) { Text(label) }
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Use 24-Hour Time Format", style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = profile.timeFormat24h,
                                            onCheckedChange = { onUpdateProfileSettings(profile.copy(timeFormat24h = it)) }
                                        )
                                    }
                                }
                            }
                        }

                        // 5. HELP AND SUPPORT
                        item {
                            SectionHeader("HELP AND SUPPORT")
                        }
                        item {
                            HelpAndSupportSection(
                                supportConfig = supportConfig,
                                isAdmin = isActualAdmin,
                                onSubmitFeedback = onSubmitSupportFeedback,
                                onShowMessage = onShowMessage,
                                onOpenAdminSupportConfig = { showAdminSupportConfig = true }
                            )
                        }

                        // 6. ABOUT & ACCOUNT ACTIONS
                        item {
                            SectionHeader("ABOUT")
                        }
                        item {
                            AboutNurseFlowCard(supportConfig = supportConfig, onShowMessage = onShowMessage)
                        }

                        if (isActualAdmin) {
                            item {
                                AdminRolePreviewCard(
                                    profile = profile,
                                    previewRoleOverride = previewRoleOverride,
                                    onSetPreviewRole = onSetPreviewRole,
                                    onLoadSampleHospitalData = onLoadSampleHospitalData
                                )
                            }
                        }

                        item {
                            OutlinedButton(
                                onClick = { signOutUser(credentialManager, scope) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign Out")
                            }
                        }
                    }

                    "Reports" -> {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Report Date Scope", style = MaterialTheme.typography.titleMedium)
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        listOf("Month", "Roster Period", "Custom").forEachIndexed { idx, label ->
                                            SegmentedButton(
                                                selected = reportScope == idx,
                                                onClick = { reportScope = idx },
                                                shape = SegmentedButtonDefaults.itemShape(idx, 3)
                                            ) { Text(label, maxLines = 1) }
                                        }
                                    }
                                    if (reportScope == 2) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(value = customReportStart, onValueChange = { customReportStart = it }, label = { Text("Start YYYY-MM-DD") }, modifier = Modifier.weight(1f))
                                            OutlinedTextField(value = customReportEnd, onValueChange = { customReportEnd = it }, label = { Text("End YYYY-MM-DD") }, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            DutyDistributionDonutCard(
                                stats = scopedStats,
                                title = "Department Statistics ($scopeLabel)"
                            )
                        }
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Period Duty Breakdown", style = MaterialTheme.typography.titleMedium)
                                    StatRow("Morning Shifts", "${scopedStats.morningCount}")
                                    StatRow("Evening Shifts", "${scopedStats.eveningCount}")
                                    StatRow("Night Shifts", "${scopedStats.nightCount}")
                                    StatRow("Full-Day Shifts", "${scopedStats.fullDayCount}")
                                    StatRow("Public Holidays", "${scopedStats.publicHolidayCount}")
                                    StatRow("Leave Days", "${scopedStats.leaveCount}")
                                    StatRow("Changed Duties", "${scopedStats.changedDutyCount}")
                                    StatRow("Total Working Hours", "${"%.1f".format(scopedStats.totalWorkingHours)}h")
                                    StatRow("Approved Overtime", "${"%.1f".format(scopedStats.approvedOvertimeHours)}h")

                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { onExportReport(true, "Department Roster Report", scopedDuties, scopedOt, scopeLabel) },
                                            modifier = Modifier.weight(1f).testTag("export_dept_pdf_btn")
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Export PDF")
                                        }
                                        OutlinedButton(
                                            onClick = { onExportReport(false, "Department Roster Report", scopedDuties, scopedOt, scopeLabel) },
                                            modifier = Modifier.weight(1f).testTag("export_dept_excel_btn")
                                        ) {
                                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Export Excel")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Staff" -> {
                        item {
                            Button(
                                onClick = { showAddStaff = true },
                                modifier = Modifier.fillMaxWidth().testTag("add_staff_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add Nursing Staff Member")
                            }
                        }
                        if (staffList.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.People,
                                    title = "No staff directory entries",
                                    subtitle = "Add nursing staff or load sample hospital data."
                                )
                            }
                        } else {
                            items(staffList, key = { it.id }) { member ->
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${member.employeeCode} • ${member.departmentName} • ${member.title}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            SemanticStatusChip(
                                                label = member.roleEnum.label,
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            IconButton(
                                                onClick = { editingStaff = member },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit staff member")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Departments" -> {
                        item {
                            Button(
                                onClick = { showAddDepartment = true },
                                modifier = Modifier.fillMaxWidth().testTag("add_dept_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add Department & Rest Rules")
                            }
                        }
                        items(departments, key = { it.id }) { dept ->
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${dept.name} (${dept.code})", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Min rest: ${dept.minRestHoursBetweenShifts}h • Max weekly: ${dept.maxWeeklyHours}h • Cycle: ${dept.rosterCycleEnum.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingDepartment = dept },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit department")
                                    }
                                }
                            }
                        }
                    }

                    "Codes & Leave" -> {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = { showAddShiftCode = true },
                                    modifier = Modifier.weight(1f).testTag("add_shift_code_btn")
                                ) { Text("Add Shift Code") }
                                FilledTonalButton(
                                    onClick = { showAddLeaveCat = true },
                                    modifier = Modifier.weight(1f).testTag("add_leave_cat_btn")
                                ) { Text("Leave Category") }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { showAdjustLeaveBalance = true },
                                modifier = Modifier.fillMaxWidth().testTag("adjust_leave_balance_btn")
                            ) { Text("Adjust Nurse Leave Balance Ledger") }
                        }
                        item { Text("Hospital Shift & Leave Code Dictionary", style = MaterialTheme.typography.titleMedium) }
                        items(shiftDictionary, key = { it.id }) { item ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${item.code} — ${item.label}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${item.startTime}–${item.endTime} (${item.durationHours}h)${if (item.ownerUid.isNotBlank()) " • Personal" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ShiftPillBadge(shiftType = item.shiftCategory)
                                }
                            }
                        }
                        item { Text("Leave Categories", style = MaterialTheme.typography.titleMedium) }
                        items(leaveCategories, key = { it.id }) { cat ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("${cat.code} — ${cat.name}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Default annual allocation: ${cat.defaultAnnualAllocation} days • ${if (cat.paidLeave) "Paid" else "Unpaid"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    "Audit Logs" -> {
                        if (auditLogs.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.History,
                                    title = "No audit entries yet",
                                    subtitle = "All roster publishes, quick edits, undo operations, swaps, and approvals are logged here."
                                )
                            }
                        } else {
                            items(auditLogs, key = { it.id }) { log ->
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text(log.action, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                            Text(log.actorRole, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "By ${log.actorName} • ${log.entityType}:${log.entityId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (log.previousState.isNotBlank() || log.newState.isNotBlank()) {
                                            Text(
                                                text = "Prev: ${log.previousState} -> New: ${log.newState}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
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

    if (showEditProfile) {
        EditProfileDialog(
            profile = profile,
            onSave = { updated ->
                onUpdateProfileSettings(updated)
                showEditProfile = false
            },
            onDismiss = { showEditProfile = false }
        )
    }

    if (showDutyPrefs) {
        DutyPreferencesDialog(
            profile = profile,
            onSave = { updated ->
                onUpdateProfileSettings(updated)
                showDutyPrefs = false
            },
            onDismiss = { showDutyPrefs = false }
        )
    }

    if (showPersonalCodes) {
        PersonalShiftCodesDialog(
            personalCodes = shiftDictionary.filter { it.ownerUid == profile.userId },
            onAddCode = onSavePersonalShiftCode,
            onDeleteCode = onDeletePersonalShiftCode,
            onDismiss = { showPersonalCodes = false }
        )
    }

    if (showAdminSupportConfig) {
        AdminSupportConfigDialog(
            current = supportConfig,
            onSave = { cfg ->
                onSaveSupportConfig(cfg)
                showAdminSupportConfig = false
            },
            onDismiss = { showAdminSupportConfig = false }
        )
    }

    if (showAddStaff || editingStaff != null) {
        StaffEditorDialog(
            existing = editingStaff,
            departments = departments,
            onSave = { name, code, role, dept, title ->
                onSaveStaffMember(editingStaff?.id, name, code, role, dept, title)
                showAddStaff = false
                editingStaff = null
            },
            onDismiss = { showAddStaff = false; editingStaff = null }
        )
    }

    if (showAddDepartment || editingDepartment != null) {
        DepartmentCycleEditorDialog(
            existing = editingDepartment,
            onSave = { name, code, minRest, maxWeekly, maxNights, cycleType, cycleStartDay ->
                onSaveDepartment(
                    editingDepartment?.id,
                    name,
                    code,
                    editingDepartment?.supervisorId.orEmpty(),
                    minRest,
                    maxWeekly,
                    maxNights,
                    cycleType,
                    cycleStartDay
                )
                showAddDepartment = false
                editingDepartment = null
            },
            onDismiss = { showAddDepartment = false; editingDepartment = null }
        )
    }

    if (showAddShiftCode) {
        ShiftCodeDialog(
            onSave = { code, label, cat, start, end, hrs ->
                onSaveShiftCode(code, label, cat, start, end, hrs)
                showAddShiftCode = false
            },
            onDismiss = { showAddShiftCode = false }
        )
    }

    if (showAddLeaveCat) {
        LeaveCategoryDialog(
            onSave = { code, name, alloc, paid ->
                onSaveLeaveCategory(code, name, alloc, paid)
                showAddLeaveCat = false
            },
            onDismiss = { showAddLeaveCat = false }
        )
    }

    if (showAdjustLeaveBalance && staffList.isNotEmpty() && leaveCategories.isNotEmpty()) {
        AdjustLeaveBalanceDialog(
            staffList = staffList,
            categories = leaveCategories,
            onSave = { nurse, cat, opening, earned, used, adj ->
                onAdjustLeaveBalance(nurse, cat, opening, earned, used, adj)
                showAdjustLeaveBalance = false
            },
            onDismiss = { showAdjustLeaveBalance = false }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun MyProfileSectionCard(
    profile: UserProfile,
    effectiveRole: UserRole,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleOperatingMode: (OperatingMode) -> Unit,
    onPasswordReset: () -> Unit,
    onExportJson: () -> Unit,
    onRequestDeletion: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (profile.photoUriOrUrl.isNotBlank()) {
                        AsyncImage(
                            model = profile.photoUriOrUrl,
                            contentDescription = "Nurse avatar",
                            modifier = Modifier.size(56.dp),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = "Nurse avatar", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.fullName.ifBlank { profile.displayName }.ifBlank { "NurseFlow Staff" }, style = MaterialTheme.typography.titleLarge)
                    Text(profile.email.ifBlank { "Verified Account" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val deptText = profile.departmentName.ifBlank {
                        if (profile.operatingModeEnum == OperatingMode.PERSONAL) "Personal Mode" else "Unassigned"
                    }
                    val idSuffix = if (profile.employeeCode.isNotBlank()) " • ID ${profile.employeeCode}" else ""
                    Text(
                        text = "${profile.title} • $deptText$idSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Open settings")
                }
            }

            // Operating Mode Toggle: Personal Mode vs Connected Hospital
            Text("Operating Mode", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                OperatingMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = profile.operatingModeEnum == mode,
                        onClick = { onToggleOperatingMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(idx, OperatingMode.entries.size),
                        modifier = Modifier.testTag("operating_mode_${mode.name.lowercase()}")
                    ) { Text(mode.label, maxLines = 1) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onEditProfile,
                    modifier = Modifier.weight(1f).testTag("edit_profile_btn")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit Profile")
                }
                OutlinedButton(
                    onClick = onExportJson,
                    modifier = Modifier.weight(1f).testTag("export_personal_json_btn")
                ) { Text("Export Data (JSON)") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onPasswordReset, modifier = Modifier.weight(1f)) {
                    Text("Password Reset")
                }
                OutlinedButton(
                    onClick = onRequestDeletion,
                    enabled = !profile.deletionRequested,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (profile.deletionRequested) "Deletion Requested" else "Delete Account")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemindersSettingsCard(
    profile: UserProfile,
    onUpdateProfile: (UserProfile) -> Unit,
    onSendTestReminder: () -> Unit
) {
    var quietStart by remember(profile.quietHoursStart) { mutableStateOf(profile.quietHoursStart) }
    var quietEnd by remember(profile.quietHoursEnd) { mutableStateOf(profile.quietHoursEnd) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Personal Notifications & Quiet Hours", style = MaterialTheme.typography.titleMedium)
            }
            ReminderSwitchRow("Upcoming Duty Reminders", profile.remindUpcomingDuties) {
                onUpdateProfile(profile.copy(remindUpcomingDuties = it))
            }
            if (profile.remindUpcomingDuties) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60L to "1 hr prior", 120L to "2 hrs prior", 720L to "12 hrs prior", 1440L to "24 hrs prior").forEach { (mins, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = profile.remindUpcomingLeadMinutes == mins,
                            onClick = { onUpdateProfile(profile.copy(remindUpcomingLeadMinutes = mins)) },
                            label = { Text(label) }
                        )
                    }
                }
            }
            ReminderSwitchRow("Leave Approvals & Changes", profile.remindLeaveUpdates) {
                onUpdateProfile(profile.copy(remindLeaveUpdates = it))
            }
            ReminderSwitchRow("Shift Swaps & Quick Edits", profile.remindShiftChanges) {
                onUpdateProfile(profile.copy(remindShiftChanges = it))
            }
            ReminderSwitchRow("Overtime Status Updates", profile.remindOvertimeUpdates) {
                onUpdateProfile(profile.copy(remindOvertimeUpdates = it))
            }
            ReminderSwitchRow("Month-End Reconciliation", profile.remindMonthEndReconciliation) {
                onUpdateProfile(profile.copy(remindMonthEndReconciliation = it))
            }
            ReminderSwitchRow("Quiet Hours Do-Not-Disturb", profile.quietHoursEnabled) {
                onUpdateProfile(profile.copy(quietHoursEnabled = it))
            }
            if (profile.quietHoursEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = quietStart, onValueChange = { quietStart = it }, label = { Text("Quiet Start") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = quietEnd, onValueChange = { quietEnd = it }, label = { Text("Quiet End") }, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        onUpdateProfile(profile.copy(quietHoursStart = quietStart.trim(), quietHoursEnd = quietEnd.trim()))
                    }) { Text("Save") }
                }
            }
            FilledTonalButton(
                onClick = onSendTestReminder,
                modifier = Modifier.fillMaxWidth().testTag("send_test_reminder_btn")
            ) { Text("Send Test Reminder Notification") }
        }
    }
}

@Composable
private fun ReminderSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AdminRolePreviewCard(
    profile: UserProfile,
    previewRoleOverride: UserRole?,
    onSetPreviewRole: (UserRole?) -> Unit,
    onLoadSampleHospitalData: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Admin Tools & Role Preview", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Preview UI as Nurse, Supervisor, or Administrator while Firestore security rules remain enforced.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                UserRole.entries.forEachIndexed { idx, role ->
                    val isSel = (previewRoleOverride ?: profile.roleEnum) == role
                    SegmentedButton(
                        selected = isSel,
                        onClick = { onSetPreviewRole(if (role == profile.roleEnum) null else role) },
                        shape = SegmentedButtonDefaults.itemShape(idx, UserRole.entries.size),
                        modifier = Modifier.testTag("preview_role_${role.name.lowercase()}")
                    ) { Text(role.label, maxLines = 1) }
                }
            }
            FilledTonalButton(
                onClick = onLoadSampleHospitalData,
                modifier = Modifier.fillMaxWidth().testTag("seed_sample_data_btn")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Load Sample Hospital Data")
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}
