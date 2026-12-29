package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.audio.AudioPreset
import com.example.audio.SilkDspConfig
import com.example.data.db.CineSilkDao
import com.example.data.db.CustomEqPresetEntity
import com.example.data.db.PlaybackProgressEntity
import com.example.data.db.SceneBookmarkEntity
import com.example.data.db.VideoProfileEntity
import com.example.data.prefs.PlayerPreferences
import com.example.data.prefs.UserPreferencesRepository
import com.example.player.AspectRatioMode
import com.example.player.SubtitleStyleConfig
import com.example.player.VisualProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val dspConfig: SilkDspConfig = SilkDspConfig(),
    val ambilightEnabled: Boolean = false,
    val spatializerEnabled: Boolean = false,
    val matchFrameRateEnabled: Boolean = false,
    val visualProfileId: String = VisualProfile.NORMAL.id,
    val aspectRatioId: String = AspectRatioMode.FIT.id,
    val doubleTapSeekSeconds: Int = 10,
    val autoNextEpisode: Boolean = true,
    val btLatencyMapJson: String = "{}",
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val customPresets: List<CustomEqPresetEntity> = emptyList(),
    val progress: List<PlaybackProgressEntity> = emptyList(),
    val videoProfiles: List<VideoProfileEntity> = emptyList(),
    val bookmarks: List<SceneBookmarkEntity> = emptyList()
)

