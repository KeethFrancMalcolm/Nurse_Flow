package com.example.ui.personal

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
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
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PageAdjustment(
    val rotation: Int = 0, val contrast: Boolean = true, val corners: List<Float> = fullPage,
)

@Composable
internal fun SmartScanPage(
    records: List<PersonalRecord>, busy: Boolean, prefs: PersonalPreferences,
    close: () -> Unit, manual: () -> Unit, runAction: PersonalAction, feedback: () -> Unit,
    importReviewed: suspend (List<PersonalRecord>, List<Pair<Duty, Duty>>) -> Int,
    saveTemplates: suspend ((List<RosterTemplate>) -> List<RosterTemplate>) -> Unit,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val templates = prefs.rosterTemplates
    val motion = prefs.motion
    val defaultCycle = prefs.scanStartDay ?: prefs.cycleDay
    val preferred = templates.firstOrNull { it.name == prefs.scanPreferredLayout }
    val gemini = remember(context) { PersonalGeminiKey(context.applicationContext) }
    val shifts = records.shiftDefinitions()
    val categories = records.leaveCategories()
    val stored = records.associateBy { it.key }
    val parser = remember(shifts, categories, prefs.scanAliases) { ShiftInterpreter(shifts, categories, prefs.scanAliases) }
    var state by remember { mutableStateOf("Choose a roster") }
    var cycle by rememberSaveable { mutableIntStateOf(preferred?.cycleDay ?: defaultCycle) }
    var startMonth by rememberSaveable {
        val today = java.time.LocalDate.now()
        mutableStateOf(YearMonth.from(today).minusMonths(if (today.dayOfMonth < cycle) 1 else 0).toString())
    }
    var templateName by rememberSaveable { mutableStateOf("") }
    var savingTemplate by rememberSaveable { mutableStateOf(false) }
    var removingTemplate by rememberSaveable { mutableStateOf(false) }
    var activeTemplateName by rememberSaveable { mutableStateOf(preferred?.name) }
    var orientation by rememberSaveable {
        mutableStateOf(ScanOrientation.entries.firstOrNull { it.name == (preferred?.orientation ?: prefs.scanOrientation) }
            ?: ScanOrientation.HORIZONTAL)
    }
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var textPages by remember { mutableStateOf<Map<Int, List<ScanToken>>>(emptyMap()) }
    var pdf by remember { mutableStateOf(false) }
    var align by rememberSaveable { mutableStateOf(prefs.scanMethod != "Offline") }
    var firstDay by rememberSaveable { mutableStateOf("") }
    var lastDay by rememberSaveable { mutableStateOf("") }
    var rowName by rememberSaveable { mutableStateOf("") }
    var priorManual by remember { mutableStateOf<ScanEmployee?>(null) }
    var cloudPreview by remember { mutableStateOf<Bitmap?>(null) }
    var cloudDates by remember { mutableStateOf(emptyList<LocalDate>()) }
    val replacements = remember { mutableStateMapOf<String, Boolean>() }

    DisposableEffect(cloudPreview) {
        val preview = cloudPreview
        onDispose { preview?.recycle() }
    }
    val adjustments = remember { mutableStateMapOf<Int, PageAdjustment>() }
    var employees by remember { mutableStateOf<List<ScanEmployee>>(emptyList()) }
    var selected by remember { mutableIntStateOf(-1) }
    var tables by remember { mutableStateOf<List<RosterTable>>(emptyList()) }
    val corrections = remember { mutableStateMapOf<Int, String>() }
    val excluded = remember { mutableStateMapOf<Int, Boolean>() }
    var confirmation by remember { mutableStateOf(false) }
    var cropMode by remember { mutableStateOf(align) }
    var showDocument by rememberSaveable { mutableStateOf(true) }
    var rowMenu by remember { mutableStateOf(false) }
    BackHandler(enabled = busy) { }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun clearRows() {
        employees = emptyList()
        selected = -1
        corrections.clear()
        excluded.clear()
        replacements.clear()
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
        pdf = false
        textPages = emptyMap()
        priorManual = null
        showDocument = true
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
                val loaded = RosterAiScannerService().loadDocumentForPreview(resolver, uri, imageMaxDimension = 3072)
                pages = loaded.previewBitmaps
                pdf = loaded.mimeType == "application/pdf"
                if (pdf) {
                    textPages = try { readPdfRosterText(resolver, uri) } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { emptyMap() }
                }
                if (workbook) {
                    tables = withContext(Dispatchers.Default) { readRosterWorksheets(requireNotNull(loaded.tabularGridText)) }
                    state = "Choose the roster period and orientation"
                } else state = when {
                    pdf && textPages.values.any { it.isNotEmpty() } -> "PDF with selectable text. Pages without a readable text grid use image OCR."
                    pdf -> "PDF uses image OCR on this device. Scanned pages keep their original handwriting."
                    else -> "Adjust the document before recognition"
                }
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
                pages = listOf(com.example.data.personal.readPhoto(context, uri, maxDimension = 3072))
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
        if (excluded[index] == true) null else if (corrected.uncertain) null else parser.record(corrected.day.toString(), corrected.raw)
    }
    val selection = selectImportableRecords(accepted, stored.keys)
    val available = selection.available
    val changes = accepted.filterIsInstance<Duty>().groupBy { it.key }.mapNotNull { (key, duties) ->
        val old = stored[key] as? Duty
        if (old == null || replacements[key] != true || duties.size != 1 || old == duties.single()) null
        else old to duties.single()
    }

    fun finishAligned(cells: List<ScanCell>, name: String, imagePage: Int) {
        val label = name.ifBlank { "Selected employee row" }
        val earlier = priorManual?.takeIf { it.label == label }?.cells.orEmpty()
        val entries = (earlier + cells).groupBy { it.day }.map { (date, values) ->
            values.singleOrNull() ?: ScanCell(date, values.map { it.raw }.distinct().joinToString(" / "), uncertain = true)
        }.sortedBy { it.day }
        val scanned = ScanEmployee(imagePage, label, entries)
        priorManual = scanned
        clearRows()
        employees = listOf(scanned)
        selected = 0
        state = "Review the aligned employee row"
        showDocument = false
        feedback()
    }

    Page(title = "SmartScan", back = { if (!busy) close() }) {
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
        if (pages.isNotEmpty() && row != null) TextButton(onClick = { showDocument = !showDocument }) {
            Text(if (showDocument) "Hide source document" else "Show original and alignment")
        }
        if (showDocument || row == null) pages.getOrNull(page)?.let { bitmap ->
            val savedCrop = template?.takeIf { it.originalPage == page && it.rowCorners.size == 8 }
            val adjustment = adjustments[page] ?: PageAdjustment(
                rotation = savedCrop?.rotation ?: 0, contrast = prefs.scanContrast, corners = savedCrop?.rowCorners ?: fullPage)
            if (pages.size > 1) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    TextButton(enabled = page > 0, onClick = { page-- }) { Text("Previous") }
                    Text("Page ${page + 1} of ${pages.size}")
                    TextButton(enabled = page < pages.lastIndex, onClick = { page++ }) { Text("Next") }
                }
            }
            val selectedMonth = runCatching { YearMonth.parse(startMonth) }.getOrNull()
            val currentDates = selectedMonth?.let { rosterDays(it, cycle) }.orEmpty()
            val first = runCatching { LocalDate.parse(firstDay) }.getOrNull() ?: currentDates.firstOrNull()
            val last = runCatching { LocalDate.parse(lastDay) }.getOrNull() ?: currentDates.lastOrNull()
            val count = if (first != null && last != null) ChronoUnit.DAYS.between(first, last) + 1 else 0
            val dates = if (count in 1..35) List(count.toInt()) { requireNotNull(first).plusDays(it.toLong()) } else emptyList()
            ToggleRow("Align one employee row", align) { value ->
                align = value
                if (value) cropMode = true
            }
            Box(Modifier.fillMaxWidth().aspectRatio((bitmap.width.toFloat() / bitmap.height).coerceIn(0.65f, 2.3f))) {
                Image(bitmap.asImageBitmap(), "Original roster page", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                val points by rememberUpdatedState(adjustment.corners)
                val grid by rememberUpdatedState(if (align) dates.size else 0)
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
                            adjustments[page] = (adjustments[page] ?: adjustment).copy(corners = next)
                        },
                    )
                }) {
                    val vertices = (0..3).map { Offset(points[2 * it] * size.width, points[2 * it + 1] * size.height) }
                    for (index in 1 until grid) {
                        val fraction = index.toFloat() / grid
                        val across = (orientation == ScanOrientation.HORIZONTAL) != (adjustment.rotation % 180 != 0)
                        val from = if (across) vertices[0] + (vertices[1] - vertices[0]) * fraction
                            else vertices[0] + (vertices[3] - vertices[0]) * fraction
                        val to = if (across) vertices[3] + (vertices[2] - vertices[3]) * fraction
                            else vertices[1] + (vertices[2] - vertices[1]) * fraction
                        drawLine(Color.Yellow.copy(alpha = .72f), from, to, strokeWidth = 2f)
                    }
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
            if (align) {
                Text("Place the four handles around the cells for one employee. Exclude the name and ID. Match the guides to the columns and confirm the dates. For a spread, align each half separately with its own dates and the same row label.")
                Field(rowName, { rowName = it.take(60) }, "Local row label (optional)")
                DateControl("First column date", first?.toString().orEmpty()) { firstDay = it }
                DateControl("Last column date", last?.toString().orEmpty()) { lastDay = it }
                if (dates.isEmpty()) Text("Choose up to 35 dates in order.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy && dates.isNotEmpty() && adjustment.corners != fullPage, onClick = {
                        val currentPage = page
                        val name = rowName.trim()
                        val vertical = orientation == ScanOrientation.VERTICAL
                        runAction(null, {}, {
                            state = "Reading the aligned cells…"
                            try {
                                val crop = prepareRosterPage(bitmap, adjustment.rotation, adjustment.contrast, adjustment.corners)
                                try { finishAligned(recognizeAlignedCells(crop, dates, vertical), name, currentPage) }
                                finally { crop.recycle() }
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { state = "The row could not be read. Check the alignment or fill the confirmed dates manually." }
                        })
                    }) { Text("Read row offline") }
                    TextButton(enabled = !busy && dates.isNotEmpty(), onClick = {
                        finishAligned(dates.map { ScanCell(it, "", true) }, rowName.trim(), page)
                    }) { Text("Fill dates manually") }
                }
                if (prefs.geminiEnabled) TextButton(
                    enabled = !busy && dates.isNotEmpty() && adjustment.corners != fullPage && prefs.geminiModel.isNotBlank() && gemini.exists(),
                    onClick = {
                        runAction(null, {}, {
                            cloudDates = dates
                            cloudPreview = prepareRosterPage(bitmap, adjustment.rotation, false, adjustment.corners)
                        })
                    },
                ) { Text("Preview crop for Gemini") }
            }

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
                            val config = options[index] ?: PageAdjustment(contrast = prefs.scanContrast)
                            val embedded = if (config.rotation == 0 && config.corners == fullPage)
                                interpretRoster(textPages[index].orEmpty(), chosenPeriod, index, layout) else emptyList()
                            if (embedded.isNotEmpty()) {
                                output += embedded
                                continue
                            }
                            val prepared = prepareRosterPage(original, config.rotation, config.contrast, config.corners)
                            try {
                                val tokens = recognizeRosterPage(prepared)
                                output += withContext(Dispatchers.Default) { interpretRoster(tokens, chosenPeriod, index, layout) }
                            } finally { prepared.recycle() }
                        }
                        employees = if (isStructured) output else output.map { employee ->
                            val knownDays = employee.cells.mapTo(hashSetOf()) { it.day }
                            employee.copy(cells = (employee.cells + chosenPeriod.filterNot { it in knownDays }
                                .map { ScanCell(it, "", true) }).sortedBy { it.day })
                        }
                        if (output.isNotEmpty()) feedback()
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
            Box {
                OutlinedButton(onClick = { rowMenu = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(row?.label ?: "Choose your employee row")
                }
                DropdownMenu(expanded = rowMenu, onDismissRequest = { rowMenu = false }) {
                    employees.forEachIndexed { i, employee ->
                        val label = if (pages.isEmpty()) employee.label else "Page ${employee.page + 1} · ${employee.label}"
                        DropdownMenuItem(
                            text = { Text(if (suggestedRow == i) "$label · Saved row" else label) },
                            onClick = {
                                selected = i
                                if (employee.page in pages.indices) page = employee.page
                                corrections.clear()
                                excluded.clear()
                                replacements.clear()
                                rowMenu = false
                                showDocument = false
                                feedback()
                            },
                        )
                    }
                }
            }
        }
        if (row != null) {
            SmartScanReview(
                row, row.cells.mapIndexed { index, cell -> reviewCell(index, cell) }, parser, shifts, categories,
                stored, accepted, excluded, replacements.filterValues { it }.keys, prefs.scanUnresolvedOnly, motion,
                change = { index, code -> corrections[index] = code; feedback() },
                exclude = { index, value -> excluded[index] = value },
                replace = { key, value -> replacements[key] = value },
            )
            Text("${available.size} new · ${changes.size} changed · ${selection.existing - changes.size} kept · ${selection.conflicts.size} conflicts · ${row.cells.size - accepted.size} excluded")
            Button(enabled = (available.isNotEmpty() || changes.isNotEmpty()) && !busy,
                onClick = { confirmation = true }) { Text("Review import") }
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
                val region = adjustments[row.page].takeIf { align }
                val layout = RosterTemplate(name, orientation.name, cycle, row.label.take(200), row.page, codes,
                    region?.corners.orEmpty(), region?.rotation ?: 0)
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
    cloudPreview?.let { preview ->
        AlertDialog(onDismissRequest = { if (!busy) cloudPreview = null },
            title = { Text("Send only this cropped row to Gemini?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(preview.asImageBitmap(), "Exact crop sent to Google", Modifier.fillMaxWidth().heightIn(max = 180.dp),
                        contentScale = ContentScale.Fit)
                    Text("Google receives this image and the selected dates. Confirm that the crop contains only the selected duty cells and excludes names, IDs and patient information. Your Google project’s usage limits and charges apply.")
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val name = rowName.trim()
                    val imagePage = page
                    val dates = cloudDates
                    runAction(null, {}, {
                        state = try {
                            val cells = readGeminiRow(gemini.read(), prefs.geminiModel, preview, dates)
                            finishAligned(cells, name, imagePage)
                            "Review every Gemini result before import"
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (error: IllegalStateException) { error.message ?: "Cloud scanning is unavailable." }
                        catch (_: Exception) { "Cloud scanning is unavailable. Use offline or manual review." }
                        finally { cloudPreview = null }
                    })
                }) { Text(if (busy) "Reading…" else "Send this crop") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { cloudPreview = null }) { Text("Cancel") } },
        )
    }
    if (confirmation) AlertDialog(
        onDismissRequest = { confirmation = false },
        title = { Text("Import reviewed duties?") },
        text = { Text("Add ${available.size} reviewed records and replace ${changes.size} explicitly selected saved duties. Uncertain cells remain excluded.") },
        confirmButton = { TextButton(onClick = {
            val additions = available
            val updates = changes
            runAction(null, { confirmation = false }, {
                val written = importReviewed(additions, updates)
                clearReview()
                state = "Imported $written records on this device"
            })
        }) { Text("Import to Self-managed") } },
        dismissButton = { TextButton(onClick = { confirmation = false }) { Text("Keep reviewing") } },
    )
}
