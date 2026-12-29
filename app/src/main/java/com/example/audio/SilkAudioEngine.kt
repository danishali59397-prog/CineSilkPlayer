package com.example.audio

import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import androidx.media3.common.C
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

data class SilkEngineStatus(
    val attachedSessionId: Int = 0,
    val backend: String = "Standby",
    val isBypassed: Boolean = true,
    val lastError: String? = null
)

/**
 * Crash-proof, low-overhead real-time DSP audio engine attached to ExoPlayer's audioSessionId.
 *
 * Key stability guarantees:
 * - All native AudioEffect calls (create / mutate / enable / release) execute sequentially on a
 *   dedicated single-threaded background executor so preset switching never blocks or crashes the UI thread.
 * - Rejects invalid/uninitialized audioSessionIds (<= 0, C.AUDIO_SESSION_ID_UNSET, AUDIO_SESSION_ID_GENERATE).
 * - Pre-allocates DynamicsProcessing Eq/Mbc/Limiter objects and mutates them in-place on preset/slider updates;
 *   never tears down or recreates DynamicsProcessing on preset taps or slider drags.
 * - Wraps every individual AudioEffect constructor, setter, and release() in try/catch (Throwable),
 *   gracefully falling back to Equalizer/LoudnessEnhancer/BassBoost or a safe no-op bypass.
 */
class SilkAudioEngine {

