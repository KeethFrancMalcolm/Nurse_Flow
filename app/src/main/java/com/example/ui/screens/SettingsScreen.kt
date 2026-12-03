package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.BackupManifest
import com.example.model.BackupRestoreMode
import com.example.model.CalendarColorConfig
import com.example.model.CustomLeaveType
import com.example.model.OperatingMode
import com.example.model.RosterCycleType
import com.example.model.RosterPeriod
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import com.example.model.SupportConfig
import com.example.model.UserProfile
import com.example.notifications.ReminderEngine
import com.example.ui.theme.contrastingForegroundFor
import com.example.ui.theme.parseHexColor
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    profile: UserProfile,
    activePeriod: RosterPeriod,
    darkThemeOverride: Boolean?,
    shiftDictionary: List<ShiftDictionaryItem>,
    customLeaves: List<CustomLeaveType>,
    backupManifests: List<BackupManifest>,
    supportConfig: SupportConfig,
    onBack: () -> Unit,
    onSetDarkTheme: (Boolean?) -> Unit,
    onUpdateProfileSettings: (UserProfile) -> Unit,
    onSavePersonalShiftCode: (String, String, ShiftType, String, String, Double, Boolean, Boolean, String) -> Unit,
    onDeletePersonalShiftCode: (String) -> Unit,
    onSaveCustomColorConfig: (CalendarColorConfig) -> Unit,
    onResetColorsToDefault: () -> Unit,
    onSaveCustomLeave: (String, String, String, String, Boolean, Boolean) -> Unit,
    onDeleteCustomLeave: (String) -> Unit,
    onCreateManualBackup: (String, Boolean) -> Unit,
    onRestoreCloudBackup: (String, BackupRestoreMode) -> Unit,
    onTogglePinBackup: (String, Boolean) -> Unit,
    onDeleteBackup: (String) -> Unit,
    onExportLocalNfBackup: () -> Unit,
    onImportLocalNfBackup: (Uri, BackupRestoreMode) -> Unit,
    onExportPersonalDataJson: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val darkTheme = darkThemeOverride ?: isSystemInDarkTheme()

    var showDutyPrefs by remember { mutableStateOf(false) }
    var showPersonalCodes by remember { mutableStateOf(false) }
    var showCustomLeaveDialog by remember { mutableStateOf(false) }
    var showCreateBackupDialog by remember { mutableStateOf(false) }
    var restoreTargetId by remember { mutableStateOf<String?>(null) }
    var importFileUri by remember { mutableStateOf<Uri?>(null) }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importFileUri = uri
    }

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

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Operating Mode
                item { SettingsSectionTitle("MODE & ORGANIZATION LINK") }
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Switch between Self-Managed Personal Mode and Organization-Managed Mode anytime. Your personal historical records remain intact.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                OperatingMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = profile.operatingModeEnum == mode,
                                        onClick = { onUpdateProfileSettings(profile.copy(operatingMode = mode.name)) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, OperatingMode.entries.size),
                                        modifier = Modifier.testTag("settings_mode_${mode.name.lowercase()}")
                                    ) { Text(mode.label, maxLines = 1) }
                                }
                            }
                        }
                    }
                }

                // 2. Work & Duty Preferences + Custom Shifts
                item { SettingsSectionTitle("DUTY & CUSTOM SHIFT SETTINGS") }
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
                                text = "Active Period: ${activePeriod.label} • Default Shift ${profile.defaultStartTime}–${profile.defaultEndTime}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = { showDutyPrefs = true },
                                    modifier = Modifier.weight(1f).testTag("settings_duty_prefs_btn")
                                ) { Text("Duty & Cycle Prefs") }
                                OutlinedButton(
                                    onClick = { showPersonalCodes = true },
                                    modifier = Modifier.weight(1f).testTag("settings_custom_shifts_btn")
                                ) { Text("Custom Shifts") }
                            }
                        }
                    }
                }

                // 3. Calendar Colors Customization
                item { SettingsSectionTitle("CALENDAR COLOR PALETTE") }
                item {
                    CalendarColorCustomizerCard(
                        colorConfig = profile.colorConfig,
                        darkTheme = darkTheme,
                        onSave = onSaveCustomColorConfig,
                        onReset = onResetColorsToDefault
                    )
                }

                // 4. Custom Leave Types
                item { SettingsSectionTitle("CUSTOM LEAVE TYPES") }
                item {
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
                                Text("Personal & Special Leave Categories", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                FilledTonalButton(
                                    onClick = { showCustomLeaveDialog = true },
                                    modifier = Modifier.testTag("add_custom_leave_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Leave")
                                }
                            }
                            if (customLeaves.isEmpty()) {
                                Text(
                                    text = "Built-in AL, CL, SL, LL, and OL are always available. Add custom leaves like Study Leave or Maternity Leave for your palette and claims.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                customLeaves.forEach { lv ->
                                    val bg = parseHexColor(lv.colorHex, MaterialTheme.colorScheme.secondaryContainer)
                                    val fg = contrastingForegroundFor(bg)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                            Surface(color = bg, shape = MaterialTheme.shapes.small) {
                                                Text(
                                                    text = lv.shortCode,
                                                    color = fg,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            Column {
                                                Text(lv.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = buildString {
                                                        append(if (lv.affectsLeaveBalance) "Affects balance" else "Informational")
                                                        if (lv.requiresOrgApproval) append(" • Org approval")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteCustomLeave(lv.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete custom leave ${lv.name}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Reminders, Display & Haptics
                item { SettingsSectionTitle("APPEARANCE, HAPTICS & REMINDERS") }
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Theme, Time & Haptics", style = MaterialTheme.typography.titleMedium)
                            }
                            val themeOptions = listOf(null to "System", false to "Light", true to "Dark")
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                themeOptions.forEachIndexed { idx, (value, label) ->
                                    SegmentedButton(
                                        selected = darkThemeOverride == value,
                                        onClick = { onSetDarkTheme(value) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, themeOptions.size),
                                        modifier = Modifier.testTag("settings_theme_${label.lowercase()}")
                                    ) { Text(label) }
                                }
                            }
                            SettingsSwitchRow("Use 24-Hour Time Format", profile.timeFormat24h) {
                                onUpdateProfileSettings(profile.copy(timeFormat24h = it))
                            }
                            SettingsSwitchRow("Tactile Haptic Feedback", profile.hapticsEnabled) {
                                onUpdateProfileSettings(profile.copy(hapticsEnabled = it))
                            }
                        }
                    }
                }

                item {
                    SettingsRemindersCard(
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

                // 6. Cloud Backup & Restore
                item { SettingsSectionTitle("CLOUD BACKUP & RESTORE") }
                item {
                    CloudBackupCard(
                        profile = profile,
                        manifests = backupManifests,
                        onToggleAutoBackup = { onUpdateProfileSettings(profile.copy(autoBackupEnabled = it)) },
                        onBackupNow = { showCreateBackupDialog = true },
                        onPinToggle = onTogglePinBackup,
                        onRestoreRequest = { restoreTargetId = it },
                        onDeleteSnapshot = onDeleteBackup,
                        onExportNfBackup = onExportLocalNfBackup,
                        onImportNfBackup = { importBackupLauncher.launch(arrayOf("*/*")) },
                        onExportJson = onExportPersonalDataJson
                    )
                }

                // 7. About & Credit
                item { SettingsSectionTitle("ABOUT NURSEFLOW") }
                item {
                    AboutNurseFlowCard(supportConfig = supportConfig, onShowMessage = onShowMessage)
                }
            }
        }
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
            onAddCode = { code, label, cat, start, end, hrs ->
                val crosses = end <= start && hrs > 0.0
                onSavePersonalShiftCode(code, label, cat, start, end, hrs, crosses, cat.countsAsWorkingShift, "")
            },
            onDeleteCode = onDeletePersonalShiftCode,
            onDismiss = { showPersonalCodes = false }
        )
    }

    if (showCustomLeaveDialog) {
        AddCustomLeaveDialog(
            onSave = { code, name, hex, desc, affects, requiresOrg ->
                onSaveCustomLeave(code, name, hex, desc, affects, requiresOrg)
                showCustomLeaveDialog = false
            },
            onDismiss = { showCustomLeaveDialog = false }
        )
    }

    if (showCreateBackupDialog) {
        CreateBackupDialog(
            onCreate = { label, pinned ->
                onCreateManualBackup(label, pinned)
                showCreateBackupDialog = false
            },
            onDismiss = { showCreateBackupDialog = false }
        )
    }

    restoreTargetId?.let { snapId ->
        BackupRestoreModeDialog(
            title = "Restore Cloud Backup",
            onConfirm = { mode ->
                onRestoreCloudBackup(snapId, mode)
                restoreTargetId = null
            },
            onDismiss = { restoreTargetId = null }
        )
    }

    importFileUri?.let { uri ->
        BackupRestoreModeDialog(
            title = "Import .nfbackup File",
            onConfirm = { mode ->
                onImportLocalNfBackup(uri, mode)
                importFileUri = null
            },
            onDismiss = { importFileUri = null }
        )
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun SettingsSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarColorCustomizerCard(
    colorConfig: CalendarColorConfig,
    darkTheme: Boolean,
    onSave: (CalendarColorConfig) -> Unit,
    onReset: () -> Unit
) {
    var draft by remember(colorConfig) { mutableStateOf(colorConfig) }
    var activeSlot by remember { mutableStateOf(ShiftType.MORNING) }
    val presetSwatches = listOf(
        "#D0E4FF", "#B8F3DA", "#C7C3FF", "#96E6DB",
        "#FDE2B8", "#FFD8D8", "#F1DFB5", "#E4E6EE",
        "#0EA5E9", "#0D9488", "#4338CA", "#E11D48"
    )

    val configurableTypes = listOf(
        ShiftType.MORNING,
        ShiftType.EVENING,
        ShiftType.NIGHT,
        ShiftType.FULL_DAY,
        ShiftType.PUBLIC_HOLIDAY,
        ShiftType.DAY_OFF,
        ShiftType.ANNUAL_LEAVE
    )

    fun updatedConfigFor(type: ShiftType, hex: String): CalendarColorConfig = when (type) {
        ShiftType.MORNING -> draft.copy(morningHex = hex)
        ShiftType.EVENING -> draft.copy(eveningHex = hex)
        ShiftType.NIGHT -> draft.copy(nightHex = hex)
        ShiftType.FULL_DAY -> draft.copy(fullDayHex = hex)
        ShiftType.PUBLIC_HOLIDAY -> draft.copy(publicHolidayHex = hex)
        ShiftType.DAY_OFF -> draft.copy(dayOffHex = hex)
        ShiftType.ANNUAL_LEAVE,
        ShiftType.CASUAL_LEAVE,
        ShiftType.SICK_LEAVE,
        ShiftType.LIEU_LEAVE,
        ShiftType.OTHER_LEAVE -> draft.copy(leaveHex = hex)
        ShiftType.CHANGED_DUTY -> draft.copy(changedDutyHex = hex)
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Customize Shift & Leave Colors", style = MaterialTheme.typography.titleMedium)
            }

            // Live split preview strip
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val mColors = ShiftType.MORNING.colors(darkTheme, draft)
                val eColors = ShiftType.EVENING.colors(darkTheme, draft)
                val nColors = ShiftType.NIGHT.colors(darkTheme, draft)
                val fdColors = ShiftType.FULL_DAY.colors(darkTheme, draft)
                Surface(color = mColors.first, shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) {
                    Text("M", color = mColors.second, modifier = Modifier.padding(8.dp), fontWeight = FontWeight.Bold)
                }
                Surface(color = eColors.first, shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) {
                    Text("E", color = eColors.second, modifier = Modifier.padding(8.dp), fontWeight = FontWeight.Bold)
                }
                Surface(color = nColors.first, shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) {
                    Text("N", color = nColors.second, modifier = Modifier.padding(8.dp), fontWeight = FontWeight.Bold)
                }
                Row(modifier = Modifier.weight(1.3f).clip(MaterialTheme.shapes.small)) {
                    Box(modifier = Modifier.weight(1f).background(fdColors.first).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("FD", color = fdColors.second, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Box(modifier = Modifier.weight(1f).background(nColors.first).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("+N", color = nColors.second, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                configurableTypes.forEach { st ->
                    val label = if (st == ShiftType.ANNUAL_LEAVE) "Leaves" else st.displayLabel
                    FilterChip(
                        selected = activeSlot == st,
                        onClick = { activeSlot = st },
                        label = { Text(label) }
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presetSwatches.forEach { hex ->
                    val swatchColor = parseHexColor(hex, MaterialTheme.colorScheme.primaryContainer)
                    val isSelected = draft.hexFor(activeSlot).equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { draft = updatedConfigFor(activeSlot, hex) }
                    )
                }
            }

            OutlinedTextField(
                value = draft.hexFor(activeSlot),
                onValueChange = { draft = updatedConfigFor(activeSlot, it) },
                label = { Text("Custom Hex for ${if (activeSlot == ShiftType.ANNUAL_LEAVE) "Leaves" else activeSlot.displayLabel} (e.g. #0D9488)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        draft = CalendarColorConfig()
                        onReset()
                    },
                    modifier = Modifier.weight(1f).testTag("reset_colors_btn")
                ) { Text("Reset Defaults") }
                Button(
                    onClick = { onSave(draft) },
                    modifier = Modifier.weight(1f).testTag("save_colors_btn")
                ) { Text("Apply Colors") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsRemindersCard(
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
            SettingsSwitchRow("Upcoming Duty Reminders", profile.remindUpcomingDuties) {
                onUpdateProfile(profile.copy(remindUpcomingDuties = it))
            }
            if (profile.remindUpcomingDuties) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60L to "1 hr prior", 120L to "2 hrs prior", 720L to "12 hrs prior", 1440L to "24 hrs prior").forEach { (mins, label) ->
                        FilterChip(
                            selected = profile.remindUpcomingLeadMinutes == mins,
                            onClick = { onUpdateProfile(profile.copy(remindUpcomingLeadMinutes = mins)) },
                            label = { Text(label) }
                        )
                    }
                }
            }
            SettingsSwitchRow("Leave Approvals & Changes", profile.remindLeaveUpdates) {
                onUpdateProfile(profile.copy(remindLeaveUpdates = it))
            }
            SettingsSwitchRow("Shift Swaps & Paint Edits", profile.remindShiftChanges) {
                onUpdateProfile(profile.copy(remindShiftChanges = it))
            }
            SettingsSwitchRow("Overtime Status Updates", profile.remindOvertimeUpdates) {
                onUpdateProfile(profile.copy(remindOvertimeUpdates = it))
            }
            SettingsSwitchRow("Quiet Hours Do-Not-Disturb", profile.quietHoursEnabled) {
                onUpdateProfile(profile.copy(quietHoursEnabled = it))
            }
            if (profile.quietHoursEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = quietStart, onValueChange = { quietStart = it }, label = { Text("Start") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = quietEnd, onValueChange = { quietEnd = it }, label = { Text("End") }, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        onUpdateProfile(profile.copy(quietHoursStart = quietStart.trim(), quietHoursEnd = quietEnd.trim()))
                    }) { Text("Save") }
                }
            }
            FilledTonalButton(
                onClick = onSendTestReminder,
                modifier = Modifier.fillMaxWidth().testTag("settings_test_reminder_btn")
            ) { Text("Send Test Reminder Notification") }
        }
    }
}

@Composable
private fun CloudBackupCard(
    profile: UserProfile,
    manifests: List<BackupManifest>,
    onToggleAutoBackup: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onPinToggle: (String, Boolean) -> Unit,
    onRestoreRequest: (String) -> Unit,
    onDeleteSnapshot: (String) -> Unit,
    onExportNfBackup: () -> Unit,
    onImportNfBackup: () -> Unit,
    onExportJson: () -> Unit
) {
    val lastText = if (profile.lastBackupAtMillis > 0L) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(profile.lastBackupAtMillis))
    } else "Never"

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Personal Schedules & Settings Backup", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "Last Cloud Backup: $lastText${if (profile.lastBackupStatus.isNotBlank()) " • ${profile.lastBackupStatus}" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingsSwitchRow("Automatic Cloud Snapshots", profile.autoBackupEnabled, onToggleAutoBackup)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onBackupNow,
                    modifier = Modifier.weight(1f).testTag("backup_now_btn")
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Backup Now")
                }
                OutlinedButton(
                    onClick = onExportNfBackup,
                    modifier = Modifier.weight(1f).testTag("export_nfbackup_btn")
                ) {
                    Text("Export .nfbackup")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = onImportNfBackup,
                    modifier = Modifier.weight(1f).testTag("import_nfbackup_btn")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .nfbackup")
                }
                OutlinedButton(
                    onClick = onExportJson,
                    modifier = Modifier.weight(1f)
                ) { Text("Export JSON") }
            }

            if (manifests.isNotEmpty()) {
                Text("Saved Cloud Snapshots (${manifests.size})", style = MaterialTheme.typography.titleSmall)
                manifests.take(8).forEach { m ->
                    val ts = if (m.createdAtMillis > 0L) {
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(m.createdAtMillis))
                    } else "Recent"
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${m.triggerType} • $ts • ${(m.byteSize / 1024).coerceAtLeast(1)} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onPinToggle(m.id, !m.pinned) }) {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = if (m.pinned) "Unpin backup" else "Pin backup",
                                        tint = if (m.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onRestoreRequest(m.id) }) {
                                    Icon(Icons.Rounded.Restore, contentDescription = "Restore snapshot", tint = MaterialTheme.colorScheme.primary)
                                }
                                if (!m.pinned && m.triggerType != "PRE_MIGRATION") {
                                    IconButton(onClick = { onDeleteSnapshot(m.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete snapshot")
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
private fun AddCustomLeaveDialog(
    onSave: (String, String, String, String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var hex by remember { mutableStateOf("#166534") }
    var desc by remember { mutableStateOf("") }
    var affectsBalance by remember { mutableStateOf(false) }
    var requiresApproval by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Leave Type") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Short Code (e.g. STL, ML)") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Leave Name (e.g. Study Leave)") }, singleLine = true)
                OutlinedTextField(value = hex, onValueChange = { hex = it }, label = { Text("Badge Color Hex") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (Optional)") })
                SettingsSwitchRow("Affects Leave Balance", affectsBalance) { affectsBalance = it }
                SettingsSwitchRow("Requires Organization Approval", requiresApproval) { requiresApproval = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(code.trim().uppercase(), name.trim(), hex.trim(), desc.trim(), affectsBalance, requiresApproval) },
                enabled = code.isNotBlank() && name.isNotBlank()
            ) { Text("Save Leave") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreateBackupDialog(
    onCreate: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("Manual NurseFlow Snapshot") }
    var pinned by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Cloud Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Snapshot Label") }, singleLine = true)
                SettingsSwitchRow("Pin Snapshot (Protect from auto-prune)", pinned) { pinned = it }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(label, pinned) }) { Text("Create Backup") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BackupRestoreModeDialog(
    title: String,
    onConfirm: (BackupRestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(BackupRestoreMode.MERGE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose how to restore this snapshot. Original immutable roster audit references remain protected.",
                    style = MaterialTheme.typography.bodySmall
                )
                BackupRestoreMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(mode) }) { Text("Restore") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
