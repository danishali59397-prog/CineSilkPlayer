package com.example.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SpatialStatus(
    val enabled: Boolean = false,
    val backend: String = "Off"
)

/**
 * Provides optional 3D Cinema Spatializer / Crossfeed for wireless earbuds.
 * Uses Android's native Spatializer status detection (API 32+) paired with Virtualizer
 * stereo widening wrapped safely in try/catch so it never crashes on any codec or device.
 */
@Suppress("DEPRECATION")
class SpatialAudioController(private val context: Context) {

    private var virtualizer: Virtualizer? = null
    private var currentSessionId: Int = 0
    private var isEnabled: Boolean = false

    private val _status = MutableStateFlow(SpatialStatus())
    val status: StateFlow<SpatialStatus> = _status.asStateFlow()

    @Synchronized
    fun attach(audioSessionId: Int, enabled: Boolean) {
        isEnabled = enabled
        if (audioSessionId <= 0) {
            _status.value = SpatialStatus(enabled, if (enabled) "Standby" else "Off")
            return
        }
        if (currentSessionId != audioSessionId) {
            release()
            currentSessionId = audioSessionId
        }
        apply(enabled)
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        apply(enabled)
    }

    private fun apply(enabled: Boolean) {
        if (!enabled) {
            try {
                virtualizer?.enabled = false
            } catch (_: Throwable) {
            }
            _status.value = SpatialStatus(enabled = false, backend = "Off")
            return
        }

        val platformSpatialAvailable = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.spatializer?.isAvailable == true && am.spatializer.isEnabled
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }

        if (currentSessionId > 0) {
            try {
                if (virtualizer == null) {
                    virtualizer = Virtualizer(0, currentSessionId)
                }
                virtualizer?.let { v ->
                    if (v.strengthSupported) {
                        v.setStrength(if (platformSpatialAvailable) 320.toShort() else 520.toShort())
                    }
                    v.enabled = true
                    _status.value = SpatialStatus(
                        enabled = true,
                        backend = if (platformSpatialAvailable) "Spatializer + Cinema Stage" else "3D Virtualizer Crossfeed"
                    )
                    return
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Virtualizer unavailable on session=$currentSessionId", t)
                release()
            }
        }

        _status.value = SpatialStatus(
            enabled = platformSpatialAvailable,
            backend = if (platformSpatialAvailable) "Platform Spatializer" else "Unsupported on route"
        )
    }

    @Synchronized
    fun release() {
        try {
            virtualizer?.enabled = false
            virtualizer?.release()
        } catch (_: Throwable) {
        } finally {
            virtualizer = null
            currentSessionId = 0
        }
    }

    companion object {
        private const val TAG = "SpatialAudioController"
    }
}
