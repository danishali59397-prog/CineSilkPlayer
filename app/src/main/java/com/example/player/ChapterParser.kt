package com.example.player

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ChapterMarker(
    val index: Int,
    val title: String,
    val startMs: Long
)

/**
 * Lightweight native chapter extractor supporting MP4 (`chpl` Nero/iTunes chapter atom)
 * and Matroska/MKV (`ChapterTimeStart` + `ChapString` EBML elements) safely bounded so
 * malformed or huge files can never cause OOM or hangs.
 */
object ChapterParser {

    suspend fun extractChapters(context: Context, uri: Uri, durationMs: Long): List<ChapterMarker> =
        withContext(Dispatchers.IO) {
            if (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "rtsp") {
                return@withContext emptyList()
            }
            try {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    val length = pfd.statSize
                    if (length <= 0L) return@withContext emptyList()
                    // Scan the header (first 2 MB) and trailer (last 2 MB) where MP4/MKV metadata lives
                    val chunkSize = 2 * 1024 * 1024
                    val fis = java.io.FileInputStream(pfd.fileDescriptor)
                    val headBytes = ByteArray(minOf(length, chunkSize.toLong()).toInt())
                    val headRead = fis.read(headBytes)
                    val head = if (headRead > 0) headBytes.copyOf(headRead) else ByteArray(0)

                    val fromHead = parseFromBytes(head)
                    if (fromHead.isNotEmpty()) return@withContext filterValid(fromHead, durationMs)

                    if (length > chunkSize && pfd.fileDescriptor.valid()) {
                        try {
                            val tailLen = minOf(length - chunkSize, chunkSize.toLong()).toInt()
                            val tailBuf = ByteArray(tailLen)
                            val ch = fis.channel
                            ch.position(length - tailLen)
                            val bb = ByteBuffer.wrap(tailBuf)
                            while (bb.hasRemaining() && ch.read(bb) > 0) {
                                // read trailer
                            }
                            val fromTail = parseFromBytes(tailBuf)
                            if (fromTail.isNotEmpty()) return@withContext filterValid(fromTail, durationMs)
                        } catch (_: Throwable) {
                        }
                    }
                    emptyList()
                } ?: emptyList()
            } catch (_: Throwable) {
                emptyList()
            }
        }

    fun parseFromBytes(data: ByteArray): List<ChapterMarker> {
        val mp4 = parseMp4Chpl(data)
        if (mp4.isNotEmpty()) return mp4
        return parseMkvChapters(data)
    }

    /**
     * Parses MP4 `chpl` box: [4-byte size][chpl][version(1)][flags(3)][reserved(4)][count(1)]
     * followed by count entries of [8-byte start_100ns][1-byte title_len][utf8_title].
     */
    fun parseMp4Chpl(data: ByteArray): List<ChapterMarker> {
        val sig = byteArrayOf('c'.code.toByte(), 'h'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte())
        val idx = indexOfSignature(data, sig, 4)
        if (idx < 0 || idx + 13 >= data.size) return emptyList()

        return try {
            val bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
            var pos = idx + 4 // past 'chpl'
            pos += 8 // version(1) + flags(3) + reserved(4)
            if (pos >= data.size) return emptyList()
            val count = data[pos].toInt() and 0xFF
            pos++
            if (count == 0 || count > 200) return emptyList()

            val result = mutableListOf<ChapterMarker>()
            for (i in 0 until count) {
                if (pos + 9 > data.size) break
                val start100ns = bb.getLong(pos)
                pos += 8
                val titleLen = data[pos].toInt() and 0xFF
                pos++
                if (pos + titleLen > data.size) break
                val title = String(data, pos, titleLen, Charsets.UTF_8).trim()
                    .ifBlank { "Chapter ${i + 1}" }
                pos += titleLen
                val startMs = (start100ns / 10_000L).coerceAtLeast(0L)
                result.add(ChapterMarker(i, title, startMs))
            }
            result.sortedBy { it.startMs }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Parses Matroska EBML chapter elements:
     * ChapterTimeStart = 0x91 (nanoseconds unsigned int)
     * ChapString       = 0x85 (UTF-8 string)
     */
    fun parseMkvChapters(data: ByteArray): List<ChapterMarker> {
        // Quick guard: must contain ChapterAtom header (0xB6) and Chapters ID (0x10 0x43 0xA7 0x70)
        val chaptersRoot = byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70)
        val rootIdx = indexOfSignature(data, chaptersRoot, 0)
        if (rootIdx < 0) return emptyList()

        return try {
            val markers = mutableListOf<ChapterMarker>()
            var pos = rootIdx + 4
            val limit = minOf(data.size, rootIdx + 256 * 1024)
            var pendingStartMs: Long? = null

            while (pos + 3 < limit && markers.size < 200) {
                val b = data[pos].toInt() and 0xFF
                if (b == 0x91) {
                    val lenByte = data[pos + 1].toInt() and 0xFF
                    val len = lenByte and 0x7F
                    if (len in 1..8 && pos + 2 + len <= limit) {
                        var ns = 0L
                        for (k in 0 until len) {
                            ns = (ns shl 8) or (data[pos + 2 + k].toLong() and 0xFFL)
                        }
                        pendingStartMs = (ns / 1_000_000L).coerceAtLeast(0L)
                        pos += 2 + len
                        continue
                    }
                } else if (b == 0x85 && pendingStartMs != null) {
                    val lenByte = data[pos + 1].toInt() and 0xFF
                    val len = lenByte and 0x7F
                    if (len in 1..120 && pos + 2 + len <= limit) {
                        val raw = String(data, pos + 2, len, Charsets.UTF_8).trim()
                        if (raw.all { it.code >= 32 }) {
                            markers.add(
                                ChapterMarker(
                                    index = markers.size,
                                    title = raw.ifBlank { "Chapter ${markers.size + 1}" },
                                    startMs = pendingStartMs
                                )
                            )
                            pendingStartMs = null
                            pos += 2 + len
                            continue
                        }
                    }
                }
                pos++
            }
            markers.distinctBy { it.startMs }.sortedBy { it.startMs }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun filterValid(list: List<ChapterMarker>, durationMs: Long): List<ChapterMarker> {
        return list.filter { durationMs <= 0L || it.startMs <= durationMs }
            .distinctBy { it.startMs }
            .mapIndexed { idx, ch -> ch.copy(index = idx) }
    }

    private fun indexOfSignature(data: ByteArray, sig: ByteArray, start: Int): Int {
        val end = data.size - sig.size
        var i = start
        while (i <= end) {
            var matched = true
            for (j in sig.indices) {
                if (data[i + j] != sig[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return i
            i++
        }
        return -1
    }
}
