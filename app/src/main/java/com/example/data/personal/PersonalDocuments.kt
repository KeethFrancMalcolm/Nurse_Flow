package com.example.data.personal

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.domain.personal.*
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlinx.serialization.Serializable
import org.json.JSONObject

@Serializable
private data class Backup(
    val version: Int,
    val owner: String,
    val records: List<PersonalRecord>,
    val scheduledMinutes: Long,
    val overtimeMinutes: Long,
)

@Serializable
private data class Envelope(val payload: String, val sha256: String)

internal data class ImportPreview(val records: List<PersonalRecord>, val skipped: Int = 0) {
    val dutyMinutes get() = unionMinutes(records.filterIsInstance<Duty>().flatMap(Duty::intervals))
}

private fun checksum(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") {
        (it.toInt() and 255).toString(16).padStart(2, '0')
    }

internal fun backupText(owner: String, records: List<PersonalRecord>): String {
    val data = records.filterNot { it is PaintDraft }
    val payload = personalJson.encodeToString(Backup(
        1, owner, data, unionMinutes(data.filterIsInstance<Duty>().flatMap(Duty::intervals)),
        data.filterIsInstance<Overtime>().sumOf { it.minutes },
    ))
    return personalJson.encodeToString(Envelope(payload, checksum(payload)))
}

internal fun readBackup(text: String): ImportPreview {
    val root = JSONObject(text)
    if (root.has("backupFormatVersion")) return readLegacyBackup(root)
    val envelope = personalJson.decodeFromString<Envelope>(text)
    require(checksum(envelope.payload) == envelope.sha256) { "Backup checksum mismatch." }
    val data = personalJson.decodeFromString<Backup>(envelope.payload)
    require(data.version == 1 && data.owner.isNotBlank())
    data.records.forEach { it.validate() }
    require(data.records.none { it is PaintDraft } && data.records.distinctBy { it.key }.size == data.records.size)
    val preview = ImportPreview(data.records)
    require(preview.dutyMinutes == data.scheduledMinutes &&
        data.records.filterIsInstance<Overtime>().sumOf { it.minutes } == data.overtimeMinutes)
    return preview
}

private fun readLegacyBackup(root: JSONObject): ImportPreview {
    require(root.getInt("backupFormatVersion") == 2)
    val profile = root.getJSONObject("profile")
    val sourceOwner = profile.getString("userId")
    require(sourceOwner.isNotBlank() && profile.optString("operatingMode") == "PERSONAL")
    val accepted = linkedMapOf<String, PersonalRecord>()
    val rows = root.getJSONArray("duties")
    var skipped = (root.optJSONArray("overtime")?.length() ?: 0) +
        (root.optJSONArray("customLeaves")?.length() ?: 0) + root.optInt("leaveRequestsCount")
    for (index in 0 until rows.length()) {
        val row = rows.getJSONObject(index)
        val record = runCatching {
            val roster = row.getString("rosterId")
            require(roster.startsWith("personal_quick_") || roster.startsWith("personal_paint_"))
            require(!row.optBoolean("deleted") && row.optString("nurseId", sourceOwner) == sourceOwner)
            val id = row.getString("id")
            require(id.isNotBlank())
            val date = row.getString("date")
            val code = row.getString("shiftCode")
            val off = code == "OFF" && row.optString("dayStatus") == "OFF"
            val shifts = if (off) emptyList() else {
                require(row.optString("dayStatus", "WORKING") == "WORKING" &&
                    (row.optJSONArray("combinedShiftCodes")?.length() ?: 0) <= 1)
                val color = defaultShifts.find { it.code == code }?.color ?: "C9B8E8"
                listOf(Shift(code, code, row.getString("startTime"), row.getString("endTime"), color))
            }
            val sourceId = checksum("$sourceOwner:$id")
            val originalCode = row.optString("originalShiftCode")
            val history = if (originalCode.isNotBlank() && originalCode != code && originalCode != "OFF") {
                val original = Shift(originalCode, originalCode, row.getString("originalStartTime"), row.getString("originalEndTime"), "C9B8E8")
                listOf(DutyRevision(listOf(original), DutyKind.SCHEDULED, "", root.optLong("exportedAtMillis")))
            } else emptyList()
            Duty(date, shifts, if (off) DutyKind.OFF else DutyKind.SCHEDULED, row.optString("notes"),
                history = history, sourceId = sourceId).also {
                it.validate()
                require(abs(unionMinutes(it.intervals()) - row.getDouble("durationHours") * 60) <= 1)
            }
        }.getOrNull()
        if (record == null || accepted.putIfAbsent(record.key, record) != null) skipped++
    }
    return ImportPreview(accepted.values.toList(), skipped)
}

internal fun readRosterCsv(text: String, shifts: List<Shift>): ImportPreview {
    val lines = text.trimStart('\uFEFF').lineSequence().filter { it.isNotBlank() }.iterator()
    require(lines.hasNext() && lines.next().trim().equals("date,shift", true)) { "Expected header date,shift." }
    var skipped = 0
    val records = linkedMapOf<String, Duty>()
    for (line in lines) {
        val duty = runCatching {
            val parts = line.split(',').map { it.trim().trim('"') }
            require(parts.size == 2)
            val date = LocalDate.parse(parts[0]).toString()
            val code = parts[1].uppercase(Locale.ROOT)
            val record = if (code == "OFF") Duty(date, emptyList(), DutyKind.OFF) else
                Duty(date, code.split('+').map { token -> shifts.first { it.code == token.trim() } })
            record.also { it.validate() }
        }.getOrNull()
        if (duty == null || records.putIfAbsent(duty.key, duty) != null) skipped++
    }
    return ImportPreview(records.values.toList(), skipped)
}

