package com.example.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class M3uChannel(
    val name: String,
    val streamUrl: String,
    val groupTitle: String = "General",
    val logoUrl: String = "",
    val playlistName: String = ""
)

/**
 * Pure-Kotlin M3U / M3U8 playlist parser supporting #EXTINF metadata (`tvg-logo`,
 * `group-title`, display name) with resilient error handling.
 */
object M3uPlaylistParser {

    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"""")

    fun parse(content: String, playlistName: String = "Playlist"): List<M3uChannel> {
        if (content.isBlank()) return emptyList()
        val lines = content.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()

        val channels = mutableListOf<M3uChannel>()
        var pendingName = ""
        var pendingGroup = "General"
        var pendingLogo = ""
        var hasExtInf = false

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val attrs = mutableMapOf<String, String>()
                attrRegex.findAll(line).forEach { m ->
                    attrs[m.groupValues[1].lowercase()] = m.groupValues[2].trim()
                }
                pendingGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: "General"
                pendingLogo = attrs["tvg-logo"].orEmpty()
                // Display title is after the last comma outside quotes
                val commaIdx = findLastUnquotedComma(line)
                val titleFromComma = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""
                pendingName = titleFromComma
                    .ifBlank { attrs["tvg-name"].orEmpty() }
                    .ifBlank { "Live Channel ${channels.size + 1}" }
                hasExtInf = true
                continue
            }

            if (line.startsWith("#")) {
                // Ignore #EXTM3U, #EXTGRP, #EXTVLCOPT, comments
                if (line.startsWith("#EXTGRP:", ignoreCase = true) && hasExtInf) {
                    val grp = line.substringAfter(':').trim()
                    if (grp.isNotBlank()) pendingGroup = grp
                }
                continue
            }

            val lower = line.lowercase()
            if (lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("rtsp://") ||
                lower.startsWith("rtmp://")
            ) {
                val finalName = if (hasExtInf && pendingName.isNotBlank()) {
                    pendingName
                } else {
                    line.substringAfterLast('/').substringBefore('?').ifBlank { "Channel ${channels.size + 1}" }
                }
                channels.add(
                    M3uChannel(
                        name = finalName,
                        streamUrl = line,
                        groupTitle = pendingGroup.ifBlank { "General" },
                        logoUrl = pendingLogo,
                        playlistName = playlistName
                    )
                )
            }

            pendingName = ""
            pendingGroup = "General"
            pendingLogo = ""
            hasExtInf = false
        }
        return channels
    }

    private fun findLastUnquotedComma(line: String): Int {
        var inQuotes = false
        var lastComma = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') inQuotes = !inQuotes
            else if (c == ',' && !inQuotes) lastComma = i
        }
        return lastComma
    }

    suspend fun fetchRemotePlaylist(url: String, playlistName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(url.trim()).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "CineSilkPlayer/1.0")
            }
            try {
                conn.connect()
                if (conn.responseCode !in 200..299) {
                    error("Playlist returned HTTP ${conn.responseCode}")
                }
                conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } finally {
                conn.disconnect()
            }
        }
    }
}
