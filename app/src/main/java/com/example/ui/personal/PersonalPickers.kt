package com.example.ui.personal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.ClinicalDepartments
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateControl(label: String, value: String, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ActionTile(label, Icons.Rounded.CalendarMonth, Modifier.fillMaxWidth(), value.ifBlank { "Choose a date" }) { open = true }
    if (open) {
        val original = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
        val state = rememberDatePickerState(initialSelectedDateMillis = original.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text("Set date") }
            },
            dismissButton = { TextButton(onClick = { onChange(LocalDate.now().toString()); open = false }) { Text("Today") } },
        ) { DatePicker(state, showModeToggle = true) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TimeControl(label: String, value: String, clock24: Boolean, haptics: String, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val formatter = DateTimeFormatter.ofPattern(if (clock24) "HH:mm" else "h:mm a")
    val time = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(7, 0))
    ActionTile(label, Icons.Rounded.Schedule, Modifier.fillMaxWidth(), time.format(formatter)) { open = true }
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, clock24)
        var keyboard by rememberSaveable { mutableStateOf(false) }
        val feedback = LocalHapticFeedback.current
        var previous by remember { mutableStateOf(time.hour to time.minute) }
        LaunchedEffect(state.hour, state.minute) {
            val next = state.hour to state.minute
            if (next != previous && haptics != "Off" && !keyboard) feedback.performHapticFeedback(
                if (haptics == "Expressive") HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
            )
            previous = next
        }
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.widthIn(max = 384.dp).fillMaxWidth(.96f),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    Modifier.imePadding().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(label, style = MaterialTheme.typography.headlineSmall)
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (keyboard) TimeInput(state) else TimePicker(state)
                        TextButton(onClick = { keyboard = !keyboard }) {
                            Text(if (keyboard) "Use clock" else "Enter with keyboard")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { open = false }) { Text("Cancel") }
                        TextButton(onClick = {
                            onChange(LocalTime.of(state.hour, state.minute).toString())
                            open = false
                        }) { Text("Set time") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DepartmentControl(selected: String, recent: List<String>, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ActionTile("Department", Icons.Rounded.CalendarMonth, Modifier.fillMaxWidth(), selected.ifBlank { "Choose or add a department" }) { open = true }
    if (open) {
        var search by rememberSaveable { mutableStateOf("") }
        val choices = (recent + ClinicalDepartments.standardDepartments.map { it.name }).distinct()
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Department") },
            text = {
                Column {
                    Field(search, { search = it.take(100) }, "Search or enter a custom name")
                    Column(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                        choices.filter { it.contains(search.trim(), ignoreCase = true) }.forEach { choice ->
                            TextButton(onClick = { onChange(choice); open = false }) { Text(choice) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = search.isNotBlank(), onClick = { onChange(search.trim()); open = false }) { Text("Use entered name") }
            },
        )
    }
}
