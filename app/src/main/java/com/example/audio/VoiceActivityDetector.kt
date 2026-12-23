package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

enum class VadState(val labelArabic: String) {
    SILENCE("صمت — متوقف"),
    BREATH_OR_NOISE("تنفّس / ضوضاء معزولة"),
    SPEECH_ACTIVE("تلاوة نشطة")
}

data class VadFrameResult(
    val state: VadState,
    val rmsDb: Float,
    val noiseFloorDb: Float,
    val snrDb: Float,
    val zeroCrossingRate: Float,
    val isSpeechActive: Boolean,
    val activeSpeechDurationMs: Long
)

/**
 * Multi-feature Voice Activity Detector separating true Quranic recitation from silence,
 * background noise, and breathing transients.
 * Strictly guarantees that SILENCE and BREATH_OR_NOISE return [isSpeechActive] == false.
 */
class VoiceActivityDetector(
    private val sampleRate: Int = 16_000,
    private val minSnrDb: Float = 8.5f,
    private val minRmsFloor: Float = 0.015f,
    private val hangoverFrames: Int = 8
) {
    private var noiseFloorRms = 0.006f
    private var remainingHangover = 0
    private var consecutiveSpeechFrames = 0
    private var activeSpeechMs = 0L

    fun analyzeFrame(samples: FloatArray): VadFrameResult {
        if (samples.isEmpty()) {
            return VadFrameResult(
                state = VadState.SILENCE,
                rmsDb = -90f,
                noiseFloorDb = toDb(noiseFloorRms),
                snrDb = 0f,
                zeroCrossingRate = 0f,
                isSpeechActive = false,
                activeSpeechDurationMs = activeSpeechMs
            )
        }

        var sumSq = 0.0
        var zeroCrossings = 0
        for (i in samples.indices) {
            val s = samples[i]
            sumSq += s * s
            if (i > 0 && ((samples[i - 1] >= 0f && s < 0f) || (samples[i - 1] < 0f && s >= 0f))) {
                zeroCrossings++
            }
        }

        val rms = sqrt(sumSq / samples.size).toFloat()
        val rmsDb = toDb(rms)
        val zcr = zeroCrossings.toFloat() / samples.size.toFloat()
        val frameMs = ((samples.size.toFloat() / sampleRate.toFloat()) * 1000f).toLong()

        // Update noise floor only when signal isn't strong voiced speech
        val tentativeSnr = rmsDb - toDb(noiseFloorRms)
        if (tentativeSnr < minSnrDb || rms < minRmsFloor) {
            noiseFloorRms = (noiseFloorRms * 0.92f + rms * 0.08f).coerceIn(0.002f, 0.05f)
        }

        val noiseFloorDb = toDb(noiseFloorRms)
        val snrDb = (rmsDb - noiseFloorDb).coerceAtLeast(0f)

        // Distinguish breath/fricative bursts (very high ZCR & low voiced energy) from active recitation
        val isLikelyBreath = rms >= minRmsFloor * 0.7f && zcr > 0.38f && snrDb < minSnrDb + 5f
        val isVoicedLike = rms >= minRmsFloor && snrDb >= minSnrDb && zcr <= 0.42f

        val state: VadState
        if (isVoicedLike) {
            consecutiveSpeechFrames++
            remainingHangover = hangoverFrames
            if (consecutiveSpeechFrames >= 2) {
                state = VadState.SPEECH_ACTIVE
                activeSpeechMs += frameMs
            } else {
                state = VadState.BREATH_OR_NOISE
            }
        } else if (isLikelyBreath) {
            consecutiveSpeechFrames = 0
            state = VadState.BREATH_OR_NOISE
        } else if (remainingHangover > 0 && rms >= noiseFloorRms * 1.4f) {
            remainingHangover--
            state = VadState.SPEECH_ACTIVE
            activeSpeechMs += frameMs
        } else {
            remainingHangover = 0
            consecutiveSpeechFrames = 0
            state = if (rms > noiseFloorRms * 1.7f) VadState.BREATH_OR_NOISE else VadState.SILENCE
        }

        return VadFrameResult(
            state = state,
            rmsDb = rmsDb,
            noiseFloorDb = noiseFloorDb,
            snrDb = snrDb,
            zeroCrossingRate = zcr,
            isSpeechActive = state == VadState.SPEECH_ACTIVE,
            activeSpeechDurationMs = activeSpeechMs
        )
    }

    fun reset() {
        noiseFloorRms = 0.006f
        remainingHangover = 0
        consecutiveSpeechFrames = 0
        activeSpeechMs = 0L
    }

    private fun toDb(rms: Float): Float {
        val safe = max(rms, 1e-5f)
        return (20f * log10(safe)).coerceIn(-90f, 0f)
    }

    /** Utility to downsample raw PCM window for smooth 60fps UI waveform display. */
    companion object {
        fun computeWaveformEnvelope(samples: FloatArray, barsCount: Int = 44): FloatArray {
            if (samples.isEmpty() || barsCount <= 0) return FloatArray(barsCount)
            val result = FloatArray(barsCount)
            val chunkSize = max(1, samples.size / barsCount)
            for (b in 0 until barsCount) {
                val start = b * chunkSize
                val end = minOf(samples.size, start + chunkSize)
                var peak = 0f
                for (i in start until end) {
                    val a = abs(samples[i])
                    if (a > peak) peak = a
                }
                result[b] = peak.coerceIn(0f, 1f)
            }
            return result
        }
    }
}
