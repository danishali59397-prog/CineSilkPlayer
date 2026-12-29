package com.example.player

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

/**
 * Pure-Kotlin synchronized .LRC lyrics parser supporting `[mm:ss.xx]`, `[mm:ss.xxx]`,
 * multiple timestamps per line, and global `[offset:+-ms]` metadata tags.
 */
object LrcLyricsParser {

    private val timeTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetTagRegex = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    fun parse(rawContent: String): List<LyricLine> {
        if (rawContent.isBlank()) return emptyList()
        val text = rawContent.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        val offsetMs = offsetTagRegex.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val result = mutableListOf<LyricLine>()

        for (rawLine in text.lines()) {
            val matches = timeTagRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val lyricText = rawLine.replace(timeTagRegex, "").trim()
            if (lyricText.isBlank()) continue

            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val ts = ((min * 60L + sec) * 1000L + ms + offsetMs).coerceAtLeast(0L)
                result.add(LyricLine(timestampMs = ts, text = lyricText))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timestampMs <= positionMs) active = i else break
        }
        return active
    }

    suspend fun loadFromUri(context: Context, uri: Uri): List<LyricLine> = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext emptyList()
            parse(text)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Auto-detects a matching `.lrc` file beside a local `file://` audio path. */
    suspend fun findSidecarLyrics(audioUri: Uri): List<LyricLine> = withContext(Dispatchers.IO) {
        if (audioUri.scheme != "file") return@withContext emptyList()
        try {
            val file = File(audioUri.path ?: return@withContext emptyList())
            val lrcFile = File(file.parentFile ?: return@withContext emptyList(), "${file.nameWithoutExtension}.lrc")
            if (lrcFile.exists() && lrcFile.canRead()) {
                return@withContext parse(lrcFile.readText(Charsets.UTF_8))
            }
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
