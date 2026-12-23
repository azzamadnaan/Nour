package com.example.audio

import com.example.engine.TajweedAuxiliaryMetrics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class RecitationPace(val labelArabic: String, val msPerHaraka: Float) {
    HADR("حدر (سريع)", 115f),
    TADWIR("تدوير (متوسط)", 155f),
    TAHQIQ("تحقيق (بطيء)", 210f)
}

data class DspSpectralSnapshot(
    val ghunnahEnergyDb: Float,
    val ghunnahBandRatio: Float,       // Ratio of 150-450Hz energy to total 100-4000Hz speech band
    val qalqalahBurstDetected: Boolean,
    val qalqalahPeakDb: Float,
    val longestSustainedVowelMs: Long,
    val estimatedMaddBeats: Float,
    val spectrumBars: List<Float>      // 16 logarithmic-ish bands for mini live spectrogram
)

/**
 * Real-time Radix-2 Cooley-Tukey FFT spectral analyzer for auxiliary Tajweed DSP diagnostics:
 *  - Ghunnah nasal resonance energy band: 150–450 Hz
 *  - Qalqalah plosive release burst: sharp transient onset jump in 1000–4500 Hz after brief dip
 *  - Madd duration tracker calibrated automatically to reader's pace (Hadr / Tadwir / Tahqiq)
 *
 * Explicitly labeled as an auxiliary diagnostic indicator — NOT a religious Ijazah certification.
 */
