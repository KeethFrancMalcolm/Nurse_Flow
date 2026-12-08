package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.domain.personal.*
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun RecordEditor(
    editor: String, selectedDate: String, current: PersonalRecord?, records: List<PersonalRecord>,
    prefs: PersonalPreferences, busy: Boolean, canDelete: Boolean, close: () -> Unit,
    save: (PersonalRecord) -> Unit, delete: (String) -> Unit,
) {
    val feedback = LocalHapticFeedback.current
    val duty = current as? Duty
    val overtime = current as? Overtime
    val leave = current as? Leave
    val holiday = current as? Holiday
    val shift = (current as? ShiftDefinition)?.shift
    val category = current as? LeaveCategory
    val shifts = records.shiftDefinitions()
    val categories = records.leaveCategories()
    var date by rememberSaveable { mutableStateOf(duty?.date ?: overtime?.date ?: leave?.firstDay ?: holiday?.date ?: selectedDate) }
    var lastDate by rememberSaveable { mutableStateOf(leave?.lastDay ?: date) }
    var name by rememberSaveable { mutableStateOf(shift?.name ?: category?.name ?: holiday?.name ?: "") }
    var note by rememberSaveable { mutableStateOf(duty?.note ?: overtime?.note ?: leave?.note ?: "") }
    var department by rememberSaveable { mutableStateOf(overtime?.department ?: prefs.department) }
    var start by rememberSaveable { mutableStateOf(overtime?.start ?: shift?.start ?: "07:00") }
    var end by rememberSaveable { mutableStateOf(overtime?.end ?: shift?.end ?: "13:00") }
    var ratePlan by rememberSaveable { mutableStateOf("Default") }
    var recalculate by rememberSaveable { mutableStateOf(false) }
    val useCurrentRates = overtime == null || recalculate
    val estimate = if (useCurrentRates) {
        if (prefs.estimateEarnings) prefs.overtimeRates[ratePlan] ?: prefs.defaultHourlyRate else null
    } else {
        overtime.hourlyRate
    }
    val currency = if (useCurrentRates) prefs.currency else overtime.currency
    var actual by rememberSaveable { mutableStateOf(duty?.actualMinutes?.toString().orEmpty()) }
    var balance by rememberSaveable { mutableStateOf(category?.balance?.toString().orEmpty()) }
    var code by rememberSaveable { mutableStateOf(shift?.code ?: "") }
    var color by rememberSaveable { mutableStateOf(shift?.color ?: "C9B8E8") }
    var chosen by rememberSaveable { mutableStateOf(duty?.shifts?.map { it.code } ?: listOf("M")) }
    var dutyKind by rememberSaveable {
        mutableStateOf(duty?.kind?.name ?: if (editor == "additional") "ADDITIONAL" else "SCHEDULED")
    }
    var chosenCategory by rememberSaveable { mutableStateOf(leave?.category ?: categories.first().name) }
    var planned by rememberSaveable { mutableStateOf(leave?.planned ?: false) }
    var error by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    fun buildRecord(): PersonalRecord = when (editor) {
        "overtime" -> Overtime(overtime?.id ?: UUID.randomUUID().toString(), date.trim(), department.trim(),
            start.trim(), end.trim(), note.trim(), estimate, currency)
        "leave" -> Leave(leave?.id ?: UUID.randomUUID().toString(), date.trim(), lastDate.trim(), chosenCategory,
            planned, note.trim())
        "holiday" -> Holiday(holiday?.date ?: date.trim(), name.trim())
        "shift" -> ShiftDefinition(Shift(shift?.code ?: code.trim().uppercase(Locale.ROOT), name.trim(),
            start.trim(), end.trim(), color.trim().removePrefix("#")))
        "category" -> LeaveCategory(category?.name ?: name.trim(), balance.trim().takeUnless(String::isEmpty)?.toInt())
        else -> {
            val kind = DutyKind.valueOf(dutyKind)
            val definitions = (shifts + duty?.shifts.orEmpty()).associateBy { it.code }.values.toList()
            val snapshots = if (kind == DutyKind.OFF) emptyList() else requireNotNull(ShiftInterpreter(definitions).selected(chosen))
            Duty(duty?.date ?: date.trim(), snapshots, kind, note.trim(),
                actual.trim().takeUnless(String::isEmpty)?.toLong(), duty?.history.orEmpty(),
                if (kind == DutyKind.ADDITIONAL) duty?.slot?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString() else "",
                duty?.sourceId.orEmpty())
        }
    }

    ModalBottomSheet(onDismissRequest = close) {
        Column(
            Modifier.fillMaxWidth().imePadding().heightIn(max = 680.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val title = when (editor) {
                    "overtime" -> "Overtime"
                    "leave" -> "Leave"
                    "holiday" -> "Public holiday"
                    "shift" -> "Shift definition"
                    "category" -> "Leave category"
                    "additional" -> "Additional duty"
                    else -> "Duty"
                }
                Text(title, style = MaterialTheme.typography.headlineSmall)
                when (editor) {
                    "overtime" -> {
                        DateControl("Date", date) { date = it }
                        DepartmentControl(department, records.filterIsInstance<Overtime>().map { it.department }.asReversed()) { department = it }
                        TimeControl("Start", start, prefs.clock24Hour, prefs.haptics) { start = it }
                        TimeControl("End", end, prefs.clock24Hour, prefs.haptics) { end = it }
                        val duration = runCatching { interval(date.trim(), start.trim(), end.trim()).minutes }.getOrNull()
                        if (overtime != null && prefs.estimateEarnings) {
                            ToggleRow("Recalculate using current rates", recalculate) { recalculate = it }
                        }
                        if (useCurrentRates && prefs.estimateEarnings && prefs.overtimeRates.isNotEmpty()) {
                            Text("Estimate category")
                            ExpressiveChoices(listOf("Default") + prefs.overtimeRates.keys, ratePlan, { ratePlan = it }, motion = prefs.motion)
                        }
                        if (duration != null) {
                            Text(duration.asHours(), style = MaterialTheme.typography.headlineSmall)
                            if (end < start) Text("Ends the next day")
                            estimate?.let {
                                val amount = "%.2f".format(it * duration / 60)
                                Text("Unofficial estimate · ${currency?.let { "$it $amount" } ?: "$amount (currency unspecified)"}")
                            }
                        } else Text("Choose different start and end times", color = MaterialTheme.colorScheme.error)
                        Field(note, { note = it }, "Notes (optional)")
                    }
                    "leave" -> {
                        Field(date, { date = it }, "First day (YYYY-MM-DD)")
                        Field(lastDate, { lastDate = it }, "Last day (YYYY-MM-DD)")
                        ChoiceRow(categories.map { it.name }, chosenCategory) { chosenCategory = it }
                        ToggleRow("Planned leave", planned) { planned = it }
                        Field(note, { note = it }, "Notes (optional)")
                    }
                    "holiday" -> {
                        Text(holiday?.date ?: date)
                        Field(name, { name = it }, "Holiday name")
                        Text(stringResource(R.string.personal_holiday_status_is_independent_of_duties))
                    }
                    "shift" -> {
                        if (shift == null) Field(code, { code = it }, "Abbreviation") else Text(shift.code)
                        Field(name, { name = it }, "Shift name")
                        Field(start, { start = it }, "Start (HH:MM)")
                        Field(end, { end = it }, "End (HH:MM)")
                        Field(color, { color = it }, "Color (hex)")
                    }
                    "category" -> {
                        if (category == null) Field(name, { name = it }, "Category name") else Text(category.name)
                        Field(balance, { balance = it }, "Personal balance, days (optional)")
                    }
                    else -> {
                        Text(duty?.date ?: date)
                        val options = if (editor == "additional" || duty?.slot?.isNotEmpty() == true) listOf("ADDITIONAL")
                            else listOf("SCHEDULED", "CHANGED", "EXCHANGED", "OFF")
                        ChoiceRow(options.map { it.lowercase().replaceFirstChar(Char::uppercaseChar) },
                            dutyKind.lowercase().replaceFirstChar(Char::uppercaseChar)) {
                            dutyKind = it.uppercase(Locale.ROOT)
                        }
                        if (dutyKind != "OFF") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                (shifts + duty?.shifts.orEmpty()).distinctBy { it.code }.forEach { item ->
                                    FilterChip(item.code in chosen, {
                                        chosen = if (item.code in chosen) chosen - item.code else chosen + item.code
                                    }, label = { Text(item.code) })
                                }
                            }
                        }
                        Field(note, { note = it }, "Reason or notes (optional)")
                        Field(actual, { actual = it }, "Actual minutes (optional)")
                        duty?.history?.asReversed()?.take(12)?.forEach { old ->
                            Text("Previous · ${old.shifts.joinToString("+") { it.code }.ifBlank { "OFF" }}${old.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}")
                        }
                    }
                }
                if (error) Text(stringResource(R.string.personal_check_the_date_times_and_required_fields), color = MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp), onClick = {
                    val value = runCatching { buildRecord().also { it.validate() } }.getOrNull()
                    error = value == null
                    if (value != null) save(value)
                    else if (prefs.haptics == "Expressive") feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    else if (prefs.haptics == "Subtle") feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }) { Text(stringResource(R.string.personal_save)) }
                if (canDelete) TextButton(onClick = { confirmingDelete = true }, enabled = !busy) { Text(stringResource(R.string.personal_delete)) }
            }
            Spacer(Modifier.height(14.dp))
        }
    }

    if (confirmingDelete && current != null) AlertDialog(
        onDismissRequest = { confirmingDelete = false },
        title = { Text(stringResource(R.string.personal_delete_this_record)) },
        text = { Text(stringResource(R.string.personal_this_removes_the_record_from_your_personal_wo)) },
        confirmButton = { TextButton(onClick = { confirmingDelete = false; delete(current.key) }) { Text(stringResource(R.string.personal_delete)) } },
        dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.personal_cancel)) } },
    )
}
