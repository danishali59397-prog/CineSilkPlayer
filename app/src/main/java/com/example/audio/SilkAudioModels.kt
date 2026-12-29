package com.example.audio

import kotlin.math.abs

/**
 * 10-band ISO graphic equalizer center frequencies (Hz) used by CineSilk Silk DSP Engine.
 */
val SILK_EQ_FREQUENCIES_HZ = floatArrayOf(
    31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
)

val SILK_EQ_LABELS = listOf(
    "31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"
)

enum class AudioPreset(
    val id: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val isDefaultBypass: Boolean = false
) {
    NORMAL(
        id = "normal",
        displayName = "Normal (Original)",
        shortName = "Normal",
        subtitle = "Clean, untouched original audio bypass",
        isDefaultBypass = true
    ),
    EARBUDS_SILK(
        id = "earbuds_silk",
        displayName = "Earbuds Silk",
        shortName = "Silk",
        subtitle = "Soft-to-soft wireless tuning: tames harsh 6–8 kHz peaks, warm sub-bass, velvety limiter"
    ),
    CRYSTAL_DIALOGUE(
        id = "crystal_dialogue",
        displayName = "Crystal Dialogue",
        shortName = "Dialogue",
        subtitle = "Elevates 1–4 kHz speech while suppressing rumble, explosions & crowd clutter"
    ),
    NIGHT_CINEMA(
        id = "night_cinema",
        displayName = "Night Cinema",
        shortName = "Night",
        subtitle = "Gentle dynamic leveling keeps whispers clear and sudden action peaks soft"
    ),
    MUSIC_STUDIO(
        id = "music_studio",
        displayName = "Music Studio",
        shortName = "Studio",
        subtitle = "Silky, balanced audiophile contour for songs and music videos"
    ),
    CUSTOM_PRO(
        id = "custom_pro",
        displayName = "Custom Pro",
        shortName = "Custom",
        subtitle = "Your personalized 10-band EQ & fine-tuned DSP curve"
    );

    companion object {
        fun fromId(id: String): AudioPreset = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

data class SilkDspConfig(
    val preset: AudioPreset = AudioPreset.NORMAL,
    val voiceClarity: Int = 0,              // 0..100
    val noiseAndBoomReduction: Int = 0,     // 0..100
    val earbudsSoftness: Int = 0,           // 0..100
    val volumeBoostPercent: Int = 100,      // 100..200 (safe anti-clipping limiter)
    val eqBandsDb: List<Float> = List(10) { 0f }, // -12f..+12f per band
    val audioDelayMs: Int = 0,              // -500..+500 ms
    val btAutoSwitchEnabled: Boolean = false,
    val btPreferredPreset: AudioPreset = AudioPreset.EARBUDS_SILK
)

/**
 * Pure acoustic parameter model passed into Android DynamicsProcessing or fallback effects.
 */
data class ComputedDspParameters(
    val bypass: Boolean,
    val bandGainsDb: FloatArray,         // 10 bands, clamped -12..+12 dB
    val inputGainDb: Float,              // 0..+8 dB safe gain
    val mbcEnabled: Boolean,
    val mbcThresholdsDb: FloatArray,     // 4 bands: Sub/Bass, LowMid, Speech, Air/High
    val mbcRatios: FloatArray,           // 4 bands
    val mbcMakeUpDb: FloatArray,         // 4 bands
    val limiterEnabled: Boolean,
    val limiterThresholdDb: Float,       // soft-knee safety ceiling
    val limiterRatio: Float,
    val limiterAttackMs: Float,
    val limiterReleaseMs: Float,
    val limiterPostGainDb: Float
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ComputedDspParameters) return false
        return bypass == other.bypass &&
            bandGainsDb.contentEquals(other.bandGainsDb) &&
            inputGainDb == other.inputGainDb &&
            mbcEnabled == other.mbcEnabled &&
            mbcThresholdsDb.contentEquals(other.mbcThresholdsDb) &&
            mbcRatios.contentEquals(other.mbcRatios) &&
            mbcMakeUpDb.contentEquals(other.mbcMakeUpDb) &&
            limiterEnabled == other.limiterEnabled &&
            limiterThresholdDb == other.limiterThresholdDb &&
            limiterRatio == other.limiterRatio &&
            limiterAttackMs == other.limiterAttackMs &&
            limiterReleaseMs == other.limiterReleaseMs &&
            limiterPostGainDb == other.limiterPostGainDb
    }

    override fun hashCode(): Int {
        var result = bypass.hashCode()
        result = 31 * result + bandGainsDb.contentHashCode()
        result = 31 * result + inputGainDb.hashCode()
        result = 31 * result + mbcEnabled.hashCode()
        return result
    }
}

/**
 * Pure Kotlin DSP curve calculator — cleanly unit-tested without Android framework mocks.
 */
object SilkDspCurveCalculator {

