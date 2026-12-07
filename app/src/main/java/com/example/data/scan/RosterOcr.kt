package com.example.data.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import com.example.domain.scan.ScanToken
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal suspend fun recognizeRosterPage(bitmap: Bitmap): List<ScanToken> {
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    return try {
        recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().textBlocks.flatMap { block ->
            block.lines.flatMap { line -> line.elements.mapNotNull { element ->
                val rect = element.boundingBox ?: return@mapNotNull null
                ScanToken(element.text, rect.exactCenterX(), rect.exactCenterY(), rect.width().toFloat(), rect.height().toFloat(), element.confidence)
            } }
        }
    } finally { recognizer.close() }
}

internal val fullPage = listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)

internal suspend fun prepareRosterPage(
    bitmap: Bitmap, rotation: Int, contrast: Boolean, corners: List<Float>,
): Bitmap = withContext(Dispatchers.Default) {
    val width = bitmap.width
    val height = bitmap.height
    val polygon = FloatArray(8) { i -> corners[i] * if (i % 2 == 0) width else height }
    // A self-intersecting crop or near-zero area makes recognition unreliable.
    val turns = (0..3).map { i ->
        val a = 2 * i
        val b = 2 * ((i + 1) % 4)
        val c = 2 * ((i + 2) % 4)
        (polygon[b] - polygon[a]) * (polygon[c + 1] - polygon[b + 1]) -
            (polygon[b + 1] - polygon[a + 1]) * (polygon[c] - polygon[b])
    }
    require(turns.all { it > width * height * .01f }) { "Invalid crop corners" }
    val matrix = Matrix()
    val ok = matrix.setPolyToPoly(polygon, 0, floatArrayOf(0f, 0f, width.toFloat(), 0f,
        width.toFloat(), height.toFloat(), 0f, height.toFloat()), 0, 4)
    require(ok) { "Invalid crop corners" }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    if (contrast) {
        val grey = ColorMatrix().apply { setSaturation(0f) }
        grey.postConcat(ColorMatrix(floatArrayOf(
            1.35f, 0f, 0f, 0f, -44f, 0f, 1.35f, 0f, 0f, -44f,
            0f, 0f, 1.35f, 0f, -44f, 0f, 0f, 0f, 1f, 0f,
        )))
        paint.colorFilter = ColorMatrixColorFilter(grey)
    }
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    var processed: Bitmap? = null
    try {
        Canvas(out).drawBitmap(bitmap, matrix, paint)
        processed = if (rotation == 0) out else Bitmap.createBitmap(out, 0, 0, width, height,
            Matrix().apply { postRotate(rotation.toFloat()) }, true)
        processed
    } finally {
        if (processed !== out) out.recycle()
    }
}
