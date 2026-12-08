package com.example.ai

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.util.Xml
import androidx.core.content.FileProvider
import com.example.model.DetectedEmployeeRow
import com.example.model.ExtractedRosterDraft
import com.example.model.ExtractedRosterEntry
import com.example.model.OperatingMode
import com.example.model.ScannerStage
import com.example.model.ShiftDictionaryItem
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min

data class LoadedRosterDocument(
    val fileName: String,
    val mimeType: String,
    val previewBitmaps: List<Bitmap>,
    val tabularGridText: String?,
    val sheetNames: List<String> = emptyList()
)

internal class RosterDocumentException(message: String) : IOException(message)

interface RosterExtractionGateway {
    val gatewayName: String
    suspend fun generateStructuredRosterJson(promptText: String, images: List<Bitmap>): String
}

class FirebaseAiRosterGateway(
    private val responseSchema: Schema
) : RosterExtractionGateway {
    override val gatewayName: String = "Firebase AI Logic (Gemini)"

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@FirebaseAiRosterGateway.responseSchema
                temperature = 0.1f
            }
        )
    }

    override suspend fun generateStructuredRosterJson(promptText: String, images: List<Bitmap>): String {
        val response = withTimeout(75_000L) {
            model.generateContent(
                content {
                    text(promptText)
                    images.forEach { bmp -> image(bmp) }
                }
            )
        }
        return response.text ?: throw IllegalStateException("Gemini returned an empty extraction response.")
    }
}