    private val dspExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "CineSilk-DSP").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
        }
    }

    private val pendingConfig = AtomicReference<SilkDspConfig?>(null)
    private val applyScheduled = AtomicBoolean(false)
    private val lock = Any()

    // Guarded by `lock` (accessed primarily on dspExecutor)
    private var currentSessionId: Int = 0
    private var dpFailedSessionId: Int = -1
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var cachedChannelCount: Int = 0
    private var cachedPreEq: Array<DynamicsProcessing.Eq>? = null
    private var cachedPostEq: Array<DynamicsProcessing.Eq>? = null
    private var cachedMbc: DynamicsProcessing.Mbc? = null
    private var cachedLimiter: DynamicsProcessing.Limiter? = null
    private var lastDpEnabled: Boolean? = null

    private var fallbackEqualizer: Equalizer? = null
    private var fallbackLoudness: LoudnessEnhancer? = null
    private var fallbackBassBoost: BassBoost? = null

    @Volatile
    private var lastConfig: SilkDspConfig = SilkDspConfig()

    @Volatile
    private var adaptSoundProfile: HearingProfile? = null

    @Volatile
    private var loudnessNormalizationEnabled: Boolean = false

    @Volatile
    private var activeChannelCount: Int = 2

    private val _status = MutableStateFlow(SilkEngineStatus())
    val status: StateFlow<SilkEngineStatus> = _status.asStateFlow()

    fun setActiveChannelCount(channelCount: Int) {
        val safeCount = if (channelCount > 0) channelCount else 2
        if (activeChannelCount == safeCount) return
        activeChannelCount = safeCount
        enqueueApply(lastConfig)
    }

    fun setAdaptSoundProfile(profile: HearingProfile?) {
        val normalized = profile?.takeUnless { it.isNeutral }
        if (adaptSoundProfile == normalized) return
        adaptSoundProfile = normalized
        enqueueApply(lastConfig)
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        if (loudnessNormalizationEnabled == enabled) return
        loudnessNormalizationEnabled = enabled
        enqueueApply(lastConfig)
    }

    fun attachToSession(audioSessionId: Int, config: SilkDspConfig = lastConfig) {
        lastConfig = config
        if (!isValidSessionId(audioSessionId)) {
            dspExecutor.execute {
                synchronized(lock) {
                    if (currentSessionId != 0 || hasActiveEffect()) {
                        releaseEffectsLocked()
                    }
                    _status.value = SilkEngineStatus(
                        attachedSessionId = 0,
                        backend = "Standby",
                        isBypassed = true
                    )
                }
            }
            return
        }

        try {
            dspExecutor.execute {
                try {
                    synchronized(lock) {
                        if (currentSessionId != audioSessionId) {
                            releaseEffectsLocked()
                            currentSessionId = audioSessionId
                        }
                        // Strict lazy attach: do NOT allocate DynamicsProcessing until a non-Normal preset
                        // or enhancement is actually active on a stereo/mono session.
                        applyConfigLocked(lastConfig)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "attachToSession error; staying in safe bypass", t)
                    synchronized(lock) { releaseEffectsLocked() }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to schedule attachToSession", t)
        }
    }

    fun applyConfig(config: SilkDspConfig) {
        lastConfig = config
        enqueueApply(config)
    }

    /** Coalesces rapid slider drags / preset taps so the DSP thread only executes the latest config. */
    private fun enqueueApply(config: SilkDspConfig) {
        pendingConfig.set(config)
        if (!applyScheduled.compareAndSet(false, true)) return
        scheduleDrain()
    }

    private fun scheduleDrain() {
        try {
            dspExecutor.execute {
                try {
                    while (true) {
                        val next = pendingConfig.getAndSet(null) ?: break
                        synchronized(lock) {
                            applyConfigLocked(next)
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Unexpected DSP worker error; staying in safe bypass", t)
                } finally {
                    applyScheduled.set(false)
                    if (pendingConfig.get() != null && applyScheduled.compareAndSet(false, true)) {
                        scheduleDrain()
                    }
                }
            }
        } catch (t: Throwable) {
            applyScheduled.set(false)
            Log.w(TAG, "Unable to schedule DSP update", t)
        }
    }

    private fun applyConfigLocked(config: SilkDspConfig) {
        val params = try {
            SilkDspCurveCalculator.compute(config)
        } catch (t: Throwable) {
            Log.w(TAG, "DSP curve compute failed", t)
            return
        }

        val hearing = adaptSoundProfile
        val normActive = loudnessNormalizationEnabled
        val needsEffect = !params.bypass || hearing != null || normActive

        if (!isValidSessionId(currentSessionId)) {
            _status.value = SilkEngineStatus(
                attachedSessionId = 0,
                backend = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) "Standby" else "Classic DSP (Standby)",
                isBypassed = !needsEffect
            )
            return
        }

        // Guard multichannel audio (e.g. 5.1 / 7.1 MKV): bypass native 2ch effects safely to avoid BT/HAL crashes
        if (activeChannelCount > 2) {
            if (hasActiveEffect()) {
                val sid = currentSessionId
                releaseEffectsLocked()
                currentSessionId = sid
            }
            _status.value = SilkEngineStatus(
                attachedSessionId = currentSessionId,
                backend = "Multichannel Safe Bypass (${activeChannelCount}ch)",
                isBypassed = true
            )
            return
        }

        // Strict pure bypass: do not keep native AudioEffects attached when Normal mode is active
        if (!needsEffect) {
            if (hasActiveEffect()) {
                val sid = currentSessionId
                releaseEffectsLocked()
                currentSessionId = sid
            }
            _status.value = SilkEngineStatus(
                attachedSessionId = currentSessionId,
                backend = "Original Bypass (Untouched)",
                isBypassed = true
            )
            return
        }

        // Lazily attach DynamicsProcessing / Fallback only when an enhancement is actually enabled
        if (!hasActiveEffect()) {
            val attachedDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                dpFailedSessionId != currentSessionId
            ) {
                tryCreateDynamicsProcessingLocked(currentSessionId)
            } else {
                false
            }
            if (!attachedDp) {
                tryCreateFallbackEffectsLocked(currentSessionId)
            }
        }

        val dp = dynamicsProcessing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dp != null) {
            val ok = applyDynamicsProcessingInPlace(dp, params)
            if (ok) {
                _status.value = SilkEngineStatus(
                    attachedSessionId = currentSessionId,
                    backend = "DynamicsProcessing 10-Band + MBC",
                    isBypassed = false
                )
                return
            } else {
                // Permanently avoid retrying broken DynamicsProcessing for this session/codec
                dpFailedSessionId = currentSessionId
                safeReleaseDpLocked()
                tryCreateFallbackEffectsLocked(currentSessionId)
            }
        }

        applyFallbackEffectsLocked(params)
    }

    private fun tryCreateDynamicsProcessingLocked(sessionId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (!isValidSessionId(sessionId)) return false
        return try {
            val dpConfig = DynamicsProcessing.Config.Builder(
                // TIME_RESOLUTION is dramatically lighter on CPU/RAM and safer on BT earbuds than FREQUENCY_RESOLUTION
                DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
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
            // Start strictly bypassed until a non-Normal preset or Adapt Sound/Norm is requested
            try {
                instance.enabled = false
            } catch (_: Throwable) {
            }
            val chCount = try {
                instance.channelCount.coerceIn(1, CHANNEL_COUNT)
            } catch (_: Throwable) {
                CHANNEL_COUNT
            }
            cachedChannelCount = chCount
            cachedPreEq = Array(chCount) { DynamicsProcessing.Eq(true, false, EQ_BAND_COUNT) }
            cachedPostEq = Array(chCount) { DynamicsProcessing.Eq(true, false, EQ_BAND_COUNT) }
            cachedMbc = DynamicsProcessing.Mbc(true, false, MBC_BAND_COUNT).also { mbc ->
                for (b in 0 until MBC_BAND_COUNT) {
                    mbc.setBand(
                        b,
                        DynamicsProcessing.MbcBand(
                            false, MBC_CUTOFFS[b], MBC_ATTACKS_MS[b], MBC_RELEASES_MS[b],
                            1f, -12f, 8f, -78f, 1f, 0f, 0f
                        )
                    )
                }
            }
            cachedLimiter = DynamicsProcessing.Limiter(true, false, 0, 3.5f, 95f, 4f, -1.5f, 0f)
            for (ch in 0 until chCount) {
                for (i in 0 until EQ_BAND_COUNT) {
                    cachedPreEq!![ch].setBand(i, DynamicsProcessing.EqBand(false, PRE_EQ_CUTOFFS[i], 0f))
                    cachedPostEq!![ch].setBand(i, DynamicsProcessing.EqBand(false, PRE_EQ_CUTOFFS[i], 0f))
                }
            }

            dynamicsProcessing = instance
            lastDpEnabled = false
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to initialize DynamicsProcessing on session=$sessionId", t)
            safeReleaseDpLocked()
            false
        }
    }

    /**
     * Mutates pre-allocated Eq/Mbc/Limiter objects in-place with strict per-call try/catch guards.
     * Returns false only if DynamicsProcessing itself appears broken/dead on this session.
     */
    private fun applyDynamicsProcessingInPlace(dp: DynamicsProcessing, params: ComputedDspParameters): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false

        val hearing = adaptSoundProfile
        val normActive = loudnessNormalizationEnabled
        val active = !params.bypass || hearing != null || normActive

        // Fast bypass path: if already disabled and staying disabled, do zero binder IPCs
        if (!active && lastDpEnabled == false) {
            return true
        }

        // Toggle enabled safely
        if (lastDpEnabled != active) {
            val enabledOk = try {
                dp.enabled = active
                lastDpEnabled = active
                true
            } catch (t: Throwable) {
                Log.w(TAG, "DynamicsProcessing setEnabled($active) failed", t)
                false
            }
            if (!enabledOk) return false
        }

        // When entering pure Normal bypass, disabling DP is enough — skip heavy parameter IPCs
        if (!active) return true

        val baseInputGain = if (params.bypass) 0f else params.inputGainDb
        val normTrim = if (normActive) 1.5f else 0f
        val leftBalanceDb = if (hearing != null && hearing.balanceOffset < 0f) (-hearing.balanceOffset * 6f) else 0f
        val rightBalanceDb = if (hearing != null && hearing.balanceOffset > 0f) (hearing.balanceOffset * 6f) else 0f

        var anyFatalError = false

        // 1. Input gain (per-channel safe)
        try {
            val chCount = cachedChannelCount.coerceAtLeast(1)
            for (ch in 0 until chCount) {
                val bal = if (ch == 0) leftBalanceDb else rightBalanceDb
                dp.setInputGainbyChannel(ch, (baseInputGain + normTrim + bal).coerceIn(-6f, 10f))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "DP setInputGainbyChannel failed (continuing safely)", t)
            if (isDeadEffectError(t)) anyFatalError = true
        }

        if (anyFatalError) return false

        // 2. Pre-EQ & Post-EQ updated in-place
        val preEqs = cachedPreEq
        val postEqs = cachedPostEq
        if (preEqs != null && postEqs != null) {
            try {
                for (ch in preEqs.indices) {
                    val preEq = preEqs[ch]
                    val postEq = postEqs[ch]
                    preEq.isEnabled = true
                    postEq.isEnabled = true
                    val earBands = if (ch == 0) hearing?.leftBandsDb else hearing?.rightBandsDb
                    for (i in 0 until EQ_BAND_COUNT) {
                        val baseGain = if (params.bypass) 0f else params.bandGainsDb[i]
                        val earGain = earBands?.getOrElse(i) { 0f } ?: 0f
                        val total = (baseGain + earGain).coerceIn(-12f, 12f)
                        preEq.getBand(i).apply {
                            isEnabled = true
                            gain = total * 0.65f
                        }
                        postEq.getBand(i).apply {
                            isEnabled = true
                            gain = total * 0.35f
                        }
                    }
                    dp.setPreEqByChannelIndex(ch, preEq)
                    dp.setPostEqByChannelIndex(ch, postEq)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "DP EQ stage failed (continuing safely)", t)
                if (isDeadEffectError(t)) anyFatalError = true
            }
        }

        if (anyFatalError) return false

        // 3. Multiband compressor updated in-place
        val mbc = cachedMbc
        if (mbc != null) {
            try {
                val mbcActive = params.mbcEnabled || normActive
                mbc.isEnabled = mbcActive
                for (b in 0 until MBC_BAND_COUNT) {
                    val threshold = if (normActive && params.bypass) -20f else params.mbcThresholdsDb[b]
                    val ratio = if (normActive && params.bypass) 3.0f else params.mbcRatios[b]
                    val makeup = if (normActive && params.bypass) 1.5f else (if (params.bypass) 0f else params.mbcMakeUpDb[b])
                    mbc.getBand(b).apply {
                        isEnabled = mbcActive
                        attackTime = MBC_ATTACKS_MS[b]
                        releaseTime = MBC_RELEASES_MS[b]
                        this.ratio = ratio
                        this.threshold = threshold
                        postGain = makeup
                    }
                }
                dp.setMbcAllChannelsTo(mbc)
            } catch (t: Throwable) {
                Log.w(TAG, "DP MBC stage failed (continuing safely)", t)
                if (isDeadEffectError(t)) anyFatalError = true
            }
        }

        if (anyFatalError) return false

        // 4. Soft-knee anti-clipping limiter updated in-place
        val limiter = cachedLimiter
        if (limiter != null) {
            try {
                val limActive = params.limiterEnabled || hearing != null || normActive
                limiter.apply {
                    isEnabled = limActive
                    attackTime = params.limiterAttackMs
                    releaseTime = params.limiterReleaseMs
                    ratio = if (normActive) maxOf(params.limiterRatio, 5.5f) else params.limiterRatio
                    threshold = if (normActive) minOf(params.limiterThresholdDb, -2.5f) else params.limiterThresholdDb
                    postGain = params.limiterPostGainDb
                }
                dp.setLimiterAllChannelsTo(limiter)
            } catch (t: Throwable) {
                Log.w(TAG, "DP Limiter stage failed (continuing safely)", t)
                if (isDeadEffectError(t)) anyFatalError = true
            }
        }

        return !anyFatalError
    }

    private fun isDeadEffectError(t: Throwable): Boolean {
        val msg = t.message?.lowercase().orEmpty()
        return t is IllegalStateException ||
            t is UnsupportedOperationException ||
            msg.contains("dead") ||
            msg.contains("invalid") ||
            msg.contains("not initialized")
    }

    private fun tryCreateFallbackEffectsLocked(sessionId: Int) {
        if (!isValidSessionId(sessionId)) return
        try {
            fallbackEqualizer = Equalizer(PRIORITY, sessionId).apply {
                try { enabled = false } catch (_: Throwable) {}
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback Equalizer unavailable on session=$sessionId", t)
            fallbackEqualizer = null
        }

        try {
            fallbackLoudness = LoudnessEnhancer(sessionId).apply {
                try { enabled = false } catch (_: Throwable) {}
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback LoudnessEnhancer unavailable on session=$sessionId", t)
            fallbackLoudness = null
        }

        try {
            fallbackBassBoost = BassBoost(PRIORITY, sessionId).apply {
                try { enabled = false } catch (_: Throwable) {}
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Fallback BassBoost unavailable on session=$sessionId", t)
            fallbackBassBoost = null
        }
    }

    private fun applyFallbackEffectsLocked(params: ComputedDspParameters) {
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
        fallbackEqualizer?.let { eq ->
            try {
                eq.enabled = active
                if (active) {
                    val range = eq.bandLevelRange
                    if (range != null && range.size >= 2) {
                        val minMb = range[0].toInt()
                        val maxMb = range[1].toInt()
                        val bands = eq.numberOfBands.toInt().coerceIn(0, 32)
                        for (bandIdx in 0 until bands) {
                            try {
                                val centerHz = eq.getCenterFreq(bandIdx.toShort()) / 1000f
                                val mappedGainDb = sampleInterpolatedGain(centerHz, mergedGains)
                                val levelMb = (mappedGainDb * 100f).roundToInt().coerceIn(minMb, maxMb).toShort()
                                eq.setBandLevel(bandIdx.toShort(), levelMb)
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
                anyOk = true
            } catch (t: Throwable) {
                Log.w(TAG, "Fallback Equalizer apply error", t)
                try { eq.release() } catch (_: Throwable) {}
                fallbackEqualizer = null
            }
        }

        fallbackLoudness?.let { le ->
            try {
                val baseGainDb = if (params.bypass) 0f else params.inputGainDb
                val totalDb = baseGainDb + if (normActive) 1.5f else 0f
                val targetMb = if (!active) 0 else (totalDb * 100f).roundToInt().coerceIn(0, 750)
                le.setTargetGain(targetMb)
                le.enabled = active && targetMb > 0
                anyOk = true
            } catch (t: Throwable) {
                Log.w(TAG, "Fallback LoudnessEnhancer apply error", t)
                try { le.release() } catch (_: Throwable) {}
                fallbackLoudness = null
            }
        }

        fallbackBassBoost?.let { bb ->
            try {
                val bassGain = if (params.bypass) 0f else mergedGains.take(2).average().toFloat()
                val strength = ((bassGain.coerceAtLeast(0f) / 6f) * 600f).roundToInt().coerceIn(0, 650).toShort()
                val supported = try { bb.strengthSupported } catch (_: Throwable) { false }
                if (supported && strength > 0 && active) {
                    bb.setStrength(strength)
                    bb.enabled = true
                } else {
                    bb.enabled = false
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Fallback BassBoost apply error", t)
                try { bb.release() } catch (_: Throwable) {}
                fallbackBassBoost = null
            }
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

    private fun isValidSessionId(sessionId: Int): Boolean {
        return sessionId > 0 &&
            sessionId != C.AUDIO_SESSION_ID_UNSET &&
            sessionId != AudioManager.AUDIO_SESSION_ID_GENERATE
    }

    private fun hasActiveEffect(): Boolean =
        dynamicsProcessing != null || fallbackEqualizer != null || fallbackLoudness != null || fallbackBassBoost != null

    private fun safeReleaseDpLocked() {
        val dp = dynamicsProcessing
        dynamicsProcessing = null
        cachedPreEq = null
        cachedPostEq = null
        cachedMbc = null
        cachedLimiter = null
        cachedChannelCount = 0
        lastDpEnabled = null
        if (dp != null) {
            try { dp.enabled = false } catch (_: Throwable) {}
            try { dp.release() } catch (_: Throwable) {}
        }
    }

    fun releaseEffects() {
        pendingConfig.set(null)
        try {
            dspExecutor.execute {
                synchronized(lock) {
                    releaseEffectsLocked()
                }
            }
        } catch (_: Throwable) {
            synchronized(lock) {
                releaseEffectsLocked()
            }
        }
    }

    private fun releaseEffectsLocked() {
        safeReleaseDpLocked()
        fallbackEqualizer?.let { eq ->
            try { eq.enabled = false } catch (_: Throwable) {}
            try { eq.release() } catch (_: Throwable) {}
        }
        fallbackEqualizer = null
        fallbackLoudness?.let { le ->
            try { le.enabled = false } catch (_: Throwable) {}
            try { le.release() } catch (_: Throwable) {}
        }
        fallbackLoudness = null
        fallbackBassBoost?.let { bb ->
            try { bb.enabled = false } catch (_: Throwable) {}
            try { bb.release() } catch (_: Throwable) {}
        }
        fallbackBassBoost = null
        currentSessionId = 0
    }

    companion object {
        private const val TAG = "SilkAudioEngine"
        private const val PRIORITY = 0
        private const val CHANNEL_COUNT = 2
        private const val EQ_BAND_COUNT = 10
        private const val MBC_BAND_COUNT = 4

        // Top cutoff capped at 18 kHz (safely below 44.1/48 kHz Nyquist on all BT codecs)
        private val PRE_EQ_CUTOFFS = floatArrayOf(
            45f, 90f, 180f, 355f, 710f, 1400f, 2800f, 5600f, 11200f, 18000f
        )
        private val MBC_CUTOFFS = floatArrayOf(180f, 800f, 4000f, 18000f)
        private val MBC_ATTACKS_MS = floatArrayOf(14f, 10f, 6f, 4f)
        private val MBC_RELEASES_MS = floatArrayOf(160f, 130f, 100f, 80f)
    }
}
