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

    private val _status = MutableStateFlow(SilkEngineStatus())
    val status: StateFlow<SilkEngineStatus> = _status.asStateFlow()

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

        // Completely bypass when Normal untouched so original audio passes through cleanly
        dp.enabled = !params.bypass
        dp.setInputGainAllChannelsTo(if (params.bypass) 0f else params.inputGainDb)

        val preEq = DynamicsProcessing.Eq(true, !params.bypass, EQ_BAND_COUNT)
        val postEq = DynamicsProcessing.Eq(true, !params.bypass, EQ_BAND_COUNT)

        for (i in 0 until EQ_BAND_COUNT) {
            val cutoff = PRE_EQ_CUTOFFS[i]
            // Split gain softly across PreEQ (shaping) and PostEQ (micro polish) for musical headroom
            val totalGain = if (params.bypass) 0f else params.bandGainsDb[i]
            preEq.setBand(i, DynamicsProcessing.EqBand(!params.bypass, cutoff, totalGain * 0.65f))
            postEq.setBand(i, DynamicsProcessing.EqBand(!params.bypass, cutoff, totalGain * 0.35f))
        }
        dp.setPreEqAllChannelsTo(preEq)
        dp.setPostEqAllChannelsTo(postEq)

        val mbc = DynamicsProcessing.Mbc(true, params.mbcEnabled && !params.bypass, MBC_BAND_COUNT)
        for (b in 0 until MBC_BAND_COUNT) {
            val band = DynamicsProcessing.MbcBand(
                params.mbcEnabled && !params.bypass,
                MBC_CUTOFFS[b],
                MBC_ATTACKS_MS[b],
                MBC_RELEASES_MS[b],
                params.mbcRatios[b],
                params.mbcThresholdsDb[b],
                /* kneeWidth = */ 8f,
                /* noiseGateThreshold = */ -78f,
                /* expanderRatio = */ 1f,
                /* preGain = */ 0f,
                /* postGain = */ if (params.bypass) 0f else params.mbcMakeUpDb[b]
            )
            mbc.setBand(b, band)
        }
        dp.setMbcAllChannelsTo(mbc)

        val limiter = DynamicsProcessing.Limiter(
            true,
            params.limiterEnabled && !params.bypass,
            /* linkGroup = */ 0,
            params.limiterAttackMs,
            params.limiterReleaseMs,
            params.limiterRatio,
            params.limiterThresholdDb,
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
        var anyOk = false
        try {
            fallbackEqualizer?.let { eq ->
                eq.enabled = !params.bypass
                if (!params.bypass) {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val bands = eq.numberOfBands.toInt()
                    for (bandIdx in 0 until bands) {
                        val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000f
                        val mappedGainDb = sampleInterpolatedGain(centerHz, params.bandGainsDb)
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
                val targetMb = if (params.bypass) 0 else (params.inputGainDb * 100f).roundToInt().coerceIn(0, 750)
                le.setTargetGain(targetMb)
                le.enabled = !params.bypass && targetMb > 0
                anyOk = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback LoudnessEnhancer apply error", t)
        }

        try {
            fallbackBassBoost?.let { bb ->
                val bassGain = if (params.bypass) 0f else params.bandGainsDb.take(2).average().toFloat()
                val strength = ((bassGain.coerceAtLeast(0f) / 6f) * 600f).roundToInt().coerceIn(0, 650).toShort()
                if (bb.strengthSupported && strength > 0 && !params.bypass) {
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
            isBypassed = params.bypass || !anyOk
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
