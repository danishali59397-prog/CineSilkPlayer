package com.example.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.media3.common.C
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

/**
 * Provides optional 3D Cinema Spatializer / Crossfeed for wireless earbuds.
 * Runs all Virtualizer calls off the main thread with strict session validation and try/catch guards.
 */
data class SpatialStatus(
    val enabled: Boolean = false,
    val backend: String = "Off"
)

@Suppress("DEPRECATION")
class SpatialAudioController(private val context: Context) {

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "CineSilk-Spatial").apply { isDaemon = true }
    }
    private val lock = Any()

    private var virtualizer: Virtualizer? = null
    private var currentSessionId: Int = 0

    @Volatile
    private var isEnabled: Boolean = false

    @Volatile
    private var activeChannelCount: Int = 2

    private val _status = MutableStateFlow(SpatialStatus())
    val status: StateFlow<SpatialStatus> = _status.asStateFlow()

    fun setActiveChannelCount(channelCount: Int) {
        val safe = if (channelCount > 0) channelCount else 2
        if (activeChannelCount == safe) return
        activeChannelCount = safe
        try {
            executor.execute {
                synchronized(lock) {
                    applyLocked(isEnabled)
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun attach(audioSessionId: Int, enabled: Boolean) {
        isEnabled = enabled
        try {
            executor.execute {
                synchronized(lock) {
                    if (!isValidSessionId(audioSessionId)) {
                        releaseLocked()
                        _status.value = SpatialStatus(false, if (enabled) "Standby" else "Off")
                        return@execute
                    }
                    if (currentSessionId != audioSessionId) {
                        releaseLocked()
                        currentSessionId = audioSessionId
                    }
                    applyLocked(enabled)
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun setEnabled(enabled: Boolean) {
        if (isEnabled == enabled && !enabled) {
            return
        }
        isEnabled = enabled
        try {
            executor.execute {
                synchronized(lock) {
                    applyLocked(enabled)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun applyLocked(enabled: Boolean) {
        if (!enabled) {
            try {
                virtualizer?.enabled = false
            } catch (_: Throwable) {
            }
            _status.value = SpatialStatus(enabled = false, backend = "Off")
            return
        }

        if (activeChannelCount > 2) {
            try {
                virtualizer?.enabled = false
            } catch (_: Throwable) {
            }
            _status.value = SpatialStatus(enabled = false, backend = "Bypassed (${activeChannelCount}ch)")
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

        if (isValidSessionId(currentSessionId)) {
            try {
                if (virtualizer == null) {
                    virtualizer = Virtualizer(0, currentSessionId)
                }
                virtualizer?.let { v ->
                    val strengthOk = try { v.strengthSupported } catch (_: Throwable) { false }
                    if (strengthOk) {
                        try {
                            v.setStrength(if (platformSpatialAvailable) 320.toShort() else 520.toShort())
                        } catch (_: Throwable) {
                        }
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
                val badSid = currentSessionId
                releaseLocked()
                currentSessionId = badSid
            }
        }

        _status.value = SpatialStatus(
            enabled = platformSpatialAvailable,
            backend = if (platformSpatialAvailable) "Platform Spatializer" else "Unsupported on route"
        )
    }

    fun release() {
        try {
            executor.execute {
                synchronized(lock) {
                    releaseLocked()
                }
            }
        } catch (_: Throwable) {
            synchronized(lock) {
                releaseLocked()
            }
        }
    }

    private fun releaseLocked() {
        val v = virtualizer
        virtualizer = null
        currentSessionId = 0
        if (v != null) {
            try { v.enabled = false } catch (_: Throwable) {}
            try { v.release() } catch (_: Throwable) {}
        }
    }

    private fun isValidSessionId(id: Int): Boolean =
        id > 0 && id != C.AUDIO_SESSION_ID_UNSET && id != AudioManager.AUDIO_SESSION_ID_GENERATE

    companion object {
        private const val TAG = "SpatialAudioController"
    }
}