    const val MIN_BAND_DB = -12f
    const val MAX_BAND_DB = 12f
    const val MIN_BOOST_PERCENT = 100
    const val MAX_BOOST_PERCENT = 200
    const val MIN_DELAY_MS = -500
    const val MAX_DELAY_MS = 500

    fun presetDefaults(preset: AudioPreset): SilkDspConfig {
        return when (preset) {
            AudioPreset.NORMAL -> SilkDspConfig(
                preset = AudioPreset.NORMAL,
                voiceClarity = 0,
                noiseAndBoomReduction = 0,
                earbudsSoftness = 0,
                volumeBoostPercent = 100,
                eqBandsDb = List(10) { 0f }
            )
            AudioPreset.EARBUDS_SILK -> SilkDspConfig(
                preset = AudioPreset.EARBUDS_SILK,
                voiceClarity = 30,
                noiseAndBoomReduction = 25,
                earbudsSoftness = 82,
                volumeBoostPercent = 105,
                // Warm controlled sub-bass, smooth mids, noticeable gentle dip around 4k-8kHz
                eqBandsDb = listOf(1.8f, 2.4f, 1.4f, 0.2f, 0.0f, 0.6f, 0.8f, -1.6f, -3.2f, -1.4f)
            )
            AudioPreset.CRYSTAL_DIALOGUE -> SilkDspConfig(
                preset = AudioPreset.CRYSTAL_DIALOGUE,
                voiceClarity = 88,
                noiseAndBoomReduction = 78,
                earbudsSoftness = 55,
                volumeBoostPercent = 115,
                // High-pass rumble roll-off, clean 1-4kHz speech focus, soft upper highs
                eqBandsDb = listOf(-4.5f, -3.5f, -2.0f, -0.8f, 1.2f, 3.6f, 4.4f, 2.8f, -2.4f, -3.0f)
            )
            AudioPreset.NIGHT_CINEMA -> SilkDspConfig(
                preset = AudioPreset.NIGHT_CINEMA,
                voiceClarity = 70,
                noiseAndBoomReduction = 85,
                earbudsSoftness = 75,
                volumeBoostPercent = 120,
                // Tame sub-boom & sharp spikes, lift gentle dialogue presence
                eqBandsDb = listOf(-5.0f, -3.5f, -1.2f, 0.0f, 1.0f, 2.8f, 3.4f, 1.4f, -2.8f, -3.5f)
            )
            AudioPreset.MUSIC_STUDIO -> SilkDspConfig(
                preset = AudioPreset.MUSIC_STUDIO,
                voiceClarity = 25,
                noiseAndBoomReduction = 15,
                earbudsSoftness = 50,
                volumeBoostPercent = 100,
                // Rich silky V-contour with gentle air and fatigue-free treble
                eqBandsDb = listOf(2.2f, 2.8f, 1.6f, -0.4f, -0.6f, 0.4f, 1.2f, 0.8f, -0.6f, 1.6f)
            )
            AudioPreset.CUSTOM_PRO -> SilkDspConfig(
                preset = AudioPreset.CUSTOM_PRO,
                voiceClarity = 40,
                noiseAndBoomReduction = 30,
                earbudsSoftness = 40,
                volumeBoostPercent = 100,
                eqBandsDb = List(10) { 0f }
            )
        }
    }

