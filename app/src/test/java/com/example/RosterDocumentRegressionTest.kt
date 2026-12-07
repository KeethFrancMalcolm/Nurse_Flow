package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.ai.LoadedRosterDocument
import com.example.ai.RosterAiScannerService
import com.example.ai.RosterExtractionGateway
import com.example.data.personal.photoFile
import com.example.data.personal.readPhoto
import com.example.data.personal.storePhoto
import com.example.domain.personal.rosterDays
import com.example.domain.scan.ScanOrientation
import com.example.domain.scan.interpretRosterTables
import com.example.domain.scan.readRosterWorksheets
import com.example.model.ScannerStage
import com.example.model.UserProfile
import java.io.File
import java.io.IOException
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class RosterDocumentRegressionTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun xlsxLoadsActualZipWithSharedStringsAndAbsoluteWorksheetTargets() = runBlocking {
        val file = File(context.cacheDir, "test-roster.xlsx")
        val workbook = """
          <workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
            <sheets><sheet name="First" r:id="rId1"/><sheet name="Second" r:id="rId2"/></sheets>
          </workbook>
        """.trimIndent()
        val relationships = """<Relationships>
          <Relationship Id="rId1" Target="/xl/worksheets/sheet2.xml"/>
          <Relationship Id="rId2" Target="worksheets/sheet1.xml"/>
        </Relationships>"""
        fun worksheet(index: Int, duty: String) = """<worksheet><sheetData>
          <row r="1"><c r="B1"><v>31</v></c><c r="C1"><v>1</v></c></row>
          <row r="2"><c r="A2" t="s"><v>$index</v></c><c r="B2" t="inlineStr"><is><t>$duty</t></is></c></row>
        </sheetData></worksheet>"""
        val entries = mapOf(
            "xl/workbook.xml" to workbook,
            "xl/_rels/workbook.xml.rels" to relationships,
            "xl/sharedStrings.xml" to "<sst><si><t>Employee 1</t></si><si><t>Employee 2</t></si></sst>",
            "xl/worksheets/sheet1.xml" to worksheet(0, "N"),
            "xl/worksheets/sheet2.xml" to worksheet(1, "M+E"),
        )
        try {
            ZipOutputStream(file.outputStream()).use { output ->
                entries.forEach { (name, content) ->
                    output.putNextEntry(ZipEntry(name))
                    output.write(content.toByteArray())
                    output.closeEntry()
                }
            }
            val document = RosterAiScannerService().loadDocumentForPreview(context.contentResolver, Uri.fromFile(file))
            assertEquals(listOf("First", "Second"), document.sheetNames)
            val rows = interpretRosterTables(
                readRosterWorksheets(requireNotNull(document.tabularGridText)),
                rosterDays(YearMonth.of(2027, 1), 21), ScanOrientation.HORIZONTAL,
            )
            assertEquals(listOf("First · Employee 2", "Second · Employee 1"), rows.map { it.label })
            assertEquals(listOf("M+E", "N"), rows.map { it.cells.first().raw })
            assertTrue(rows.all { it.cells.last().raw.isEmpty() })
        } finally {
            file.delete()
        }
    }

    @Test
    fun cloudRecognitionFailureUsesManualFallbackMessageWithoutProviderDetails() = runBlocking {
        val gateway = object : RosterExtractionGateway {
            override val gatewayName = "Synthetic failing provider"
            override suspend fun generateStructuredRosterJson(promptText: String, images: List<Bitmap>): String {
                throw IOException("private provider failure detail")
            }
        }
        val stages = mutableListOf<ScannerStage>()
        val result = runCatching {
            RosterAiScannerService(gateway).extractRosterWithGemini(
                LoadedRosterDocument("fixture.csv", "text/csv", emptyList(), "date,shift\n2027-01-01,M"),
                "", "2027-01", emptyList(), emptyList(), UserProfile(),
            ) { stages.add(it) }
        }
        assertEquals(ScannerStage.FAILED, stages.last())
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("SmartScan on-device"))
        assertFalse(result.exceptionOrNull()?.message.orEmpty().contains("private provider"))
    }

    @Test
    fun cloudReviewExcludesMissingDatesAndUnrecognizedCodes() = runBlocking {
        val gateway = object : RosterExtractionGateway {
            override val gatewayName = "Synthetic provider"
            override suspend fun generateStructuredRosterJson(promptText: String, images: List<Bitmap>) =
                """{"entries":[
                  {"nurseName":"Nurse A","date":"2027-01-01","rawCode":"N","shiftCategory":"NIGHT","confidence":0.98},
                  {"nurseName":"Nurse A","date":"2027-01-02","rawCode":"??","shiftCategory":"MORNING","confidence":0.98},
                  {"nurseName":"Nurse A","date":"2027-02-30","rawCode":"E","shiftCategory":"EVENING","confidence":0.98},
                  {"nurseName":"Nurse A","rawCode":"M","shiftCategory":"MORNING","confidence":0.98}
                ]}"""
        }
        val draft = RosterAiScannerService(gateway).extractRosterWithGemini(
            LoadedRosterDocument("fixture.csv", "text/csv", emptyList(), "date,shift"),
            "", "2027-01", emptyList(), emptyList(), UserProfile(),
        )
        assertEquals(listOf("N"), draft.entries.map { it.shiftCode })
        assertEquals("2027-01-01", draft.entries.single().date)
        assertTrue(draft.summaryNotes.contains("3 incomplete or unrecognized row(s)"))
    }

    @Test
    fun profilePhotoRoundTripsFromInstallPrivateStorage() = runBlocking {
        val owner = "part3-test-owner"
        val file = photoFile(context, owner)
        val input = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        try {
            storePhoto(context, owner, input)
            assertEquals(context.noBackupFilesDir, file.parentFile)
            assertFalse(photoFile(context, "different-test-owner").exists())
            val restored = readPhoto(context, Uri.fromFile(file))
            try {
                assertEquals(32, restored.width)
                assertEquals(24, restored.height)
            } finally {
                restored.recycle()
            }
        } finally {
            input.recycle()
            file.delete()
        }
    }
}
