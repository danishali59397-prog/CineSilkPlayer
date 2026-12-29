package com.example.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

data class StoryboardFrame(
    val timestampMs: Long,
    val imagePath: String
)

data class AmbilightPalette(
    val top: Int = Color.TRANSPARENT,
    val bottom: Int = Color.TRANSPARENT,
    val left: Int = Color.TRANSPARENT,
    val right: Int = Color.TRANSPARENT
)

/**
 * Clean native video frame utilities:
 * - In-player snapshot capture to Pictures/CineSilk/
 * - Disk-cached Storyboard timeline thumbnails
 * - Low-res OLED Ambilight edge color sampling
 */
object FrameTools {

    private const val MAX_CACHE_KB = 16 * 1024
    private const val MAX_THUMB_WIDTH_PX = 320

    private val thumbCache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun getCachedThumbnail(key: String): Bitmap? = thumbCache.get(key)

    fun clearThumbnailCache() {
        thumbCache.evictAll()
    }

    private fun toLowRamRgb565(source: Bitmap, maxWidth: Int): Bitmap {
        val targetW = source.width.coerceAtMost(maxWidth.coerceAtLeast(1))
        val targetH = if (source.width > targetW) {
            ((source.height.toLong() * targetW) / source.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        } else {
            source.height.coerceAtLeast(1)
        }
        var scaled: Bitmap = source
        return try {
            if (source.width > targetW) {
                scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
            }
            if (scaled.config == Bitmap.Config.RGB_565) {
                if (scaled !== source) source.recycle()
                scaled
            } else {
                val rgb565 = scaled.copy(Bitmap.Config.RGB_565, false)
                if (rgb565 != null) {
                    if (scaled !== source) scaled.recycle()
                    source.recycle()
                    rgb565
                } else {
                    if (scaled !== source) source.recycle()
                    scaled
                }
            }
        } catch (_: Throwable) {
            if (scaled !== source) {
                try { scaled.recycle() } catch (_: Throwable) {}
            }
            source
        }
    }

    suspend fun captureAndSaveSnapshot(
        context: Context,
        videoSurfaceChild: View?,
        mediaUri: Uri?,
        positionMs: Long,
        title: String
    ): Result<Uri> {
        val bitmap: Bitmap? = withContext(Dispatchers.Main) {
            when (videoSurfaceChild) {
                is TextureView -> runCatching { videoSurfaceChild.bitmap }.getOrNull()
                is SurfaceView -> copyFromSurfaceView(videoSurfaceChild)
                else -> null
            }
        } ?: withContext(Dispatchers.IO) {
            mediaUri?.let { extractSingleFrame(context, it, positionMs, maxWidth = 1280) }
        }

        if (bitmap == null) {
            return Result.failure(IllegalStateException("Could not capture current video frame."))
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val safeTitle = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(32).ifBlank { "Frame" }
                val fileName = "CineSilk_${safeTitle}_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CineSilk")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create image in Pictures/CineSilk.")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                } ?: error("Unable to write image data.")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    context.contentResolver.update(uri, done, null, null)
                }
                uri
            }.also {
                bitmap.recycle()
            }
        }
    }

    private suspend fun copyFromSurfaceView(surfaceView: SurfaceView): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        if (surfaceView.width <= 0 || surfaceView.height <= 0 || !surfaceView.holder.surface.isValid) {
            return null
        }
        return suspendCancellableCoroutine { cont ->
            try {
                val bmp = Bitmap.createBitmap(
                    surfaceView.width.coerceAtMost(1280),
                    surfaceView.height.coerceAtMost(720),
                    Bitmap.Config.ARGB_8888
                )
                PixelCopy.request(
                    surfaceView,
                    bmp,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            cont.resume(bmp)
                        } else {
                            bmp.recycle()
                            cont.resume(null)
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
            } catch (_: Throwable) {
                cont.resume(null)
            }
        }
    }

    suspend fun sampleAmbilight(
        context: Context,
        videoSurfaceChild: View?,
        mediaUri: Uri?,
        positionMs: Long
    ): AmbilightPalette? {
        val sample: Bitmap? = withContext(Dispatchers.Main) {
            when (videoSurfaceChild) {
                is TextureView -> runCatching { videoSurfaceChild.getBitmap(32, 18) }.getOrNull()
                is SurfaceView -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && videoSurfaceChild.holder.surface.isValid) {
                    suspendCancellableCoroutine { cont ->
                        try {
                            val bmp = Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888)
                            PixelCopy.request(
                                videoSurfaceChild,
                                bmp,
                                { code ->
                                    if (code == PixelCopy.SUCCESS) cont.resume(bmp)
                                    else {
                                        bmp.recycle()
                                        cont.resume(null)
                                    }
                                },
                                Handler(Looper.getMainLooper())
                            )
                        } catch (_: Throwable) {
                            cont.resume(null)
                        }
                    }
                } else null
                else -> null
            }
        } ?: withContext(Dispatchers.IO) {
            mediaUri?.let { uri ->
                if (uri.scheme == "http" || uri.scheme == "https") null
                else extractSingleFrame(context, uri, positionMs, maxWidth = 32)
            }
        }

        if (sample == null) return null
        return withContext(Dispatchers.Default) {
            try {
                val w = sample.width
                val h = sample.height
                if (w < 4 || h < 4) return@withContext null
                val top = averageRegion(sample, 0, 0, w, maxOf(1, h / 4))
                val bottom = averageRegion(sample, 0, h - maxOf(1, h / 4), w, h)
                val left = averageRegion(sample, 0, 0, maxOf(1, w / 4), h)
                val right = averageRegion(sample, w - maxOf(1, w / 4), 0, w, h)
                AmbilightPalette(top, bottom, left, right)
            } finally {
                sample.recycle()
            }
        }
    }

    private fun averageRegion(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Int {
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0L
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val p = bmp.getPixel(x, y)
                r += Color.red(p)
                g += Color.green(p)
                b += Color.blue(p)
                count++
            }
        }
        if (count == 0L) return Color.TRANSPARENT
        return Color.argb(140, (r / count).toInt(), (g / count).toInt(), (b / count).toInt())
    }

    suspend fun generateStoryboardThumbnails(
        context: Context,
        uri: Uri,
        durationMs: Long,
        count: Int = 12
    ): List<StoryboardFrame> = withContext(Dispatchers.IO) {
        if (durationMs <= 1000L || uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "rtsp") {
            return@withContext emptyList()
        }
        val key = uri.toString().hashCode().toUInt().toString(16)
        val dir = File(context.cacheDir, "storyboard/$key").apply { if (!exists()) mkdirs() }
        val step = durationMs / count.coerceAtLeast(1)
        val frames = mutableListOf<StoryboardFrame>()

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            for (i in 0 until count) {
                val tsMs = (i * step + step / 2).coerceIn(0L, durationMs - 200L)
                val outFile = File(dir, "frame_$i.jpg")
                if (!outFile.exists()) {
                    val rawBmp = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                tsMs * 1000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                MAX_THUMB_WIDTH_PX,
                                180
                            )
                        } else {
                            retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                    } catch (_: Throwable) {
                        null
                    }
                    if (rawBmp != null) {
                        val bmp = toLowRamRgb565(rawBmp, MAX_THUMB_WIDTH_PX)
                        try {
                            FileOutputStream(outFile).use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 74, out)
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
                if (outFile.exists()) {
                    frames.add(StoryboardFrame(tsMs, outFile.absolutePath))
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
        frames
    }

    suspend fun saveBookmarkThumbnail(
        context: Context,
        uri: Uri,
        positionMs: Long
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "bookmarks").apply { if (!exists()) mkdirs() }
        val outFile = File(dir, "bm_${uri.toString().hashCode()}_${positionMs}.jpg")
        if (outFile.exists()) return@withContext outFile.absolutePath
        val rawBmp = extractSingleFrame(context, uri, positionMs, maxWidth = MAX_THUMB_WIDTH_PX)
            ?: return@withContext ""
        val bmp = toLowRamRgb565(rawBmp, MAX_THUMB_WIDTH_PX)
        return@withContext try {
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            outFile.absolutePath
        } catch (_: Throwable) {
            ""
        } finally {
            bmp.recycle()
        }
    }

    private fun extractSingleFrame(
        context: Context,
        uri: Uri,
        positionMs: Long,
        maxWidth: Int
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val aspectH = ((maxWidth * 9) / 16).coerceAtLeast(1)
                retriever.getScaledFrameAtTime(
                    positionMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxWidth,
                    aspectH
                )
            } else {
                retriever.getFrameAtTime(
                    positionMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
            }
            raw?.let { toLowRamRgb565(it, maxWidth) }
        } catch (_: Throwable) {
            null
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
    }
}
