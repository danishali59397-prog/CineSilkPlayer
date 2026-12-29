package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * 100% offline, strictly opt-in Ambient Knock / Call Alert monitor.
 * Never starts unless the user explicitly enables it AND grants RECORD_AUDIO.
 * Monitors short-window RMS energy spikes relative to a rolling noise floor.
 */
class AmbientKnockDetector(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var audioRecord: AudioRecord? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _knockEvents = MutableSharedFlow<Float>(extraBufferCapacity = 4)
    val knockEvents: SharedFlow<Float> = _knockEvents.asSharedFlow()

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(): Boolean {
        if (_isRunning.value) return true
        if (!hasMicPermission()) return false

        val sampleRate = 16_000
        val minBuf = try {
            AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        } catch (_: Throwable) {
            return false
        }
        if (minBuf <= 0) return false

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf.coerceAtLeast(2048)
            )
        } catch (_: Throwable) {
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            try { recorder.release() } catch (_: Throwable) {}
            return false
        }

        audioRecord = recorder
        _isRunning.value = true

        monitorJob = scope.launch {
            val buffer = ShortArray(1024)
            var rollingFloor = 450.0
            var lastTriggerMs = 0L
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = buffer[i].toDouble()
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / read)
                        val threshold = (rollingFloor * 4.2).coerceAtLeast(2600.0)
                        val now = System.currentTimeMillis()
                        if (rms > threshold && (now - lastTriggerMs) > 3500L) {
                            lastTriggerMs = now
                            _knockEvents.tryEmit((rms / threshold).toFloat().coerceIn(1f, 3f))
                        } else {
                            // Slow exponential moving baseline adapts to quiet/noisy rooms
                            rollingFloor = rollingFloor * 0.94 + rms * 0.06
                        }
                    } else {
                        delay(40L)
                    }
                }
            } catch (_: Throwable) {
            } finally {
                stopInternal()
            }
        }
        return true
    }

    @Synchronized
    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        stopInternal()
    }

    @Synchronized
    private fun stopInternal() {
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null
        _isRunning.value = false
    }
}
