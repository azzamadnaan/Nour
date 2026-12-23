package com.example.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Exact Whisper / Tarteel-AI (`tarteel-ai/whisper-base-ar-quran`) 80-channel Log-Mel Spectrogram
 * front-end implemented in pure Kotlin for offline 16kHz PCM processing:
 *  - sample_rate = 16000 Hz
 *  - n_fft = 400 (zero-padded to 512 for fast Radix-2 FFT)
 *  - hop_length = 160 (10 ms per frame)
 *  - n_mels = 80 triangular Slaney mel filters across 0..8000 Hz
 *  - dynamic-range clamping (max - 8.0) and affine normalization ((x + 4.0) / 4.0)
 */
object WhisperMelExtractor {
    const val SAMPLE_RATE = 16_000
    const val N_FFT_WINDOW = 400
    const val FFT_SIZE = 512
    const val HOP_LENGTH = 160
    const val N_MELS = 80

    private val hannWindow: FloatArray by lazy {
        FloatArray(N_FFT_WINDOW) { n ->
            (0.5 * (1.0 - cos(2.0 * PI * n / (N_FFT_WINDOW - 1)))).toFloat()
        }
    }

    private val melFilters: Array<FloatArray> by lazy {
        buildSlaneyMelFilterbank(
            sampleRate = SAMPLE_RATE,
            fftSize = FFT_SIZE,
            nMels = N_MELS,
            fMin = 0.0,
            fMax = SAMPLE_RATE / 2.0
        )
    }

    /**
     * Converts raw 16kHz mono float PCM samples [-1, 1] into [nMels][numFrames] Whisper Log-Mel tensor.
     */
    fun extractLogMel(pcm16k: FloatArray): Array<FloatArray> {
        if (pcm16k.size < N_FFT_WINDOW) {
            return Array(N_MELS) { FloatArray(0) }
        }
        val numFrames = 1 + (pcm16k.size - N_FFT_WINDOW) / HOP_LENGTH
        val melSpec = Array(N_MELS) { FloatArray(numFrames) }
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        val power = FloatArray(FFT_SIZE / 2 + 1)

        var globalMax = -100f

        for (t in 0 until numFrames) {
            val offset = t * HOP_LENGTH
            real.fill(0.0)
            imag.fill(0.0)
            for (i in 0 until N_FFT_WINDOW) {
                real[i] = (pcm16k[offset + i] * hannWindow[i]).toDouble()
            }
            fftRadix2(real, imag)

            for (k in 0..FFT_SIZE / 2) {
                power[k] = (real[k] * real[k] + imag[k] * imag[k]).toFloat()
            }

            for (m in 0 until N_MELS) {
                val filter = melFilters[m]
                var sum = 0f
                for (k in filter.indices) {
                    sum += filter[k] * power[k]
                }
                val logVal = log10(max(sum, 1e-10f))
                melSpec[m][t] = logVal
                if (logVal > globalMax) globalMax = logVal
            }
        }

        val clampMin = globalMax - 8.0f
        for (m in 0 until N_MELS) {
            val row = melSpec[m]
            for (t in 0 until numFrames) {
                row[t] = (max(row[t], clampMin) + 4.0f) / 4.0f
            }
        }
        return melSpec
    }

    private fun hzToMelSlaney(hz: Double): Double {
        val fSp = 200.0 / 3.0
        var mel = hz / fSp
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fSp
        val logStep = ln(6.4) / 27.0
        if (hz >= minLogHz) {
            mel = minLogMel + ln(hz / minLogHz) / logStep
        }
        return mel
    }

    private fun melToHzSlaney(mel: Double): Double {
        val fSp = 200.0 / 3.0
        var hz = fSp * mel
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fSp
        val logStep = ln(6.4) / 27.0
        if (mel >= minLogMel) {
            hz = minLogHz * kotlin.math.exp(logStep * (mel - minLogMel))
        }
        return hz
    }

    private fun buildSlaneyMelFilterbank(
        sampleRate: Int,
        fftSize: Int,
        nMels: Int,
        fMin: Double,
        fMax: Double
    ): Array<FloatArray> {
        val nFreqs = fftSize / 2 + 1
        val minMel = hzToMelSlaney(fMin)
        val maxMel = hzToMelSlaney(fMax)
        val melPoints = DoubleArray(nMels + 2) { i ->
            minMel + (maxMel - minMel) * i / (nMels + 1)
        }
        val hzPoints = DoubleArray(nMels + 2) { i -> melToHzSlaney(melPoints[i]) }
        val fftFreqs = DoubleArray(nFreqs) { k -> k * sampleRate.toDouble() / fftSize.toDouble() }

        return Array(nMels) { m ->
            val fLeft = hzPoints[m]
            val fCenter = hzPoints[m + 1]
            val fRight = hzPoints[m + 2]
            val norm = 2.0 / max(1e-6, fRight - fLeft)
            FloatArray(nFreqs) { k ->
                val f = fftFreqs[k]
                val raw = when {
                    f >= fLeft && f <= fCenter -> (f - fLeft) / max(1e-6, fCenter - fLeft)
                    f > fCenter && f <= fRight -> (fRight - f) / max(1e-6, fRight - fCenter)
                    else -> 0.0
                }
                (raw * norm).toFloat().coerceAtLeast(0f)
            }
        }
    }

    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + len / 2] * wRe - imag[i + k + len / 2] * wIm
                    val vIm = real[i + k + len / 2] * wIm + imag[i + k + len / 2] * wRe
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + len / 2] = uRe - vRe
                    imag[i + k + len / 2] = uIm - vIm
                    val nextRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
