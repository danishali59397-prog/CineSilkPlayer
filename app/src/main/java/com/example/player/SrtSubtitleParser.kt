package com.example.player

/**
 * Lightweight, resilient parser for .SRT, .VTT, and basic .ASS/.SSA dialogue lines.
 * Supports real-time ±ms synchronization offset lookups without restarting playback.
 */
object SrtSubtitleParser {

    private val timeLineRegex = Regex(
        "(\\d{1,2}):(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(\\d{1,2}):(\\d{2}):(\\d{2})[,.](\\d{1,3})"
    )
    private val shortVttRegex = Regex(
        "(\\d{2}):(\\d{2})[,.](\\d{1,3})\\s*-->\\s*(\\d{2}):(\\d{2})[,.](\\d{1,3})"
    )
    private val htmlTagRegex = Regex("<[^>]+>|\\{\\\\[^}]+\\}")

    fun parse(rawContent: String): List<SubtitleCue> {
        val text = rawContent.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        if (text.contains("[Events]") && text.contains("Dialogue:")) {
            return parseAss(text)
        }

        val cues = mutableListOf<SubtitleCue>()
        val blocks = text.split(Regex("\n\\s*\n"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            if (lines.first().startsWith("WEBVTT") || lines.first().startsWith("NOTE")) continue

            val timingIndex = lines.indexOfFirst { it.contains("-->") }
            if (timingIndex < 0) continue

            val timing = parseTimingLine(lines[timingIndex]) ?: continue
            val bodyLines = lines.drop(timingIndex + 1)
                .map { cleanTags(it) }
                .filter { it.isNotBlank() }
            if (bodyLines.isEmpty()) continue

            cues.add(
                SubtitleCue(
                    startMs = timing.first,
                    endMs = timing.second,
                    text = bodyLines.joinToString("\n")
                )
            )
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseAss(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (line in text.lines()) {
            if (!line.startsWith("Dialogue:")) continue
            val payload = line.removePrefix("Dialogue:").trim()
            val parts = payload.split(",", limit = 10)
            if (parts.size < 10) continue
            val start = parseAssTimeMs(parts[1].trim()) ?: continue
            val end = parseAssTimeMs(parts[2].trim()) ?: continue
            val body = cleanTags(parts[9].replace("\\N", "\n").replace("\\n", "\n")).trim()
            if (body.isNotEmpty() && end > start) {
                cues.add(SubtitleCue(start, end, body))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseAssTimeMs(value: String): Long? {
        val m = Regex("(\\d+):(\\d{2}):(\\d{2})\\.(\\d{1,3})").matchEntire(value) ?: return null
        val h = m.groupValues[1].toLong()
        val min = m.groupValues[2].toLong()
        val s = m.groupValues[3].toLong()
        val frac = m.groupValues[4].let { if (it.length == 2) it.toLong() * 10 else it.padEnd(3, '0').take(3).toLong() }
        return ((h * 3600 + min * 60 + s) * 1000) + frac
    }

    private fun parseTimingLine(line: String): Pair<Long, Long>? {
        timeLineRegex.find(line)?.let { m ->
            val start = toMs(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val end = toMs(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            if (end > start) return start to end
        }
        shortVttRegex.find(line)?.let { m ->
            val start = toMs("0", m.groupValues[1], m.groupValues[2], m.groupValues[3])
            val end = toMs("0", m.groupValues[4], m.groupValues[5], m.groupValues[6])
            if (end > start) return start to end
        }
        return null
    }

    private fun toMs(h: String, m: String, s: String, ms: String): Long {
        val millis = ms.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((h.toLongOrNull() ?: 0L) * 3600L +
            (m.toLongOrNull() ?: 0L) * 60L +
            (s.toLongOrNull() ?: 0L)) * 1000L + millis
    }

    private fun cleanTags(raw: String): String {
        return raw.replace(htmlTagRegex, "").trim()
    }

    /**
     * Finds the active subtitle text at [positionMs] with [delayMs] applied.
     * Positive delayMs delays subtitles (shows them later); negative shows them earlier.
     */
    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Long, delayMs: Int): String {
        if (cues.isEmpty()) return ""
        val shiftedPos = positionMs - delayMs
        return cues.firstOrNull { shiftedPos in it.startMs..it.endMs }?.text ?: ""
    }

    /**
     * Case-insensitive Live Dialogue Finder across loaded subtitle cues.
     */
    fun searchCues(cues: List<SubtitleCue>, query: String, maxResults: Int = 60): List<SubtitleCue> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty() || cues.isEmpty()) return emptyList()
        return cues.filter { it.text.lowercase().contains(needle) }.take(maxResults)
    }
}
