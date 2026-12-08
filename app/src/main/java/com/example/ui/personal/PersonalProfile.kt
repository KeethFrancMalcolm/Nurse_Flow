package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.data.personal.sriLankaHolidays
import com.example.data.personal.HolidayCalendar
import com.example.support.SupportIntentHelper
import com.example.config.DeveloperConfig
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.personal.*

@Composable
internal fun ProfilePage(
    prefs: PersonalPreferences, owner: String, runAction: PersonalAction,
    setPhotoVersion: suspend (String) -> Unit, onEdit: () -> Unit, onSettings: () -> Unit,
    onDocuments: () -> Unit, onHelp: () -> Unit, onCloud: () -> Unit,
) {
    Page(title = "Profile", expressive = prefs.motion, supporting = "Your workspace") {
        ToneCard(MaterialTheme.colorScheme.primaryContainer) {
            PersonalAvatar(owner, prefs.photoVersion, 68)
            ProfilePhotoActions(owner, prefs, runAction, setPhotoVersion)
            Text(prefs.name.ifBlank { "Your profile" }, style = MaterialTheme.typography.headlineMedium)
            if (prefs.designation.isNotBlank()) Text(prefs.designation)
            if (prefs.details.isNotBlank()) Text(prefs.details)
            listOf("Nursing grade", "Hospital or workplace", "Ward or department").forEach {
                prefs.professional[it]?.let { value -> Text(value, style = MaterialTheme.typography.bodyMedium) }
            }
            Text(stringResource(R.string.personal_self_managed_private_to_this_device), style = MaterialTheme.typography.labelLarge)
            FilledTonalButton(onClick = onEdit) { Text(stringResource(R.string.personal_edit_profile)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingTile("Settings", "Calendar and appearance", Icons.Rounded.Settings,
                MaterialTheme.colorScheme.secondaryContainer, Modifier.weight(1f), onSettings)
            SettingTile("Your data", "Reports and backups", Icons.Rounded.Folder,
                MaterialTheme.colorScheme.tertiaryContainer, Modifier.weight(1f), onDocuments)
        }
        SettingTile("Help & about", "Using NurseFlow and protecting your data", Icons.Rounded.Info,
            MaterialTheme.colorScheme.surfaceContainer, Modifier, onHelp)
        SettingTile("Connected workspace", "Open existing team tools", Icons.Rounded.Groups,
            MaterialTheme.colorScheme.surfaceContainerHigh, Modifier, onCloud)
    }
}

@Composable
private fun SettingTile(title: String, subtitle: String, icon: ImageVector, color: Color, modifier: Modifier, open: () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 112.dp), onClick = open,
        shape = RoundedCornerShape(28.dp, 24.dp, 28.dp, 18.dp), color = color,
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconTile(icon, MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SettingsPage(
    prefs: PersonalPreferences, data: List<PersonalRecord>, close: () -> Unit,
    update: ((PersonalPreferences) -> PersonalPreferences) -> Unit, runAction: PersonalAction,
    persist: suspend ((PersonalPreferences) -> PersonalPreferences) -> Unit,
    onEdit: (String, PersonalRecord?) -> Unit,
    openDocuments: () -> Unit, openWorkspace: () -> Unit, openHelp: () -> Unit,
    holidayCalendar: HolidayCalendar, holidayNotice: String, busy: Boolean, onRefreshHolidays: (Int) -> Unit,
) {
    var section by rememberSaveable { mutableStateOf("") }
    val initial = prefs.cycleDay.toString()
    var cycle by rememberSaveable(initial) { mutableStateOf(initial) }
    val initialRest = prefs.restHours.toString()
    var rest by rememberSaveable(initialRest) { mutableStateOf(initialRest) }
    val supportsDynamic = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val context = LocalContext.current
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted -> if (granted) update { it.copy(reminders = true) }
    }
    val feedback = LocalHapticFeedback.current
    BackHandler(enabled = section.isNotEmpty()) { section = "" }
    if (section.isEmpty()) {
        Page(title = "Settings", back = close, expressive = prefs.motion, supporting = "Make NurseFlow yours") {
            var search by rememberSaveable { mutableStateOf("") }
            Field(search, { search = it }, "Find a setting")
            val entries = listOf(
                Triple("Calendar and duties", "Roster cycles, shifts and leave", Icons.Rounded.CalendarMonth),
                Triple("Overtime and earnings", if (prefs.estimateEarnings) "${prefs.currency} estimates" else "Estimates off", Icons.Rounded.Schedule),
                Triple("Appearance", "${prefs.theme}${if (prefs.dynamic) " · Material You" else ""}", Icons.Rounded.Palette),
                Triple("Motion and haptics", "${prefs.haptics} feedback", Icons.Rounded.Vibration),
                Triple("Notifications and reminders", if (prefs.reminders) "Duty reminders on" else "Duty reminders off", Icons.Rounded.Notifications),
                Triple("Smart scanner", "On-device roster recognition", Icons.Rounded.AutoAwesome),
                Triple("Holidays and regional settings", "Sri Lanka · 2025–2027", Icons.Rounded.Event),
                Triple("Data and backup", "Reports, export and restore", Icons.Rounded.Folder),
                Triple("Account and privacy", "Private personal records", Icons.Rounded.Lock),
                Triple("Workspace and teams", "Self-managed workspace", Icons.Rounded.Groups),
                Triple("Help and support", "FAQs and contact", Icons.Rounded.HelpOutline),
                Triple("About", "NurseFlow ${BuildConfig.VERSION_NAME}", Icons.Rounded.Info),
            )
            val shown = entries.filter { "${it.first} ${it.second}".contains(search.trim(), true) }
            val colors = MaterialTheme.colorScheme
            shown.chunked(4).forEach { group ->
                Surface(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
                    Column {
                        group.forEachIndexed { index, (title, summary, icon) ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 66.dp, end = 12.dp), color = colors.outlineVariant)
                            Surface(onClick = {
                                when (title) {
                                    "Data and backup" -> openDocuments()
                                    "Workspace and teams" -> openWorkspace()
                                    "Help and support", "About" -> openHelp()
                                    else -> { section = settingsDestination(title); if (prefs.haptics != "Off") feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                }
                            }, color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    IconTile(icon, if (index % 2 == 0) colors.secondaryContainer else colors.tertiaryContainer, 41)
                                    Column(Modifier.weight(1f)) {
                                        Text(title, style = MaterialTheme.typography.titleSmall)
                                        Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    key(section) {
    Page(title = section, back = { section = "" }, expressive = prefs.motion) {
        when (section) {
            SMARTSCAN_SETTINGS -> SmartScanSettings(prefs, data, update, runAction, persist)
            "Appearance" -> ToneCard(MaterialTheme.colorScheme.surfaceContainerHigh) {
                AppearanceChoices(prefs.theme, { choice -> update { it.copy(theme = choice) } }, prefs.motion)
                if (supportsDynamic) ToggleRow("Material You colors", prefs.dynamic) { enabled -> update { it.copy(dynamic = enabled) } }
                else Text("Signature colors are used on this Android version.")
                ToggleRow("Wavy duty progress", prefs.waveProgress) { enabled -> update { it.copy(waveProgress = enabled) } }
            }
            "Motion and haptics" -> ToneCard(MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text("Motion")
                ExpressiveChoices(listOf("Reduced", "Standard", "Expressive"),
                    prefs.motionLevel.ifBlank { if (prefs.motion) "Standard" else "Reduced" }, { choice ->
                        update { it.copy(motion = choice != "Reduced", motionLevel = choice) }
                    }, motion = prefs.motion)
                Text("Haptic feedback", style = MaterialTheme.typography.titleMedium)
                ExpressiveChoices(listOf("Off", "Subtle", "Expressive"), prefs.haptics,
                    { choice -> update { it.copy(haptics = choice) } }, motion = prefs.motion)
                TextButton(enabled = prefs.haptics != "Off", onClick = {
                    feedback.performHapticFeedback(if (prefs.haptics == "Expressive") HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                }) { Text("Preview feedback") }
            }
            "Overtime and earnings" -> OvertimeSettings(prefs, update)
            "Holidays and regional settings" -> ToneCard {
                Text("Sri Lanka", style = MaterialTheme.typography.titleLarge)
                Text("Bundled calendar · 2025–2027 · revision ${sriLankaHolidays.revision}")
                Text("Public, Full Moon Poya, bank, mercantile and special holidays are shown when listed by the source.")
                val currentYear = java.time.LocalDate.now().year
                var refreshYear by rememberSaveable { mutableStateOf(currentYear.toString()) }
                Field(refreshYear, { refreshYear = it.filter(Char::isDigit).take(4) }, "Calendar year")
                holidayCalendar.refreshed[refreshYear.toIntOrNull()]?.let { timestamp ->
                    Text("Official edition checked ${timestamp.atZone(java.time.ZoneId.systemDefault()).toLocalDate()}")
                }
                val year = refreshYear.toIntOrNull()
                Button(enabled = !busy && year != null && year in 2000..2200, onClick = {
                    year?.let(onRefreshHolidays)
                }) { Text("Refresh from Central Bank") }
                if (holidayNotice.isNotBlank()) Text(holidayNotice)
                TextButton(onClick = {
                    SupportIntentHelper.launchExternalHttpsUrl(context, sriLankaHolidays.source, "Holiday source")
                }) { Text("View source and revisions") }
                TextButton(onClick = {
                    SupportIntentHelper.launchExternalHttpsUrl(context, "https://documents.gov.lk/en/calendar.php", "Government calendar")
                }) { Text("Open official calendar") }
            }
            "Notifications and reminders" -> ToneCard(MaterialTheme.colorScheme.secondaryContainer) {
                Text(stringResource(R.string.personal_upcoming_duties), style = MaterialTheme.typography.titleLarge)
                ToggleRow("Shift notifications", prefs.reminders) { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !NotificationManagerCompat.from(context).areNotificationsEnabled()
                    ) requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else update { it.copy(reminders = enabled) }
                }
                Text(stringResource(R.string.personal_android_controls_delivery_timing))
                ChoiceRow(listOf("30 min", "60 min", "120 min"), "${prefs.reminderLead} min") { choice ->
                    update { it.copy(reminderLead = choice.substringBefore(' ').toInt()) }
                }
                ToggleRow("Quiet hours", prefs.quietHours) { enabled -> update { it.copy(quietHours = enabled) } }
                if (prefs.quietHours) {
                    var start by rememberSaveable(prefs.quietStart) { mutableStateOf(prefs.quietStart) }
                    var end by rememberSaveable(prefs.quietEnd) { mutableStateOf(prefs.quietEnd) }
                    Field(start, { start = it }, "Quiet from (HH:MM)")
                    Field(end, { end = it }, "Quiet until (HH:MM)")
                    val valid = runCatching { java.time.LocalTime.parse(start) != java.time.LocalTime.parse(end) }.getOrDefault(false)
                    OutlinedButton(enabled = valid, onClick = { update { it.copy(quietStart = start, quietEnd = end) } }) {
                        Text(stringResource(R.string.personal_save_quiet_hours))
                    }
                }
            }
            "Calendar and duties" -> {
                ToneCard(MaterialTheme.colorScheme.secondaryContainer) {
                    Text(stringResource(R.string.personal_roster_period), style = MaterialTheme.typography.titleLarge)
                    ChoiceRow(listOf("Calendar month", "21st to 20th", "Custom"), when (prefs.cycleDay) {
                        1 -> "Calendar month"; 21 -> "21st to 20th"; else -> "Custom"
                    }) { option ->
                        when (option) {
                            "Calendar month" -> update { it.copy(cycleDay = 1) }
                            "21st to 20th" -> update { it.copy(cycleDay = 21) }
                            else -> cycle = ""
                        }
                    }
                    Field(cycle, { cycle = it }, "Cycle start day (1–28)")
                    Field(rest, { rest = it }, "Short rest warning (hours)")
                    val start = cycle.toIntOrNull()?.takeIf { it in 1..28 }
                    val threshold = rest.toIntOrNull()?.takeIf { it in 0..24 }
                    Button(enabled = start != null && threshold != null, onClick = {
                        update { it.copy(cycleDay = start ?: 1, restHours = threshold ?: 11) }
                    }) { Text(stringResource(R.string.personal_save_calendar_preferences)) }
                }
                ToneCard {
                    Text(stringResource(R.string.personal_shift_definitions), style = MaterialTheme.typography.titleLarge)
                    data.shiftDefinitions().forEach { shift ->
                        TextButton(onClick = { onEdit("shift", ShiftDefinition(shift)) }) { Text("${shift.code} · ${shift.name} · ${shift.start}–${shift.end}") }
                    }
                    Button(onClick = { onEdit("shift", null) }) { Text(stringResource(R.string.personal_add_custom_shift)) }
                }
                ToneCard(MaterialTheme.colorScheme.tertiaryContainer) {
                    Text(stringResource(R.string.personal_leave_categories), style = MaterialTheme.typography.titleLarge)
                    data.leaveCategories().forEach { category ->
                        TextButton(onClick = { onEdit("category", category) }) {
                            Text(category.name + (category.balance?.let { " · $it days budgeted" } ?: ""))
                        }
                    }
                    Button(onClick = { onEdit("category", null) }) { Text(stringResource(R.string.personal_add_leave_category)) }
                }
            }
            else -> ToneCard {
                Text(stringResource(R.string.personal_personal_workspace), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.personal_your_personal_records_stay_on_this_device_a_f))
                Text(stringResource(R.string.personal_connected_records_are_managed_separately_open))
            }
        }
    }
}
}

@Composable
private fun OvertimeSettings(prefs: PersonalPreferences, update: ((PersonalPreferences) -> PersonalPreferences) -> Unit) {
    var rate by rememberSaveable(prefs.defaultHourlyRate) { mutableStateOf(prefs.defaultHourlyRate?.toString().orEmpty()) }
    var label by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }
    ToneCard {
        ToggleRow("Show unofficial earnings estimates for new entries", prefs.estimateEarnings) { enabled ->
            update { it.copy(estimateEarnings = enabled) }
        }
        ExpressiveChoices(listOf("LKR", "USD", "GBP", "EUR"), prefs.currency, { currency -> update { it.copy(currency = currency) } }, motion = prefs.motion)
        Field(rate, { rate = it }, "Default hourly rate")
        val number = rate.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        Button(enabled = rate.isBlank() || number != null, onClick = {
            update { it.copy(defaultHourlyRate = number) }
        }) { Text("Save default rate") }
        Text("Historical entries retain their original rate and currency.")
    }
    ToneCard {
        Text("Rate categories", style = MaterialTheme.typography.titleMedium)
        prefs.overtimeRates.forEach { (name, amount) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$name · $amount", Modifier.weight(1f))
                TextButton(onClick = { update { it.copy(overtimeRates = it.overtimeRates - name) } }) { Text("Remove") }
            }
        }
        Field(label, { label = it.take(45) }, "Category")
        Field(value, { value = it }, "Hourly rate")
        val amount = value.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        Button(enabled = label.isNotBlank() && !label.equals("Default", true) && amount != null, onClick = {
            val name = label.trim()
            if (amount != null) update { it.copy(overtimeRates = it.overtimeRates + (name to amount)) }
            label = ""; value = ""
        }) { Text("Save category") }
    }
    ToneCard { ToggleRow("24-hour clock", prefs.clock24Hour) { enabled -> update { it.copy(clock24Hour = enabled) } } }
}

@Composable
internal fun ToggleRow(title: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { change(!value) }.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = null)
    }
}
