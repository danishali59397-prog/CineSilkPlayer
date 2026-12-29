package com.example.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Lossless zero-re-encode scene clipper (MP4) and audio extractor (M4A)
 * using Android's native MediaExtractor + MediaMuxer APIs.
 */
object MediaClipper {

    suspend fun clipVideoRange(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        title: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (endMs <= startMs + 500L) {
            return@withContext Result.failure(IllegalArgumentException("Select an A–B range of at least 0.5 seconds."))
        }
        muxRange(
            context = context,
            sourceUri = sourceUri,
            startMs = startMs,
            endMs = endMs,
            includeVideo = true,
            includeAudio = true,
            title = title,
            isAudioOnlyOutput = false
        )
    }

    suspend fun extractAudioTrack(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        title: String
    ): Result<String> = withContext(Dispatchers.IO) {
        muxRange(
            context = context,
            sourceUri = sourceUri,
            startMs = startMs.coerceAtLeast(0L),
            endMs = endMs,
            includeVideo = false,
            includeAudio = true,
            title = title,
            isAudioOnlyOutput = true
        )
    }

    private fun muxRange(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        includeVideo: Boolean,
        includeAudio: Boolean,
        title: String,
        isAudioOnlyOutput: Boolean
    ): Result<String> = runCatching {
        if (sourceUri.scheme == "http" || sourceUri.scheme == "https" || sourceUri.scheme == "rtsp") {
            error("Clipping is supported for local video files.")
        }

        val ext = if (isAudioOnlyOutput) "m4a" else "mp4"
        val safeTitle = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(28).ifBlank { "Clip" }
        val fileName = "CineSilk_${safeTitle}_${System.currentTimeMillis()}.$ext"
        val tempOut = File(context.cacheDir, fileName)

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val trackMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 1024 * 1024

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                val want = (includeVideo && mime.startsWith("video/")) ||
                    (includeAudio && mime.startsWith("audio/"))
                if (want) {
                    val outTrack = muxer.addTrack(fmt)
                    trackMap[i] = outTrack
                    extractor.selectTrack(i)
                    if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }

            if (trackMap.isEmpty()) {
                error("No compatible tracks found in this file.")
            }

            muxer.start()
            val startUs = startMs * 1000L
            val endUs = if (endMs > startMs) endMs * 1000L else Long.MAX_VALUE
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val trackIndex = extractor.sampleTrackIndex
                val ptsUs = extractor.sampleTime
                if (ptsUs > endUs) break
                val outTrack = trackMap[trackIndex]
                if (outTrack != null && ptsUs >= startUs - 500_000L) {
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (ptsUs - startUs).coerceAtLeast(0L)
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(outTrack, buffer, info)
                }
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            muxer = null
            extractor.release()

            val collection = if (isAudioOnlyOutput) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
            }

            val relDir = if (isAudioOnlyOutput) {
                "${Environment.DIRECTORY_MUSIC}/CineSilk"
            } else {
                "${Environment.DIRECTORY_MOVIES}/CineSilk Clips"
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, if (isAudioOnlyOutput) "audio/mp4" else "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Unable to save output to $relDir.")
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(tempOut).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.update(destUri, ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }, null, null)
            }
            tempOut.delete()
            if (isAudioOnlyOutput) "Saved audio to Music/CineSilk/$fileName" else "Saved clip to Movies/CineSilk Clips/$fileName"
        } catch (t: Throwable) {
            try { muxer?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
            tempOut.delete()
            throw t
        }
    }
}
