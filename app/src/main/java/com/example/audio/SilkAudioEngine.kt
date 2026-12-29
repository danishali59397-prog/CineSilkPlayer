package com.example.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class SilkEngineStatus(
    val attachedSessionId: Int = 0,
    val backend: String = "Standby",
    val isBypassed: Boolean = true,
    val lastError: String? = null
)

/**
 * Real-time DSP audio engine attached to ExoPlayer's audioSessionId.
 *
 * Uses Android's DynamicsProcessing API (API 28+: 10-band PreEQ + 4-band MBC + PostEQ + Limiter)
 * with graceful, zero-crash fallback to Equalizer + LoudnessEnhancer + BassBoost on older APIs
 * or Bluetooth codecs/OEM HALs that reject DynamicsProcessing.
 */
class SilkAudioEngine {

    private var currentSessionId: Int = 0
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var fallbackEqualizer: Equalizer? = null
    private var fallbackLoudness: LoudnessEnhancer? = null
    private var fallbackBassBoost: BassBoost? = null

    private var lastConfig: SilkDspConfig = SilkDspConfig()
    private var adaptSoundProfile: HearingProfile? = null
    private var loudnessNormalizationEnabled: Boolean = false

    private val _status = MutableStateFlow(SilkEngineStatus())
    val status: StateFlow<SilkEngineStatus> = _status.asStateFlow()

    @Synchronized
    fun setAdaptSoundProfile(profile: HearingProfile?) {
        adaptSoundProfile = profile?.takeUnless { it.isNeutral }
        applyConfig(lastConfig)
    }

    @Synchronized
    fun setLoudnessNormalization(enabled: Boolean) {
        if (loudnessNormalizationEnabled == enabled) return
        loudnessNormalizationEnabled = enabled
        applyConfig(lastConfig)
    }

    @Synchronized
    fun attachToSession(audioSessionId: Int, config: SilkDspConfig = lastConfig) {
        lastConfig = config
        if (audioSessionId <= 0) return
        if (currentSessionId == audioSessionId && hasActiveEffect()) {
            applyConfig(config)
            return
        }

        releaseEffects()
        currentSessionId = audioSessionId

        val attachedDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tryCreateDynamicsProcessing(audioSessionId)
        } else {
            false
        }

        if (!attachedDp) {
            tryCreateFallbackEffects(audioSessionId)
        }

