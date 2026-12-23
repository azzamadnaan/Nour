package com.example.audio

import kotlin.math.min

/**
 * Thread-safe Sliding Ring Buffer for continuous 16kHz mono PCM audio frames.
 * Enables zero-dropout lookback windows for VAD, CTC Forced Alignment, and DSP analysis.
 */
class PcmRingBuffer(val capacitySamples: Int = 16_000 * 12) { // 12 seconds @ 16kHz default
    private val buffer = FloatArray(capacitySamples)
    private var writeIndex = 0
    private var filledCount = 0
    private val lock = Any()

    fun write(samples: FloatArray, count: Int = samples.size) {
        synchronized(lock) {
            val n = min(count, samples.size)
            for (i in 0 until n) {
                buffer[writeIndex] = samples[i]
                writeIndex = (writeIndex + 1) % capacitySamples
                if (filledCount < capacitySamples) filledCount++
            }
        }
    }

    fun writeShortPcm(samples: ShortArray, count: Int = samples.size) {
        synchronized(lock) {
            val n = min(count, samples.size)
            for (i in 0 until n) {
                buffer[writeIndex] = samples[i] / 32768f
                writeIndex = (writeIndex + 1) % capacitySamples
                if (filledCount < capacitySamples) filledCount++
            }
        }
    }

    fun readLatest(requestedSamples: Int): FloatArray {
        synchronized(lock) {
            val actual = min(requestedSamples, filledCount)
            val output = FloatArray(actual)
            var readIdx = (writeIndex - actual + capacitySamples) % capacitySamples
            for (i in 0 until actual) {
                output[i] = buffer[readIdx]
                readIdx = (readIdx + 1) % capacitySamples
            }
            return output
        }
    }

    fun availableSamples(): Int = synchronized(lock) { filledCount }

    fun clear() {
        synchronized(lock) {
            buffer.fill(0f)
            writeIndex = 0
            filledCount = 0
        }
    }
}
