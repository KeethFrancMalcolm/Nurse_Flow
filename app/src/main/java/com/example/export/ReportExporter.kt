package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.model.DutyEntry
import com.example.model.DutyStatistics
import com.example.model.OvertimeRecord
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    fun exportPdfReport(
        context: Context,
        title: String,
        subtitle: String,
        stats: DutyStatistics,
        duties: List<DutyEntry>,
        overtime: List<OvertimeRecord>
    ): Result<Intent> = runCatching {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, "NurseFlow_Report_${System.currentTimeMillis()}.pdf")

        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val headerPaint = Paint().apply {
            color = Color.rgb(91, 71, 148)
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        val sectionPaint = Paint().apply {
            color = Color.rgb(30, 122, 117)
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint().apply {
            color = Color.BLACK
            textSize = 10f
        }

        var y = 50f
        canvas.drawText("NurseFlow • $title", 40f, y, headerPaint)
        y += 20f
        canvas.drawText(subtitle, 40f, y, subPaint)
        y += 28f

        canvas.drawText("Duty & Overtime Summary", 40f, y, sectionPaint)
        y += 18f
        val summaryLines = listOf(
            "Morning: ${stats.morningCount}   Evening: ${stats.eveningCount}   Night: ${stats.nightCount}   Full-Day: ${stats.fullDayCount}",
            "Public Holiday: ${stats.publicHolidayCount}   Day Off: ${stats.dayOffCount}   Leave: ${stats.leaveCount}   Changed: ${stats.changedDutyCount}",
            "Total Scheduled Hours: ${"%.1f".format(stats.totalWorkingHours)}h   Approved Overtime: ${"%.1f".format(stats.approvedOvertimeHours)}h"
        )
        summaryLines.forEach { line ->
            canvas.drawText(line, 40f, y, bodyPaint)
            y += 16f
        }

        y += 14f
        canvas.drawText("Duty Roster Records (${duties.size})", 40f, y, sectionPaint)
        y += 18f

        duties.sortedBy { it.date }.forEach { entry ->
            if (y > pageHeight - 60) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 50f
            }
            val row = "${entry.date} | ${entry.nurseName.take(18)} | ${entry.shiftTypeEnum.displayLabel} (${entry.startTime}-${entry.endTime}) | ${entry.departmentName} | ${entry.confirmationStatus}"
            canvas.drawText(row, 40f, y, bodyPaint)
            y += 14f
        }

        if (overtime.isNotEmpty()) {
            y += 14f
            if (y > pageHeight - 80) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 50f
            }
            canvas.drawText("Overtime Records (${overtime.size})", 40f, y, sectionPaint)
            y += 18f
            overtime.sortedBy { it.date }.forEach { ot ->
                if (y > pageHeight - 60) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 50f
                }
                val row = "${ot.date} | ${ot.nurseName.take(18)} | ${ot.startTime}-${ot.endTime} (${ot.durationHours}h) | ${ot.statusEnum.label}"
                canvas.drawText(row, 40f, y, bodyPaint)
                y += 14f
            }
        }

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()

        buildShareIntent(context, file, "application/pdf", title)
    }

    fun exportExcelCsvReport(
        context: Context,
        title: String,
        duties: List<DutyEntry>,
        overtime: List<OvertimeRecord>
    ): Result<Intent> = runCatching {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, "NurseFlow_Excel_Report_${System.currentTimeMillis()}.csv")

        val csv = buildString {
            appendLine("Section,Date,Nurse,Department,Shift/Type,Start,End,Hours,Status,Original Reference,Notes")
            duties.sortedBy { it.date }.forEach { d ->
                appendLine(
                    listOf(
                        "DUTY", d.date, d.nurseName, d.departmentName,
                        d.shiftTypeEnum.displayLabel, d.startTime, d.endTime,
                        d.durationHours.toString(), d.confirmationStatus,
                        d.originalRosterRef, d.notes
                    ).joinToString(",") { escapeCsv(it) }
                )
            }
            overtime.sortedBy { it.date }.forEach { ot ->
                appendLine(
                    listOf(
                        "OVERTIME", ot.date, ot.nurseName, ot.departmentName,
                        "Overtime", ot.startTime, ot.endTime,
                        ot.durationHours.toString(), ot.statusEnum.label,
                        ot.approvingSupervisorName, ot.reason
                    ).joinToString(",") { escapeCsv(it) }
                )
            }
        }

        file.writeText(csv)
        buildShareIntent(context, file, "text/csv", "$title (Excel CSV)")
    }

    fun exportJsonData(
        context: Context,
        title: String,
        jsonContent: String
    ): Result<Intent> = runCatching {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, "NurseFlow_MyData_${System.currentTimeMillis()}.json")
        file.writeText(jsonContent)
        buildShareIntent(context, file, "application/json", "$title (Personal Data JSON)")
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }

    private fun buildShareIntent(context: Context, file: File, mimeType: String, subject: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Export $subject").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
