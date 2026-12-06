package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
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
            val decoded = decodeBitmapFromUri(context, uri, maxDimensionPx)
                ?: throw IllegalArgumentException("ছবি পড়া সম্ভব হয়নি, অনুগ্রহ করে অন্য একটি JPG/PNG ছবি বেছে নিন।")

            val scaled = scaleDownIfNeeded(decoded, maxDimensionPx)
            if (scaled !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }

            var dataUri = ""
            try {
                val qualities = intArrayOf(82, 70, 58, 46, 36)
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
                        if (smaller !== scaled && !smaller.isRecycled) smaller.recycle()
                    }
                }
            } finally {
                if (!scaled.isRecycled) scaled.recycle()
            }

            require(dataUri.length <= 340_000) {
                "Image is too large after compression. Please pick a smaller image."
            }
            dataUri
        }
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri, maxDimensionPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decodedModern = runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val maxSide = max(w, h)
                    if (maxSide > maxDimensionPx) {
                        val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            max(1, (w * ratio).roundToInt()),
                            max(1, (h * ratio).roundToInt())
                        )
                    }
                }
            }.getOrNull()
            if (decodedModern != null) return decodedModern
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var inSampleSize = 1
        while ((srcW / inSampleSize) > maxDimensionPx * 2 || (srcH / inSampleSize) > maxDimensionPx * 2) {
            inSampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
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

    fun decodeDataUriAndroidBitmap(dataUri: String): Bitmap? {
        if (dataUri.isBlank()) return null
        return runCatching {
            val commaIdx = dataUri.indexOf(',')
            val b64 = if (commaIdx >= 0) dataUri.substring(commaIdx + 1) else dataUri
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun decodeDataUriBitmap(dataUri: String): ImageBitmap? {
        return decodeDataUriAndroidBitmap(dataUri)?.asImageBitmap()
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
        context.startActivity(Intent.createChooser(intent, "Share Shiva Sangha Backup JSON"))
    }
}
