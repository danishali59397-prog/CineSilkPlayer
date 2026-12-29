package com.example.player

import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pure-Kotlin normalized fuzzy subtitle matcher.
 * Automatically finds matching `.srt` / `.vtt` files beside local videos or inside `Download/Subtitles`.
 */
object SubtitleAutoMatcher {

    private val noiseTokens = setOf(
        "1080p", "2160p", "720p", "480p", "4k", "hdr", "bluray", "webrip", "webdl",
        "x264", "x265", "hevc", "aac", "ddp", "eng", "en", "hi", "hin", "sub", "subs"
    )

    fun normalizeTitle(rawName: String): String {
        val noExt = rawName.substringBeforeLast('.')
        return noExt
            .lowercase()
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .split(" ")
            .filter { it.isNotBlank() && it !in noiseTokens }
            .joinToString(" ")
            .trim()
    }

    /** Returns similarity score in 0f..1f between video filename and candidate subtitle filename. */
    fun scoreMatch(videoName: String, subtitleFileName: String): Float {
        val normVideo = normalizeTitle(videoName)
        val normSub = normalizeTitle(subtitleFileName)
        if (normVideo.isBlank() || normSub.isBlank()) return 0f
        if (normVideo == normSub) return 1.0f
        if (normSub.startsWith(normVideo) || normVideo.startsWith(normSub)) return 0.9f

        val vTokens = normVideo.split(" ").toSet()
        val sTokens = normSub.split(" ").toSet()
        val intersection = vTokens.intersect(sTokens).size.toFloat()
        val union = vTokens.union(sTokens).size.toFloat().coerceAtLeast(1f)
        return (intersection / union).coerceIn(0f, 1f)
    }

    fun pickBestMatch(videoName: String, candidateNames: List<String>, minThreshold: Float = 0.65f): String? {
        return candidateNames
            .filter { name ->
                val lower = name.lowercase()
                lower.endsWith(".srt") || lower.endsWith(".vtt")
            }
            .map { it to scoreMatch(videoName, it) }
            .filter { it.second >= minThreshold }
            .maxByOrNull { it.second }
            ?.first
    }

    suspend fun findMatchingSubtitleUri(videoUri: Uri, videoTitle: String): Pair<Uri, String>? =
        withContext(Dispatchers.IO) {
            try {
                val searchDirs = mutableListOf<File>()
                if (videoUri.scheme == "file") {
                    videoUri.path?.let { File(it).parentFile?.let(searchDirs::add) }
                }
                val downloadsSub = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Subtitles"
                )
                if (downloadsSub.exists() && downloadsSub.isDirectory) searchDirs.add(downloadsSub)

                val allCandidates = searchDirs
                    .flatMap { dir -> dir.listFiles()?.filter { it.isFile }.orEmpty() }
                    .distinctBy { it.absolutePath }

                val bestName = pickBestMatch(videoTitle, allCandidates.map { it.name }) ?: return@withContext null
                val matchedFile = allCandidates.firstOrNull { it.name == bestName } ?: return@withContext null
                Uri.fromFile(matchedFile) to matchedFile.name
            } catch (_: Throwable) {
                null
            }
        }
}