fun createScannerCameraCaptureUri(context: Context): Uri {
    val dir = File(context.cacheDir, "scanner").apply { mkdirs() }
    val photoFile = File(dir, "roster_cam_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
}

fun deleteRetainedScannerFile(context: Context, uriString: String) {
    if (uriString.isBlank()) return
    runCatching {
        val parsed = Uri.parse(uriString)
        val seg = parsed.lastPathSegment ?: return
        val candidate = File(File(context.cacheDir, "scanner"), seg)
        if (candidate.exists()) candidate.delete()
    }
}

class RosterAiScannerService(
    customGateway: RosterExtractionGateway? = null
) {

    private val rosterSchema = Schema.obj(
        properties = mapOf(
            "rosterTitle" to Schema.string("Detected title of the duty roster"),
            "monthKey" to Schema.string("Primary year-month in YYYY-MM format, e.g. 2026-11"),
            "periodStartDate" to Schema.string("Detected roster period start date in YYYY-MM-DD (e.g. 2026-11-21). Inspect titles, first date column, and explicit date ranges rather than assuming day 1."),
            "periodEndDate" to Schema.string("Detected roster period end date in YYYY-MM-DD (e.g. 2026-12-20). May cross into the next calendar month."),
            "periodConfidence" to Schema.double("Confidence 0.0 to 1.0 for the detected roster period dates"),
            "periodDetectionReason" to Schema.string("Brief explanation of how the period dates were determined from headings, columns, or weekday alignment"),
            "summaryNotes" to Schema.string("Short summary of layout, illegible areas, or handwritten annotations"),
            "entries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "nurseName" to Schema.string("Nurse full name as shown on the document"),
                        "employeeCode" to Schema.string("Employee ID if present, otherwise empty string"),
                        "date" to Schema.string("Duty date in YYYY-MM-DD format (preserving cross-month dates accurately)"),
                        "rawCode" to Schema.string("Exact shift or leave code/abbreviation seen in the cell"),
                        "shiftCategory" to Schema.enumeration(
                            values = ShiftType.entries.map { it.name },
                            description = "Mapped shift category from the dictionary"
                        ),
                        "startTime" to Schema.string("Start time HH:mm (empty if day off/leave)"),
                        "endTime" to Schema.string("End time HH:mm (empty if day off/leave)"),
                        "durationHours" to Schema.double("Scheduled working hours as a decimal"),
                        "confidence" to Schema.double("Extraction confidence 0.0 to 1.0"),
                        "uncertain" to Schema.boolean("True if handwriting/code is ambiguous, crossed out, or unknown"),
                        "uncertaintyReason" to Schema.string("Why entry is uncertain, or empty string if clear"),
                        "sourceCellHint" to Schema.string("Location in document such as Row 2, Col 14 or Page 1 Cell B6"),
                        "sourceRowIndex" to Schema.integer("1-based row number in the roster grid"),
                        "sourceColIndex" to Schema.integer("1-based column number in the roster grid"),
                        "notes" to Schema.string("Any correction, strike-through, or annotation noted")
                    ),
                    optionalProperties = listOf("employeeCode", "uncertaintyReason", "notes")
                ),
                description = "Extracted duty assignments; NEVER invent missing shifts or guess illegible codes"
            )
        ),
        optionalProperties = listOf("summaryNotes", "periodDetectionReason")
    )

    private val gateway: RosterExtractionGateway = customGateway ?: FirebaseAiRosterGateway(rosterSchema)

    suspend fun loadDocumentForPreview(
        contentResolver: ContentResolver,
        uri: Uri,
        imageMaxDimension: Int = 2048,
        onStageChange: (ScannerStage) -> Unit = {},
    ): LoadedRosterDocument = withContext(Dispatchers.IO) {
        onStageChange(ScannerStage.PREPARING_DOCUMENT)
        val fileName = queryDisplayName(contentResolver, uri) ?: uri.lastPathSegment ?: "roster_document"
        val mimeType = contentResolver.getType(uri) ?: inferMimeFromName(fileName)

        when {
            fileName.endsWith(".xls", ignoreCase = true) && !fileName.endsWith(".xlsx", ignoreCase = true) -> {
                throw IllegalStateException("Legacy binary .xls files are not supported. Please save as .xlsx, .csv, PDF, or take a clear photo of the sheet.")
            }
            mimeType.startsWith("image/") ||
                fileName.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "webp", "heic", "heif") -> {
                val bmp = decodeScaledBitmap(contentResolver, uri, maxDim = imageMaxDimension)
                    ?: throw IllegalStateException("Could not decode the selected image.")
                LoadedRosterDocument(fileName, mimeType, listOf(bmp), null)
            }
            mimeType == "application/pdf" || fileName.endsWith(".pdf", ignoreCase = true) -> {
                val pages = renderPdfPages(contentResolver, uri, maxPages = 12)
                if (pages.isEmpty()) throw IllegalStateException("PDF contained no readable pages.")
                LoadedRosterDocument(fileName, "application/pdf", pages, null)
            }
            fileName.endsWith(".xlsx", ignoreCase = true) || mimeType.contains("spreadsheetml") -> {
                val (grid, names) = parseXlsxToGridText(contentResolver, uri)
                LoadedRosterDocument(fileName, mimeType, emptyList(), grid, names)
            }
            else -> {
                val text = readCsvOrTextGrid(contentResolver, uri)
                LoadedRosterDocument(fileName, mimeType, emptyList(), text)
            }
        }
    }

    suspend fun extractRosterWithGemini(
        document: LoadedRosterDocument,
        departmentName: String,
        targetMonthKey: String,
        dictionary: List<ShiftDictionaryItem>,
        staffList: List<StaffDirectoryMember>,
        currentUserProfile: UserProfile,
        onStageChange: (ScannerStage) -> Unit = {}
    ): ExtractedRosterDraft = withContext(Dispatchers.IO) {
        val activeShifts = dictionary.filter { it.active }
        val allowedCodes = (activeShifts.map { it.code } + ShiftType.entries.map { it.shortCode })
            .mapTo(hashSetOf()) { it.trim().uppercase() }
        val dictBlock = activeShifts.joinToString("\n") {
            "- Code '${it.code}' => ${it.category} (${it.label}), ${it.startTime}-${it.endTime} (${it.durationHours}h)"
        }
        val staffBlock = if (currentUserProfile.operatingModeEnum == OperatingMode.PERSONAL) {
            "- Self: ${currentUserProfile.fullName.ifBlank { currentUserProfile.displayName }} (Employee Code: ${currentUserProfile.employeeCode})"
        } else {
            staffList.filter { it.active }.joinToString("\n") {
                "- ${it.displayName} (ID: ${it.employeeCode}, Dept: ${it.departmentName})"
            }
        }

        val basePrompt = buildString {
            appendLine("You are a clinical nursing roster interpreter for NurseFlow.")
            appendLine("Department: ${departmentName.ifBlank { "Personal Roster" }} | Target Month: $targetMonthKey")
            appendLine()
            appendLine("SHIFT & LEAVE CODE DICTIONARY (Authoritative):")
            appendLine(dictBlock.ifBlank { "Standard: M=MORNING (07:00-13:00), E=EVENING (13:00-19:00), N=NIGHT (19:00-07:00), FD=FULL_DAY (07:00-19:00), AL=ANNUAL_LEAVE, CL=CASUAL_LEAVE, SL=SICK_LEAVE, LL=LIEU_LEAVE, PH=PUBLIC_HOLIDAY, OFF=DAY_OFF." })
            appendLine()
            appendLine("RELEVANT STAFF IDENTITY:")
            appendLine(staffBlock.ifBlank { "No directory entries." })
            appendLine()
            appendLine("STRICT EXTRACTION & ROSTER PERIOD RULES:")
            appendLine("1. DO NOT assume the roster starts on day 1 of a calendar month. Many hospitals use 21st-20th, 26th-25th, 15th-14th, or custom cycles.")
            appendLine("2. Inspect headings, first date column, last date column, explicit ranges, and weekday/date alignment to determine exact periodStartDate and periodEndDate (YYYY-MM-DD).")
            appendLine("3. Identify ALL nurse/employee rows visible with their exact nurseName, employeeCode (if visible), sourceRowIndex, and column duties.")
            appendLine("4. If a code is ambiguous, handwritten unclearly, crossed out, or unlisted, set uncertain=true, confidence <= 0.55, and explain in uncertaintyReason.")
            appendLine("5. NEVER invent missing shifts or guess illegible codes.")
            appendLine("6. Always include sourceCellHint, sourceRowIndex, and sourceColIndex.")
        }

        try {
            onStageChange(ScannerStage.SENDING_TO_GEMINI)

            val allEntries = mutableListOf<ExtractedRosterEntry>()
            var lastDraftMeta: ExtractedRosterDraft? = null

            if (document.previewBitmaps.isNotEmpty()) {
                val pageBatches = document.previewBitmaps.chunked(4)
                pageBatches.forEachIndexed { batchIdx, batchBitmaps ->
                    val batchPrompt = buildString {
                        append(basePrompt)
                        if (pageBatches.size > 1) {
                            appendLine()
                            appendLine("DOCUMENT PAGE BATCH ${batchIdx + 1} OF ${pageBatches.size}: Extract all rows from these pages.")
                        }
                    }
                    onStageChange(ScannerStage.DETECTING_STRUCTURE)
                    val images = batchBitmaps.map { downscaleForUpload(it, 1400) }
                    val rawJson = try {
                        gateway.generateStructuredRosterJson(batchPrompt, images)
                    } finally {
                        images.forEachIndexed { index, image -> if (image !== batchBitmaps[index]) image.recycle() }
                    }
                    onStageChange(ScannerStage.IDENTIFYING_EMPLOYEES)
                    val parsed = parseStructuredRosterJson(
                        rawJson = rawJson,
                        document = document,
                        fallbackMonthKey = targetMonthKey,
                        allowedCodes = allowedCodes,
                        staffList = staffList,
                        currentUserProfile = currentUserProfile
                    )
                    lastDraftMeta = parsed
                    allEntries.addAll(parsed.entries)
                }
            } else {
                val tabText = document.tabularGridText.orEmpty()
                val textChunks = tabText.chunked(26_000).ifEmpty { listOf("") }
                textChunks.forEachIndexed { chunkIdx, chunk ->
                    val chunkPrompt = buildString {
                        append(basePrompt)
                        if (textChunks.size > 1) {
                            appendLine("SPREADSHEET CHUNK ${chunkIdx + 1} OF ${textChunks.size}:")
                        } else {
                            appendLine("SPREADSHEET / TABULAR ROSTER DATA:")
                        }
                        appendLine(chunk)
                    }
                    onStageChange(ScannerStage.DETECTING_STRUCTURE)
                    val rawJson = gateway.generateStructuredRosterJson(promptText = chunkPrompt, images = emptyList())
                    onStageChange(ScannerStage.IDENTIFYING_EMPLOYEES)
                    val parsed = parseStructuredRosterJson(
                        rawJson = rawJson,
                        document = document,
                        fallbackMonthKey = targetMonthKey,
                        allowedCodes = allowedCodes,
                        staffList = staffList,
                        currentUserProfile = currentUserProfile
                    )
                    lastDraftMeta = parsed
                    allEntries.addAll(parsed.entries)
                }
            }

            onStageChange(ScannerStage.MAPPING_SHIFT_CODES)
            val meta = lastDraftMeta ?: throw IllegalStateException("No extractable schedule data returned by Gemini.")
            val distinctEntries = allEntries.distinctBy { "${it.nurseName.lowercase()}|${it.date}|${it.shiftCode}|${it.sourceRowIndex}" }
            require(distinctEntries.isNotEmpty()) { "No usable dated roster entries were returned." }
            val employees = buildDetectedEmployeeRows(distinctEntries, currentUserProfile)
            val preselectedRow = employees.firstOrNull { it.matchedSelf }?.rowIndex
                ?: if (employees.size == 1) employees.first().rowIndex else null

            onStageChange(ScannerStage.READY_FOR_REVIEW)
            meta.copy(
                entries = distinctEntries,
                detectedUncertainCount = distinctEntries.count { it.uncertain },
                detectedEmployees = employees,
                selectedEmployeeRowIndex = preselectedRow,
                confirmedByUser = employees.size <= 1 && preselectedRow != null,
                gatewayUsed = gateway.gatewayName
            )
        } catch (e: TimeoutCancellationException) {
            onStageChange(ScannerStage.FAILED)
            Log.w(TAG, "AI roster extraction timed out")
            throw IllegalStateException("AI roster scan timed out. Try cropping to fewer rows or uploading a clearer image.")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onStageChange(ScannerStage.FAILED)
            Log.w(TAG, "AI roster extraction failed")
            throw IllegalStateException("Cloud roster recognition is unavailable. Review the document manually or use SmartScan on-device.")
        }
    }

    private fun parseStructuredRosterJson(
        rawJson: String,
        document: LoadedRosterDocument,
        fallbackMonthKey: String,
        allowedCodes: Set<String>,
        staffList: List<StaffDirectoryMember>,
        currentUserProfile: UserProfile
    ): ExtractedRosterDraft {
        val root = JSONObject(rawJson)
        val title = root.optString("rosterTitle", "").ifBlank { "Scanned Roster (${document.fileName})" }
        val monthKey = root.optString("monthKey", fallbackMonthKey).ifBlank { fallbackMonthKey }
        val summaryNotes = root.optString("summaryNotes", "")
        val arr = root.optJSONArray("entries")
        val entries = mutableListOf<ExtractedRosterEntry>()
        var skipped = 0
        val isPersonal = currentUserProfile.operatingModeEnum == OperatingMode.PERSONAL

        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val nurseName = obj.optString("nurseName", "").trim()
                val empCode = obj.optString("employeeCode", "").trim()
                val day = runCatching { LocalDate.parse(obj.optString("date").trim()) }.getOrNull()
                val code = obj.optString("rawCode").trim()
                val type = ShiftType.entries.firstOrNull { it.name.equals(obj.optString("shiftCategory").trim(), ignoreCase = true) }
                if (day == null || code.uppercase() !in allowedCodes || type == null || nurseName.isBlank()) {
                    skipped++
                    continue
                }
                val matched = if (isPersonal) {
                    val selfMatches = matchesUserIdentity(nurseName, empCode, currentUserProfile)
                    if (selfMatches) {
                        StaffDirectoryMember(
                            staffUid = currentUserProfile.userId,
                            displayName = currentUserProfile.displayName,
                            employeeCode = currentUserProfile.employeeCode
                        )
                    } else null
                } else {
                    val matches = staffList.filter { member ->
                        member.active && if (empCode.isNotBlank()) member.employeeCode.equals(empCode, ignoreCase = true)
                        else member.displayName.equals(nurseName, ignoreCase = true)
                    }
                    matches.singleOrNull()
                }
                val confidence = obj.optDouble("confidence", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0
                val uncertain = obj.optBoolean("uncertain", false) || confidence < 0.75 || (!isPersonal && matched == null)
                val reason = buildString {
                    val r = obj.optString("uncertaintyReason", "").trim()
                    if (r.isNotBlank()) append(r)
                    if (!isPersonal && matched == null) {
                        if (isNotEmpty()) append(" • ")
                        append("Nurse not yet matched in Staff Directory")
                    }
                }
                entries.add(
                    ExtractedRosterEntry(
                        localId = UUID.randomUUID().toString(),
                        nurseName = nurseName.ifBlank { "Row Staff" },
                        matchedNurseId = matched?.staffUid ?: if (isPersonal) currentUserProfile.userId else "",
                        employeeCode = empCode.ifBlank { matched?.employeeCode ?: "" },
                        date = day.toString(),
                        shiftCode = code,
                        shiftType = type,
                        startTime = obj.optString("startTime", type.defaultStart),
                        endTime = obj.optString("endTime", type.defaultEnd),
                        durationHours = obj.optDouble("durationHours", type.defaultHours),
                        confidence = confidence,
                        uncertain = uncertain,
                        uncertaintyReason = reason,
                        sourceCellHint = obj.optString("sourceCellHint", "Row ${i + 1}"),
                        sourceRowIndex = obj.optInt("sourceRowIndex", i + 1),
                        sourceColIndex = obj.optInt("sourceColIndex", 1),
                        notes = obj.optString("notes", "")
                    )
                )
            }
        }

        val minEntryDate = entries.mapNotNull { runCatching { java.time.LocalDate.parse(it.date) }.getOrNull() }.minOrNull()?.toString().orEmpty()
        val maxEntryDate = entries.mapNotNull { runCatching { java.time.LocalDate.parse(it.date) }.getOrNull() }.maxOrNull()?.toString().orEmpty()
        val periodStart = root.optString("periodStartDate", "").trim().ifBlank { minEntryDate.ifBlank { "$monthKey-01" } }
        val periodEnd = root.optString("periodEndDate", "").trim().ifBlank {
            maxEntryDate.ifBlank {
                runCatching { java.time.YearMonth.parse(monthKey).atEndOfMonth().toString() }.getOrDefault("$monthKey-28")
            }
        }
        val periodConfidence = root.optDouble("periodConfidence", 0.85).coerceIn(0.0, 1.0)
        val periodReason = root.optString("periodDetectionReason", "").ifBlank {
            "Detected from roster date columns ($periodStart to $periodEnd)."
        }

        return ExtractedRosterDraft(
            title = title,
            monthKey = monthKey,
            periodStartDate = periodStart,
            periodEndDate = periodEnd,
            periodConfidence = periodConfidence,
            periodDetectionReason = periodReason,
            sourceFileName = document.fileName,
            sourceMimeType = document.mimeType,
            summaryNotes = if (skipped == 0) summaryNotes else listOf(summaryNotes,
                "$skipped incomplete or unrecognized row(s) were excluded. Use the source for manual entry."
            ).filter(String::isNotBlank).joinToString("\n"),
            entries = entries,
            detectedUncertainCount = entries.count { it.uncertain }
        )
    }

    private fun buildDetectedEmployeeRows(
        entries: List<ExtractedRosterEntry>,
        profile: UserProfile
    ): List<DetectedEmployeeRow> {
        return entries.groupBy { it.sourceRowIndex to it.nurseName }
            .map { (key, list) ->
                val sample = list.first()
                DetectedEmployeeRow(
                    nurseName = key.second,
                    employeeCode = sample.employeeCode,
                    rowIndex = key.first,
                    shiftCount = list.size,
                    matchedSelf = matchesUserIdentity(key.second, sample.employeeCode, profile)
                )
            }
            .sortedWith(compareByDescending<DetectedEmployeeRow> { it.matchedSelf }.thenBy { it.rowIndex })
    }

    private fun matchesUserIdentity(
        nurseName: String,
        employeeCode: String,
        profile: UserProfile
    ): Boolean {
        if (profile.employeeCode.isNotBlank() && employeeCode.isNotBlank() &&
            profile.employeeCode.equals(employeeCode, ignoreCase = true)
        ) {
            return true
        }
        val candidates = listOf(profile.fullName, profile.displayName, profile.preferredName)
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
        val target = nurseName.trim().lowercase()
        if (target.isBlank()) return false
        return candidates.any { cand ->
            cand == target || cand.contains(target) || (target.length >= 4 && target.contains(cand))
        }
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun inferMimeFromName(name: String): String = when {
        name.endsWith(".pdf", true) -> "application/pdf"
        name.endsWith(".xlsx", true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        name.endsWith(".csv", true) -> "text/csv"
        name.endsWith(".png", true) -> "image/png"
        else -> "image/jpeg"
    }

    private fun decodeScaledBitmap(resolver: ContentResolver, uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val maxSide = max(boundsOpts.outWidth, boundsOpts.outHeight)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        var sampleSize = 1
        while ((maxSide.toLong() + sampleSize - 1) / sampleSize > maxDim) sampleSize *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }

    private fun downscaleForUpload(bitmap: Bitmap, maxDim: Int): Bitmap {
        val scale = min(1f, maxDim.toFloat() / max(bitmap.width, bitmap.height).toFloat())
        if (scale >= 0.99f) return bitmap
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private suspend fun renderPdfPages(resolver: ContentResolver, uri: Uri, maxPages: Int): List<Bitmap> {
        val result = mutableListOf<Bitmap>()
        val descriptor = resolver.openFileDescriptor(uri, "r") ?: return result
        val renderer = try {
            PdfRenderer(descriptor)
        } catch (error: Exception) {
            descriptor.close()
            throw error
        }
        try {
            renderer.use {
                if (renderer.pageCount > maxPages) {
                    throw RosterDocumentException("This PDF exceeds $maxPages pages. Split it before importing so every page can be reviewed.")
                }
                for (index in 0 until renderer.pageCount) {
                    currentCoroutineContext().ensureActive()
                    renderer.openPage(index).use { page ->
                        val scale = min(2f, 1200f / max(page.width, page.height))
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        result.add(bitmap)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        } catch (error: Exception) {
            result.forEach { it.recycle() }
            throw error
        }
        return result
    }

    private fun readCsvOrTextGrid(resolver: ContentResolver, uri: Uri): String {
        val sb = StringBuilder()
        resolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input)).use { reader ->
                var rowNum = 1
                var line = reader.readLine()
                while (line != null && rowNum <= 250) {
                    sb.append("Row ").append(rowNum).append(": ").append(line).append('\n')
                    rowNum++
                    line = reader.readLine()
                }
            }
        }
        return sb.toString()
    }

    private fun parseXlsxToGridText(resolver: ContentResolver, uri: Uri): Pair<String, List<String>> {
        val sharedStrings = mutableListOf<String>()
        var workbookXml: ByteArray? = null
        var relsXml: ByteArray? = null
        val worksheets = linkedMapOf<String, ByteArray>()

        resolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var expandedBytes = 0
                var entries = 0
                val buffer = ByteArray(8192)
                var entry = zip.nextEntry
                while (entry != null) {
                    require(++entries <= 1024) { "Workbook contains too many entries." }
                    val name = entry.name
                    val keep = name in setOf("xl/sharedStrings.xml", "xl/workbook.xml", "xl/_rels/workbook.xml.rels") ||
                        name.startsWith("xl/worksheets/") && name.endsWith(".xml")
                    val output = if (keep) java.io.ByteArrayOutputStream() else null
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        expandedBytes += count
                        require(expandedBytes <= 16 * 1024 * 1024) { "Workbook is too large to open safely." }
                        output?.write(buffer, 0, count)
                    }
                    val bytes = output?.toByteArray()
                    if (bytes != null) when (name) {
                        "xl/sharedStrings.xml" -> sharedStrings.addAll(parseSharedStrings(bytes))
                        "xl/workbook.xml" -> workbookXml = bytes
                        "xl/_rels/workbook.xml.rels" -> relsXml = bytes
                        else -> worksheets[name] = bytes
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        if (worksheets.isEmpty()) {
            return "Empty Excel workbook (no worksheets found)." to emptyList()
        }

        val relMap = relsXml?.let { parseWorkbookRels(it) }.orEmpty()
        val orderedSheets = workbookXml?.let { parseWorkbookSheetOrder(it, relMap) }.orEmpty()

        val sb = StringBuilder()
        val sheetNames = mutableListOf<String>()
        if (orderedSheets.isNotEmpty()) {
            orderedSheets.forEach { (sheetName, targetPath) ->
                val relativePath = targetPath.trimStart('/')
                val fullPath = if (relativePath.startsWith("xl/")) relativePath else "xl/$relativePath"
                val bytes = worksheets[fullPath] ?: worksheets.entries.firstOrNull { it.key.endsWith(targetPath.substringAfterLast('/')) }?.value
                if (bytes != null) {
                    sheetNames.add(sheetName)
                    sb.append("=== SHEET: ").append(sheetName).append(" ===\n")
                    sb.append(parseWorksheetXml(bytes, sharedStrings)).append('\n')
                }
            }
        } else {
            worksheets.entries.sortedBy { it.key }.forEach { (path, bytes) ->
                val shortName = path.substringAfterLast('/').removeSuffix(".xml")
                sheetNames.add(shortName)
                sb.append("=== SHEET: ").append(shortName).append(" ===\n")
                sb.append(parseWorksheetXml(bytes, sharedStrings)).append('\n')
            }
        }
        return sb.toString() to sheetNames
    }

    private fun parseWorkbookRels(xmlBytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setInput(xmlBytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    map[id] = target
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseWorkbookSheetOrder(xmlBytes: ByteArray, relMap: Map<String, String>): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val parser = Xml.newPullParser()
        parser.setInput(xmlBytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val name = parser.getAttributeValue(null, "name") ?: "Sheet"
                val relId = parser.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                    ?: parser.getAttributeValue(null, "r:id")
                val target = relId?.let { relMap[it] } ?: "worksheets/sheet${list.size + 1}.xml"
                list.add(name to target)
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(xmlBytes.inputStream(), "UTF-8")
        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.clear()
                    }
                }
                XmlPullParser.TEXT -> if (inSi) current.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): String {
        val parser = Xml.newPullParser()
        parser.setInput(xmlBytes.inputStream(), "UTF-8")
        val sb = StringBuilder()
        var currentRow = ""
        var currentCellRef = ""
        var currentCellType = ""
        var inValue = false
        val rowCells = mutableListOf<String>()
        val valBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        currentRow = parser.getAttributeValue(null, "r") ?: ""
                        rowCells.clear()
                    }
                    "c" -> {
                        currentCellRef = parser.getAttributeValue(null, "r") ?: ""
                        currentCellType = parser.getAttributeValue(null, "t") ?: ""
                    }
                    "v", "t" -> {
                        inValue = true
                        valBuilder.clear()
                    }
                }
                XmlPullParser.TEXT -> if (inValue) valBuilder.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> {
                        inValue = false
                        val raw = valBuilder.toString()
                        val resolved = if (currentCellType == "s") {
                            raw.toIntOrNull()?.let { idx -> sharedStrings.getOrNull(idx) } ?: raw
                        } else {
                            raw
                        }
                        if (resolved.isNotBlank()) {
                            rowCells.add("$currentCellRef=${resolved.replace('\n', ' ').replace('\r', ' ')}")
                        }
                    }
                    "row" -> {
                        if (rowCells.isNotEmpty()) {
                            sb.append("Row ").append(currentRow).append(": ")
                                .append(rowCells.joinToString(" | ")).append('\n')
                        }
                    }
                }
            }
            event = parser.next()
        }
        return sb.toString().ifBlank { "No cells parsed from Excel sheet." }
    }

    private companion object {
        const val TAG = "RosterAiScanner"
    }
}
