package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

data class StoredImagePaths(
    val fullPath: String,
    val thumbnailPath: String
)

class ImageStorageManager(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, "images").apply { mkdirs() }

    private val thumbnailsDir: File
        get() = File(context.filesDir, "thumbnails").apply { mkdirs() }

    private val cameraCacheDir: File
        get() = File(context.cacheDir, "camera").apply { mkdirs() }

    fun createCameraCaptureUri(entryId: String): Pair<Uri, File> {
        val tempFile = File(cameraCacheDir, "capture_${entryId}_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return uri to tempFile
    }

    suspend fun importAndCompressUri(
        sourceUri: Uri,
        entryId: String
    ): Result<StoredImagePaths> = withContext(Dispatchers.IO) {
        runCatching {
            val tempCopy = File(cameraCacheDir, "import_${entryId}.tmp")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempCopy).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Cannot open selected image stream")

            try {
                compressFileInternal(tempCopy, entryId)
            } finally {
                tempCopy.delete()
            }
        }
    }

    suspend fun compressCapturedFile(
        capturedFile: File,
        entryId: String
    ): Result<StoredImagePaths> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                compressFileInternal(capturedFile, entryId)
            } finally {
                capturedFile.delete()
            }
        }
    }

    private fun compressFileInternal(sourceFile: File, entryId: String): StoredImagePaths {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid image dimensions" }

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_FULL_DIM, MAX_FULL_DIM)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val rawBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
            ?: error("Failed to decode image")

        val orientedBitmap = applyExifOrientation(rawBitmap, sourceFile.absolutePath)
        if (orientedBitmap !== rawBitmap) {
            rawBitmap.recycle()
        }

        val fullBitmap = scaleDownIfNeeded(orientedBitmap, MAX_FULL_DIM)
        if (fullBitmap !== orientedBitmap) {
            orientedBitmap.recycle()
        }

        val outFullFile = File(imagesDir, "entry_${entryId}.jpg")
        FileOutputStream(outFullFile).use { stream ->
            fullBitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        }

        val thumbBitmap = scaleDownIfNeeded(fullBitmap, MAX_THUMB_DIM)
        val outThumbFile = File(thumbnailsDir, "thumb_${entryId}.jpg")
        FileOutputStream(outThumbFile).use { stream ->
            thumbBitmap.compress(Bitmap.CompressFormat.JPEG, 75, stream)
        }

        if (thumbBitmap !== fullBitmap) {
            thumbBitmap.recycle()
        }
        fullBitmap.recycle()

        return StoredImagePaths(
            fullPath = outFullFile.absolutePath,
            thumbnailPath = outThumbFile.absolutePath
        )
    }

    fun deleteEntryImages(
        localImagePath: String?,
        thumbnailPath: String?,
        extraImagePaths: List<String> = emptyList()
    ) {
        localImagePath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
        thumbnailPath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
        extraImagePaths.forEach { path ->
            runCatching { File(path).takeIf { it.exists() }?.delete() }
        }
    }

    suspend fun deleteAllSavedImages() = withContext(Dispatchers.IO) {
        imagesDir.listFiles()?.forEach { it.delete() }
        thumbnailsDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun calculateSavedStorageBytes(): Long = withContext(Dispatchers.IO) {
        val imagesBytes = imagesDir.listFiles()?.sumOf { it.length() } ?: 0L
        val thumbsBytes = thumbnailsDir.listFiles()?.sumOf { it.length() } ?: 0L
        imagesBytes + thumbsBytes
    }

    suspend fun clearTemporaryCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        cameraCacheDir.listFiles()?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        freed
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val exif = runCatching { ExifInterface(path) }.getOrNull() ?: return bitmap
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    companion object {
        private const val MAX_FULL_DIM = 1440
        private const val MAX_THUMB_DIM = 420
    }
}
