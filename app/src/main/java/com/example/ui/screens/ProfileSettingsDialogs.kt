package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.Department
import com.example.model.OperatingMode
import com.example.model.RosterCycleType
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import com.example.model.SupportConfig
import com.example.model.UserProfile
import java.util.TimeZone

@Composable
fun EditProfileDialog(
    profile: UserProfile,
    onSave: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val isConnectedLocked = profile.operatingModeEnum == OperatingMode.CONNECTED_HOSPITAL
    var fullName by remember { mutableStateOf(profile.fullName.ifBlank { profile.displayName }) }
    var preferredName by remember { mutableStateOf(profile.preferredName) }
    var photoUriOrUrl by remember { mutableStateOf(profile.photoUriOrUrl) }
    var mobileNumber by remember { mutableStateOf(profile.mobileNumber) }
    var preferredLanguage by remember { mutableStateOf(profile.preferredLanguage.ifBlank { "English" }) }
    var country by remember { mutableStateOf(profile.country) }
    var timeZone by remember { mutableStateOf(profile.timeZone.ifBlank { TimeZone.getDefault().id }) }

    var nursingRegNumber by remember { mutableStateOf(profile.nursingRegNumber) }
    var nursingGrade by remember { mutableStateOf(profile.nursingGrade) }
    var hospitalName by remember { mutableStateOf(profile.hospitalName) }
    var departmentName by remember { mutableStateOf(profile.departmentName) }
    var additionalDepts by remember { mutableStateOf(profile.additionalDepartments) }
    var employeeCode by remember { mutableStateOf(profile.employeeCode) }
    var title by remember { mutableStateOf(profile.title) }
    var employmentType by remember { mutableStateOf(profile.employmentType) }
    var joiningDate by remember { mutableStateOf(profile.joiningDate) }
    var employmentStatus by remember { mutableStateOf(profile.employmentStatus.ifBlank { "Active" }) }

    var emergencyName by remember { mutableStateOf(profile.emergencyContactName) }
    var emergencyPhone by remember { mutableStateOf(profile.emergencyContactPhone) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) photoUriOrUrl = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Nurse Profile") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoUriOrUrl.isNotBlank()) {
                            AsyncImage(
                                model = photoUriOrUrl,
                                contentDescription = "Nurse profile avatar",
                                modifier = Modifier.size(56.dp),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = "Default profile avatar",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("pick_profile_photo_btn")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Change Photo")
                    }
                }

                Text("Personal Information", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = preferredName, onValueChange = { preferredName = it }, label = { Text("Preferred Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mobileNumber, onValueChange = { mobileNumber = it }, label = { Text("Mobile Number") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = preferredLanguage, onValueChange = { preferredLanguage = it }, label = { Text("Language") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = timeZone, onValueChange = { timeZone = it }, label = { Text("Time Zone") }, modifier = Modifier.fillMaxWidth())

                HorizontalDivider()
                Text("Professional Information", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                if (isConnectedLocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Hospital verified lock", modifier = Modifier.size(16.dp))
                            Text(
                                text = "Connected Hospital Mode: Staff ID, Primary Dept, Grade, and Status are hospital-verified. Switch to Personal Mode in Profile if self-managing.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                OutlinedTextField(value = nursingRegNumber, onValueChange = { nursingRegNumber = it }, label = { Text("Nursing Registration #") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = hospitalName, onValueChange = { hospitalName = it }, label = { Text("Hospital / Facility Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = departmentName,
                    onValueChange = { departmentName = it },
                    enabled = !isConnectedLocked,
                    label = { Text(if (isConnectedLocked) "Department (Hospital Verified)" else "Ward / Department") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = additionalDepts, onValueChange = { additionalDepts = it }, label = { Text("Additional Wards / Units") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = employeeCode,
                        onValueChange = { employeeCode = it },
                        enabled = !isConnectedLocked,
                        label = { Text(if (isConnectedLocked) "Staff ID (Locked)" else "Staff / Emp ID") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = nursingGrade,
                        onValueChange = { nursingGrade = it },
                        enabled = !isConnectedLocked,
                        label = { Text(if (isConnectedLocked) "Grade (Locked)" else "Grade / Rank") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Designation / Role Title") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = employmentType, onValueChange = { employmentType = it }, label = { Text("Employment Type") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = employmentStatus,
                        onValueChange = { employmentStatus = it },
                        enabled = !isConnectedLocked,
                        label = { Text(if (isConnectedLocked) "Status (Locked)" else "Status") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = joiningDate, onValueChange = { joiningDate = it }, label = { Text("Joining Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())

                HorizontalDivider()
                Text("Emergency Contact (Optional)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(value = emergencyName, onValueChange = { emergencyName = it }, label = { Text("Contact Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emergencyPhone, onValueChange = { emergencyPhone = it }, label = { Text("Contact Phone") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeDisplay = fullName.trim().ifBlank { profile.displayName.ifBlank { "NurseFlow Staff" } }
                    onSave(
                        profile.copy(
                            displayName = safeDisplay,
                            fullName = safeDisplay,
                            preferredName = preferredName.trim(),
                            photoUriOrUrl = photoUriOrUrl.trim(),
                            mobileNumber = mobileNumber.trim(),
                            preferredLanguage = preferredLanguage.trim(),
                            country = country.trim(),
                            timeZone = timeZone.trim(),
                            nursingRegNumber = nursingRegNumber.trim(),
                            nursingGrade = if (isConnectedLocked) profile.nursingGrade else nursingGrade.trim(),
                            hospitalName = hospitalName.trim(),
                            departmentName = if (isConnectedLocked) profile.departmentName else departmentName.trim(),
                            additionalDepartments = additionalDepts.trim(),
                            employeeCode = if (isConnectedLocked) profile.employeeCode else employeeCode.trim(),
                            title = title.trim().ifBlank { "Registered Nurse" },
                            employmentType = employmentType.trim(),
                            joiningDate = joiningDate.trim(),
                            employmentStatus = if (isConnectedLocked) profile.employmentStatus else employmentStatus.trim(),
                            emergencyContactName = emergencyName.trim(),
                            emergencyContactPhone = emergencyPhone.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_profile_dialog_btn")
            ) { Text("Save Profile") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DutyPreferencesDialog(
    profile: UserProfile,
    onSave: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedShiftPrefs = remember(profile) {
        mutableStateListOf<String>().apply { addAll(profile.preferredShiftTypes) }
    }
    var cycleType by remember { mutableStateOf(profile.rosterCycleEnum) }
    var cycleExpanded by remember { mutableStateOf(false) }
    var startDayText by remember { mutableStateOf(profile.rosterCycleStartDay.toString()) }
    var customStart by remember { mutableStateOf(profile.customPeriodStart) }
    var customEnd by remember { mutableStateOf(profile.customPeriodEnd) }
    var defaultStart by remember { mutableStateOf(profile.defaultStartTime) }
    var defaultEnd by remember { mutableStateOf(profile.defaultEndTime) }
    var defaultBreak by remember { mutableStateOf(profile.defaultBreakMinutes.toString()) }
    var defaultView by remember { mutableStateOf(profile.preferredCalendarView) }
    var firstDay by remember { mutableStateOf(profile.firstDayOfWeek) }
    var use24h by remember { mutableStateOf(profile.timeFormat24h) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Duty & Roster Cycle Preferences") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Preferred Shift Types", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        ShiftType.MORNING, ShiftType.EVENING, ShiftType.NIGHT,
                        ShiftType.FULL_DAY, ShiftType.PUBLIC_HOLIDAY
                    ).forEach { st ->
                        val picked = st.name in selectedShiftPrefs
                        FilterChip(
                            selected = picked,
                            onClick = {
                                if (picked) selectedShiftPrefs.remove(st.name) else selectedShiftPrefs.add(st.name)
                            },
                            label = { Text(st.displayLabel) }
                        )
                    }
                }

                ExposedDropdownMenuBox(expanded = cycleExpanded, onExpandedChange = { cycleExpanded = it }) {
                    OutlinedTextField(
                        value = cycleType.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Roster Cycle Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(cycleExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = cycleExpanded, onDismissRequest = { cycleExpanded = false }) {
                        RosterCycleType.entries.forEach { c ->
                            DropdownMenuItem(text = { Text(c.label) }, onClick = { cycleType = c; cycleExpanded = false })
                        }
                    }
                }

                if (cycleType == RosterCycleType.FIXED_START_DAY) {
                    OutlinedTextField(
                        value = startDayText,
                        onValueChange = { startDayText = it },
                        label = { Text("Cycle Start Day of Month (1–28, e.g. 21)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cycle_start_day_input")
                    )
                } else if (cycleType == RosterCycleType.CUSTOM_RANGE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = customStart, onValueChange = { customStart = it }, label = { Text("Start YYYY-MM-DD") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = customEnd, onValueChange = { customEnd = it }, label = { Text("End YYYY-MM-DD") }, modifier = Modifier.weight(1f))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = defaultStart, onValueChange = { defaultStart = it }, label = { Text("Default Start") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = defaultEnd, onValueChange = { defaultEnd = it }, label = { Text("Default End") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = defaultBreak, onValueChange = { defaultBreak = it }, label = { Text("Break (m)") }, modifier = Modifier.weight(1f))
                }

                Text("Calendar Default View", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("MONTH", "WEEK", "DAY", "LIST").forEachIndexed { idx, v ->
                        SegmentedButton(
                            selected = defaultView == v,
                            onClick = { defaultView = v },
                            shape = SegmentedButtonDefaults.itemShape(idx, 4)
                        ) { Text(v.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1) }
                    }
                }

                Text("First Day of Week", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("MONDAY", "SUNDAY", "SATURDAY").forEachIndexed { idx, dow ->
                        SegmentedButton(
                            selected = firstDay == dow,
                            onClick = { firstDay = dow },
                            shape = SegmentedButtonDefaults.itemShape(idx, 3)
                        ) { Text(dow.take(3), maxLines = 1) }
                    }
                }

                Text("Time Format", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = use24h, onClick = { use24h = true }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                        Text("24-Hour (14:00)")
                    }
                    SegmentedButton(selected = !use24h, onClick = { use24h = false }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                        Text("12-Hour (2:00 PM)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeDay = (startDayText.toLongOrNull() ?: 1L).coerceIn(1L, 28L)
                    val safeBreak = (defaultBreak.toLongOrNull() ?: 30L).coerceIn(0L, 180L)
                    onSave(
                        profile.copy(
                            preferredShiftTypes = selectedShiftPrefs.toList(),
                            rosterCycleType = cycleType.name,
                            rosterCycleStartDay = safeDay,
                            customPeriodStart = customStart.trim(),
                            customPeriodEnd = customEnd.trim(),
                            defaultStartTime = defaultStart.trim().ifBlank { "07:00" },
                            defaultEndTime = defaultEnd.trim().ifBlank { "15:00" },
                            defaultBreakMinutes = safeBreak,
                            preferredCalendarView = defaultView,
                            firstDayOfWeek = firstDay,
                            timeFormat24h = use24h
                        )
                    )
                },
                modifier = Modifier.testTag("save_duty_prefs_btn")
            ) { Text("Save Preferences") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalShiftCodesDialog(
    personalCodes: List<ShiftDictionaryItem>,
    onAddCode: (String, String, ShiftType, String, String, Double) -> Unit,
    onDeleteCode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ShiftType.MORNING) }
    var catExpanded by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf("07:00") }
    var end by remember { mutableStateOf("15:00") }
    var hours by remember { mutableStateOf("8.0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My Custom Shift Codes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (personalCodes.isNotEmpty()) {
                    personalCodes.forEach { item ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item.code} • ${item.label}", style = MaterialTheme.typography.titleSmall)
                                    Text("${item.startTime}–${item.endTime} (${item.durationHours}h)", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteCode(item.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete custom code")
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }
                Text("Add Personal Shift Code", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Short Code (e.g., X1, OC)") })
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label (e.g., On-Call Scrub)") })
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = category.displayLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        ShiftType.entries.forEach { st ->
                            DropdownMenuItem(text = { Text(st.displayLabel) }, onClick = {
                                category = st
                                start = st.defaultStart
                                end = st.defaultEnd
                                hours = st.defaultHours.toString()
                                catExpanded = false
                            })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Hrs") }, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        onAddCode(code.trim().uppercase(), label.trim(), category, start.trim(), end.trim(), hours.toDoubleOrNull() ?: 8.0)
                        code = ""
                        label = ""
                    },
                    enabled = code.isNotBlank() && label.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add Code to Palette") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentCycleEditorDialog(
    existing: Department?,
    onSave: (String, String, Long, Long, Long, RosterCycleType, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var code by remember { mutableStateOf(existing?.code.orEmpty()) }
    var minRest by remember { mutableStateOf((existing?.minRestHoursBetweenShifts ?: 11L).toString()) }
    var maxWeekly by remember { mutableStateOf((existing?.maxWeeklyHours ?: 48L).toString()) }
    var maxNights by remember { mutableStateOf((existing?.maxConsecutiveNightShifts ?: 4L).toString()) }
    var cycleType by remember { mutableStateOf(existing?.rosterCycleEnum ?: RosterCycleType.CALENDAR_MONTH) }
    var cycleExpanded by remember { mutableStateOf(false) }
    var startDay by remember { mutableStateOf((existing?.rosterCycleStartDay ?: 1L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Department" else "Edit Department") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Department Name") })
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Short Code (e.g., ICU)") })
                OutlinedTextField(value = minRest, onValueChange = { minRest = it }, label = { Text("Min Rest Hours Between Shifts") })
                OutlinedTextField(value = maxWeekly, onValueChange = { maxWeekly = it }, label = { Text("Max Weekly Working Hours") })
                OutlinedTextField(value = maxNights, onValueChange = { maxNights = it }, label = { Text("Max Consecutive Night Shifts") })
                ExposedDropdownMenuBox(expanded = cycleExpanded, onExpandedChange = { cycleExpanded = it }) {
                    OutlinedTextField(
                        value = cycleType.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Department Roster Cycle") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(cycleExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = cycleExpanded, onDismissRequest = { cycleExpanded = false }) {
                        RosterCycleType.entries.forEach { c ->
                            DropdownMenuItem(text = { Text(c.label) }, onClick = { cycleType = c; cycleExpanded = false })
                        }
                    }
                }
                if (cycleType == RosterCycleType.FIXED_START_DAY) {
                    OutlinedTextField(value = startDay, onValueChange = { startDay = it }, label = { Text("Cycle Start Day (1–28)") })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name.trim(),
                        code.trim().uppercase(),
                        minRest.toLongOrNull() ?: 11L,
                        maxWeekly.toLongOrNull() ?: 48L,
                        maxNights.toLongOrNull() ?: 4L,
                        cycleType,
                        (startDay.toLongOrNull() ?: 1L).coerceIn(1L, 28L)
                    )
                },
                enabled = name.isNotBlank() && code.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AdminSupportConfigDialog(
    current: SupportConfig,
    onSave: (SupportConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var whatsApp by remember { mutableStateOf(current.supportWhatsAppNumber) }
    var email by remember { mutableStateOf(current.supportEmail) }
    var coffeeUrl by remember { mutableStateOf(current.buyMeACoffeeUrl) }
    var websiteUrl by remember { mutableStateOf(current.appWebsiteUrl) }
    var privacyUrl by remember { mutableStateOf(current.privacyPolicyUrl) }
    var termsUrl by remember { mutableStateOf(current.termsUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Platform Support Configuration") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Configure real organization support channels. Buttons remain disabled until a real value is configured.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(value = whatsApp, onValueChange = { whatsApp = it }, label = { Text("Support WhatsApp (+CountryCode...)") })
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Support Email") })
                OutlinedTextField(value = coffeeUrl, onValueChange = { coffeeUrl = it }, label = { Text("Buy Me a Coffee URL (Optional)") })
                OutlinedTextField(value = websiteUrl, onValueChange = { websiteUrl = it }, label = { Text("App Website URL") })
                OutlinedTextField(value = privacyUrl, onValueChange = { privacyUrl = it }, label = { Text("Privacy Policy URL") })
                OutlinedTextField(value = termsUrl, onValueChange = { termsUrl = it }, label = { Text("Terms & Conditions URL") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        current.copy(
                            supportWhatsAppNumber = whatsApp.trim(),
                            supportEmail = email.trim(),
                            buyMeACoffeeUrl = coffeeUrl.trim(),
                            appWebsiteUrl = websiteUrl.trim(),
                            privacyPolicyUrl = privacyUrl.trim(),
                            termsUrl = termsUrl.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("save_support_config_btn")
            ) { Text("Save Contacts") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