internal fun InputStream.readPersonalDocument(): String {
    val limit = 8 * 1024 * 1024
    return bufferedReader().use { reader ->
        val text = StringBuilder()
        val chunk = CharArray(8192)
        while (true) {
            val count = reader.read(chunk)
            if (count == -1) break
            require(text.length + count <= limit) { "File exceeds import limit." }
            text.append(chunk, 0, count)
        }
        text.toString()
    }
}

@Serializable
internal data class ReportRow(val type: String, val date: String, val label: String, val minutes: Long? = null)

@Serializable
internal data class PersonalReport(
    val period: String, val scheduled: Long, val actual: Long, val overtime: Long, val rows: List<ReportRow>,
)

internal fun monthlyReport(records: List<PersonalRecord>, days: List<LocalDate>): PersonalReport {
    val first = days.first().toString()
    val last = days.last().toString()
    val duties = records.filterIsInstance<Duty>()
    val overtime = records.filterIsInstance<Overtime>()
    val rows = duties.mapNotNull { duty ->
        val minutes = minutesInDays(duty.intervals(), days)
        if (minutes > 0 || duty.date in first..last) ReportRow(duty.kind.name.lowercase(), duty.date, duty.label, minutes) else null
    } + overtime.mapNotNull { entry ->
        val minutes = minutesInDays(listOf(interval(entry.date, entry.start, entry.end)), days)
        if (minutes > 0) ReportRow("overtime", entry.date, entry.department, minutes) else null
    } + records.filterIsInstance<Leave>().filter { it.firstDay <= last && it.lastDay >= first }
        .map { ReportRow("leave", it.firstDay, "${it.category} through ${it.lastDay}") } +
        records.filterIsInstance<Holiday>().filter { it.date in first..last }
            .map { ReportRow("public holiday", it.date, it.name) }
    return PersonalReport(
        "$first to $last", minutesInDays(duties.flatMap(Duty::intervals), days),
        duties.filter { it.date in first..last }.sumOf { it.actualMinutes ?: 0 },
        minutesInDays(overtime.map { interval(it.date, it.start, it.end) }, days),
        rows.sortedBy { it.date },
    )
}

internal fun reportCsv(report: PersonalReport): String = buildString {
    fun cell(value: String): String {
        val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        return "\"${safe.replace("\"", "\"\"")}\""
    }
    appendLine("Type,Date,Description,Minutes")
    appendLine("Scheduled total,,${cell(report.period)},${report.scheduled}")
    appendLine("Actual recorded total,,${cell(report.period)},${report.actual}")
    appendLine("Personal overtime total,,${cell(report.period)},${report.overtime}")
    report.rows.forEach { appendLine(listOf(it.type, it.date, it.label, it.minutes?.toString().orEmpty()).joinToString(",") { value -> cell(value) }) }
}

internal fun writeReportPdf(report: PersonalReport, output: OutputStream) {
    val document = PdfDocument()
    try {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val lists = report.rows.chunked(29).ifEmpty { listOf(emptyList()) }
        lists.forEachIndexed { index, rows ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
            paint.textSize = 25f
            page.canvas.drawText("NurseFlow \u00b7 Monthly report", 40f, 58f, paint)
            paint.textSize = 12f
            page.canvas.drawText(report.period, 40f, 83f, paint)
            page.canvas.drawText("Scheduled ${report.scheduled} min   Actual ${report.actual} min   Overtime ${report.overtime} min", 40f, 107f, paint)
            rows.forEachIndexed { line, row ->
                val summary = "${row.date}    ${row.type}    ${row.label.replace('\n', ' ')}"
                val length = paint.breakText(summary, true, 460f, null)
                page.canvas.drawText(summary.take(length), 40f, 144f + line * 22, paint)
                row.minutes?.let { page.canvas.drawText(it.toString(), 510f, 144f + line * 22, paint) }
            }
            document.finishPage(page)
        }
        document.writeTo(output)
    } finally {
        document.close()
    }
}

/** Converts only worksheets whose first two columns explicitly identify date and shift. */
internal fun readWorksheetGrid(grid: String, shifts: List<Shift>): ImportPreview {
    val row = Regex("^Row (\\d+): A\\1=([^|]+) \\| B\\1=([^|]+)(?: \\| .*)?$")
    var recognized = false
    var inRoster = false
    val csv = buildString {
        appendLine("date,shift")
        for (line in grid.lineSequence()) {
            if (line.startsWith("=== SHEET:")) inRoster = false
            val cells = row.matchEntire(line) ?: continue
            val date = cells.groupValues[2].trim()
            val shift = cells.groupValues[3].trim()
            if (date.equals("date", ignoreCase = true) && shift.equals("shift", ignoreCase = true)) {
                recognized = true
                inRoster = true
            } else if (inRoster) {
                val isoDate = date.toLongOrNull()?.takeIf { it in 61..100000 }?.let {
                    LocalDate.of(1899, 12, 30).plusDays(it).toString()
                } ?: date
                appendLine("$isoDate,$shift")
            }
        }
    }
    require(recognized) { "Expected date and shift columns in the workbook." }
    return readRosterCsv(csv, shifts)
}
