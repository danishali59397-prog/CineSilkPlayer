package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
    @PrimaryKey val mediaUri: String,
    val title: String,
    val isVideo: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val folderName: String = "",
    val lastPlayedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_eq_presets")
data class CustomEqPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val voiceClarity: Int,
    val noiseReduction: Int,
    val earbudsSoftness: Int,
    val volumeBoostPercent: Int,
    val bandsCsv: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_items")
data class VaultItemEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val filePath: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val durationMs: Long,
    val originalUri: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "video_profiles")
data class VideoProfileEntity(
    @PrimaryKey val mediaUri: String,
    val presetId: String,
    val volumeBoostPercent: Int,
    val preferredAudioLang: String,
    val subtitleDelayMs: Int,
    val playbackSpeed: Float,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scene_bookmarks")
data class SceneBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val mediaUri: String,
    val positionMs: Long,
    val note: String,
    val thumbnailPath: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "live_playlists")
data class LiveTvPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val sourceUrl: String,
    val cachedM3uContent: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "live_channel_state")
data class LiveChannelStateEntity(
    @PrimaryKey val streamUrl: String,
    val title: String,
    val isFavorite: Boolean = false,
    val lastWatchedAt: Long = 0L
)