object BackupSerializer {
    fun encode(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("format", "cinesilk_backup")
        root.put("version", payload.version)
        root.put("exportedAtMs", payload.exportedAtMs)

        root.put("dsp", JSONObject().apply {
            put("preset", payload.dspConfig.preset.id)
            put("voiceClarity", payload.dspConfig.voiceClarity)
            put("noiseAndBoomReduction", payload.dspConfig.noiseAndBoomReduction)
            put("earbudsSoftness", payload.dspConfig.earbudsSoftness)
            put("volumeBoostPercent", payload.dspConfig.volumeBoostPercent)
            put("eqBands", JSONArray(payload.dspConfig.eqBandsDb))
            put("audioDelayMs", payload.dspConfig.audioDelayMs)
            put("btAutoSwitchEnabled", payload.dspConfig.btAutoSwitchEnabled)
            put("btPreferredPreset", payload.dspConfig.btPreferredPreset.id)
        })

        root.put("prefs", JSONObject().apply {
            put("ambilightEnabled", payload.ambilightEnabled)
            put("spatializerEnabled", payload.spatializerEnabled)
            put("matchFrameRateEnabled", payload.matchFrameRateEnabled)
            put("visualProfileId", payload.visualProfileId)
            put("aspectRatioId", payload.aspectRatioId)
            put("doubleTapSeekSeconds", payload.doubleTapSeekSeconds)
            put("autoNextEpisode", payload.autoNextEpisode)
            put("btLatencyMapJson", payload.btLatencyMapJson)
            put("subFontSp", payload.subtitleStyle.fontSizeSp.toDouble())
            put("subColorArgb", payload.subtitleStyle.textColorArgb)
            put("subBgOpacity", payload.subtitleStyle.bgOpacity.toDouble())
            put("subShadow", payload.subtitleStyle.hasShadow)
            put("subDelayMs", payload.subtitleStyle.delayMs)
        })

        root.put("customPresets", JSONArray().apply {
            payload.customPresets.forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name)
                    put("voiceClarity", p.voiceClarity)
                    put("noiseReduction", p.noiseReduction)
                    put("earbudsSoftness", p.earbudsSoftness)
                    put("volumeBoostPercent", p.volumeBoostPercent)
                    put("bandsCsv", p.bandsCsv)
                })
            }
        })

        root.put("progress", JSONArray().apply {
            payload.progress.forEach { e ->
                put(JSONObject().apply {
                    put("mediaUri", e.mediaUri)
                    put("title", e.title)
                    put("isVideo", e.isVideo)
                    put("positionMs", e.positionMs)
                    put("durationMs", e.durationMs)
                    put("folderName", e.folderName)
                    put("lastPlayedAt", e.lastPlayedAt)
                })
            }
        })

        root.put("videoProfiles", JSONArray().apply {
            payload.videoProfiles.forEach { vp ->
                put(JSONObject().apply {
                    put("mediaUri", vp.mediaUri)
                    put("presetId", vp.presetId)
                    put("volumeBoostPercent", vp.volumeBoostPercent)
                    put("preferredAudioLang", vp.preferredAudioLang)
                    put("subtitleDelayMs", vp.subtitleDelayMs)
                    put("playbackSpeed", vp.playbackSpeed.toDouble())
                })
            }
        })

        root.put("bookmarks", JSONArray().apply {
            payload.bookmarks.forEach { bm ->
                put(JSONObject().apply {
                    put("mediaUri", bm.mediaUri)
                    put("positionMs", bm.positionMs)
                    put("note", bm.note)
                    put("thumbnailPath", bm.thumbnailPath)
                })
            }
        })

        return root.toString(2)
    }

    fun decode(rawJson: String): BackupPayload? {
        return try {
            val root = JSONObject(rawJson)
            if (root.optString("format") != "cinesilk_backup") return null

            val dspObj = root.optJSONObject("dsp")
            val eqList = mutableListOf<Float>()
            val eqArr = dspObj?.optJSONArray("eqBands")
            if (eqArr != null) {
                for (i in 0 until eqArr.length().coerceAtMost(10)) {
                    eqList.add(eqArr.optDouble(i, 0.0).toFloat())
                }
            }
            while (eqList.size < 10) eqList.add(0f)

            val dsp = SilkDspConfig(
                preset = AudioPreset.fromId(dspObj?.optString("preset", AudioPreset.NORMAL.id) ?: AudioPreset.NORMAL.id),
                voiceClarity = dspObj?.optInt("voiceClarity", 0) ?: 0,
                noiseAndBoomReduction = dspObj?.optInt("noiseAndBoomReduction", 0) ?: 0,
                earbudsSoftness = dspObj?.optInt("earbudsSoftness", 0) ?: 0,
                volumeBoostPercent = dspObj?.optInt("volumeBoostPercent", 100) ?: 100,
                eqBandsDb = eqList,
                audioDelayMs = dspObj?.optInt("audioDelayMs", 0) ?: 0,
                btAutoSwitchEnabled = dspObj?.optBoolean("btAutoSwitchEnabled", false) ?: false,
                btPreferredPreset = AudioPreset.fromId(
                    dspObj?.optString("btPreferredPreset", AudioPreset.EARBUDS_SILK.id) ?: AudioPreset.EARBUDS_SILK.id
                )
            )

            val prefsObj = root.optJSONObject("prefs")
            val presetsArr = root.optJSONArray("customPresets")
            val presets = buildList {
                if (presetsArr != null) {
                    for (i in 0 until presetsArr.length()) {
                        val o = presetsArr.getJSONObject(i)
                        add(
                            CustomEqPresetEntity(
                                name = o.optString("name", "Custom"),
                                voiceClarity = o.optInt("voiceClarity", 0),
                                noiseReduction = o.optInt("noiseReduction", 0),
                                earbudsSoftness = o.optInt("earbudsSoftness", 0),
                                volumeBoostPercent = o.optInt("volumeBoostPercent", 100),
                                bandsCsv = o.optString("bandsCsv", "0,0,0,0,0,0,0,0,0,0")
                            )
                        )
                    }
                }
            }

            val progArr = root.optJSONArray("progress")
            val progress = buildList {
                if (progArr != null) {
                    for (i in 0 until progArr.length()) {
                        val o = progArr.getJSONObject(i)
                        add(
                            PlaybackProgressEntity(
                                mediaUri = o.optString("mediaUri"),
                                title = o.optString("title", "Video"),
                                isVideo = o.optBoolean("isVideo", true),
                                positionMs = o.optLong("positionMs", 0L),
                                durationMs = o.optLong("durationMs", 0L),
                                folderName = o.optString("folderName", ""),
                                lastPlayedAt = o.optLong("lastPlayedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }

            val vpArr = root.optJSONArray("videoProfiles")
            val videoProfiles = buildList {
                if (vpArr != null) {
                    for (i in 0 until vpArr.length()) {
                        val o = vpArr.getJSONObject(i)
                        add(
                            VideoProfileEntity(
                                mediaUri = o.optString("mediaUri"),
                                presetId = o.optString("presetId", AudioPreset.NORMAL.id),
                                volumeBoostPercent = o.optInt("volumeBoostPercent", 100),
                                preferredAudioLang = o.optString("preferredAudioLang", ""),
                                subtitleDelayMs = o.optInt("subtitleDelayMs", 0),
                                playbackSpeed = o.optDouble("playbackSpeed", 1.0).toFloat()
                            )
                        )
                    }
                }
            }

            val bmArr = root.optJSONArray("bookmarks")
            val bookmarks = buildList {
                if (bmArr != null) {
                    for (i in 0 until bmArr.length()) {
                        val o = bmArr.getJSONObject(i)
                        add(
                            SceneBookmarkEntity(
                                mediaUri = o.optString("mediaUri"),
                                positionMs = o.optLong("positionMs", 0L),
                                note = o.optString("note", ""),
                                thumbnailPath = o.optString("thumbnailPath", "")
                            )
                        )
                    }
                }
            }

            BackupPayload(
                version = root.optInt("version", 1),
                exportedAtMs = root.optLong("exportedAtMs", 0L),
                dspConfig = dsp,
                ambilightEnabled = prefsObj?.optBoolean("ambilightEnabled", false) ?: false,
                spatializerEnabled = prefsObj?.optBoolean("spatializerEnabled", false) ?: false,
                matchFrameRateEnabled = prefsObj?.optBoolean("matchFrameRateEnabled", false) ?: false,
                visualProfileId = prefsObj?.optString("visualProfileId", VisualProfile.NORMAL.id) ?: VisualProfile.NORMAL.id,
                aspectRatioId = prefsObj?.optString("aspectRatioId", AspectRatioMode.FIT.id) ?: AspectRatioMode.FIT.id,
                doubleTapSeekSeconds = prefsObj?.optInt("doubleTapSeekSeconds", 10) ?: 10,
                autoNextEpisode = prefsObj?.optBoolean("autoNextEpisode", true) ?: true,
                btLatencyMapJson = prefsObj?.optString("btLatencyMapJson", "{}") ?: "{}",
                subtitleStyle = SubtitleStyleConfig(
                    fontSizeSp = prefsObj?.optDouble("subFontSp", 18.0)?.toFloat() ?: 18f,
                    textColorArgb = prefsObj?.optInt("subColorArgb", 0xFFFFFFFF.toInt()) ?: 0xFFFFFFFF.toInt(),
                    bgOpacity = prefsObj?.optDouble("subBgOpacity", 0.55)?.toFloat() ?: 0.55f,
                    hasShadow = prefsObj?.optBoolean("subShadow", true) ?: true,
                    delayMs = prefsObj?.optInt("subDelayMs", 0) ?: 0
                ),
                customPresets = presets,
                progress = progress,
                videoProfiles = videoProfiles,
                bookmarks = bookmarks
            )
        } catch (_: Throwable) {
            null
        }
    }
}

class BackupManager(
    private val context: Context,
    private val dao: CineSilkDao,
    private val prefs: UserPreferencesRepository
) {
    suspend fun exportToUri(targetUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dsp = prefs.silkDspConfig.first()
            val pp: PlayerPreferences = prefs.playerPreferences.first()
            val payload = BackupPayload(
                dspConfig = dsp,
                ambilightEnabled = pp.ambilightEnabled,
                spatializerEnabled = pp.spatializerEnabled,
                matchFrameRateEnabled = pp.matchFrameRateEnabled,
                visualProfileId = pp.visualProfile.id,
                aspectRatioId = pp.aspectRatioMode.id,
                doubleTapSeekSeconds = pp.doubleTapSeekSeconds,
                autoNextEpisode = pp.autoNextEpisode,
                btLatencyMapJson = pp.btLatencyMapJson,
                subtitleStyle = pp.subtitleStyle,
                customPresets = dao.getAllCustomPresetsOnce(),
                progress = dao.getAllProgressOnce(),
                videoProfiles = dao.getAllVideoProfilesOnce(),
                bookmarks = dao.getAllSceneBookmarksOnce()
            )
            val json = BackupSerializer.encode(payload)
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open destination file.")
            "Exported ${payload.progress.size} resume items & ${payload.customPresets.size} custom presets."
        }
    }

    suspend fun importFromUri(sourceUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Cannot read backup file.")
            val payload = BackupSerializer.decode(raw) ?: error("Invalid CineSilk backup JSON.")
            prefs.saveSilkDspConfig(payload.dspConfig)
            prefs.saveAmbilightEnabled(payload.ambilightEnabled)
            prefs.saveSpatializerEnabled(payload.spatializerEnabled)
            prefs.saveMatchFrameRateEnabled(payload.matchFrameRateEnabled)
            prefs.saveVisualProfile(VisualProfile.fromId(payload.visualProfileId))
            prefs.saveAspectRatio(AspectRatioMode.fromId(payload.aspectRatioId))
            prefs.saveDoubleTapSeconds(payload.doubleTapSeekSeconds)
            prefs.saveAutoNextEpisode(payload.autoNextEpisode)
            prefs.saveBtLatencyMapJson(payload.btLatencyMapJson)
            prefs.saveSubtitleStyle(payload.subtitleStyle)
            payload.customPresets.forEach { dao.insertCustomPreset(it) }
            payload.progress.forEach { if (it.mediaUri.isNotBlank()) dao.upsertProgress(it) }
            payload.videoProfiles.forEach { if (it.mediaUri.isNotBlank()) dao.upsertVideoProfile(it) }
            payload.bookmarks.forEach { if (it.mediaUri.isNotBlank()) dao.insertSceneBookmark(it) }
            "Restored ${payload.progress.size} resume points, ${payload.customPresets.size} presets & ${payload.bookmarks.size} bookmarks."
        }
    }
}
