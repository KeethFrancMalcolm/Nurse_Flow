package com.example.ui.personal

import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import com.example.ai.RosterAiScannerService
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.personal.*
import com.example.domain.personal.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun RecordsPage(
    data: List<PersonalRecord>, period: List<LocalDate>, report: PersonalReport, onStep: (Long) -> Unit,
    onExport: () -> Unit, onEdit: (String, PersonalRecord?) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("Duties") }
    val first = period.first().toString()
    val last = period.last().toString()
    val leave = data.filterIsInstance<Leave>()
    val displayedOvertime = data.overtimeIn(period)
    Page(title = "Records") {
        PeriodHeader(period, onStep)
        ToneCard(MaterialTheme.colorScheme.secondaryContainer) {
            Text(stringResource(R.string.personal_period_summary), style = MaterialTheme.typography.titleLarge)
            Text("Scheduled ${report.scheduled.asHours()} · Actual recorded ${report.actual.asHours()}")
            Text("Personal overtime ${report.overtime.asHours()} · logged start dates")
            TextButton(onClick = onExport) { Text(stringResource(R.string.personal_reports_and_exports)) }
        }
        ChoiceRow(listOf("Duties", "Overtime", "Leave"), filter) { filter = it }
        when (filter) {
            "Overtime" -> {
                Button(onClick = { onEdit("overtime", null) }) { Text(stringResource(R.string.personal_log_overtime)) }
                if (displayedOvertime.isEmpty()) Text(stringResource(R.string.personal_no_overtime_entered_for_this_period))
                displayedOvertime.groupBy { it.department }.forEach { (department, entries) ->
                    Text("$department · ${entries.sumOf { it.minutes }.asHours()} logged", style = MaterialTheme.typography.titleMedium)
                    entries.sortedByDescending { it.date }.forEach { record ->
                        RecordRow("${record.date} · ${record.minutes.asHours()}", "${record.start}–${record.end}", { onEdit("overtime", record) })
                    }
                }
                val estimated = displayedOvertime.filter { it.hourlyRate != null }
                estimated.groupBy { it.currency }.forEach { (currency, entries) ->
                    val total = entries.sumOf { (it.hourlyRate ?: 0.0) * it.minutes / 60 }
                    val amount = "%.2f".format(total)
                    Text("Estimated earnings (unofficial) · ${currency?.let { "$it $amount" } ?: "$amount (currency unspecified)"}")
                }
            }
            "Leave" -> {
                Button(onClick = { onEdit("leave", null) }) { Text(stringResource(R.string.personal_record_leave)) }
                val displayed = leave.filter { it.firstDay <= last && it.lastDay >= first }
                val year = LocalDate.parse(last).year
                fun daysUsed(category: String, days: List<LocalDate>): Int = days.count { date ->
                    leave.any { it.category == category && it.includes(date.toString()) }
                }
                val yearStart = LocalDate.of(year, 1, 1)
                val yearDays = List(yearStart.lengthOfYear()) { yearStart.plusDays(it.toLong()) }
                data.leaveCategories().forEach { category ->
                    val monthCount = daysUsed(category.name, period)
                    val yearCount = daysUsed(category.name, yearDays)
                    Text("${category.name} · $monthCount days this period · $yearCount in $year" +
                        (category.balance?.let { " · ${it - yearCount} of $it remaining" } ?: ""))
                }
                if (displayed.isEmpty()) Text(stringResource(R.string.personal_no_leave_entered_for_this_period))
                displayed.sortedByDescending { it.firstDay }.forEach {
                    RecordRow(it.category, "${it.firstDay}–${it.lastDay}${if (it.planned) " · Planned" else ""}") { onEdit("leave", it) }
                }
            }
            else -> {
                val duties = data.filterIsInstance<Duty>().filter { it.date in first..last }.sortedByDescending { it.date }
                if (duties.isEmpty()) Text(stringResource(R.string.personal_no_duties_entered_for_this_period))
                duties.forEach {
                    val subtitle = "${it.date} · ${it.kind.name.lowercase().replaceFirstChar(Char::uppercaseChar)}" +
                        if (it.history.isEmpty()) "" else " · ${it.history.size} previous versions"
                    RecordRow(it.label, subtitle) { onEdit("duty", it) }
                }
            }
        }
    }
}

@Composable
private fun RecordRow(title: String, details: String, open: () -> Unit) {
    ListItem(headlineContent = { Text(title) }, supportingContent = { Text(details) }, modifier = Modifier.clickable(onClick = open))
}

