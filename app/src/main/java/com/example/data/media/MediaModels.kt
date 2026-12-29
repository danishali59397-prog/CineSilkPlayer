package com.example.data.media

import android.net.Uri

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateAddedSec: Long,
    val resumePositionMs: Long = 0L
) {
    val resolutionBadge: String
        get() = when {
            width >= 3800 || height >= 2100 -> "4K"
            width >= 1900 || height >= 1000 -> "FHD"
            width >= 1200 || height >= 700 -> "HD"
            else -> "SD"
        }

    val progressFraction: Float
        get() = if (durationMs > 0L) (resumePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class AudioItem(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtUri: Uri?,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String
)

data class MediaFolder(
    val name: String,
    val path: String,
    val videos: List<VideoItem>,
    val totalDurationMs: Long
)

data class PlayableMedia(
    val uri: Uri,
    val title: String,
    val subtitle: String = "",
    val isVideo: Boolean = true,
    val isStream: Boolean = false,
    val folderName: String = "",
    val mimeType: String? = null,
    val resumePositionMs: Long = 0L,
    val artworkUri: Uri? = null,
    val queue: List<PlayableMedia> = emptyList(),
    val queueIndex: Int = 0
)
