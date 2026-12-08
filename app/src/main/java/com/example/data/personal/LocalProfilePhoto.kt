package com.example.data.personal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun photoFile(context: Context, owner: String) =
    File(context.noBackupFilesDir, "personal-photo-$owner.jpg")

internal suspend fun readPhoto(context: Context, uri: Uri, maxDimension: Int = 2048): Bitmap = withContext(Dispatchers.IO) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    requireNotNull(context.contentResolver.openInputStream(uri)).use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDimension) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    requireNotNull(context.contentResolver.openInputStream(uri)).use {
        requireNotNull(BitmapFactory.decodeStream(it, null, options))
    }
}

internal suspend fun storePhoto(context: Context, owner: String, bitmap: Bitmap) = withContext(Dispatchers.IO) {
    val atomic = AtomicFile(photoFile(context, owner))
    val output = atomic.startWrite()
    try {
        require(bitmap.compress(Bitmap.CompressFormat.JPEG, 89, output))
        atomic.finishWrite(output)
    } catch (error: Exception) {
        atomic.failWrite(output)
        throw error
    }
}
