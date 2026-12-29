package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Lightweight real-time PCM delay line (AudioProcessor) for lip-sync adjustment on dubbed movies.
 * Positive delayMs inserts real silence latency via a ring buffer so audio trails video smoothly.
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {

    @Volatile
    private var delayMs: Int = 0

    private var ringBuffer: ByteArray = ByteArray(0)
    private var writePos = 0
    private var readPos = 0
    private var filled = 0
    private var configuredDelayBytes = 0
    private var bytesPerFrame = 4

    fun setDelayMs(ms: Int) {
        val clamped = ms.coerceIn(0, 500)
        delayMs = clamped
    }

    fun getDelayMs(): Int = delayMs

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return try {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
                inputAudioFormat.channelCount !in 1..2 ||
                inputAudioFormat.sampleRate <= 0
            ) {
                return AudioProcessor.AudioFormat.NOT_SET
            }
            bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(2)
            val maxDelayBytes = ((inputAudioFormat.sampleRate * 0.55).toInt()) * bytesPerFrame
            ringBuffer = ByteArray(maxDelayBytes.coerceAtLeast(bytesPerFrame * 64))
            resetBufferState()
            inputAudioFormat
        } catch (_: Throwable) {
            ringBuffer = ByteArray(0)
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    private fun targetDelayBytes(): Int {
        if (inputAudioFormat.sampleRate <= 0 || delayMs <= 0 || bytesPerFrame <= 0 || ringBuffer.isEmpty()) return 0
        val frames = ((inputAudioFormat.sampleRate.toLong() * delayMs.toLong()) / 1000L).toInt()
        val bytes = frames * bytesPerFrame
        val maxAligned = ((ringBuffer.size - bytesPerFrame).coerceAtLeast(0) / bytesPerFrame) * bytesPerFrame
        return bytes.coerceIn(0, maxAligned)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        try {
            val remaining = inputBuffer.remaining()
            if (remaining <= 0) return

            val desiredDelay = targetDelayBytes()
            if (desiredDelay != configuredDelayBytes) {
                configuredDelayBytes = desiredDelay
                if (desiredDelay == 0) {
                    resetBufferState()
                } else if (ringBuffer.isNotEmpty() && filled > desiredDelay) {
                    val skip = filled - desiredDelay
                    readPos = (readPos + skip) % ringBuffer.size
                    filled = desiredDelay
                }
            }

            if (configuredDelayBytes == 0 || ringBuffer.isEmpty()) {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
                return
            }

            val out = replaceOutputBuffer(remaining)
            val temp = ByteArray(remaining)
            inputBuffer.get(temp)

            val bufSize = ringBuffer.size
            for (i in 0 until remaining) {
                ringBuffer[writePos] = temp[i]
                writePos = (writePos + 1) % bufSize
                if (filled < bufSize) {
                    filled++
                }

                if (filled > configuredDelayBytes) {
                    out.put(ringBuffer[readPos])
                    readPos = (readPos + 1) % bufSize
                    filled--
                } else {
                    out.put(0.toByte())
                }
            }
            out.flip()
        } catch (_: Throwable) {
            try {
                resetBufferState()
                val rem = inputBuffer.remaining()
                if (rem > 0) {
                    val out = replaceOutputBuffer(rem)
                    out.put(inputBuffer)
                    out.flip()
                }
            } catch (_: Throwable) {
            }
        }
    }

    override fun onFlush() {
        try {
            resetBufferState()
        } catch (_: Throwable) {
        }
    }

    override fun onReset() {
        try {
            resetBufferState()
        } catch (_: Throwable) {
        }
        ringBuffer = ByteArray(0)
    }

    private fun resetBufferState() {
        writePos = 0
        readPos = 0
        filled = 0
        configuredDelayBytes = 0
        if (ringBuffer.isNotEmpty()) {
            ringBuffer.fill(0)
        }
    }
}
