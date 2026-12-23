package com.example.audio

import com.example.engine.TajweedAuxiliaryMetrics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Curated phonetic test scenarios for interactive Emulator Preview simulation.
 * Clearly labeled as Simulation Mode — never disguised as live hardware microphone capture.
 */
data class SimulationScenario(
    val id: String,
    val titleArabic: String,
    val subtitleArabic: String,
    val targetSurah: Int,
    val targetAyah: Int,
    val spokenTranscript: String,
    val isSilenceScenario: Boolean = false
)

object PreviewRecitationSimulator {
    val SCENARIOS: List<SimulationScenario> = listOf(
        SimulationScenario(
            id = "perfect_fatihah_1",
            titleArabic = "تلاوة متقنة 100%",
            subtitleArabic = "مطابقة عثمانية كاملة (بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ)",
            targetSurah = 1,
            targetAyah = 1,
            spokenTranscript = "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ"
        ),
        SimulationScenario(
            id = "dad_dal",
            titleArabic = "إبدال ض ← د",
            subtitleArabic = "الضالين ← الدالين (مخرج حافة اللسان)",
            targetSurah = 1,
            targetAyah = 7,
            spokenTranscript = "صراط الذين أنعمت عليهم غير المغضوب عليهم ولا الدالين"
        ),
        SimulationScenario(
            id = "sad_seen",
            titleArabic = "إبدال ص ← س",
            subtitleArabic = "الصراط ← السراط (تفخيم وإطباق)",
            targetSurah = 1,
            targetAyah = 6,
            spokenTranscript = "اهدنا السراط المستقيم"
        ),
        SimulationScenario(
            id = "missing_ayn",
            titleArabic = "نقص حرف العين",
            subtitleArabic = "العالمين ← الالمين (حذف حرف ع)",
            targetSurah = 1,
            targetAyah = 2,
            spokenTranscript = "الحمد لله رب الالمين"
        ),
        SimulationScenario(
            id = "haraka_irab",
            titleArabic = "خطأ حركة إعراب أصلية",
            subtitleArabic = "بِسْمِ ← بَسْمَ (فتحة نصب بدل كسرة جر)",
            targetSurah = 1,
            targetAyah = 1,
            spokenTranscript = "بَسْمَ اللَّهِ الرَّحْمَنِ الرَّحِيمِ"
        ),
        SimulationScenario(
            id = "extra_and_skip",
            titleArabic = "زيادة وتخطّي",
            subtitleArabic = "إسقاط كلمة مع زيادة كلمة لا تنتمي للآية",
            targetSurah = 1,
            targetAyah = 5,
            spokenTranscript = "اياك نعبد واياك نستعين دائما"
        ),
        SimulationScenario(
            id = "silence_gate",
            titleArabic = "اختبار الصمت (VAD)",
            subtitleArabic = "يتأكد أن الصمت والتنفس لا يمرران تقييماً",
            targetSurah = 1,
            targetAyah = 1,
            spokenTranscript = "",
            isSilenceScenario = true
        )
    )

    fun generateSimulatedTelemetry(
        step: Int,
        active: Boolean,
        isBreathPhase: Boolean,
        pace: RecitationPace
    ): AudioTelemetryState {
        if (!active) {
            return AudioTelemetryState(
                isCapturing = false,
                vadState = VadState.SILENCE,
                isSpeechActive = false,
                rmsDb = -64f,
                snrDb = 0f,
                waveformBars = List(44) { 0.05f },
                spectrumBars = List(16) { 0.06f }
            )
        }
        val phase = step * 0.45
        val bars = List(44) { i ->
            if (isBreathPhase) {
                (0.06f + abs(sin(phase + i * 0.35f)).toFloat() * 0.14f)
            } else {
                val env = 0.25f + 0.55f * abs(sin(phase * 0.65f + i * 0.22f)).toFloat()
                (env * (0.65f + 0.35f * sin(i * 0.48f).toFloat())).coerceIn(0.06f, 0.96f)
            }
        }
        val spectrum = List(16) { i ->
            if (isBreathPhase) {
                if (i > 6) (0.15f + 0.25f * abs(sin(phase + i)).toFloat()) else 0.08f
            } else {
                // Strong Ghunnah band in low indices 0..2
                val base = if (i <= 2) 0.72f else if (i in 3..7) 0.55f else 0.32f
                (base * (0.7f + 0.3f * abs(sin(phase * 0.8 + i * 0.6)).toFloat())).coerceIn(0.08f, 0.95f)
            }
        }
        val ms = step * 260L
        return AudioTelemetryState(
            isCapturing = true,
            sampleRateHz = 16_000,
            hardwareNoiseSuppressorActive = false,
            vadState = if (isBreathPhase) VadState.BREATH_OR_NOISE else VadState.SPEECH_ACTIVE,
            isSpeechActive = !isBreathPhase,
            rmsDb = if (isBreathPhase) -41f else -19f,
            noiseFloorDb = -52f,
            snrDb = if (isBreathPhase) 4f else 24f,
            activeSpeechDurationMs = ms,
            waveformBars = bars,
            spectrumBars = spectrum,
            ghunnahDb = if (isBreathPhase) -50f else -21f,
            ghunnahBandRatio = if (isBreathPhase) 0.12f else 0.68f,
            qalqalahDetected = !isBreathPhase && step % 3 == 0,
            estimatedMaddBeats = if (isBreathPhase) 0f else ((ms / pace.msPerHaraka) % 4f + 1.8f).coerceAtMost(4.5f)
        )
    }

    fun buildSimulatedMetrics(pace: RecitationPace): TajweedAuxiliaryMetrics =
        TajweedAuxiliaryMetrics(
            maddRatio = 1.05f,
            maddTargetBeats = 2,
            maddFeedbackArabic = "المدّ موافق للمعايرة (2.1 حركة — محاكاة معاينة)",
            ghunnahAvgDb = -21f,
            ghunnahBandRatio = 0.68f,
            qalqalahBurstDetected = true,
            qalqalahPeakDb = -16f,
            diagnosticDisclaimer = "محاكاة معاينة للمتصفح — على الهاتف الفعلي يعمل الميكروفون الحقيقي 16kHz"
        )
}
