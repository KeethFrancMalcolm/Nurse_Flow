package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import android.Manifest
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
    prefs: PersonalPreferences, onEdit: () -> Unit, onSettings: () -> Unit,
    onDocuments: () -> Unit, onHelp: () -> Unit, onCloud: () -> Unit,
) {
    Page(title = "Profile") {
        ToneCard(MaterialTheme.colorScheme.primaryContainer) {
            IconTile(Icons.Rounded.Person, MaterialTheme.colorScheme.surface, 64)
            Text(prefs.name.ifBlank { "Your profile" }, style = MaterialTheme.typography.headlineMedium)
            if (prefs.designation.isNotBlank()) Text(prefs.designation)
            if (prefs.details.isNotBlank()) Text(prefs.details)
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
    update: ((PersonalPreferences) -> PersonalPreferences) -> Unit,
    onEdit: (String, PersonalRecord?) -> Unit,
) {
    var section by rememberSaveable { mutableStateOf("Calendar") }
    val initial = prefs.cycleDay.toString()
    var cycle by rememberSaveable(initial) { mutableStateOf(initial) }
    val initialRest = prefs.restHours.toString()
    var rest by rememberSaveable(initialRest) { mutableStateOf(initialRest) }
    val supportsDynamic = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    val context = LocalContext.current
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted -> if (granted) update { it.copy(reminders = true) }
    }
    Page(title = "Settings", back = close) {
        ChoiceRow(listOf("Calendar", "Look & feel", "Reminders", "Privacy"), section) { section = it }
        when (section) {
            "Look & feel" -> {
                ToneCard(MaterialTheme.colorScheme.primaryContainer) {
                    IconTile(Icons.Rounded.Palette, MaterialTheme.colorScheme.surface)
                    Text(stringResource(R.string.personal_appearance), style = MaterialTheme.typography.titleLarge)
                    ChoiceRow(listOf("System", "Light", "Dark", "AMOLED"), prefs.theme) { update { p -> p.copy(theme = it) } }
                    if (supportsDynamic && prefs.theme != "AMOLED") ToggleRow("Material You colors", prefs.dynamic) {
                        update { p -> p.copy(dynamic = it) }
                    }
                }
                ToneCard(MaterialTheme.colorScheme.secondaryContainer) {
                    ToggleRow("Smooth motion", prefs.motion) { update { p -> p.copy(motion = it) } }
                    Text(stringResource(R.string.personal_haptic_feedback), style = MaterialTheme.typography.titleMedium)
                    ChoiceRow(listOf("Off", "Subtle", "Expressive"), prefs.haptics) { update { p -> p.copy(haptics = it) } }
                }
            }
            "Reminders" -> ToneCard(MaterialTheme.colorScheme.secondaryContainer) {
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
            "Calendar" -> {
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

@Composable
internal fun HelpPage(close: () -> Unit) {
    Page(title = "Help & about", back = close) {
        ToneCard(MaterialTheme.colorScheme.primaryContainer) {
            Text("NurseFlow ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.personal_plan_your_duties_and_record_personal_overtime))
        }
        ToneCard {
            Text(stringResource(R.string.personal_paint_a_roster), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.personal_choose_a_shift_then_tap_or_drag_across_dates))
            Text(stringResource(R.string.personal_import_a_roster), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.personal_use_a_csv_file_with_date_shift_as_the_header))
            Text(stringResource(R.string.personal_protect_your_data), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.personal_make_a_personal_backup_before_moving_devices))
        }
    }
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
