package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.audiofx.Visualizer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot

enum class BassHapticsIntensity(val id: String, val label: String, val scale: Float) {
    OFF("off", "Off", 0f),
    SUBTLE("subtle", "Subtle", 0.55f),
    CINEMA("cinema", "Cinema", 0.85f),
    STRONG("strong", "Strong", 1.15f);

    companion object {
        fun fromId(id: String): BassHapticsIntensity = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/**
 * Strictly opt-in 4D Cinema Bass Haptics engine.
 * Consumes ZERO CPU, RAM, or battery when OFF, paused, backgrounded, or sessionId is invalid.
 */
class BassHapticsEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var visualizer: Visualizer? = null
    private var workerJob: Job? = null
    private var attachedSessionId: Int = 0
    private var currentIntensity: BassHapticsIntensity = BassHapticsIntensity.OFF
    private var isPlaybackActive: Boolean = false
    private var activeChannelCount: Int = 2

    private val _statusLabel = MutableStateFlow("Off")
    val statusLabel: StateFlow<String> = _statusLabel.asStateFlow()

    private val vibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun hasRequiredPermission(): Boolean {
        return try {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    @Synchronized
    fun setActiveChannelCount(channelCount: Int) {
        val safe = if (channelCount > 0) channelCount else 2
        if (activeChannelCount == safe) return
        activeChannelCount = safe
        if (safe > 2) {
            stopVisualizerOnly()
            if (currentIntensity != BassHapticsIntensity.OFF) {
                _statusLabel.value = "Bypassed (${safe}ch)"
            }
        } else if (isPlaybackActive && currentIntensity != BassHapticsIntensity.OFF && isValidSessionId(attachedSessionId)) {
            configure(attachedSessionId, currentIntensity)
        }
    }

    @Synchronized
    fun setPlaybackActive(active: Boolean) {
        if (isPlaybackActive == active) return
        isPlaybackActive = active
        if (!active) {
            stopVisualizerOnly()
        } else if (currentIntensity != BassHapticsIntensity.OFF && activeChannelCount <= 2 && isValidSessionId(attachedSessionId)) {
            configure(attachedSessionId, currentIntensity)
        }
    }

    @Synchronized
    fun configure(sessionId: Int, intensity: BassHapticsIntensity) {
        currentIntensity = intensity
        if (intensity == BassHapticsIntensity.OFF) {
            stop()
            _statusLabel.value = "Off"
            return
        }
        if (activeChannelCount > 2) {
            stopVisualizerOnly()
            _statusLabel.value = "Bypassed (${activeChannelCount}ch)"
            return
        }
        if (!isValidSessionId(sessionId)) {
            stop()
            _statusLabel.value = "Standby"
            return
        }
        attachedSessionId = sessionId
        if (!isPlaybackActive) {
            stopVisualizerOnly()
            _statusLabel.value = "Paused (${intensity.label})"
            return
        }
        if (vibrator?.hasVibrator() != true) {
            stop()
            _statusLabel.value = "No vibrator on device"
            return
        }
        if (!hasRequiredPermission()) {
            stop()
            _statusLabel.value = "Needs audio permission"
            return
        }
        if (visualizer != null && workerJob?.isActive == true) {
            _statusLabel.value = "4D Bass (${intensity.label})"
            return
        }

        stopVisualizerOnly()
        try {
            val vis = Visualizer(sessionId).apply {
                captureSize = try {
                    Visualizer.getCaptureSizeRange().firstOrNull() ?: 256
                } catch (_: Throwable) {
                    256
                }
                scalingMode = Visualizer.SCALING_MODE_NORMALIZED
                enabled = true
            }
            visualizer = vis
            _statusLabel.value = "4D Bass (${intensity.label})"
            startAnalysisLoop(vis)
        } catch (_: Throwable) {
            stopVisualizerOnly()
            _statusLabel.value = "Unavailable on this output"
        }
    }

    private fun startAnalysisLoop(vis: Visualizer) {
        workerJob = scope.launch {
            val fft = ByteArray(try { vis.captureSize } catch (_: Throwable) { 256 })
            var rollingBassFloor = 12.0
            var lastPulseMs = 0L

            while (isActive && isPlaybackActive && currentIntensity != BassHapticsIntensity.OFF) {
                try {
                    val status = vis.getFft(fft)
                    if (status == Visualizer.SUCCESS) {
                        val sampleRateHz = (vis.samplingRate / 1000.0).coerceAtLeast(16_000.0)
                        val binHz = sampleRateHz / fft.size.coerceAtLeast(1)
                        val maxBin = ((105.0 / binHz).toInt()).coerceIn(2, (fft.size / 2) - 1)

                        var subEnergy = 0.0
                        var count = 0
                        for (k in 1..maxBin) {
                            val r = fft[k * 2].toDouble()
                            val im = fft[k * 2 + 1].toDouble()
                            subEnergy += hypot(r, im)
                            count++
                        }
                        val avgBass = if (count > 0) subEnergy / count else 0.0

                        val threshold = (rollingBassFloor * 1.95).coerceAtLeast(24.0)
                        val now = System.currentTimeMillis()
                        if (avgBass > threshold && (now - lastPulseMs) > 220L) {
                            lastPulseMs = now
                            val punch = ((avgBass - threshold) / (threshold * 0.9)).toFloat().coerceIn(0.25f, 1.0f)
                            fireHapticPulse(punch, currentIntensity)
                        } else {
                            rollingBassFloor = rollingBassFloor * 0.90 + avgBass * 0.10
                        }
                    }
                } catch (_: Throwable) {
                }
                delay(80L)
            }
        }
    }

    private fun fireHapticPulse(punch: Float, intensity: BassHapticsIntensity) {
        val vib = vibrator ?: return
        try {
            val amplitude = (90f + punch * 160f * intensity.scale).toInt().coerceIn(30, 255)
            val durationMs = (22L + (punch * 36f * intensity.scale).toLong()).coerceIn(18L, 75L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Throwable) {
        }
    }

    @Synchronized
    private fun stopVisualizerOnly() {
        workerJob?.cancel()
        workerJob = null
        val vis = visualizer
        visualizer = null
        if (vis != null) {
            try { vis.enabled = false } catch (_: Throwable) {}
            try { vis.release() } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun stop() {
        stopVisualizerOnly()
        attachedSessionId = 0
    }

    private fun isValidSessionId(id: Int): Boolean =
        id > 0 && id != C.AUDIO_SESSION_ID_UNSET && id != AudioManager.AUDIO_SESSION_ID_GENERATE
}
