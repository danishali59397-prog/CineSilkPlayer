package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

val HEARING_TEST_FREQUENCIES_HZ = listOf(250, 500, 1000, 2000, 4000, 8000)

enum class HearingResponse(val label: String, val boostDb: Float) {
    HEAR_CLEARLY("I Hear It", 0.0f),
    BARELY("Barely", 2.5f),
    NO("No", 5.0f)
}

enum class HearingChannel(val label: String) {
    LEFT("Left Ear"),
    RIGHT("Right Ear")
}

data class HearingProfile(
    val deviceName: String = "Default",
    val leftBandsDb: List<Float> = List(10) { 0f },
    val rightBandsDb: List<Float> = List(10) { 0f },
    val balanceOffset: Float = 0f, // -0.5 (favor L) .. +0.5 (favor R)
    val calibratedAtMs: Long = System.currentTimeMillis()
) {
    val isNeutral: Boolean
        get() = leftBandsDb.all { abs(it) < 0.05f } &&
            rightBandsDb.all { abs(it) < 0.05f } &&
            abs(balanceOffset) < 0.02f
}

object HearingCurveCalculator {

    /**
     * Converts 6-band L/R responses (250Hz, 500Hz, 1kHz, 2kHz, 4kHz, 8kHz)
     * into gentle 10-band compensation curves capped safely at +6 dB plus stereo balance offset.
     */
    fun computeProfile(
        deviceName: String,
        leftResponses: List<HearingResponse>,
        rightResponses: List<HearingResponse>
    ): HearingProfile {
        val leftSix = HEARING_TEST_FREQUENCIES_HZ.indices.map { i ->
            (leftResponses.getOrNull(i) ?: HearingResponse.HEAR_CLEARLY).boostDb
        }
        val rightSix = HEARING_TEST_FREQUENCIES_HZ.indices.map { i ->
            (rightResponses.getOrNull(i) ?: HearingResponse.HEAR_CLEARLY).boostDb
        }

        val leftTen = interpolateToTenBands(leftSix)
        val rightTen = interpolateToTenBands(rightSix)

        val avgLeft = leftSix.average().toFloat()
        val avgRight = rightSix.average().toFloat()
        // Positive favors right ear, negative favors left ear
        val balance = ((avgRight - avgLeft) / 10f).coerceIn(-0.4f, 0.4f)

        return HearingProfile(
            deviceName = deviceName.trim().ifBlank { "Default" },
            leftBandsDb = leftTen,
            rightBandsDb = rightTen,
            balanceOffset = balance,
            calibratedAtMs = System.currentTimeMillis()
        )
    }

    private fun interpolateToTenBands(sixBandGains: List<Float>): List<Float> {
        val freqs = HEARING_TEST_FREQUENCIES_HZ.map { it.toFloat() }
        return SILK_EQ_FREQUENCIES_HZ.map { targetHz ->
            val raw = when {
                targetHz <= freqs.first() -> sixBandGains.first() * 0.65f
                targetHz >= freqs.last() -> sixBandGains.last() * 0.85f
                else -> {
                    var value = 0f
                    for (i in 0 until freqs.lastIndex) {
                        if (targetHz in freqs[i]..freqs[i + 1]) {
                            val t = (targetHz - freqs[i]) / (freqs[i + 1] - freqs[i])
                            value = sixBandGains[i] + (sixBandGains[i + 1] - sixBandGains[i]) * t
                            break
                        }
                    }
                    value
                }
            }
            raw.coerceIn(0f, 6.0f)
        }
    }

    /** Zero-dependency pure-Kotlin serialization: dev1|L0,..,L9|R0,..,R9|bal;;dev2|... */
    fun encodeMap(profiles: Map<String, HearingProfile>): String {
        if (profiles.isEmpty()) return ""
        return profiles.values.joinToString(";;") { p ->
            val safeName = p.deviceName.replace("|", " ").replace(";", " ")
            val l = p.leftBandsDb.take(10).joinToString(",") { "%.2f".format(it) }
            val r = p.rightBandsDb.take(10).joinToString(",") { "%.2f".format(it) }
            "$safeName|$l|$r|${"%.3f".format(p.balanceOffset)}"
        }
    }

    fun decodeMap(raw: String): Map<String, HearingProfile> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, HearingProfile>()
        raw.split(";;").forEach { entry ->
            val parts = entry.split("|")
            if (parts.size < 4) return@forEach
            val name = parts[0].trim().ifBlank { return@forEach }
            val left = parts[1].split(",").mapNotNull { it.toFloatOrNull() }
            val right = parts[2].split(",").mapNotNull { it.toFloatOrNull() }
            val bal = parts[3].toFloatOrNull() ?: 0f
            if (left.size == 10 && right.size == 10) {
                result[name] = HearingProfile(name, left, right, bal.coerceIn(-0.4f, 0.4f))
            }
        }
        return result
    }
}

/**
 * Generates clean, click-free low-volume sine wave test tones routed strictly
 * to Left or Right stereo channel using Android's AudioTrack API.
 */
object HearingToneSynthesizer {

    private const val SAMPLE_RATE = 44_100
    private const val DURATION_MS = 620
    private const val AMPLITUDE = 0.22 // Gentle ear-safe calibration level

    suspend fun playTestTone(frequencyHz: Int, channel: HearingChannel) = withContext(Dispatchers.IO) {
        val sampleCount = (SAMPLE_RATE * DURATION_MS) / 1000
        val fadeSamples = (SAMPLE_RATE * 0.04).toInt()
        val stereoPcm = ShortArray(sampleCount * 2)

        for (i in 0 until sampleCount) {
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > sampleCount - fadeSamples -> (sampleCount - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val sine = sin(2.0 * PI * frequencyHz * i / SAMPLE_RATE) * AMPLITUDE * env
            val pcm = (sine * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            if (channel == HearingChannel.LEFT) {
                stereoPcm[i * 2] = pcm
                stereoPcm[i * 2 + 1] = 0
            } else {
                stereoPcm[i * 2] = 0
                stereoPcm[i * 2 + 1] = pcm
            }
        }

        var track: AudioTrack? = null
        try {
            val byteLen = stereoPcm.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(stereoPcm, 0, stereoPcm.size)
            track.play()
            Thread.sleep(DURATION_MS.toLong() + 40L)
        } catch (_: Throwable) {
        } finally {
            try { track?.stop() } catch (_: Throwable) {}
            try { track?.release() } catch (_: Throwable) {}
        }
    }
}
