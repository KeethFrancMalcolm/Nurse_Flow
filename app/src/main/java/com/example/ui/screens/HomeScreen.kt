package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AppNotification
import com.example.model.ConfirmationStatus
import com.example.model.ConflictWarning
import com.example.model.DutyEntry
import com.example.model.DutyStatistics
import com.example.model.ExchangeStatus
import com.example.model.LeaveRequest
import com.example.model.LeaveRequestStatus
import com.example.model.OperatingMode
import com.example.model.OvertimeRecord
import com.example.model.OvertimeStatus
import com.example.model.ShiftExchangeRequest
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.ConflictWarningItemCard
import com.example.ui.components.DutyDistributionDonutCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveStatCard
import com.example.ui.components.NotificationsSheet
import com.example.ui.components.NurseFlowBrandMark
import com.example.ui.components.SemanticStatusChip
import com.example.ui.components.ShiftPillBadge
import java.time.LocalDate

@Composable
fun HomeScreen(
    profile: UserProfile,
    effectiveRole: UserRole,
    currentUserId: String,
    duties: List<DutyEntry>,
    exchanges: List<ShiftExchangeRequest>,
    overtime: List<OvertimeRecord>,
    leaveRequests: List<LeaveRequest>,
    conflicts: List<ConflictWarning>,
    notifications: List<AppNotification>,
    personalStats: DutyStatistics,
    departmentStats: DutyStatistics,
    onNavigateCalendar: () -> Unit,
    onNavigateRosterScanner: () -> Unit,
    onNavigateOvertime: () -> Unit,
    onNavigateAdminHub: () -> Unit,
    onOpenSettings: () -> Unit,
    onLoadSampleData: () -> Unit,
    onMarkNotificationRead: (String) -> Unit
) {
    var showNotifications by remember { mutableStateOf(false) }
    val todayStr = remember { LocalDate.now().toString() }
    val haptics = LocalHapticFeedback.current

    val activeDuties = remember(duties) { duties.filter { !it.deleted } }
    val myDuties = remember(activeDuties, currentUserId) {
        activeDuties.filter { it.nurseId == currentUserId }.sortedBy { it.date }
    }
    val upcomingDuties = remember(myDuties, todayStr) {
        myDuties.filter { it.date >= todayStr }.take(5)
    }
    val nextDuty = upcomingDuties.firstOrNull()

    val pendingExchangeCount = exchanges.count {
        when (effectiveRole) {
            UserRole.ADMINISTRATOR -> it.statusEnum == ExchangeStatus.PENDING_ADMIN || it.statusEnum == ExchangeStatus.PENDING_SUPERVISOR
            UserRole.SUPERVISOR -> it.statusEnum == ExchangeStatus.PENDING_SUPERVISOR
            UserRole.NURSE -> it.statusEnum == ExchangeStatus.PENDING_PEER && it.targetNurseId == currentUserId
        }
    }
    val pendingOvertimeCount = overtime.filter { !it.deleted }.count {
        when (effectiveRole) {
            UserRole.ADMINISTRATOR -> it.statusEnum == OvertimeStatus.VERIFIED_BY_SUPERVISOR || it.statusEnum == OvertimeStatus.PENDING
            UserRole.SUPERVISOR -> it.statusEnum == OvertimeStatus.PENDING
            UserRole.NURSE -> it.nurseId == currentUserId && it.statusEnum == OvertimeStatus.PENDING
        }
    }
    val pendingLeaveCount = leaveRequests.count {
        when (effectiveRole) {
            UserRole.ADMINISTRATOR -> it.statusEnum == LeaveRequestStatus.SUPERVISOR_VERIFIED || it.statusEnum == LeaveRequestStatus.PENDING
            UserRole.SUPERVISOR -> it.statusEnum == LeaveRequestStatus.PENDING
            UserRole.NURSE -> it.nurseId == currentUserId && it.statusEnum == LeaveRequestStatus.PENDING
        }
    }
    val unreadNotifs = notifications.count { !it.readFlag }
    val showConnectedDeptBadge = profile.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL &&
        profile.departmentName.isNotBlank()

    if (showNotifications) {
        NotificationsSheet(
            notifications = notifications.sortedByDescending { it.createdAt?.seconds ?: 0L },
            onMarkRead = onMarkNotificationRead,
            onDismiss = { showNotifications = false }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Minimal Home Header: Circular avatar (or app icon if no photo), optional Org Dept chip ONLY when connected, and Settings gear button.
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_minimal_header"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (profile.photoUriOrUrl.isNotBlank()) {
                            AsyncImage(
                                model = profile.photoUriOrUrl,
                                contentDescription = "Nurse profile photo",
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            NurseFlowBrandMark(
                                badgeSize = 40.dp,
                                showWordmark = false
                            )
                        }
                        if (showConnectedDeptBadge) {
                            SemanticStatusChip(
                                label = profile.departmentName,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.testTag("home_connected_dept_chip")
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (profile.hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onOpenSettings()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Hero Next Shift / Admin Action Card
            item {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column {
                            if (effectiveRole == UserRole.ADMINISTRATOR) {
                                Text(
                                    text = "COMMAND OVERVIEW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Roster & Approval Queue",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "$pendingExchangeCount shift exchanges • $pendingOvertimeCount overtime • $pendingLeaveCount leave requests pending",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onNavigateRosterScanner,
                                        modifier = Modifier.testTag("home_ai_scanner_btn")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("AI Roster Scan")
                                    }
                                    FilledTonalButton(
                                        onClick = onNavigateAdminHub,
                                        modifier = Modifier.testTag("home_admin_tools_btn")
                                    ) {
                                        Text("Admin Console")
                                    }
                                }
                            } else if (nextDuty != null) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (nextDuty.date == todayStr) "TODAY'S DUTY" else "NEXT SCHEDULED DUTY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    ShiftPillBadge(
                                        shiftType = nextDuty.shiftTypeEnum,
                                        customConfig = profile.colorConfig
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                val deptOrModeLabel = if (profile.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL && nextDuty.departmentName.isNotBlank()) {
                                    nextDuty.departmentName
                                } else {
                                    "Personal Schedule"
                                }
                                Text(
                                    text = "${nextDuty.date} • ${nextDuty.startTime} – ${nextDuty.endTime}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "$deptOrModeLabel • ${nextDuty.durationHours}h (${nextDuty.confirmationStatus})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f)
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onNavigateCalendar,
                                        modifier = Modifier.testTag("home_view_calendar_btn")
                                    ) {
                                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Open Calendar")
                                    }
                                    FilledTonalButton(
                                        onClick = onNavigateRosterScanner,
                                        modifier = Modifier.testTag("home_reconcile_btn")
                                    ) {
                                        Text("AI Scan / Reconcile")
                                    }
                                }
                            } else {
                                Text(
                                    text = if (profile.operatingModeEnum == OperatingMode.PERSONAL) "PERSONAL SCHEDULE" else "READY FOR SCHEDULING",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "No upcoming duties added yet",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (profile.operatingModeEnum == OperatingMode.PERSONAL) {
                                        "Tap Open Calendar to paint shifts visually, or use AI Scan to import your roster sheet."
                                    } else {
                                        "Check your calendar, or ask an Administrator to publish a roster."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onNavigateCalendar,
                                        modifier = Modifier.testTag("home_empty_calendar_btn")
                                    ) {
                                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Paint Schedule")
                                    }
                                    FilledTonalButton(
                                        onClick = onNavigateRosterScanner,
                                        modifier = Modifier.testTag("home_empty_scanner_btn")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("AI Scan")
                                    }
                                }
                                if (profile.roleEnum == UserRole.ADMINISTRATOR) {
                                    Spacer(Modifier.height(8.dp))
                                    FilledTonalButton(
                                        onClick = onLoadSampleData,
                                        modifier = Modifier.testTag("home_seed_sample_btn")
                                    ) {
                                        Text("Load Sample Hospital Data")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Alerts & Reminders Feed Card (Notifications moved out of crowded header)
            item {
                Card(
                    onClick = { showNotifications = true },
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_notifications_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifs > 0) {
                                        Badge { Text(unreadNotifs.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = "Alerts & Notifications",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column {
                                Text(
                                    text = if (unreadNotifs > 0) "$unreadNotifs Unread Alerts" else "Shift Alerts & Reminders",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = notifications.firstOrNull()?.title ?: "Quiet hours, shift changes, and approvals",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = "View",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 2x2 Key Metrics Grid
            item {
                val stats = if (effectiveRole == UserRole.NURSE) personalStats else departmentStats
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ExpressiveStatCard(
                            title = "Total Hours",
                            value = "${"%.1f".format(stats.totalWorkingHours)}h",
                            subtitle = "${stats.morningCount + stats.eveningCount + stats.nightCount + stats.fullDayCount} active duties",
                            icon = Icons.Rounded.Schedule,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateCalendar
                        )
                        ExpressiveStatCard(
                            title = "Overtime",
                            value = "${"%.1f".format(stats.approvedOvertimeHours)}h",
                            subtitle = "${"%.1f".format(stats.pendingOvertimeHours)}h pending",
                            icon = Icons.AutoMirrored.Rounded.FactCheck,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateOvertime
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ExpressiveStatCard(
                            title = "Shift Exchanges",
                            value = "$pendingExchangeCount",
                            subtitle = "${stats.changedDutyCount} changed duties",
                            icon = Icons.Rounded.SwapHoriz,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateRosterScanner
                        )
                        ExpressiveStatCard(
                            title = "Conflict Alerts",
                            value = "${conflicts.size}",
                            subtitle = if (conflicts.isEmpty()) "All rules clear" else "Human review needed",
                            icon = Icons.Rounded.WarningAmber,
                            accentColor = if (conflicts.isEmpty()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateRosterScanner
                        )
                    }
                }
            }

            // Duty Distribution Donut Chart
            item {
                val stats = if (effectiveRole == UserRole.NURSE) personalStats else departmentStats
                DutyDistributionDonutCard(
                    stats = stats,
                    title = if (effectiveRole == UserRole.NURSE) "My Shift Distribution" else "Department Duty Mix"
                )
            }

            // Conflict Detection Warnings (if any)
            if (conflicts.isNotEmpty()) {
                item {
                    Text(
                        text = "Automated Validation Warnings (${conflicts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(conflicts.take(4), key = { it.id }) { warning ->
                    ConflictWarningItemCard(warning = warning)
                }
            }

            // Upcoming Personal Shifts
            item {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Upcoming Duties",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("home_all_shifts_chip")
                    ) {
                        Text(
                            text = "${upcomingDuties.size} upcoming",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (upcomingDuties.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Description,
                        title = "No upcoming shifts",
                        subtitle = "Shifts painted on Calendar or imported via AI Scanner will appear here."
                    )
                }
            } else {
                items(upcomingDuties, key = { it.id }) { duty ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        onClick = onNavigateCalendar
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val labelSuffix = if (profile.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL && duty.departmentName.isNotBlank()) {
                                    duty.departmentName
                                } else {
                                    duty.shiftTypeEnum.displayLabel
                                }
                                Text(
                                    text = "${duty.date} • $labelSuffix",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (duty.shiftTypeEnum.countsAsWorkingShift) {
                                        "${duty.startTime} – ${duty.endTime} (${duty.durationHours}h)"
                                    } else {
                                        duty.shiftTypeEnum.displayLabel
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (duty.confirmationEnum == ConfirmationStatus.CONFIRMED) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Confirmed",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                ShiftPillBadge(
                                    shiftType = duty.shiftTypeEnum,
                                    customConfig = profile.colorConfig
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
