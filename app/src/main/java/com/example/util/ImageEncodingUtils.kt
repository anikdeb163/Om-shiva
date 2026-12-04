package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageEncodingUtils {

    suspend fun encodeUriToCompressedDataUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 720,
        maxDataUriLength: Int = 240_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: throw IllegalArgumentException("Unable to read selected image")

            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) {
                throw IllegalArgumentException("Invalid image file")
            }

            var inSampleSize = 1
            while ((srcW / inSampleSize) > maxDimensionPx * 2 || (srcH / inSampleSize) > maxDimensionPx * 2) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalArgumentException("Unable to decode image")

            val scaled = scaleDownIfNeeded(decoded, maxDimensionPx)
            if (scaled !== decoded) {
                decoded.recycle()
            }

            var dataUri = ""
            try {
                val qualities = intArrayOf(80, 68, 56, 44, 34)
                for (q in qualities) {
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, q, baos)
                    val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    val candidate = "data:image/jpeg;base64,$encoded"
                    dataUri = candidate
                    if (candidate.length <= maxDataUriLength) {
                        break
                    }
                }
                if (dataUri.length > maxDataUriLength) {
                    val smaller = scaleDownIfNeeded(scaled, (maxDimensionPx * 0.65f).roundToInt())
                    try {
                        val baos = ByteArrayOutputStream()
                        smaller.compress(Bitmap.CompressFormat.JPEG, 40, baos)
                        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                        dataUri = "data:image/jpeg;base64,$encoded"
                    } finally {
                        if (smaller !== scaled) smaller.recycle()
                    }
                }
            } finally {
                scaled.recycle()
            }

            require(dataUri.length <= 340_000) {
                "Image is too large after compression. Please pick a smaller image."
            }
            dataUri
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDimensionPx: Int): Bitmap {
        val maxSide = max(src.width, src.height)
        if (maxSide <= maxDimensionPx) return src
        val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = max(1, (src.width * ratio).roundToInt())
        val targetH = max(1, (src.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    fun decodeDataUriBitmap(dataUri: String): ImageBitmap? {
        return runCatching {
            val commaIdx = dataUri.indexOf(',')
            val b64 = if (commaIdx >= 0) dataUri.substring(commaIdx + 1) else dataUri
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    fun saveBackupJsonFile(context: Context, jsonContent: String, fileName: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(dir, safeName)
        FileOutputStream(outFile).use { fos ->
            fos.write(jsonContent.toByteArray(Charsets.UTF_8))
        }
        return outFile
    }

    fun shareJsonFile(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Om Shiva Backup JSON"))
    }
}
