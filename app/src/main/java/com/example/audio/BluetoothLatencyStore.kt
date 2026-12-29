package com.example.audio

import org.json.JSONObject

/**
 * Pure Kotlin helper for Bluetooth Earbuds Lip-Sync calibration math
 * and per-device offset persistence inside a JSON map string.
 */
object BluetoothLatencyStore {

    /**
     * Given raw tap deltas (in ms) relative to scheduled metronome pulses,
     * discards outliers and returns the clamped median latency in -500..+500 ms.
     */
    fun computeCalibratedOffsetMs(rawDeltasMs: List<Long>): Int {
        if (rawDeltasMs.isEmpty()) return 0
        val sorted = rawDeltasMs.map { it.coerceIn(-500L, 500L) }.sorted()
        val mid = sorted.size / 2
        val median = if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
        // Round to nearest 5 ms for clean UI readout
        return ((median / 5.0).let { kotlin.math.round(it) } * 5.0).toInt().coerceIn(-500, 500)
    }

    fun getOffsetForDevice(jsonMap: String, deviceName: String): Int? {
        if (deviceName.isBlank()) return null
        return try {
            val obj = JSONObject(jsonMap.ifBlank { "{}" })
            if (obj.has(deviceName)) obj.optInt(deviceName, 0).coerceIn(-500, 500) else null
        } catch (_: Throwable) {
            null
        }
    }

    fun putOffsetForDevice(jsonMap: String, deviceName: String, offsetMs: Int): String {
        val cleanName = deviceName.trim().ifBlank { return jsonMap }
        return try {
            val obj = JSONObject(jsonMap.ifBlank { "{}" })
            obj.put(cleanName, offsetMs.coerceIn(-500, 500))
            obj.toString()
        } catch (_: Throwable) {
            jsonMap
        }
    }
}