@Composable
internal fun DocumentsPage(
    owner: String, records: List<PersonalRecord>, report: PersonalReport, close: () -> Unit,
    runAction: PersonalAction, merge: suspend (List<PersonalRecord>) -> Int, aliases: Map<String, String>, openCalendar: () -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var correcting by remember { mutableStateOf<Duty?>(null) }
    var imported by remember { mutableStateOf<Int?>(null) }
    var referencePages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var referenceIndex by remember { mutableIntStateOf(0) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            referencePages = listOf(bitmap)
            referenceIndex = 0
        }
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runAction("JSON report exported", {}) {
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri, "wt")).use { output ->
                    output.write(personalJson.encodeToString(report).toByteArray())
                }
            }
        }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) runAction("CSV report exported", {}) {
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(reportCsv(report).toByteArray()) }
            }
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) runAction("PDF report exported", {}) {
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri, "wt")).use { writeReportPdf(report, it) }
            }
        }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runAction("Personal backup exported", {}) {
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(backupText(owner, records).toByteArray()) }
            }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runAction(null, {}) {
            preview = withContext(Dispatchers.IO) {
                readBackup(requireNotNull(resolver.openInputStream(uri)).readPersonalDocument())
            }
        }
    }
    val rosterImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runAction(null, {}) {
            val mime = resolver.getType(uri).orEmpty()
            val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
            val workbook = mime.contains("spreadsheetml") || name.endsWith(".xlsx", ignoreCase = true)
            val reference = mime.startsWith("image/") || mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)
            if (!workbook && !reference) {
                preview = withContext(Dispatchers.IO) {
                    readRosterCsv(requireNotNull(resolver.openInputStream(uri)).readPersonalDocument(), records.shiftDefinitions(), records.leaveCategories(), aliases)
                }
                return@runAction
            }
            val document = RosterAiScannerService().loadDocumentForPreview(resolver, uri)
            if (document.previewBitmaps.isNotEmpty()) {
                referencePages = document.previewBitmaps
                referenceIndex = 0
            } else {
                preview = withContext(Dispatchers.Default) {
                    val grid = requireNotNull(document.tabularGridText)
                    readWorksheetGrid(grid, records.shiftDefinitions())
                }
            }
        }
    }
    Page(title = "Reports & data", back = close) {
        ToneCard(MaterialTheme.colorScheme.primaryContainer) {
            IconTile(Icons.Rounded.Description, MaterialTheme.colorScheme.surface)
            Text(stringResource(R.string.personal_monthly_report), style = MaterialTheme.typography.titleLarge)
            Text(report.period)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(onClick = { csv.launch("nurseflow-report.csv") }) { Text(stringResource(R.string.personal_csv)) }
                FilledTonalButton(onClick = { json.launch("nurseflow-report.json") }) { Text(stringResource(R.string.personal_json)) }
                FilledTonalButton(onClick = { pdf.launch("nurseflow-report.pdf") }) { Text(stringResource(R.string.personal_pdf)) }
            }
        }
        ToneCard(MaterialTheme.colorScheme.secondaryContainer) {
            IconTile(Icons.Rounded.Folder, MaterialTheme.colorScheme.surface)
            Text(stringResource(R.string.personal_personal_backup), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.personal_back_up_your_saved_records_restoring_adds_mis))
            TextButton(onClick = { backup.launch("nurseflow-personal-backup.json") }) { Text(stringResource(R.string.personal_create_backup)) }
            TextButton(onClick = { restore.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.personal_preview_a_restore)) }
        }
        ToneCard {
            Text(stringResource(R.string.personal_import_a_roster), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.personal_import_date_and_shift_columns_from_csv_or_xls))
            TextButton(onClick = {
                rosterImport.launch(arrayOf("text/*", "application/csv", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/pdf", "image/*"))
            }) { Text(stringResource(R.string.personal_choose_roster_file)) }
            TextButton(onClick = {
                runAction(null, {}) { camera.launch(null) }
            }) { Text(stringResource(R.string.personal_photograph_a_roster)) }
        }
        referencePages.getOrNull(referenceIndex)?.let { bitmap ->
            ToneCard {
                Text("Roster reference · ${referenceIndex + 1} of ${referencePages.size}", style = MaterialTheme.typography.titleLarge)
                Image(bitmap.asImageBitmap(), "Selected roster page", Modifier.fillMaxWidth().heightIn(max = 440.dp))
                if (referencePages.size > 1) Row {
                    TextButton(enabled = referenceIndex > 0, onClick = { referenceIndex-- }) { Text(stringResource(R.string.personal_previous_page)) }
                    TextButton(enabled = referenceIndex < referencePages.lastIndex, onClick = { referenceIndex++ }) { Text(stringResource(R.string.personal_next_page)) }
                }
                Button(onClick = openCalendar) { Text(stringResource(R.string.personal_enter_duties_in_calendar)) }
            }
        }
        imported?.let { Text("$it records added. Existing records were kept.") }
    }
    preview?.takeIf { correcting == null }?.let { source ->
        val existing = records.mapTo(hashSetOf()) { it.key }
        val available = source.records.count { it.key !in existing }
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(R.string.personal_import_preview)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("$available new · ${source.records.size - available} existing · ${source.skipped} skipped")
                    Text("${source.dutyMinutes.asHours()} verified duty time in the accepted rows.")
                    Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        source.records.filterIsInstance<Duty>().forEach { duty ->
                            TextButton(onClick = { correcting = duty }) { Text("${duty.date} · ${duty.label}") }
                        }
                    }
                    Text(stringResource(R.string.personal_continue_only_if_these_records_belong_to_you))
                }
            },
            confirmButton = {
                TextButton(enabled = available > 0, onClick = {
                    runAction(null, { preview = null }) { imported = merge(source.records) }
                }) { Text(stringResource(R.string.personal_merge_records)) }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.personal_cancel)) } },
        )
    }
    correcting?.let { duty ->
        RecordEditor("duty", duty.date, duty, records, PersonalPreferences(), false, false,
            close = { correcting = null },
            save = { corrected ->
                preview = preview?.let { source ->
                    source.copy(records = source.records.map { if (it.key == duty.key) corrected else it })
                }
                correcting = null
            },
            delete = {},
        )
    }
}
