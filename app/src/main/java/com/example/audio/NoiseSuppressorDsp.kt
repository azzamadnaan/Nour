package com.example.audio

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin real-time pre-processing DSP noise suppressor for 16kHz mono PCM.
 * Combines:
 *  1) 80 Hz 2nd-order Butterworth high-pass filter (removes breath pops, AC hum, handling rumble)
 *  2) Adaptive soft noise gate tracking ambient noise floor
 * Designed to complement Android's hardware NoiseSuppressor / RNNoise model.
 */
class NoiseSuppressorDsp(sampleRate: Int = 16_000, cutoffHz: Double = 85.0) {

    // Biquad high-pass filter coefficients
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    var estimatedNoiseFloorRms: Float = 0.008f
        private set

    init {
        val omega = 2.0 * Math.PI * cutoffHz / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / sqrt(2.0) // Butterworth Q = 0.7071
        val a0 = 1.0 + alpha

        b0 = ((1.0 + cs) / 2.0) / a0
        b1 = (-(1.0 + cs)) / a0
        b2 = ((1.0 + cs) / 2.0) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha) / a0
    }

    /**
     * Filters frame in-place (or returns a clean copy) while continuously updating adaptive noise floor.
     */
    fun process(input: FloatArray, suppressionStrength: Float = 0.7f): FloatArray {
        val out = FloatArray(input.size)
        var energySum = 0.0

        // Step 1: High-pass biquad filter
        for (i in input.indices) {
            val x0 = input[i].toDouble()
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            val filtered = y0.toFloat().coerceIn(-1f, 1f)
            out[i] = filtered
            energySum += filtered * filtered
        }

        val frameRms = if (out.isNotEmpty()) sqrt(energySum / out.size).toFloat() else 0f

        // Step 2: Adaptive noise floor estimate (fast drop, very slow rise)
        estimatedNoiseFloorRms = if (frameRms < estimatedNoiseFloorRms) {
            estimatedNoiseFloorRms * 0.85f + frameRms * 0.15f
        } else {
            estimatedNoiseFloorRms * 0.992f + frameRms * 0.008f
        }.coerceIn(0.0015f, 0.06f)

        // Step 3: Smooth soft noise gate below threshold
        val gateThreshold = estimatedNoiseFloorRms * (1.8f + suppressionStrength * 1.4f)
        val attenuation = (1f - suppressionStrength * 0.85f).coerceIn(0.08f, 1f)

        if (frameRms < gateThreshold) {
            val ratio = (frameRms / gateThreshold).coerceIn(0f, 1f)
            val gain = attenuation + (1f - attenuation) * (ratio * ratio)
            for (i in out.indices) {
                out[i] *= gain
            }
        } else {
            // Gentle sample-level soft reduction for micro-pauses
            val microFloor = gateThreshold * 0.25f
            for (i in out.indices) {
                val a = abs(out[i])
                if (a < microFloor) {
                    out[i] *= 0.45f
                }
            }
        }
        return out
    }

    fun reset() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
        estimatedNoiseFloorRms = 0.008f
    }
}
