package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioOutputRoute(
    val isWirelessOrHeadphones: Boolean = false,
    val isBluetoothEarbuds: Boolean = false,
    val deviceName: String = "Phone Speakers"
)

/**
 * Monitors Bluetooth A2DP / LE Audio and wired headphone output routes via AudioDeviceCallback.
 * Requires zero runtime permissions.
 */
class BluetoothAudioMonitor(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _currentRoute = MutableStateFlow(detectCurrentRoute())
    val currentRoute: StateFlow<AudioOutputRoute> = _currentRoute.asStateFlow()

    private var registered = false

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            _currentRoute.value = detectCurrentRoute()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            _currentRoute.value = detectCurrentRoute()
        }
    }

    fun start() {
        if (registered) return
        try {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            registered = true
            _currentRoute.value = detectCurrentRoute()
        } catch (_: Throwable) {
        }
    }

    fun stop() {
        if (!registered) return
        try {
            audioManager.unregisterAudioDeviceCallback(callback)
        } catch (_: Throwable) {
        } finally {
            registered = false
        }
    }

    private fun detectCurrentRoute(): AudioOutputRoute {
        return try {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val btDevice = devices.firstOrNull { isBluetoothOutput(it) }
            if (btDevice != null) {
                val label = btDevice.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Bluetooth Earbuds"
                return AudioOutputRoute(
                    isWirelessOrHeadphones = true,
                    isBluetoothEarbuds = true,
                    deviceName = label
                )
            }
            val wiredDevice = devices.firstOrNull { isWiredHeadphoneOutput(it) }
            if (wiredDevice != null) {
                val label = wiredDevice.productName?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Wired Headphones"
                return AudioOutputRoute(
                    isWirelessOrHeadphones = true,
                    isBluetoothEarbuds = false,
                    deviceName = label
                )
            }
            AudioOutputRoute(
                isWirelessOrHeadphones = false,
                isBluetoothEarbuds = false,
                deviceName = "Phone Speakers"
            )
        } catch (_: Throwable) {
            AudioOutputRoute()
        }
    }

    private fun isBluetoothOutput(info: AudioDeviceInfo): Boolean {
        val type = info.type
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            ) {
                return true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (type == AudioDeviceInfo.TYPE_BLE_BROADCAST) {
                return true
            }
        }
        return false
    }

    private fun isWiredHeadphoneOutput(info: AudioDeviceInfo): Boolean {
        val type = info.type
        if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (type == AudioDeviceInfo.TYPE_USB_HEADSET) {
                return true
            }
        }
        return false
    }
}
