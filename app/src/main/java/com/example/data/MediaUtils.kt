package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class EncodedMedia(
    val dataUriOrBase64: String,
    val mimeType: String,
    val fileName: String,
    val sizeBytes: Long
)

enum class StoryTextStyle(val label: String) {
    CLASSIC("Classic"),
    PILL("Solid Pill"),
    TRANSLUCENT("Glass Box"),
    NEON("Neon")
}

data class StoryTextOverlay(
    val id: String,
    val text: String,
    val colorArgb: Int = android.graphics.Color.WHITE,
    val style: StoryTextStyle = StoryTextStyle.PILL,
    val scale: Float = 1f,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.45f
)

data class StoryStickerOverlay(
    val id: String,
    val content: String,
    val isBadge: Boolean = false,
    val badgeColorArgb: Int = android.graphics.Color.parseColor("#FF2563EB"),
    val scale: Float = 1f,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.55f
)

object MediaUtils {
    private const val TAG = "MediaUtils"

    private fun applyExifOrientation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            bitmap
        }
    }

    suspend fun decodeFullHdBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1920
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalArgumentException("Could not open selected image."))
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)

            var sampleSize = 1
            while (options.outWidth / sampleSize > maxDimension * 2 || options.outHeight / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported image format."))
            val oriented = applyExifOrientation(bytes, decoded)

            val scale = minOf(
                maxDimension.toFloat() / oriented.width.coerceAtLeast(1),
                maxDimension.toFloat() / oriented.height.coerceAtLeast(1),
                1f
            )
            val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
            val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
            val finalBmp = if (targetW != oriented.width || targetH != oriented.height) {
                val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                if (scaled != oriented) oriented.recycle()
                scaled
            } else {
                oriented
            }
            Result.success(finalBmp)
        } catch (e: Exception) {
            Log.e(TAG, "Full HD bitmap decode failed", e)
            Result.failure(e)
        }
    }

    suspend fun renderStoryBitmapWithOverlays(
        source: Bitmap,
        textOverlays: List<StoryTextOverlay>,
        stickerOverlays: List<StoryStickerOverlay>
    ): Bitmap = withContext(Dispatchers.Default) {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        if (textOverlays.isEmpty() && stickerOverlays.isEmpty()) {
            return@withContext output
        }
        val canvas = Canvas(output)
        val w = output.width.toFloat()
        val h = output.height.toFloat()

        // Draw stickers first, then text overlays on top
        for (sticker in stickerOverlays) {
            val cx = (sticker.xFraction.coerceIn(0.05f, 0.95f)) * w
            val cy = (sticker.yFraction.coerceIn(0.05f, 0.95f)) * h
            val baseSize = (w * 0.14f * sticker.scale).coerceIn(32f, w * 0.45f)

            if (sticker.isBadge) {
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textSize = (w * 0.048f * sticker.scale).coerceIn(22f, w * 0.14f)
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val textWidth = tp.measureText(sticker.content)
                val padX = tp.textSize * 0.65f
                val padY = tp.textSize * 0.35f
                val fm = tp.fontMetrics
                val textHeight = fm.descent - fm.ascent
                val rect = RectF(
                    cx - textWidth / 2f - padX,
                    cy - textHeight / 2f - padY,
                    cx + textWidth / 2f + padX,
                    cy + textHeight / 2f + padY
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = sticker.badgeColorArgb
                    setShadowLayer(12f, 0f, 4f, android.graphics.Color.argb(110, 0, 0, 0))
                }
                val radius = rect.height() / 2f
                canvas.drawRoundRect(rect, radius, radius, bgPaint)
                val textBaseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
                canvas.drawText(sticker.content, cx - textWidth / 2f, textBaseline, tp)
            } else {
                val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = baseSize
                    textAlign = Paint.Align.CENTER
                    setShadowLayer(10f, 0f, 3f, android.graphics.Color.argb(120, 0, 0, 0))
                }
                val fm = emojiPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) / 2f
                canvas.drawText(sticker.content, cx, baseline, emojiPaint)
            }
        }

        for (overlay in textOverlays) {
            if (overlay.text.isBlank()) continue
            val cx = (overlay.xFraction.coerceIn(0.06f, 0.94f)) * w
            val cy = (overlay.yFraction.coerceIn(0.06f, 0.94f)) * h
            val fontSize = (w * 0.056f * overlay.scale).coerceIn(24f, w * 0.16f)

            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = overlay.colorArgb
                textSize = fontSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                if (overlay.style == StoryTextStyle.CLASSIC) {
                    setShadowLayer(10f, 0f, 3f, android.graphics.Color.argb(190, 0, 0, 0))
                } else if (overlay.style == StoryTextStyle.NEON) {
                    setShadowLayer(24f, 0f, 0f, overlay.colorArgb)
                }
            }

            val maxBoxWidth = (w * 0.84f).toInt().coerceAtLeast(120)
            val layout = StaticLayout.Builder
                .obtain(overlay.text, 0, overlay.text.length, textPaint, maxBoxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(true)
                .build()

            var maxLineW = 0f
            for (i in 0 until layout.lineCount) {
                maxLineW = maxOf(maxLineW, layout.getLineWidth(i))
            }
            val blockW = maxLineW.coerceAtLeast(fontSize)
            val blockH = layout.height.toFloat()

            if (overlay.style == StoryTextStyle.PILL || overlay.style == StoryTextStyle.TRANSLUCENT) {
                val padX = fontSize * 0.55f
                val padY = fontSize * 0.30f
                val isLightText = androidx.core.graphics.ColorUtils.calculateLuminance(overlay.colorArgb) > 0.55
                val boxColor = when (overlay.style) {
                    StoryTextStyle.PILL -> if (isLightText) android.graphics.Color.argb(235, 18, 22, 34) else android.graphics.Color.argb(242, 255, 255, 255)
                    StoryTextStyle.TRANSLUCENT -> android.graphics.Color.argb(150, 10, 14, 24)
                    else -> android.graphics.Color.TRANSPARENT
                }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = boxColor
                    setShadowLayer(12f, 0f, 4f, android.graphics.Color.argb(90, 0, 0, 0))
                }
                val rect = RectF(
                    cx - blockW / 2f - padX,
                    cy - blockH / 2f - padY,
                    cx + blockW / 2f + padX,
                    cy + blockH / 2f + padY
                )
                val corner = fontSize * 0.45f
                canvas.drawRoundRect(rect, corner, corner, bgPaint)
            }

            canvas.save()
            canvas.translate(cx - maxBoxWidth / 2f, cy - blockH / 2f)
            layout.draw(canvas)
            canvas.restore()
        }
        output
    }

    suspend fun encodeBitmapToJpegBytes(
        bitmap: Bitmap,
        quality: Int = 92
    ): ByteArray = withContext(Dispatchers.IO) {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(70, 98), out)
        out.toByteArray()
    }

    suspend fun encodeBitmapToDataUri(
        bitmap: Bitmap,
        maxDimension: Int = 1920,
        maxBytes: Int = 580_000
    ): Result<EncodedMedia> = withContext(Dispatchers.IO) {
        try {
            var working = bitmap
            var scale = minOf(
                maxDimension.toFloat() / working.width.coerceAtLeast(1),
                maxDimension.toFloat() / working.height.coerceAtLeast(1),
                1f
            )
            if (scale < 1f) {
                working = Bitmap.createScaledBitmap(
                    working,
                    (working.width * scale).toInt().coerceAtLeast(1),
                    (working.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
            var quality = 92
            var compressed: ByteArray
            do {
                val out = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                compressed = out.toByteArray()
                quality -= 6
            } while (compressed.size > maxBytes && quality >= 56)

            // If still above maxBytes on ultra-detailed photos, gently step down dimension once while keeping >=1280px HD
            if (compressed.size > maxBytes) {
                val hdScale = minOf(1280f / working.width.coerceAtLeast(1), 1280f / working.height.coerceAtLeast(1), 1f)
                if (hdScale < 1f) {
                    val hdBmp = Bitmap.createScaledBitmap(
                        working,
                        (working.width * hdScale).toInt().coerceAtLeast(1),
                        (working.height * hdScale).toInt().coerceAtLeast(1),
                        true
                    )
                    if (working != bitmap) working.recycle()
                    working = hdBmp
                }
                quality = 86
                do {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    compressed = out.toByteArray()
                    quality -= 8
                } while (compressed.size > maxBytes && quality >= 40)
            }
            if (working != bitmap) working.recycle()

            if (compressed.size > maxBytes) {
                return@withContext Result.failure(IllegalArgumentException("Image exceeds maximum story size (${maxBytes / 1024} KB)."))
            }
            val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
            Result.success(
                EncodedMedia(
                    dataUriOrBase64 = "data:image/jpeg;base64,$b64",
                    mimeType = "image/jpeg",
                    fileName = "story_${System.currentTimeMillis()}.jpg",
                    sizeBytes = compressed.size.toLong()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int,
        maxBytes: Int
    ): Result<EncodedMedia> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalArgumentException("Could not open selected image."))
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)

            var sampleSize = 1
            while (options.outWidth / sampleSize > maxDimension * 2 || options.outHeight / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported image format."))
            val original = applyExifOrientation(bytes, decoded)

            val scale = minOf(
                maxDimension.toFloat() / original.width.coerceAtLeast(1),
                maxDimension.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            val targetW = (original.width * scale).toInt().coerceAtLeast(1)
            val targetH = (original.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (targetW != original.width || targetH != original.height) {
                Bitmap.createScaledBitmap(original, targetW, targetH, true)
            } else {
                original
            }

            var quality = 88
            var compressed: ByteArray
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                compressed = out.toByteArray()
                quality -= 8
            } while (compressed.size > maxBytes && quality >= 35)

            if (scaled != original) original.recycle()
            scaled.recycle()

            if (compressed.size > maxBytes) {
                return@withContext Result.failure(IllegalArgumentException("Image exceeds maximum compressed size (${maxBytes / 1024} KB)."))
            }

            val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
            val dataUri = "data:image/jpeg;base64,$b64"
            Result.success(
                EncodedMedia(
                    dataUriOrBase64 = dataUri,
                    mimeType = "image/jpeg",
                    fileName = "image_${System.currentTimeMillis()}.jpg",
                    sizeBytes = compressed.size.toLong()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Image compression failed", e)
            Result.failure(e)
        }
    }

    /**
     * Automatically center-crops and resizes any picked image into the exact
     * profile cover banner ratio (1000x340) so it fits cleanly without stretching.
     */
    suspend fun compressCoverPhotoToBase64(
        context: Context,
        uri: Uri,
        targetWidth: Int = 1000,
        targetHeight: Int = 340,
        maxBytes: Int = 310_000
    ): Result<EncodedMedia> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalArgumentException("Could not open selected image."))
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)

            var sampleSize = 1
            while (options.outWidth / sampleSize > targetWidth * 2 || options.outHeight / sampleSize > targetWidth * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported image format."))
            val original = applyExifOrientation(bytes, decoded)

            val srcW = original.width.coerceAtLeast(1)
            val srcH = original.height.coerceAtLeast(1)
            val targetRatio = targetWidth.toFloat() / targetHeight.toFloat()
            val srcRatio = srcW.toFloat() / srcH.toFloat()

            val cropX: Int
            val cropY: Int
            val cropW: Int
            val cropH: Int
            if (srcRatio > targetRatio) {
                cropH = srcH
                cropW = (srcH * targetRatio).toInt().coerceIn(1, srcW)
                cropX = ((srcW - cropW) / 2).coerceAtLeast(0)
                cropY = 0
            } else {
                cropW = srcW
                cropH = (srcW / targetRatio).toInt().coerceIn(1, srcH)
                cropX = 0
                cropY = ((srcH - cropH) * 0.42f).toInt().coerceAtLeast(0)
            }

            val cropped = Bitmap.createBitmap(original, cropX, cropY, cropW, cropH)
            if (cropped != original) original.recycle()

            var working = Bitmap.createScaledBitmap(cropped, targetWidth, targetHeight, true)
            if (working != cropped) cropped.recycle()

            var quality = 88
            var compressed: ByteArray
            do {
                val out = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                compressed = out.toByteArray()
                quality -= 8
            } while (compressed.size > maxBytes && quality >= 44)

            if (compressed.size > maxBytes) {
                val smaller = Bitmap.createScaledBitmap(working, 750, 255, true)
                if (smaller != working) working.recycle()
                working = smaller
                quality = 78
                do {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    compressed = out.toByteArray()
                    quality -= 8
                } while (compressed.size > maxBytes && quality >= 40)
            }
            working.recycle()

            if (compressed.size > maxBytes) {
                return@withContext Result.failure(IllegalArgumentException("Cover photo is too large. Please pick a smaller image."))
            }
            val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
            Result.success(
                EncodedMedia(
                    dataUriOrBase64 = "data:image/jpeg;base64,$b64",
                    mimeType = "image/jpeg",
                    fileName = "cover_${System.currentTimeMillis()}.jpg",
                    sizeBytes = compressed.size.toLong()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Cover photo compression failed", e)
            Result.failure(e)
        }
    }

    suspend fun encodeAttachment(
        context: Context,
        uri: Uri,
        maxRawBytes: Int = 360_000
    ): Result<EncodedMedia> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var fileName = "attachment_${System.currentTimeMillis()}"
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIdx) ?: fileName
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected file."))
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Selected file is empty."))
            }
            if (bytes.size > maxRawBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException("File too large (${bytes.size / 1024} KB). Maximum allowed size is ${maxRawBytes / 1024} KB.")
                )
            }
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(
                EncodedMedia(
                    dataUriOrBase64 = b64,
                    mimeType = mimeType,
                    fileName = fileName.take(180),
                    sizeBytes = bytes.size.toLong()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Attachment encoding failed", e)
            Result.failure(e)
        }
    }

    private val maxBitmapCacheBytes: Int =
        (Runtime.getRuntime().maxMemory() / 8L).coerceIn(8L * 1024L * 1024L, 32L * 1024L * 1024L).toInt()

    private val imageBitmapCache = object : LruCache<String, ImageBitmap>(maxBitmapCacheBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4).coerceAtLeast(1)
    }

    private fun cacheKeyFor(data: String, maxDimension: Int): String =
        "${maxDimension}_${data.length}_${data.take(24)}_${data.takeLast(24)}"

    fun peekBase64ImageBitmap(data: String, maxDimension: Int = 0): ImageBitmap? {
        if (data.isBlank() || data.startsWith("http://") || data.startsWith("https://")) return null
        return imageBitmapCache.get(cacheKeyFor(data, maxDimension))
    }

    fun decodeBase64ToImageBitmap(data: String, maxDimension: Int = 0): ImageBitmap? {
        if (data.isBlank() || data.startsWith("http://") || data.startsWith("https://")) return null
        val key = cacheKeyFor(data, maxDimension)
        imageBitmapCache.get(key)?.let { return it }
        return try {
            val clean = data.substringAfter("base64,", data)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            val decoded = if (maxDimension > 0) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxDimension &&
                    bounds.outHeight / (sample * 2) >= maxDimension
                ) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } else {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            val bmp = decoded?.asImageBitmap()
            if (bmp != null) {
                imageBitmapCache.put(key, bmp)
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    suspend fun prewarmThumbnails(items: List<Pair<String, Int>>) = withContext(Dispatchers.Default) {
        for ((data, maxDim) in items) {
            if (data.isBlank() || data.startsWith("http://") || data.startsWith("https://")) continue
            if (peekBase64ImageBitmap(data, maxDim) == null) {
                decodeBase64ToImageBitmap(data, maxDim)
            }
        }
    }

    fun writeBase64ToTempFile(context: Context, base64: String, fileName: String): File? {
        return try {
            val clean = base64.substringAfter("base64,", base64)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(context.cacheDir, safeName)
            FileOutputStream(file).use { it.write(bytes) }
            file
        } catch (e: Exception) {
            Log.e(TAG, "Failed writing temp file", e)
            null
        }
    }

    suspend fun resolveMediaBytes(
        mediaData: String,
        fallbackMimeType: String = "application/octet-stream"
    ): Result<Pair<ByteArray, String>> = withContext(Dispatchers.IO) {
        try {
            if (mediaData.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Media data is empty."))
            }
            if (mediaData.startsWith("http://") || mediaData.startsWith("https://")) {
                val conn = (URL(mediaData).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    instanceFollowRedirects = true
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("Download failed (HTTP $code)"))
                }
                val contentType = conn.contentType?.substringBefore(';')?.trim()
                    ?.takeIf { it.isNotBlank() } ?: fallbackMimeType
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Downloaded file is empty."))
                }
                return@withContext Result.success(bytes to contentType)
            }

            val mime = if (mediaData.startsWith("data:")) {
                mediaData.substringAfter("data:").substringBefore(';').substringBefore(',').trim()
                    .takeIf { it.contains('/') } ?: fallbackMimeType
            } else {
                fallbackMimeType
            }
            val rawB64 = mediaData.substringAfter("base64,", mediaData)
            val bytes = Base64.decode(rawB64, Base64.DEFAULT)
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Decoded media is empty."))
            }
            Result.success(bytes to mime)
        } catch (e: Exception) {
            Log.e(TAG, "resolveMediaBytes failed", e)
            Result.failure(e)
        }
    }

    suspend fun saveImageToGallery(
        context: Context,
        mediaData: String,
        preferredFileName: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val resolved = resolveMediaBytes(mediaData, fallbackMimeType = "image/jpeg")
            val (bytes, detectedMime) = resolved.getOrElse { return@withContext Result.failure(it) }

            val mimeType = when {
                detectedMime.equals("image/png", ignoreCase = true) ||
                    mediaData.contains("image/png", ignoreCase = true) ||
                    mediaData.lowercase().contains(".png") -> "image/png"
                detectedMime.equals("image/webp", ignoreCase = true) ||
                    mediaData.contains("image/webp", ignoreCase = true) ||
                    mediaData.lowercase().contains(".webp") -> "image/webp"
                else -> "image/jpeg"
            }
            val ext = when (mimeType) {
                "image/png" -> ".png"
                "image/webp" -> ".webp"
                else -> ".jpg"
            }
            val cleanBase = preferredFileName
                .substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .takeIf { it.isNotBlank() } ?: "Connectro_${System.currentTimeMillis()}"
            val fileName = "$cleanBase$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Connectro")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry."))
                try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Unable to open gallery output stream.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    try {
                        resolver.delete(uri, null, null)
                    } catch (_: Exception) {}
                    return@withContext Result.failure(e)
                }
                Result.success(fileName)
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Connectro"
                )
                val targetDir = if (picturesDir.exists() || picturesDir.mkdirs()) {
                    picturesDir
                } else {
                    File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Connectro").apply { mkdirs() }
                }
                val outFile = File(targetDir, fileName)
                FileOutputStream(outFile).use { it.write(bytes) }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(outFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                Result.success(fileName)
            }
        } catch (e: Exception) {
            Log.e(TAG, "saveImageToGallery failed", e)
            Result.failure(e)
        }
    }
}

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var meterJob: Job? = null
    private val amplitudes = mutableListOf<Long>()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _liveAmplitudes = MutableStateFlow(List(28) { 8L })
    val liveAmplitudes: StateFlow<List<Long>> = _liveAmplitudes.asStateFlow()

    private val _currentLevel = MutableStateFlow(0f)
    val currentLevel: StateFlow<Float> = _currentLevel.asStateFlow()

    fun start(scope: CoroutineScope): Result<Unit> {
        return try {
            stopInternal(deleteFile = true)
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            outputFile = file
            amplitudes.clear()
            _liveAmplitudes.value = List(28) { 8L }
            _currentLevel.value = 0f

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(24_000)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioChannels(1)
            mr.setMaxDuration(180_000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            startTimeMs = System.currentTimeMillis()
            _isRecording.value = true
            _durationMs.value = 0L

            meterJob = scope.launch {
                val rolling = ArrayDeque<Long>(28)
                repeat(28) { rolling.addLast(8L) }
                while (isActive && _isRecording.value) {
                    _durationMs.value = System.currentTimeMillis() - startTimeMs
                    val rawAmp = try {
                        recorder?.maxAmplitude ?: 0
                    } catch (_: Exception) {
                        0
                    }
                    val scaled = ((rawAmp / 240f).coerceIn(6f, 100f)).toLong()
                    _currentLevel.value = (scaled / 100f).coerceIn(0.06f, 1f)
                    rolling.removeFirst()
                    rolling.addLast(scaled)
                    _liveAmplitudes.value = rolling.toList()
                    if (amplitudes.size < 60) {
                        amplitudes.add(scaled)
                    }
                    delay(85L)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("VoiceRecorder", "Failed to start recording", e)
            stopInternal(deleteFile = true)
            Result.failure(e)
        }
    }

    fun cancel() {
        stopInternal(deleteFile = true)
    }

    fun stopForUpload(): Result<Triple<ByteArray, Long, List<Long>>> {
        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(400L)
        val file = outputFile
        val capturedWaveform = amplitudes.ifEmpty { listOf(20L, 45L, 70L, 40L, 60L, 30L) }.take(40)
        stopInternal(deleteFile = false)
        return try {
            if (file == null || !file.exists()) {
                return Result.failure(IllegalStateException("Recording file missing."))
            }
            val bytes = file.readBytes()
            file.delete()
            if (bytes.isEmpty()) {
                return Result.failure(IllegalStateException("Recorded audio is empty."))
            }
            if (bytes.size > 4_000_000) {
                return Result.failure(IllegalArgumentException("Voice note exceeds 4 MB limit."))
            }
            Result.success(Triple(bytes, elapsed, capturedWaveform))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun stopInternal(deleteFile: Boolean) {
        meterJob?.cancel()
        meterJob = null
        _isRecording.value = false
        _durationMs.value = 0L
        _currentLevel.value = 0f
        _liveAmplitudes.value = List(28) { 8L }
        try {
            recorder?.apply {
                stop()
                release()
            }
        } catch (_: Exception) {
            try { recorder?.release() } catch (_: Exception) {}
        }
        recorder = null
        if (deleteFile) {
            outputFile?.delete()
            outputFile = null
        }
    }
}

class VoicePlayer(private val context: Context) {
    companion object {
        val SPEED_OPTIONS = listOf(1.0f, 1.5f, 2.0f)
    }

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

    fun clearError() {
        _playbackError.value = null
    }

    fun cyclePlaybackSpeed(): Float {
        val currentIndex = SPEED_OPTIONS.indexOfFirst { kotlin.math.abs(it - _playbackSpeed.value) < 0.05f }
        val nextSpeed = SPEED_OPTIONS[(currentIndex + 1) % SPEED_OPTIONS.size]
        _playbackSpeed.value = nextSpeed
        val mp = mediaPlayer
        if (mp != null) {
            try {
                // Only apply immediately while actively playing; calling setPlaybackParams
                // on a paused MediaPlayer auto-resumes playback on many Android versions.
                if (mp.isPlaying) {
                    applyPlaybackSpeed(mp, nextSpeed)
                }
            } catch (_: Exception) {
                // Speed will be applied when playback resumes
            }
        }
        return nextSpeed
    }

    private fun applyPlaybackSpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val params = mp.playbackParams
                params.speed = speed.coerceIn(0.5f, 2.5f)
                mp.playbackParams = params
            } catch (e: Exception) {
                Log.w("VoicePlayer", "Failed to apply playback speed $speed", e)
            }
        }
    }

    fun togglePlay(messageId: String, mediaData: String, scope: CoroutineScope) {
        _playbackError.value = null
        if (_playingMessageId.value == messageId && mediaPlayer != null) {
            val mp = mediaPlayer!!
            try {
                if (mp.isPlaying) {
                    mp.pause()
                    _isPlaying.value = false
                } else {
                    mp.start()
                    applyPlaybackSpeed(mp, _playbackSpeed.value)
                    _isPlaying.value = true
                    startProgressLoop(scope)
                }
            } catch (e: Exception) {
                _playbackError.value = "Unable to resume audio playback."
                stop()
            }
            return
        }

        stop()
        if (mediaData.isBlank()) {
            _playbackError.value = "Voice note audio data is unavailable."
            return
        }

        val safeId = messageId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val ext = detectAudioExtension(mediaData)

        if (mediaData.startsWith("http://") || mediaData.startsWith("https://")) {
            _playingMessageId.value = messageId
            scope.launch {
                val cacheFile = File(context.cacheDir, "play_${safeId}$ext")
                val downloaded = withContext(Dispatchers.IO) {
                    StorageRepository().downloadToCacheFile(mediaData, cacheFile)
                }
                val fileToPlay = downloaded.getOrNull()
                if (fileToPlay != null) {
                    startMediaPlayerFromFile(messageId, fileToPlay, scope)
                } else {
                    startMediaPlayerFromUrl(messageId, mediaData, scope)
                }
            }
            return
        }

        val file = MediaUtils.writeBase64ToTempFile(context, mediaData, "play_${safeId}$ext")
        if (file == null || !file.exists() || file.length() == 0L) {
            _playbackError.value = "Could not decode voice note."
            return
        }
        startMediaPlayerFromFile(messageId, file, scope)
    }

    private fun detectAudioExtension(mediaData: String): String {
        val lower = mediaData.lowercase()
        return when {
            lower.startsWith("data:audio/webm") || lower.contains(".webm") -> ".webm"
            lower.startsWith("data:audio/ogg") || lower.contains(".ogg") -> ".ogg"
            lower.startsWith("data:audio/wav") || lower.contains(".wav") -> ".wav"
            lower.startsWith("data:audio/mpeg") || lower.startsWith("data:audio/mp3") || lower.contains(".mp3") -> ".mp3"
            else -> ".m4a"
        }
    }

    private fun speechAudioAttributes(): android.media.AudioAttributes =
        android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

    private fun startMediaPlayerFromFile(messageId: String, file: File, scope: CoroutineScope) {
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(speechAudioAttributes())
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _isPlaying.value = false
                    _progress.value = 0f
                    _playingMessageId.value = null
                    progressJob?.cancel()
                }
                setOnErrorListener { _, _, _ ->
                    _playbackError.value = "Failed to play voice note."
                    stop()
                    true
                }
                prepare()
                start()
            }
            if (kotlin.math.abs(_playbackSpeed.value - 1.0f) >= 0.05f) {
                applyPlaybackSpeed(mp, _playbackSpeed.value)
            }
            mediaPlayer = mp
            _playingMessageId.value = messageId
            _isPlaying.value = true
            _progress.value = 0f
            startProgressLoop(scope)
        } catch (e: Exception) {
            Log.e("VoicePlayer", "Failed to play voice message file", e)
            _playbackError.value = "Playback error: ${e.localizedMessage ?: "Unsupported audio"}"
            stop()
        }
    }

    private fun startMediaPlayerFromUrl(messageId: String, url: String, scope: CoroutineScope) {
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(speechAudioAttributes())
                setDataSource(url)
                setOnPreparedListener { player ->
                    player.start()
                    if (kotlin.math.abs(_playbackSpeed.value - 1.0f) >= 0.05f) {
                        applyPlaybackSpeed(player, _playbackSpeed.value)
                    }
                    _playingMessageId.value = messageId
                    _isPlaying.value = true
                    _progress.value = 0f
                    startProgressLoop(scope)
                }
                setOnErrorListener { _, _, _ ->
                    _playbackError.value = "Unable to stream voice note."
                    stop()
                    true
                }
                setOnCompletionListener {
                    _isPlaying.value = false
                    _progress.value = 0f
                    _playingMessageId.value = null
                    progressJob?.cancel()
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            Log.e("VoicePlayer", "Failed to stream voice message URL", e)
            _playbackError.value = "Playback error: ${e.localizedMessage ?: "Stream failed"}"
            stop()
        }
    }

    private fun startProgressLoop(scope: CoroutineScope) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _isPlaying.value) {
                val mp = mediaPlayer ?: break
                val dur = try { mp.duration.coerceAtLeast(1) } catch (_: Exception) { 1 }
                val pos = try { mp.currentPosition } catch (_: Exception) { 0 }
                _progress.value = (pos.toFloat() / dur).coerceIn(0f, 1f)
                delay(80L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        _isPlaying.value = false
        _progress.value = 0f
        _playingMessageId.value = null
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
            try { mediaPlayer?.release() } catch (_: Exception) {}
        }
        mediaPlayer = null
    }
}
