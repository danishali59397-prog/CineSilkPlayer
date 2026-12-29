package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.AudioPreset
import com.example.audio.SilkDspConfig
import com.example.data.media.VideoSortMode
import com.example.player.AspectRatioMode
import com.example.player.SubtitleStyleConfig
import com.example.player.VisualProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cinesilk_prefs")

data class PlayerPreferences(
    val visualProfile: VisualProfile = VisualProfile.NORMAL,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val doubleTapSeekSeconds: Int = 10,
    val autoNextEpisode: Boolean = true,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val vaultPinHash: String? = null,
    val vaultFlagSecure: Boolean = false,
    val ambilightEnabled: Boolean = false,
    val spatializerEnabled: Boolean = false,
    val ambientKnockAlertEnabled: Boolean = false,
    val matchFrameRateEnabled: Boolean = false,
    val btLatencyMapJson: String = "{}",
    val customGithubRepo: String = "",
    val videoSortMode: VideoSortMode = VideoSortMode.NEWEST
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val AUDIO_PRESET = stringPreferencesKey("audio_preset")
        val VOICE_CLARITY = intPreferencesKey("voice_clarity")
        val NOISE_REDUCTION = intPreferencesKey("noise_reduction")
        val EARBUDS_SOFTNESS = intPreferencesKey("earbuds_softness")
        val VOLUME_BOOST = intPreferencesKey("volume_boost")
        val EQ_BANDS_CSV = stringPreferencesKey("eq_bands_csv")
        val AUDIO_DELAY_MS = intPreferencesKey("audio_delay_ms")
        val BT_AUTO_SWITCH = booleanPreferencesKey("bt_auto_switch")
        val BT_PREFERRED_PRESET = stringPreferencesKey("bt_preferred_preset")

        val VISUAL_PROFILE = stringPreferencesKey("visual_profile")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val DOUBLE_TAP_SECONDS = intPreferencesKey("double_tap_seconds")
        val AUTO_NEXT_EPISODE = booleanPreferencesKey("auto_next_episode")

        val SUB_FONT_SP = floatPreferencesKey("sub_font_sp")
        val SUB_COLOR_ARGB = intPreferencesKey("sub_color_argb")
        val SUB_BG_OPACITY = floatPreferencesKey("sub_bg_opacity")
        val SUB_SHADOW = booleanPreferencesKey("sub_shadow")
        val SUB_DELAY_MS = intPreferencesKey("sub_delay_ms")

        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_FLAG_SECURE = booleanPreferencesKey("vault_flag_secure")

        val AMBILIGHT_ENABLED = booleanPreferencesKey("ambilight_enabled")
        val SPATIALIZER_ENABLED = booleanPreferencesKey("spatializer_enabled")
        val KNOCK_ALERT_ENABLED = booleanPreferencesKey("knock_alert_enabled")
        val MATCH_FRAME_RATE = booleanPreferencesKey("match_frame_rate")
        val BT_LATENCY_MAP_JSON = stringPreferencesKey("bt_latency_map_json")
        val CUSTOM_GITHUB_REPO = stringPreferencesKey("custom_github_repo")
        val VIDEO_SORT_MODE = stringPreferencesKey("video_sort_mode")
    }

    val silkDspConfig: Flow<SilkDspConfig> = context.dataStore.data.map { p ->
        val preset = AudioPreset.fromId(p[Keys.AUDIO_PRESET] ?: AudioPreset.NORMAL.id)
        val csv = p[Keys.EQ_BANDS_CSV]
        val bands = if (!csv.isNullOrBlank()) {
            csv.split(",").mapNotNull { it.toFloatOrNull() }.take(10).let { list ->
                if (list.size == 10) list else List(10) { 0f }
            }
        } else {
            List(10) { 0f }
        }
        SilkDspConfig(
            preset = preset,
            voiceClarity = p[Keys.VOICE_CLARITY] ?: 0,
            noiseAndBoomReduction = p[Keys.NOISE_REDUCTION] ?: 0,
            earbudsSoftness = p[Keys.EARBUDS_SOFTNESS] ?: 0,
            volumeBoostPercent = p[Keys.VOLUME_BOOST] ?: 100,
            eqBandsDb = bands,
            audioDelayMs = p[Keys.AUDIO_DELAY_MS] ?: 0,
            btAutoSwitchEnabled = p[Keys.BT_AUTO_SWITCH] ?: false,
            btPreferredPreset = AudioPreset.fromId(
                p[Keys.BT_PREFERRED_PRESET] ?: AudioPreset.EARBUDS_SILK.id
            )
        )
    }

    val playerPreferences: Flow<PlayerPreferences> = context.dataStore.data.map { p ->
        PlayerPreferences(
            visualProfile = VisualProfile.fromId(p[Keys.VISUAL_PROFILE] ?: VisualProfile.NORMAL.id),
            aspectRatioMode = AspectRatioMode.fromId(p[Keys.ASPECT_RATIO] ?: AspectRatioMode.FIT.id),
            doubleTapSeekSeconds = (p[Keys.DOUBLE_TAP_SECONDS] ?: 10).coerceIn(5, 30),
            autoNextEpisode = p[Keys.AUTO_NEXT_EPISODE] ?: true,
            subtitleStyle = SubtitleStyleConfig(
                fontSizeSp = p[Keys.SUB_FONT_SP] ?: 18f,
                textColorArgb = p[Keys.SUB_COLOR_ARGB] ?: 0xFFFFFFFF.toInt(),
                bgOpacity = p[Keys.SUB_BG_OPACITY] ?: 0.55f,
                hasShadow = p[Keys.SUB_SHADOW] ?: true,
                delayMs = p[Keys.SUB_DELAY_MS] ?: 0
            ),
            vaultPinHash = p[Keys.VAULT_PIN_HASH],
            vaultFlagSecure = p[Keys.VAULT_FLAG_SECURE] ?: false,
            ambilightEnabled = p[Keys.AMBILIGHT_ENABLED] ?: false,
            spatializerEnabled = p[Keys.SPATIALIZER_ENABLED] ?: false,
            ambientKnockAlertEnabled = p[Keys.KNOCK_ALERT_ENABLED] ?: false,
            matchFrameRateEnabled = p[Keys.MATCH_FRAME_RATE] ?: false,
            btLatencyMapJson = p[Keys.BT_LATENCY_MAP_JSON] ?: "{}",
            customGithubRepo = p[Keys.CUSTOM_GITHUB_REPO] ?: "",
            videoSortMode = VideoSortMode.fromId(p[Keys.VIDEO_SORT_MODE] ?: VideoSortMode.NEWEST.id)
        )
    }

    suspend fun saveSilkDspConfig(config: SilkDspConfig) {
        context.dataStore.edit { p ->
            p[Keys.AUDIO_PRESET] = config.preset.id
            p[Keys.VOICE_CLARITY] = config.voiceClarity.coerceIn(0, 100)
            p[Keys.NOISE_REDUCTION] = config.noiseAndBoomReduction.coerceIn(0, 100)
            p[Keys.EARBUDS_SOFTNESS] = config.earbudsSoftness.coerceIn(0, 100)
            p[Keys.VOLUME_BOOST] = config.volumeBoostPercent.coerceIn(100, 200)
            p[Keys.EQ_BANDS_CSV] = config.eqBandsDb.joinToString(",")
            p[Keys.AUDIO_DELAY_MS] = config.audioDelayMs.coerceIn(-500, 500)
            p[Keys.BT_AUTO_SWITCH] = config.btAutoSwitchEnabled
            p[Keys.BT_PREFERRED_PRESET] = config.btPreferredPreset.id
        }
    }

    suspend fun saveVisualProfile(profile: VisualProfile) {
        context.dataStore.edit { it[Keys.VISUAL_PROFILE] = profile.id }
    }

    suspend fun saveAspectRatio(mode: AspectRatioMode) {
        context.dataStore.edit { it[Keys.ASPECT_RATIO] = mode.id }
    }

    suspend fun saveDoubleTapSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.DOUBLE_TAP_SECONDS] = seconds.coerceIn(5, 30) }
    }

    suspend fun saveAutoNextEpisode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_NEXT_EPISODE] = enabled }
    }

    suspend fun saveSubtitleStyle(style: SubtitleStyleConfig) {
        context.dataStore.edit { p ->
            p[Keys.SUB_FONT_SP] = style.fontSizeSp.coerceIn(12f, 36f)
            p[Keys.SUB_COLOR_ARGB] = style.textColorArgb
            p[Keys.SUB_BG_OPACITY] = style.bgOpacity.coerceIn(0f, 1f)
            p[Keys.SUB_SHADOW] = style.hasShadow
            p[Keys.SUB_DELAY_MS] = style.delayMs.coerceIn(-5000, 5000)
        }
    }

    suspend fun saveVaultPinHash(hash: String?) {
        context.dataStore.edit { p ->
            if (hash == null) p.remove(Keys.VAULT_PIN_HASH) else p[Keys.VAULT_PIN_HASH] = hash
        }
    }

    suspend fun saveVaultFlagSecure(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VAULT_FLAG_SECURE] = enabled }
    }

    suspend fun saveAmbilightEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMBILIGHT_ENABLED] = enabled }
    }

    suspend fun saveSpatializerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPATIALIZER_ENABLED] = enabled }
    }

    suspend fun saveAmbientKnockAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KNOCK_ALERT_ENABLED] = enabled }
    }

    suspend fun saveMatchFrameRateEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MATCH_FRAME_RATE] = enabled }
    }

    suspend fun saveBtLatencyMapJson(json: String) {
        context.dataStore.edit { it[Keys.BT_LATENCY_MAP_JSON] = json }
    }

    suspend fun saveCustomGithubRepo(repo: String) {
        context.dataStore.edit { it[Keys.CUSTOM_GITHUB_REPO] = repo.trim() }
    }

    suspend fun saveVideoSortMode(mode: VideoSortMode) {
        context.dataStore.edit { it[Keys.VIDEO_SORT_MODE] = mode.id }
    }
}
