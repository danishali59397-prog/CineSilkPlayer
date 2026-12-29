package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPreset
import com.example.audio.BluetoothLatencyStore
import com.example.audio.SilkDspConfig
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupSerializer
import com.example.data.db.CustomEqPresetEntity
import com.example.data.db.PlaybackProgressEntity
import com.example.data.db.SceneBookmarkEntity
import com.example.data.db.VideoProfileEntity
import com.example.data.media.LibraryFileActions
import com.example.data.media.MediaStoreScanner
import com.example.data.media.VideoItem
import com.example.data.media.VideoSortMode
import com.example.data.vault.VaultManager
import com.example.update.UpdateVersionLogic
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches CineSilk Player`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CineSilk Player", context.getString(R.string.app_name))
    }

    @Test
    fun `vault pin hashing is deterministic and salted`() {
        val h1 = VaultManager.hashPin("4829")
        val h2 = VaultManager.hashPin("4829")
        val h3 = VaultManager.hashPin("1234")
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
        assertNotEquals("4829", h1)
    }

    @Test
    fun `folder grouping sorts episodes naturally`() {
        val sample = listOf(
            VideoItem(1, Uri.parse("content://v/1"), "Episode 10", "Show", "/Movies/Show", 1000, 100, 1920, 1080, "video/mp4", 1),
            VideoItem(2, Uri.parse("content://v/2"), "Episode 2", "Show", "/Movies/Show", 1000, 100, 1920, 1080, "video/mp4", 2),
            VideoItem(3, Uri.parse("content://v/3"), "Episode 1", "Show", "/Movies/Show", 1000, 100, 1920, 1080, "video/mp4", 3)
        )
        val grouped = MediaStoreScanner.groupFolders(sample)
        assertEquals(1, grouped.size)
        assertEquals(listOf("Episode 1", "Episode 2", "Episode 10"), grouped[0].videos.map { it.title })
    }

    @Test
    fun `parse version json parses valid payload and rejects invalid json`() {
        val parsed = UpdateVersionLogic.parseVersionJson(
            """{"versionCode": 42, "versionName": "1.0.42", "apkName": "CineSilkPlayer.apk"}"""
        )
        assertEquals(Triple(42, "1.0.42", "CineSilkPlayer.apk"), parsed)
        assertNull(UpdateVersionLogic.parseVersionJson("""{"versionCode": 0}"""))
        assertNull(UpdateVersionLogic.parseVersionJson("not-json"))
    }

    @Test
    fun `bluetooth latency map stores and retrieves per device offsets`() {
        var json = "{}"
        json = BluetoothLatencyStore.putOffsetForDevice(json, "Pixel Buds Pro", 145)
        json = BluetoothLatencyStore.putOffsetForDevice(json, "AirPods Max", 95)
        assertEquals(145, BluetoothLatencyStore.getOffsetForDevice(json, "Pixel Buds Pro"))
        assertEquals(95, BluetoothLatencyStore.getOffsetForDevice(json, "AirPods Max"))
        assertNull(BluetoothLatencyStore.getOffsetForDevice(json, "Unknown Device"))
    }

    @Test
    fun `backup serializer round trips dsp presets profiles progress and bookmarks`() {
        val original = BackupPayload(
            version = 1,
            exportedAtMs = 1_700_000_000_000L,
            dspConfig = SilkDspConfig(
                preset = AudioPreset.EARBUDS_SILK,
                voiceClarity = 72,
                noiseAndBoomReduction = 55,
                earbudsSoftness = 88,
                volumeBoostPercent = 135,
                eqBandsDb = listOf(2f, 1.5f, 0f, -1f, 1f, 2f, 1f, -1.5f, -2f, 0f),
                audioDelayMs = 120,
                btAutoSwitchEnabled = true,
                btPreferredPreset = AudioPreset.CRYSTAL_DIALOGUE
            ),
            ambilightEnabled = true,
            spatializerEnabled = true,
            matchFrameRateEnabled = true,
            btLatencyMapJson = """{"Sony WF":140}""",
            customPresets = listOf(CustomEqPresetEntity(name = "Night Bass", voiceClarity = 40, noiseReduction = 60, earbudsSoftness = 80, volumeBoostPercent = 110, bandsCsv = "1,2,0,0,0,0,0,0,0,0")),
            progress = listOf(PlaybackProgressEntity("content://m/1", "Dune", true, 45000L, 120000L, "Movies", 123456L)),
            videoProfiles = listOf(VideoProfileEntity("content://m/1", AudioPreset.NIGHT_CINEMA.id, 125, "eng", -250, 1.25f)),
            bookmarks = listOf(SceneBookmarkEntity(mediaUri = "content://m/1", positionMs = 30000L, note = "Sandworm", thumbnailPath = ""))
        )
        val encoded = BackupSerializer.encode(original)
        val decoded = BackupSerializer.decode(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(AudioPreset.EARBUDS_SILK, decoded.dspConfig.preset)
        assertEquals(72, decoded.dspConfig.voiceClarity)
        assertEquals(120, decoded.dspConfig.audioDelayMs)
        assertTrue(decoded.ambilightEnabled)
        assertTrue(decoded.spatializerEnabled)
        assertTrue(decoded.matchFrameRateEnabled)
        assertEquals(1, decoded.customPresets.size)
        assertEquals("Night Bass", decoded.customPresets[0].name)
        assertEquals(45000L, decoded.progress[0].positionMs)
        assertEquals(AudioPreset.NIGHT_CINEMA.id, decoded.videoProfiles[0].presetId)
        assertEquals("Sandworm", decoded.bookmarks[0].note)
        assertNull(BackupSerializer.decode("""{"format":"other"}"""))
    }

    @Test
    fun `library sort videos supports all four modes`() {
        val v1 = VideoItem(1, Uri.parse("content://v/1"), "Zulu", "F", "/F", 5000, 300, 1920, 1080, "video/mp4", 10)
        val v2 = VideoItem(2, Uri.parse("content://v/2"), "Alpha", "F", "/F", 2000, 900, 1920, 1080, "video/mp4", 30)
        val v3 = VideoItem(3, Uri.parse("content://v/3"), "Mid", "F", "/F", 9000, 100, 1920, 1080, "video/mp4", 20)
        val all = listOf(v1, v2, v3)
        assertEquals(listOf("Alpha", "Mid", "Zulu"), LibraryFileActions.sortVideos(all, VideoSortMode.NEWEST).map { it.title })
        assertEquals(listOf("Alpha", "Mid", "Zulu"), LibraryFileActions.sortVideos(all, VideoSortMode.NAME).map { it.title })
        assertEquals(listOf("Alpha", "Zulu", "Mid"), LibraryFileActions.sortVideos(all, VideoSortMode.SIZE).map { it.title })
        assertEquals(listOf("Mid", "Zulu", "Alpha"), LibraryFileActions.sortVideos(all, VideoSortMode.DURATION).map { it.title })
    }
}
