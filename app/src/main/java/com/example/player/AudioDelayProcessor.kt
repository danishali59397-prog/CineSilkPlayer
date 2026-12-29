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
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(2)
        val maxDelayBytes = ((inputAudioFormat.sampleRate * 0.55).toInt()) * bytesPerFrame
        ringBuffer = ByteArray(maxDelayBytes.coerceAtLeast(bytesPerFrame * 64))
        resetBufferState()
        return inputAudioFormat
    }

    private fun targetDelayBytes(): Int {
        if (inputAudioFormat.sampleRate <= 0 || delayMs <= 0) return 0
        val frames = ((inputAudioFormat.sampleRate.toLong() * delayMs.toLong()) / 1000L).toInt()
        val bytes = frames * bytesPerFrame
        return bytes.coerceIn(0, (ringBuffer.size - bytesPerFrame).coerceAtLeast(0))
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val desiredDelay = targetDelayBytes()
        if (desiredDelay != configuredDelayBytes) {
            configuredDelayBytes = desiredDelay
            if (desiredDelay == 0) {
                resetBufferState()
            } else {
                // Clamp buffered samples cleanly when slider moves
                if (filled > desiredDelay) {
                    val skip = filled - desiredDelay
                    readPos = (readPos + skip) % ringBuffer.size
                    filled = desiredDelay
                }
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

        for (i in 0 until remaining) {
            // Write incoming sample byte
            ringBuffer[writePos] = temp[i]
            writePos = (writePos + 1) % ringBuffer.size
            if (filled < ringBuffer.size) {
                filled++
            }

            if (filled > configuredDelayBytes) {
                out.put(ringBuffer[readPos])
                readPos = (readPos + 1) % ringBuffer.size
                filled--
            } else {
                out.put(0.toByte())
            }
        }
        out.flip()
    }

    override fun onFlush() {
        resetBufferState()
    }

    override fun onReset() {
        resetBufferState()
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