    fun compute(config: SilkDspConfig): ComputedDspParameters {
        val isUntouchedNormal = config.preset == AudioPreset.NORMAL &&
            config.volumeBoostPercent <= 100 &&
            config.voiceClarity == 0 &&
            config.noiseAndBoomReduction == 0 &&
            config.earbudsSoftness == 0 &&
            config.eqBandsDb.all { abs(it) < 0.05f }

        if (isUntouchedNormal) {
            return ComputedDspParameters(
                bypass = true,
                bandGainsDb = FloatArray(10) { 0f },
                inputGainDb = 0f,
                mbcEnabled = false,
                mbcThresholdsDb = floatArrayOf(-12f, -12f, -12f, -12f),
                mbcRatios = floatArrayOf(1f, 1f, 1f, 1f),
                mbcMakeUpDb = floatArrayOf(0f, 0f, 0f, 0f),
                limiterEnabled = false,
                limiterThresholdDb = -0.5f,
                limiterRatio = 1f,
                limiterAttackMs = 5f,
                limiterReleaseMs = 80f,
                limiterPostGainDb = 0f
            )
        }

        val voice = (config.voiceClarity.coerceIn(0, 100)) / 100f
        val noise = (config.noiseAndBoomReduction.coerceIn(0, 100)) / 100f
        val soft = (config.earbudsSoftness.coerceIn(0, 100)) / 100f
        val boostNorm = (config.volumeBoostPercent.coerceIn(MIN_BOOST_PERCENT, MAX_BOOST_PERCENT) - 100) / 100f

        val gains = FloatArray(10) { idx ->
            val base = config.eqBandsDb.getOrElse(idx) { 0f }
            val modifier = when (config.preset) {
                // In preset modes, slider fine-tuning subtly blends on top of the EQ contour
                AudioPreset.EARBUDS_SILK,
                AudioPreset.CRYSTAL_DIALOGUE,
                AudioPreset.NIGHT_CINEMA,
                AudioPreset.MUSIC_STUDIO,
                AudioPreset.CUSTOM_PRO -> {
                    when (idx) {
                        0 -> (soft * 1.0f) - (noise * 2.5f)        // 31Hz sub-rumble
                        1 -> (soft * 1.2f) - (noise * 2.0f)        // 62Hz boom
                        2 -> (soft * 0.6f) - (noise * 1.1f)        // 125Hz mud
                        3 -> -(noise * 0.7f) + (voice * 0.3f)      // 250Hz warmth/boxiness
                        4 -> voice * 0.8f                          // 500Hz vocal body
                        5 -> voice * 2.0f                          // 1kHz speech core
                        6 -> voice * 2.4f                          // 2kHz vocal clarity
                        7 -> (voice * 1.4f) - (soft * 0.8f)        // 4kHz articulation vs bite
                        8 -> -(soft * 2.6f) - (noise * 1.0f)       // 8kHz sibilance softening
                        9 -> -(soft * 1.4f) - (noise * 1.0f)       // 16kHz harsh air smoothing
                        else -> 0f
                    }
                }
                AudioPreset.NORMAL -> 0f
            }
            // Prevent excessive stacking when presets already include strong EQ shapes
            val blended = if (config.preset == AudioPreset.CUSTOM_PRO || config.preset == AudioPreset.NORMAL) {
                base + modifier
            } else {
                base + (modifier * 0.45f)
            }
            blended.coerceIn(MIN_BAND_DB, MAX_BAND_DB)
        }

        // Multiband dynamic compressor smooths sudden loud booms/screams while lifting quiet dialogue
        val nightFactor = if (config.preset == AudioPreset.NIGHT_CINEMA) 1f else 0f
        val mbcEnabled = voice > 0.1f || noise > 0.1f || soft > 0.25f || nightFactor > 0f
        val mbcThresholds = floatArrayOf(
            (-16f - noise * 12f - nightFactor * 6f).coerceIn(-36f, -6f), // Bass/Boom band
            (-18f - noise * 8f - nightFactor * 6f).coerceIn(-34f, -8f),  // Low-Mid band
            (-20f - voice * 8f - nightFactor * 8f).coerceIn(-36f, -10f), // Speech clarity band
            (-17f - soft * 10f - nightFactor * 6f).coerceIn(-34f, -8f)   // Sibilance/High band
        )
        val mbcRatios = floatArrayOf(
            (1.6f + noise * 2.6f + nightFactor * 2.5f).coerceIn(1f, 8f),
            (1.4f + noise * 1.8f + nightFactor * 2.2f).coerceIn(1f, 6f),
            (1.5f + voice * 1.8f + nightFactor * 2.5f).coerceIn(1f, 6f),
            (1.6f + soft * 2.2f + noise * 1.2f).coerceIn(1f, 7f)
        )
        val mbcMakeUp = floatArrayOf(
            (soft * 0.8f - noise * 0.8f).coerceIn(-2f, 2f),
            (voice * 0.6f + nightFactor * 1.0f).coerceIn(0f, 3f),
            (voice * 2.8f + nightFactor * 2.6f).coerceIn(0f, 5f),
            (0f).coerceIn(0f, 1.5f)
        )

        // Safe volume boost (0 to +7.5 dB) paired with soft-knee anti-clipping limiter
        val inputGainDb = (boostNorm * 7.5f).coerceIn(0f, 7.5f)
        val limiterEnabled = soft > 0.15f || boostNorm > 0f || nightFactor > 0f || noise > 0.3f
        val limiterThresholdDb = when {
            nightFactor > 0f -> -6.0f
            boostNorm > 0.5f -> -3.5f
            soft > 0.5f -> -3.0f
            else -> -1.5f
        }
        val limiterRatio = if (boostNorm > 0.2f || nightFactor > 0f) 6.5f else 4.0f
        val limiterAttackMs = 3.5f
        val limiterReleaseMs = 95f + (soft * 70f)

        return ComputedDspParameters(
            bypass = false,
            bandGainsDb = gains,
            inputGainDb = inputGainDb,
            mbcEnabled = mbcEnabled,
            mbcThresholdsDb = mbcThresholds,
            mbcRatios = mbcRatios,
            mbcMakeUpDb = mbcMakeUp,
            limiterEnabled = limiterEnabled,
            limiterThresholdDb = limiterThresholdDb,
            limiterRatio = limiterRatio,
            limiterAttackMs = limiterAttackMs,
            limiterReleaseMs = limiterReleaseMs,
            limiterPostGainDb = 0f
        )
    }

    fun formatGainDb(db: Float): String {
        val rounded = (kotlin.math.round(db * 10f) / 10f)
        return if (rounded > 0f) "+%.1f".format(rounded) else "%.1f".format(rounded)
    }
}