        applyConfig(config)
    }

    @Synchronized
    fun applyConfig(config: SilkDspConfig) {
        lastConfig = config
        val params = SilkDspCurveCalculator.compute(config)

        if (currentSessionId <= 0) {
            _status.value = SilkEngineStatus(
                attachedSessionId = 0,
                backend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) "DynamicsProcessing (Ready)" else "Classic DSP (Ready)",
                isBypassed = params.bypass
            )
            return
        }

        val dp = dynamicsProcessing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dp != null) {
            try {
                applyDynamicsProcessing(dp, params)
                _status.value = SilkEngineStatus(
                    attachedSessionId = currentSessionId,
                    backend = "DynamicsProcessing 10-Band + MBC",
                    isBypassed = params.bypass
                )
                return
            } catch (t: Throwable) {
                Log.w(TAG, "DynamicsProcessing failed during apply; falling back safely", t)
                safeReleaseDp()
                tryCreateFallbackEffects(currentSessionId)
            }
        }

        applyFallbackEffects(params)
    }

    private fun tryCreateDynamicsProcessing(sessionId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val dpConfig = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                CHANNEL_COUNT,
                /* preEqInUse = */ true,
                /* preEqBandCount = */ EQ_BAND_COUNT,
                /* mbcInUse = */ true,
                /* mbcBandCount = */ MBC_BAND_COUNT,
                /* postEqInUse = */ true,
                /* postEqBandCount = */ EQ_BAND_COUNT,
                /* limiterInUse = */ true
            ).build()

            val instance = DynamicsProcessing(PRIORITY, sessionId, dpConfig)
            instance.enabled = true
            dynamicsProcessing = instance
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to initialize DynamicsProcessing on session=$sessionId", t)
            dynamicsProcessing = null
            false
        }
    }

    private fun applyDynamicsProcessing(dp: DynamicsProcessing, params: ComputedDspParameters) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return

        val hearing = adaptSoundProfile
        val normActive = loudnessNormalizationEnabled
        val active = !params.bypass || hearing != null || normActive

        // Completely bypass when Normal untouched and neither Adapt Sound nor Loudness Norm is enabled
        dp.enabled = active
        val baseInputGain = if (params.bypass) 0f else params.inputGainDb
        val normTrim = if (normActive) 1.5f else 0f
        val leftBalanceDb = if (hearing != null && hearing.balanceOffset < 0f) (-hearing.balanceOffset * 6f) else 0f
        val rightBalanceDb = if (hearing != null && hearing.balanceOffset > 0f) (hearing.balanceOffset * 6f) else 0f
        dp.setInputGainbyChannel(0, (baseInputGain + normTrim + leftBalanceDb).coerceIn(-6f, 10f))
        dp.setInputGainbyChannel(1, (baseInputGain + normTrim + rightBalanceDb).coerceIn(-6f, 10f))

        val preEqLeft = DynamicsProcessing.Eq(true, active, EQ_BAND_COUNT)
        val preEqRight = DynamicsProcessing.Eq(true, active, EQ_BAND_COUNT)
        val postEqLeft = DynamicsProcessing.Eq(true, active, EQ_BAND_COUNT)
        val postEqRight = DynamicsProcessing.Eq(true, active, EQ_BAND_COUNT)

        for (i in 0 until EQ_BAND_COUNT) {
            val cutoff = PRE_EQ_CUTOFFS[i]
            val baseGain = if (params.bypass) 0f else params.bandGainsDb[i]
            val lGain = (baseGain + (hearing?.leftBandsDb?.getOrElse(i) { 0f } ?: 0f)).coerceIn(-12f, 12f)
            val rGain = (baseGain + (hearing?.rightBandsDb?.getOrElse(i) { 0f } ?: 0f)).coerceIn(-12f, 12f)
            preEqLeft.setBand(i, DynamicsProcessing.EqBand(active, cutoff, lGain * 0.65f))
            postEqLeft.setBand(i, DynamicsProcessing.EqBand(active, cutoff, lGain * 0.35f))
            preEqRight.setBand(i, DynamicsProcessing.EqBand(active, cutoff, rGain * 0.65f))
            postEqRight.setBand(i, DynamicsProcessing.EqBand(active, cutoff, rGain * 0.35f))
        }
        dp.setPreEqByChannelIndex(0, preEqLeft)
        dp.setPreEqByChannelIndex(1, preEqRight)
        dp.setPostEqByChannelIndex(0, postEqLeft)
        dp.setPostEqByChannelIndex(1, postEqRight)

        val mbcActive = active && (params.mbcEnabled || normActive)
        val mbc = DynamicsProcessing.Mbc(true, mbcActive, MBC_BAND_COUNT)
        for (b in 0 until MBC_BAND_COUNT) {
            val threshold = if (normActive && params.bypass) -20f else params.mbcThresholdsDb[b]
            val ratio = if (normActive && params.bypass) 3.0f else params.mbcRatios[b]
            val makeup = if (normActive && params.bypass) 1.5f else (if (params.bypass) 0f else params.mbcMakeUpDb[b])
            val band = DynamicsProcessing.MbcBand(
                mbcActive,
                MBC_CUTOFFS[b],
                MBC_ATTACKS_MS[b],
                MBC_RELEASES_MS[b],
                ratio,
                threshold,
                /* kneeWidth = */ 8f,
                /* noiseGateThreshold = */ -78f,
                /* expanderRatio = */ 1f,
                /* preGain = */ 0f,
                /* postGain = */ makeup
            )
            mbc.setBand(b, band)
        }
        dp.setMbcAllChannelsTo(mbc)

        val limActive = active && (params.limiterEnabled || hearing != null || normActive)
        val limiter = DynamicsProcessing.Limiter(
            true,
            limActive,
            /* linkGroup = */ 0,
            params.limiterAttackMs,
            params.limiterReleaseMs,
            if (normActive) maxOf(params.limiterRatio, 5.5f) else params.limiterRatio,
            if (normActive) minOf(params.limiterThresholdDb, -2.5f) else params.limiterThresholdDb,
            params.limiterPostGainDb
        )
        dp.setLimiterAllChannelsTo(limiter)
    }

    private fun tryCreateFallbackEffects(sessionId: Int) {
        try {
            fallbackEqualizer = Equalizer(PRIORITY, sessionId).apply { enabled = false }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback Equalizer unavailable on session=$sessionId", t)
            fallbackEqualizer = null
        }

        try {
            fallbackLoudness = LoudnessEnhancer(sessionId).apply { enabled = false }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback LoudnessEnhancer unavailable on session=$sessionId", t)
            fallbackLoudness = null
        }

        try {
            fallbackBassBoost = BassBoost(PRIORITY, sessionId).apply { enabled = false }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback BassBoost unavailable on session=$sessionId", t)
            fallbackBassBoost = null
        }
    }

    private fun applyFallbackEffects(params: ComputedDspParameters) {
        val hearing = adaptSoundProfile
        val normActive = loudnessNormalizationEnabled
        val active = !params.bypass || hearing != null || normActive
        val mergedGains = FloatArray(10) { i ->
            val base = if (params.bypass) 0f else params.bandGainsDb[i]
            val adaptAvg = if (hearing != null) {
                (hearing.leftBandsDb.getOrElse(i) { 0f } + hearing.rightBandsDb.getOrElse(i) { 0f }) * 0.5f
            } else 0f
            (base + adaptAvg).coerceIn(-12f, 12f)
        }

        var anyOk = false
        try {
            fallbackEqualizer?.let { eq ->
                eq.enabled = active
                if (active) {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val bands = eq.numberOfBands.toInt()
                    for (bandIdx in 0 until bands) {
                        val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000f
                        val mappedGainDb = sampleInterpolatedGain(centerHz, mergedGains)
                        val levelMb = (mappedGainDb * 100f).roundToInt().coerceIn(minMb, maxMb).toShort()
                        eq.setBandLevel(bandIdx.toShort(), levelMb)
                    }
                }
                anyOk = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback Equalizer apply error", t)
        }

        try {
            fallbackLoudness?.let { le ->
                val baseGainDb = if (params.bypass) 0f else params.inputGainDb
                val totalDb = baseGainDb + if (normActive) 1.5f else 0f
                val targetMb = if (!active) 0 else (totalDb * 100f).roundToInt().coerceIn(0, 750)
                le.setTargetGain(targetMb)
                le.enabled = active && targetMb > 0
                anyOk = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback LoudnessEnhancer apply error", t)
        }

        try {
            fallbackBassBoost?.let { bb ->
                val bassGain = if (params.bypass) 0f else mergedGains.take(2).average().toFloat()
                val strength = ((bassGain.coerceAtLeast(0f) / 6f) * 600f).roundToInt().coerceIn(0, 650).toShort()
                if (bb.strengthSupported && strength > 0 && active) {
                    bb.setStrength(strength)
                    bb.enabled = true
                } else {
                    bb.enabled = false
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback BassBoost apply error", t)
        }

        _status.value = SilkEngineStatus(
            attachedSessionId = currentSessionId,
            backend = if (anyOk) "Classic EQ + Loudness Fallback" else "Device Safe Bypass",
            isBypassed = !active || !anyOk
        )
    }

    private fun sampleInterpolatedGain(targetHz: Float, gains: FloatArray): Float {
        if (targetHz <= SILK_EQ_FREQUENCIES_HZ.first()) return gains.first()
        if (targetHz >= SILK_EQ_FREQUENCIES_HZ.last()) return gains.last()
        for (i in 0 until SILK_EQ_FREQUENCIES_HZ.lastIndex) {
            val f0 = SILK_EQ_FREQUENCIES_HZ[i]
            val f1 = SILK_EQ_FREQUENCIES_HZ[i + 1]
            if (targetHz in f0..f1) {
                val t = (targetHz - f0) / (f1 - f0)
                return gains[i] + (gains[i + 1] - gains[i]) * t
            }
        }
        return 0f
    }

    private fun hasActiveEffect(): Boolean =
        dynamicsProcessing != null || fallbackEqualizer != null || fallbackLoudness != null

    private fun safeReleaseDp() {
        try {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        } catch (_: Throwable) {
        } finally {
            dynamicsProcessing = null
        }
    }

    @Synchronized
    fun releaseEffects() {
        safeReleaseDp()
        try {
            fallbackEqualizer?.release()
        } catch (_: Throwable) {
        } finally {
            fallbackEqualizer = null
        }
        try {
            fallbackLoudness?.release()
        } catch (_: Throwable) {
        } finally {
            fallbackLoudness = null
        }
        try {
            fallbackBassBoost?.release()
        } catch (_: Throwable) {
        } finally {
            fallbackBassBoost = null
        }
        currentSessionId = 0
    }

    companion object {
        private const val TAG = "SilkAudioEngine"
        private const val PRIORITY = 0
        private const val CHANNEL_COUNT = 2
        private const val EQ_BAND_COUNT = 10
        private const val MBC_BAND_COUNT = 4

        private val PRE_EQ_CUTOFFS = floatArrayOf(
            45f, 90f, 180f, 355f, 710f, 1400f, 2800f, 5600f, 11200f, 20000f
        )
        private val MBC_CUTOFFS = floatArrayOf(180f, 800f, 4000f, 20000f)
        private val MBC_ATTACKS_MS = floatArrayOf(14f, 10f, 6f, 4f)
        private val MBC_RELEASES_MS = floatArrayOf(160f, 130f, 100f, 80f)
    }
}
