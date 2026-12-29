package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CineSilkDao {

    // Playback progress
    @Query("SELECT * FROM playback_progress ORDER BY lastPlayedAt DESC")
    fun observeAllProgress(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress ORDER BY lastPlayedAt DESC")
    suspend fun getAllProgressOnce(): List<PlaybackProgressEntity>

    @Query("SELECT * FROM playback_progress WHERE isVideo = 1 AND positionMs > 3000 ORDER BY lastPlayedAt DESC LIMIT 15")
    fun observeContinueWatching(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE mediaUri = :uri LIMIT 1")
    suspend fun getProgress(uri: String): PlaybackProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: PlaybackProgressEntity)

    @Query("DELETE FROM playback_progress WHERE mediaUri = :uri")
    suspend fun deleteProgress(uri: String)

    // Custom EQ presets
    @Query("SELECT * FROM custom_eq_presets ORDER BY createdAt DESC")
    fun observeCustomPresets(): Flow<List<CustomEqPresetEntity>>

    @Query("SELECT * FROM custom_eq_presets ORDER BY createdAt DESC")
    suspend fun getAllCustomPresetsOnce(): List<CustomEqPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomPreset(preset: CustomEqPresetEntity)

    @Query("DELETE FROM custom_eq_presets WHERE id = :id")
    suspend fun deleteCustomPreset(id: Int)

    // Private Vault
    @Query("SELECT * FROM vault_items ORDER BY addedAt DESC")
    fun observeVaultItems(): Flow<List<VaultItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaultItem(item: VaultItemEntity)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteVaultItem(id: String)

    // Per-Video Audio & Playback Profile Memory
    @Query("SELECT * FROM video_profiles WHERE mediaUri = :uri LIMIT 1")
    suspend fun getVideoProfile(uri: String): VideoProfileEntity?

    @Query("SELECT * FROM video_profiles ORDER BY updatedAt DESC")
    suspend fun getAllVideoProfilesOnce(): List<VideoProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideoProfile(profile: VideoProfileEntity)

    // Scene Bookmarks
    @Query("SELECT * FROM scene_bookmarks WHERE mediaUri = :uri ORDER BY positionMs ASC")
    fun observeSceneBookmarks(uri: String): Flow<List<SceneBookmarkEntity>>

    @Query("SELECT * FROM scene_bookmarks ORDER BY createdAt DESC")
    suspend fun getAllSceneBookmarksOnce(): List<SceneBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSceneBookmark(bookmark: SceneBookmarkEntity)

    @Query("DELETE FROM scene_bookmarks WHERE id = :id")
    suspend fun deleteSceneBookmark(id: Int)

    // Live TV Playlists & Channel Favorites / Recents
    @Query("SELECT * FROM live_playlists ORDER BY updatedAt DESC")
    fun observeLivePlaylists(): Flow<List<LiveTvPlaylistEntity>>

    @Query("SELECT * FROM live_playlists ORDER BY updatedAt DESC")
    suspend fun getAllLivePlaylistsOnce(): List<LiveTvPlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLivePlaylist(playlist: LiveTvPlaylistEntity)

    @Query("DELETE FROM live_playlists WHERE id = :id")
    suspend fun deleteLivePlaylist(id: Int)

    @Query("SELECT * FROM live_channel_state")
    fun observeLiveChannelStates(): Flow<List<LiveChannelStateEntity>>

    @Query("SELECT * FROM live_channel_state WHERE streamUrl = :url LIMIT 1")
    suspend fun getLiveChannelState(url: String): LiveChannelStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLiveChannelState(state: LiveChannelStateEntity)
}
