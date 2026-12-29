package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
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
 * Safely attaches Android's Visualizer to ExoPlayer's audioSessionId, measures 20Hz-100Hz
 * sub-bass energy on a background coroutine against a rolling floor so dialogue never buzzes,
 * and triggers crisp throttled proportional vibration impacts during explosions and bass drops.
 */
class BassHapticsEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var visualizer: Visualizer? = null
    private var workerJob: Job? = null
    private var attachedSessionId: Int = 0
    private var currentIntensity: BassHapticsIntensity = BassHapticsIntensity.OFF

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
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    @Synchronized
    fun configure(sessionId: Int, intensity: BassHapticsIntensity) {
        currentIntensity = intensity
        if (intensity == BassHapticsIntensity.OFF || sessionId <= 0) {
            stop()
            _statusLabel.value = "Off"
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
        if (attachedSessionId == sessionId && visualizer != null && workerJob?.isActive == true) {
            _statusLabel.value = "4D Bass (${intensity.label})"
            return
        }

        stop()
        attachedSessionId = sessionId
        try {
            val vis = Visualizer(sessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange().firstOrNull() ?: 256
                scalingMode = Visualizer.SCALING_MODE_NORMALIZED
                enabled = true
            }
            visualizer = vis
            _statusLabel.value = "4D Bass (${intensity.label})"
            startAnalysisLoop(vis)
        } catch (_: Throwable) {
            stop()
            _statusLabel.value = "Unavailable on this output"
        }
    }

    private fun startAnalysisLoop(vis: Visualizer) {
        workerJob = scope.launch {
            val fft = ByteArray(try { vis.captureSize } catch (_: Throwable) { 256 })
            var rollingBassFloor = 12.0
            var lastPulseMs = 0L

            while (isActive) {
                try {
                    val intensity = currentIntensity
                    if (intensity == BassHapticsIntensity.OFF) break
                    val status = vis.getFft(fft)
                    if (status == Visualizer.SUCCESS) {
                        // Bin 0 is DC; bins 1..3 cover ~20Hz-120Hz at typical 44.1/48kHz capture sizes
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
                        if (avgBass > threshold && (now - lastPulseMs) > 190L) {
                            lastPulseMs = now
                            val punch = ((avgBass - threshold) / (threshold * 0.9)).toFloat().coerceIn(0.25f, 1.0f)
                            fireHapticPulse(punch, intensity)
                        } else {
                            rollingBassFloor = rollingBassFloor * 0.90 + avgBass * 0.10
                        }
                    }
                } catch (_: Throwable) {
                }
                delay(55L)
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
    fun stop() {
        workerJob?.cancel()
        workerJob = null
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Throwable) {
        } finally {
            visualizer = null
            attachedSessionId = 0
        }
    }
}
