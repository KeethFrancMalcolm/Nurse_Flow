package com.example.ui.personal

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.ai.RosterAiScannerService
import com.example.ai.RosterDocumentException
import com.example.data.personal.readPersonalDocument
import com.example.data.scan.*
import com.example.domain.personal.*
import com.example.domain.scan.*
import java.io.File
import java.time.YearMonth
import kotlin.math.pow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PageAdjustment(
    val rotation: Int = 0, val contrast: Boolean = true, val corners: List<Float> = fullPage,
)

@Composable
internal fun SmartScanPage(
    records: List<PersonalRecord>, busy: Boolean, templates: List<RosterTemplate>, defaultCycle: Int, motion: Boolean,
    close: () -> Unit, manual: () -> Unit, runAction: PersonalAction, merge: suspend (List<PersonalRecord>) -> Int,
    saveTemplates: suspend ((List<RosterTemplate>) -> List<RosterTemplate>) -> Unit,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val shifts = records.shiftDefinitions()
    val categories = records.leaveCategories()
    val existing = records.mapTo(hashSetOf()) { it.key }
    var state by remember { mutableStateOf("Choose a roster") }
    var cycle by rememberSaveable { mutableIntStateOf(defaultCycle) }
    var startMonth by rememberSaveable {
        val today = java.time.LocalDate.now()
        mutableStateOf(YearMonth.from(today).minusMonths(if (today.dayOfMonth < cycle) 1 else 0).toString())
    }
    var templateName by rememberSaveable { mutableStateOf("") }
    var savingTemplate by rememberSaveable { mutableStateOf(false) }
    var removingTemplate by rememberSaveable { mutableStateOf(false) }
    var activeTemplateName by rememberSaveable { mutableStateOf<String?>(null) }
    var orientation by rememberSaveable { mutableStateOf(ScanOrientation.HORIZONTAL) }
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    val adjustments = remember { mutableStateMapOf<Int, PageAdjustment>() }
    var employees by remember { mutableStateOf<List<ScanEmployee>>(emptyList()) }
    var selected by remember { mutableIntStateOf(-1) }
    var tables by remember { mutableStateOf<List<RosterTable>>(emptyList()) }
    val corrections = remember { mutableStateMapOf<Int, String>() }
    val excluded = remember { mutableStateMapOf<Int, Boolean>() }
    var confirmation by remember { mutableStateOf(false) }
    var cropMode by remember { mutableStateOf(false) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun clearRows() {
        employees = emptyList()
        selected = -1
        corrections.clear()
        excluded.clear()
    }

    fun chooseLayout(layout: RosterTemplate?) {
        activeTemplateName = layout?.name
        if (layout != null) {
            cycle = layout.cycleDay
            orientation = ScanOrientation.valueOf(layout.orientation)
        }
        clearRows()
    }

    fun clearReview() {
        pages = emptyList()
        page = 0
        adjustments.clear()
        clearRows()
        tables = emptyList()
    }

    suspend fun load(uri: android.net.Uri) {
        clearReview()
        state = "Preparing document…"
        try {
            val name = withContext(Dispatchers.IO) {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
            }
            require(!name.endsWith(".xls", true)) { "Legacy XLS is unsupported. Save as XLSX, CSV or TSV." }
            val mime = resolver.getType(uri).orEmpty()
            val workbook = name.endsWith(".xlsx", true) || mime.contains("spreadsheetml")
            val image = mime.startsWith("image/") || mime == "application/pdf" || name.endsWith(".pdf", true) ||
                listOf(".jpg", ".jpeg", ".png", ".webp").any { name.endsWith(it, true) }
            if (workbook || image) {
                val loaded = RosterAiScannerService().loadDocumentForPreview(resolver, uri)
                pages = loaded.previewBitmaps
                if (workbook) {
                    tables = withContext(Dispatchers.Default) { readRosterWorksheets(requireNotNull(loaded.tabularGridText)) }
                    state = "Choose the roster period and orientation"
                } else state = "Adjust the document before recognition"
            } else {
                tables = withContext(Dispatchers.IO) {
                    val text = requireNotNull(resolver.openInputStream(uri)).readPersonalDocument()
                    listOf(readDelimitedRoster(text))
                }
                state = "Choose the roster period and orientation"
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: RosterDocumentException) {
            state = error.message.orEmpty()
        } catch (_: Exception) {
            state = "Could not open this roster. Legacy XLS files require conversion to XLSX, CSV or TSV."
        }
    }

    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) state = "Choose a roster" else runAction(null, {}, { load(uri) })
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val file = cameraPath?.let(::File)
        cameraPath = null
        if (captured && file != null) runAction(null, {}, {
            try {
                clearReview()
                state = "Preparing photo…"
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                pages = listOf(com.example.data.personal.readPhoto(context, uri))
                state = "Adjust the document before recognition"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state = "Could not read the captured photo."
            } finally { file.delete() }
        }) else {
            file?.delete()
            state = "Choose a roster"
        }
    }

    val template = templates.firstOrNull { it.name == activeTemplateName }
    val row = employees.getOrNull(selected)
    val suggestedRow = template?.suggestRow(employees)
    val rowTemplate = template?.takeIf { suggestedRow == selected }
    fun reviewCell(index: Int, cell: ScanCell): ScanCell =
        corrections[index]?.let { cell.copy(raw = it, uncertain = false) } ?: rowTemplate?.apply(cell) ?: cell

    val accepted = row?.cells.orEmpty().mapIndexedNotNull { index, cell ->
        val corrected = reviewCell(index, cell)
        if (excluded[index] == true) null else resolveScanCell(corrected, shifts, categories)
    }
    val selection = selectImportableRecords(accepted, existing)
    val available = selection.available

    Page(title = "SmartScan", back = close) {
        ToneCard(MaterialTheme.colorScheme.surfaceContainerHigh) {
            IconTile(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.secondaryContainer, 56)
            Text(state, style = MaterialTheme.typography.titleMedium)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Printed-text recognition runs on this device. Review the detected dates and choose your employee row before saving.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ActionTile("Camera", Icons.Rounded.CameraAlt, Modifier.weight(1f)) {
                if (!busy) runAction(null, {}, {
                    val folder = File(context.cacheDir, "scanner").apply { mkdirs() }
                    val file = File.createTempFile("roster-", ".jpg", folder)
                    cameraPath = file.absolutePath
                    state = "Selecting photo…"
                    try {
                        camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                    } catch (error: Exception) {
                        file.delete()
                        cameraPath = null
                        state = "Camera is unavailable. Choose a file or enter duties manually."
                    }
                })
            }
            ActionTile("Gallery or file", Icons.Rounded.FolderOpen, Modifier.weight(1f)) {
                if (!busy) {
                    state = "Selecting document…"
                    documents.launch(arrayOf("image/*", "application/pdf", "text/*", "application/octet-stream",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                }
            }
        }
        pages.getOrNull(page)?.let { bitmap ->
            val adjustment = adjustments[page] ?: PageAdjustment()
            if (pages.size > 1) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    TextButton(enabled = page > 0, onClick = { page-- }) { Text("Previous") }
                    Text("Page ${page + 1} of ${pages.size}")
                    TextButton(enabled = page < pages.lastIndex, onClick = { page++ }) { Text("Next") }
                }
            }
            Box(Modifier.fillMaxWidth().aspectRatio((bitmap.width.toFloat() / bitmap.height).coerceIn(0.65f, 2.3f))) {
                Image(bitmap.asImageBitmap(), "Original roster page", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                val points by rememberUpdatedState(adjustment.corners)
                if (cropMode) Canvas(Modifier.fillMaxSize().pointerInput(page) {
                    var corner = 0
                    detectDragGestures(
                        onDragStart = { point ->
                            corner = (0..3).minBy { i ->
                                val dx = points[2 * i] * size.width - point.x
                                val dy = points[2 * i + 1] * size.height - point.y
                                dx.pow(2) + dy.pow(2)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val next = points.toMutableList()
                            next[corner * 2] = (change.position.x / size.width).coerceIn(0f, 1f)
                            next[corner * 2 + 1] = (change.position.y / size.height).coerceIn(0f, 1f)
                            adjustments[page] = (adjustments[page] ?: PageAdjustment()).copy(corners = next)
                        },
                    )
                }) {
                    val vertices = (0..3).map { Offset(points[2 * it] * size.width, points[2 * it + 1] * size.height) }
                    vertices.indices.forEach { i ->
                        drawLine(Color.Yellow, vertices[i], vertices[(i + 1) % 4], strokeWidth = 4f)
                        drawCircle(Color.Yellow, radius = 12f, center = vertices[i])
                    }
                }
            }
            Row {
                TextButton(onClick = { cropMode = !cropMode }) { Text(if (cropMode) "Done adjusting" else "Crop & straighten") }
                TextButton(onClick = { adjustments[page] = adjustment.copy(rotation = (adjustment.rotation + 90) % 360) }) {
                    Text("Rotate · ${adjustment.rotation}°")
                }
            }
            if (cropMode) {
                Text("Drag the four corners around the roster. The selected area will be straightened.")
                TextButton(onClick = { adjustments[page] = adjustment.copy(corners = fullPage) }) { Text("Reset corners") }
            }
            ToggleRow("Enhance contrast", adjustment.contrast) { adjustments[page] = adjustment.copy(contrast = it) }
        }
        if (pages.isNotEmpty() || tables.isNotEmpty()) {
            if (templates.isNotEmpty() && !busy) {
                Text("Saved layouts", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = template != null, onCheckedChange = { checked ->
                        chooseLayout(templates.firstOrNull().takeIf { checked })
                    })
                    Text("Use a saved layout")
                }
                if (template != null) {
                    ExpressiveChoices(templates.map { it.name }, template.name, { name ->
                        chooseLayout(templates.firstOrNull { it.name == name })
                    }, motion = motion)
                    TextButton(onClick = { removingTemplate = true }) { Text("Remove selected layout") }
                }
            }
            Field(startMonth, { value ->
                if (!busy) {
                    startMonth = value.take(7)
                    clearRows()
                }
            }, "Roster start month (YYYY-MM)")
            val periods = listOf(1, 21, defaultCycle, cycle).distinct()
            fun cycleLabel(day: Int) = if (day == 1) "Calendar month" else "$day to ${day - 1}"
            ExpressiveChoices(periods.map { cycleLabel(it) }, cycleLabel(cycle), { label ->
                if (!busy) {
                    cycle = periods.first { cycleLabel(it) == label }
                    clearRows()
                }
            }, motion = motion)
            ExpressiveChoices(listOf("Dates across", "Dates down"), if (orientation == ScanOrientation.HORIZONTAL) "Dates across" else "Dates down",
                {
                    if (!busy) {
                        orientation = if (it == "Dates across") ScanOrientation.HORIZONTAL else ScanOrientation.VERTICAL
                        clearRows()
                    }
                }, motion = motion)
            val month = runCatching { YearMonth.parse(startMonth) }.getOrNull()
            val isStructured = tables.isNotEmpty()
            Button(enabled = !busy && month != null, onClick = {
                val chosenPeriod = rosterDays(requireNotNull(month), cycle)
                val currentPages = pages
                val sourceTables = tables
                val options = adjustments.toMap()
                val layout = orientation
                runAction(null, {}, {
                    clearRows()
                    try {
                        val output = mutableListOf<ScanEmployee>()
                        if (sourceTables.isNotEmpty()) {
                            state = "Reading structured rows…"
                            output += withContext(Dispatchers.Default) { interpretRosterTables(sourceTables, chosenPeriod, layout) }
                        } else for ((index, original) in currentPages.withIndex()) {
                            state = "Processing page ${index + 1} of ${currentPages.size}…"
                            val config = options[index] ?: PageAdjustment()
                            val prepared = prepareRosterPage(original, config.rotation, config.contrast, config.corners)
                            try {
                                val tokens = recognizeRosterPage(prepared)
                                output += withContext(Dispatchers.Default) { interpretRoster(tokens, chosenPeriod, index, layout) }
                            } finally { prepared.recycle() }
                        }
                        employees = output
                        state = if (output.isEmpty()) "No reliable grid detected. Check the date headers and orientation, or use manual entry." else "Reviewing employee rows"
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        state = "Recognition failed. Adjust the document or enter duties manually."
                    }
                })
            }) { Text(if (isStructured) "Review structured roster" else "Recognize roster") }
        }
        if (employees.isNotEmpty()) {
            Text("Choose your employee row", style = MaterialTheme.typography.titleMedium)
            employees.forEachIndexed { i, employee ->
                val saved = suggestedRow == i
                FilterChip(selected == i, onClick = {
                    selected = i; page = employee.page; corrections.clear(); excluded.clear()
                }, label = {
                    val label = if (pages.isEmpty()) employee.label else "Page ${employee.page + 1} · ${employee.label}"
                    Text(if (saved) "$label · Saved row" else label)
                })
            }
        }
        if (row != null) {
            Text("${row.label} · ${row.cells.first().day} to ${row.cells.last().day}")
            row.cells.forEachIndexed { index, cell ->
                val corrected = reviewCell(index, cell)
                val edited = corrected.raw
                val valid = resolveScanCell(corrected, shifts, categories)
                ToneCard {
                    Text(cell.day.toString(), style = MaterialTheme.typography.titleMedium)
                    when {
                        corrected.uncertain -> {
                            Text("Low recognition confidence · excluded")
                            TextButton(onClick = { corrections[index] = edited }) { Text("I checked this value") }
                        }
                        valid == null -> Text(if (edited.isBlank()) "Missing cell · excluded" else "Unrecognized code · excluded")
                        valid.key in existing -> Text("Existing record · will be kept")
                        valid.key in selection.conflicts -> Text("Duplicate date · exclude the competing result to import")
                    }
                    if (corrected.raw != cell.raw) Text("Original · ${cell.raw}")
                    Field(edited, { corrections[index] = it.take(60) }, "Shift code")
                    if (valid == null) {
                        ExpressiveChoices(listOf("OFF", "PH") + categories.map { "LEAVE:${it.name}" }, edited,
                            { corrections[index] = it })
                    } else ToggleRow("Include this date", excluded[index] != true) { excluded[index] = !it }
                }
            }
        }
        if (row != null) {
            Text("${available.size} ready · ${selection.existing} existing · ${selection.conflicts.size} duplicate keys · ${row.cells.size - accepted.size} excluded")
            Button(enabled = available.isNotEmpty() && !busy, onClick = { confirmation = true }) { Text("Review import") }
            TextButton(enabled = !busy && templates.size < 12, onClick = {
                templateName = ""
                savingTemplate = true
            }) { Text("Save as a local layout") }
        }
        TextButton(onClick = manual) { Text("Manual entry and import options") }
    }

    if (savingTemplate && row != null) AlertDialog(
        onDismissRequest = { savingTemplate = false },
        title = { Text("Save this roster layout") },
        text = {
            Column {
                Text("Keep this employee label, layout and reviewed code mappings on this device.")
                Field(templateName, { templateName = it.take(40) }, "Layout name")
            }
        },
        confirmButton = {
            val name = templateName.trim()
            TextButton(enabled = !busy && name.isNotEmpty() && templates.none { it.name.equals(name, true) }, onClick = {
                val codes = approvedRosterCodes(row, corrections.filterKeys { excluded[it] != true }, shifts, categories)
                val layout = RosterTemplate(name, orientation.name, cycle, row.label.take(200), row.page, codes)
                runAction("Layout saved", { savingTemplate = false }, { saveTemplates { it + layout } })
            }) { Text("Save layout") }
        },
        dismissButton = { TextButton(onClick = { savingTemplate = false }) { Text("Cancel") } },
    )
    if (removingTemplate && template != null) AlertDialog(
        onDismissRequest = { removingTemplate = false },
        title = { Text("Remove ${template.name}?") },
        text = { Text("This removes the saved layout from this device.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                runAction("Layout removed", { removingTemplate = false; chooseLayout(null) }, {
                    saveTemplates { saved -> saved.filterNot { it.name == template.name } }
                })
            }) { Text("Remove layout") }
        },
        dismissButton = { TextButton(onClick = { removingTemplate = false }) { Text("Cancel") } },
    )
    if (confirmation) AlertDialog(
        onDismissRequest = { confirmation = false },
        title = { Text("Import reviewed duties?") },
        text = { Text("Add ${available.size} reviewed records to Self-managed. Existing records and uncertain cells stay untouched.") },
        confirmButton = { TextButton(onClick = {
            val import = available
            runAction(null, { confirmation = false }, {
                val written = merge(import)
                clearReview()
                state = "Imported $written records on this device"
            })
        }) { Text("Import to Self-managed") } },
        dismissButton = { TextButton(onClick = { confirmation = false }) { Text("Keep reviewing") } },
    )
}
