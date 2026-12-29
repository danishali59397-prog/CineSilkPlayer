package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore

enum class VideoSortMode(val id: String, val label: String) {
    NEWEST("newest", "Newest"),
    NAME("name", "Name"),
    SIZE("size", "Size"),
    DURATION("duration", "Duration");

    companion object {
        fun fromId(id: String): VideoSortMode = entries.firstOrNull { it.id == id } ?: NEWEST
    }
}

object LibraryFileActions {

    fun sortVideos(videos: List<VideoItem>, mode: VideoSortMode): List<VideoItem> {
        return when (mode) {
            VideoSortMode.NEWEST -> videos.sortedByDescending { it.dateAddedSec }
            VideoSortMode.NAME -> videos.sortedBy { it.title.lowercase() }
            VideoSortMode.SIZE -> videos.sortedByDescending { it.sizeBytes }
            VideoSortMode.DURATION -> videos.sortedByDescending { it.durationMs }
        }
    }

    fun shareVideo(context: Context, video: VideoItem) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = video.mimeType.ifBlank { "video/*" }
                putExtra(Intent.EXTRA_STREAM, video.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share \"${video.title}\"").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Throwable) {
        }
    }

    fun renameVideo(context: Context, video: VideoItem, newTitle: String): Result<String> {
        val clean = newTitle.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Name cannot be empty."))
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, clean)
                put(MediaStore.Video.Media.TITLE, clean.substringBeforeLast('.'))
            }
            val rows = context.contentResolver.update(video.uri, values, null, null)
            if (rows <= 0) {
                error("Android restricted renaming this file directly. You can rename it from your Files app.")
            }
            clean
        }
    }

    fun deleteVideo(context: Context, video: VideoItem): Result<Unit> {
        return runCatching {
            val rows = context.contentResolver.delete(video.uri, null, null)
            if (rows <= 0) {
                error("Could not delete file. Android may require confirmation or system Files access.")
            }
        }
    }

    fun queryUriInfo(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.getType(uri)
        } catch (_: Throwable) {
            null
        }
    }
}
