package com.example.data.scan

import android.content.ContentResolver
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.domain.scan.ScanToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun readPdfRosterText(resolver: ContentResolver, uri: Uri): Map<Int, List<ScanToken>> =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 35) pdfTextPages(resolver, uri) else emptyMap()
    }

@RequiresApi(35)
private fun pdfTextPages(resolver: ContentResolver, uri: Uri): Map<Int, List<ScanToken>> {
    val descriptor = resolver.openFileDescriptor(uri, "r") ?: return emptyMap()
    val renderer = try {
        PdfRenderer(descriptor)
    } catch (error: Exception) {
        descriptor.close()
        throw error
    }
    return renderer.use { pdf ->
        (0 until minOf(pdf.pageCount, 12)).associateWith { index ->
            pdf.openPage(index).use { page ->
                page.textContents.mapNotNull { span ->
                    val bounds = span.bounds.singleOrNull() ?: return@mapNotNull null
                    val text = span.text.trim()
                    if (text.isBlank() || '\n' in text) return@mapNotNull null
                    ScanToken(text, bounds.centerX(), bounds.centerY(), bounds.width(), bounds.height())
                }
            }
        }
    }
}