class TajweedDspAnalyzer(
    private val sampleRate: Int = 16_000,
    private val fftSize: Int = 1024
) {
    private var previousHighBandRms = 0f
    private var sustainedVowelStartMs = -1L
    private var longestVowelMs = 0L
    private var rollingElapsedMs = 0L
    private var ghunnahSumDb = 0f
    private var ghunnahFrames = 0
    private var qalqalahEverDetected = false
    private var peakQalqalahDb = -60f

    fun analyzeFrame(
        samples: FloatArray,
        isSpeechActive: Boolean,
        pace: RecitationPace = RecitationPace.TADWIR
    ): DspSpectralSnapshot {
        val frameMs = ((samples.size.toFloat() / sampleRate.toFloat()) * 1000f).toLong().coerceAtLeast(1L)
        rollingElapsedMs += frameMs

        val window = FloatArray(fftSize)
        val copyLen = min(samples.size, fftSize)
        for (i in 0 until copyLen) {
            // Hann window to eliminate spectral leakage
            val hann = 0.5f * (1f - cos(2.0 * PI * i / (fftSize - 1))).toFloat()
            window[i] = samples[samples.size - copyLen + i] * hann
        }

        val real = DoubleArray(fftSize) { window[it].toDouble() }
        val imag = DoubleArray(fftSize)
        fftRadix2(real, imag)

        val binHz = sampleRate.toDouble() / fftSize.toDouble()
        val halfBins = fftSize / 2
        val magnitudes = FloatArray(halfBins)
        for (k in 0 until halfBins) {
            magnitudes[k] = sqrt(real[k] * real[k] + imag[k] * imag[k]).toFloat() / (fftSize / 2f)
        }

        val ghunnahPower = bandEnergy(magnitudes, binHz, 150.0, 450.0)
        val speechTotalPower = bandEnergy(magnitudes, binHz, 100.0, 4000.0).coerceAtLeast(1e-8f)
        val highBurstPower = bandEnergy(magnitudes, binHz, 1000.0, 4500.0)

        val ghunnahRatio = (ghunnahPower / speechTotalPower).coerceIn(0f, 1f)
        val ghunnahDb = toDb(sqrt(ghunnahPower))
        val highBandRms = sqrt(highBurstPower)
        val highBandDb = toDb(highBandRms)

        // Qalqalah plosive burst: abrupt onset transient (> +11 dB jump or > 3.2x previous frame) during active speech
        val qalqalahNow = isSpeechActive &&
            previousHighBandRms > 0.0005f &&
            highBandRms > previousHighBandRms * 3.1f &&
            highBandDb > -38f
        previousHighBandRms = previousHighBandRms * 0.55f + highBandRms * 0.45f

        if (isSpeechActive) {
            ghunnahSumDb += ghunnahDb
            ghunnahFrames++
            if (qalqalahNow) {
                qalqalahEverDetected = true
                if (highBandDb > peakQalqalahDb) peakQalqalahDb = highBandDb
            }
            // Track sustained harmonic vowel for Madd estimation (dominant low-mid energy)
            if (ghunnahRatio >= 0.25f) {
                if (sustainedVowelStartMs < 0L) sustainedVowelStartMs = rollingElapsedMs
                val dur = rollingElapsedMs - sustainedVowelStartMs
                if (dur > longestVowelMs) longestVowelMs = dur
            } else {
                sustainedVowelStartMs = -1L
            }
        } else {
            sustainedVowelStartMs = -1L
        }

        val maddBeats = if (longestVowelMs > 0L) longestVowelMs / pace.msPerHaraka else 0f

        // Build 16 visual spectrum bars across 80Hz..4500Hz
        val bars = List(16) { idx ->
            val lowFreq = 80.0 + idx * 270.0
            val highFreq = lowFreq + 270.0
            val e = sqrt(bandEnergy(magnitudes, binHz, lowFreq, highFreq))
            ((toDb(e) + 65f) / 60f).coerceIn(0.05f, 1f)
        }

        return DspSpectralSnapshot(
            ghunnahEnergyDb = ghunnahDb,
            ghunnahBandRatio = ghunnahRatio,
            qalqalahBurstDetected = qalqalahNow || qalqalahEverDetected,
            qalqalahPeakDb = max(peakQalqalahDb, highBandDb),
            longestSustainedVowelMs = longestVowelMs,
            estimatedMaddBeats = maddBeats,
            spectrumBars = bars
        )
    }

    fun buildSessionMetrics(targetMaddBeats: Int = 2, pace: RecitationPace = RecitationPace.TADWIR): TajweedAuxiliaryMetrics {
        val avgGhunnah = if (ghunnahFrames > 0) ghunnahSumDb / ghunnahFrames else -60f
        val beats = if (longestVowelMs > 0L) longestVowelMs / pace.msPerHaraka else 0f
        val ratio = (beats / max(1, targetMaddBeats)).coerceIn(0f, 3f)
        val maddFeedback = when {
            beats <= 0.4f -> "لم يُرصد مدّ طويل في هذا المقطع"
            beats < targetMaddBeats * 0.75f -> "المدّ أقصر من المقدار (${String.format("%.1f", beats)} حركة)"
            beats > targetMaddBeats * 1.45f -> "المدّ أطول من المعايرة (${String.format("%.1f", beats)} حركة)"
            else -> "المدّ موافق للمعايرة (${String.format("%.1f", beats)} حركة)"
        }
        return TajweedAuxiliaryMetrics(
            maddRatio = ratio,
            maddTargetBeats = targetMaddBeats,
            maddFeedbackArabic = maddFeedback,
            ghunnahAvgDb = avgGhunnah,
            ghunnahBandRatio = if (ghunnahFrames > 0) ((avgGhunnah + 60f) / 50f).coerceIn(0f, 1f) else 0f,
            qalqalahBurstDetected = qalqalahEverDetected,
            qalqalahPeakDb = peakQalqalahDb
        )
    }

    fun reset() {
        previousHighBandRms = 0f
        sustainedVowelStartMs = -1L
        longestVowelMs = 0L
        rollingElapsedMs = 0L
        ghunnahSumDb = 0f
        ghunnahFrames = 0
        qalqalahEverDetected = false
        peakQalqalahDb = -60f
    }

    private fun bandEnergy(magnitudes: FloatArray, binHz: Double, lowHz: Double, highHz: Double): Float {
        val start = (lowHz / binHz).toInt().coerceIn(0, magnitudes.lastIndex)
        val end = (highHz / binHz).toInt().coerceIn(start, magnitudes.lastIndex)
        var sum = 0f
        for (k in start..end) {
            sum += magnitudes[k] * magnitudes[k]
        }
        return sum
    }

    private fun toDb(amp: Float): Float = (20f * log10(max(amp, 1e-5f))).coerceIn(-80f, 0f)

    /** Iterative in-place Radix-2 Cooley-Tukey FFT. */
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
