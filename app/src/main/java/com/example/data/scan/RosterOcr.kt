package com.example.data.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import com.example.domain.scan.ScanToken
import com.example.domain.scan.ScanCell
import java.time.LocalDate
import kotlin.math.hypot
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    require(corners.size == 8 && corners.all { it.isFinite() && it in 0f..1f })
    val polygon = FloatArray(8) { i -> corners[i] * if (i % 2 == 0) bitmap.width else bitmap.height }
    fun distance(a: Int, b: Int) = hypot(polygon[a] - polygon[b], polygon[a + 1] - polygon[b + 1])
    val width = maxOf(distance(0, 2), distance(6, 4)).toInt().coerceIn(1, bitmap.width)
    val height = maxOf(distance(0, 6), distance(2, 4)).toInt().coerceIn(1, bitmap.height)
    require(width >= 8 && height >= 8) { "Choose a larger crop" }
    // A self-intersecting crop or near-zero area makes recognition unreliable.
    val turns = (0..3).map { i ->
        val a = 2 * i
        val b = 2 * ((i + 1) % 4)
        val c = 2 * ((i + 2) % 4)
        (polygon[b] - polygon[a]) * (polygon[c + 1] - polygon[b + 1]) -
            (polygon[b + 1] - polygon[a + 1]) * (polygon[c] - polygon[b])
    }
    require(turns.all { it > 8f }) { "Invalid crop corners" }
    val matrix = Matrix()
    val ok = matrix.setPolyToPoly(polygon, 0, floatArrayOf(0f, 0f, width.toFloat(), 0f,
        width.toFloat(), height.toFloat(), 0f, height.toFloat()), 0, 4)
    require(ok) { "Invalid crop corners" }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    if (contrast) {
        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            1.24f, 0f, 0f, 0f, -28f, 0f, 1.24f, 0f, 0f, -28f,
            0f, 0f, 1.24f, 0f, -28f, 0f, 0f, 0f, 1f, 0f,
        )))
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


/** The user has aligned the strip to the complete bounding rectangle of one employee's cells. */
internal suspend fun recognizeAlignedCells(bitmap: Bitmap, days: List<LocalDate>, vertical: Boolean): List<ScanCell> =
    withContext(Dispatchers.Default) {
        require(days.size in 1..35)
        val length = if (vertical) bitmap.height else bitmap.width
        require(length / days.size >= 10) { "Zoom into the row or photograph each page separately." }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            days.mapIndexed { index, day ->
                currentCoroutineContext().ensureActive()
                val first = length * index / days.size
                val last = length * (index + 1) / days.size
                val inset = ((last - first) * .05f).toInt()
                val span = last - first - 2 * inset
                val cell = if (vertical) Bitmap.createBitmap(bitmap, 0, first + inset, bitmap.width, span)
                    else Bitmap.createBitmap(bitmap, first + inset, 0, span, bitmap.height)
                val scale = (136f / maxOf(cell.width, cell.height)).coerceIn(1f, 4f)
                val enlarged = if (scale > 1f) Bitmap.createScaledBitmap(
                    cell, (cell.width * scale).toInt(), (cell.height * scale).toInt(), true,
                ) else cell
                try {
                    val parts = withContext(NonCancellable) {
                        recognizer.process(InputImage.fromBitmap(enlarged, 0)).await().textBlocks
                            .flatMap { it.lines }.flatMap { it.elements }
                    }
                    ScanCell(day, parts.joinToString(" ") { it.text }.take(60),
                        uncertain = parts.size != 1 || parts.any { it.confidence < .80f })
                } finally {
                    if (enlarged !== cell) enlarged.recycle()
                    if (cell !== bitmap) cell.recycle()
                }
            }
        } finally { recognizer.close() }
    }
