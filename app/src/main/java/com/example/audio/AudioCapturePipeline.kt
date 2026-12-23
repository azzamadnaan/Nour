package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import com.example.engine.TajweedAuxiliaryMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AudioTelemetryState(
    val isCapturing: Boolean = false,
    val sampleRateHz: Int = 16_000,
    val hardwareNoiseSuppressorActive: Boolean = false,
    val vadState: VadState = VadState.SILENCE,
    val isSpeechActive: Boolean = false,
    val rmsDb: Float = -90f,
    val noiseFloorDb: Float = -50f,
    val snrDb: Float = 0f,
    val activeSpeechDurationMs: Long = 0L,
    val waveformBars: List<Float> = List(44) { 0.04f },
    val spectrumBars: List<Float> = List(16) { 0.05f },
    val ghunnahDb: Float = -60f,
    val ghunnahBandRatio: Float = 0f,
    val qalqalahDetected: Boolean = false,
    val estimatedMaddBeats: Float = 0f,
    val lastErrorArabic: String? = null
)

/**
 * Dedicated background-thread 16kHz Mono PCM capture pipeline:
 *  AudioRecord -> Hardware NoiseSuppressor (if supported) -> Sliding Ring Buffer
 *  -> Pure-Kotlin HPF + Noise Gate -> Multi-feature VAD -> Radix-2 FFT Tajweed DSP Analyzer.
 * Keeps UI thread at 60fps with throttled telemetry StateFlow updates.
 */
class AudioCapturePipeline {

    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_SAMPLES = 512 // 32ms per frame @ 16kHz
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var hwNoiseSuppressor: NoiseSuppressor? = null

    val ringBuffer = PcmRingBuffer(SAMPLE_RATE * 12)
    private val dspSuppressor = NoiseSuppressorDsp(SAMPLE_RATE)
    private val vad = VoiceActivityDetector(SAMPLE_RATE)
    private val tajweedAnalyzer = TajweedDspAnalyzer(SAMPLE_RATE)

    private val _telemetry = MutableStateFlow(AudioTelemetryState())
    val telemetry: StateFlow<AudioTelemetryState> = _telemetry.asStateFlow()

    @Volatile
    var currentPace: RecitationPace = RecitationPace.TADWIR

    @SuppressLint("MissingPermission")
    fun startCapture(onSpeechStopped: ((activeDurationMs: Long, dspMetrics: TajweedAuxiliaryMetrics) -> Unit)? = null) {
        if (captureJob?.isActive == true) return

        val minBufBytes = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 4)

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBufBytes * 2
            )
        } catch (t: Throwable) {
            _telemetry.value = _telemetry.value.copy(
                isCapturing = false,
                lastErrorArabic = "تعذّر تهيئة الميكروفون (16kHz PCM): ${t.localizedMessage ?: ""}"
            )
            return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            _telemetry.value = _telemetry.value.copy(
                isCapturing = false,
                lastErrorArabic = "لم يُهيّأ الميكروفون. تحقق من منح صلاحية التسجيل الصوتي."
            )
            return
        }

        var nsActive = false
        if (NoiseSuppressor.isAvailable()) {
            try {
                hwNoiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = true
                    nsActive = enabled
                }
            } catch (_: Throwable) {
                nsActive = false
            }
        }

        ringBuffer.clear()
        dspSuppressor.reset()
        vad.reset()
        tajweedAnalyzer.reset()
        audioRecord = record

        try {
            record.startRecording()
        } catch (t: Throwable) {
            stopCapture()
            _telemetry.value = _telemetry.value.copy(
                isCapturing = false,
                lastErrorArabic = "تعذّر بدء التقاط الصوت: ${t.localizedMessage ?: ""}"
            )
            return
        }

        _telemetry.value = AudioTelemetryState(
            isCapturing = true,
            hardwareNoiseSuppressorActive = nsActive
        )

        captureJob = scope.launch {
            val shortBuf = ShortArray(FRAME_SAMPLES)
            val floatBuf = FloatArray(FRAME_SAMPLES)
            var frameCount = 0

            while (isActive) {
                val read = record.read(shortBuf, 0, FRAME_SAMPLES)
                if (read <= 0) continue

                for (i in 0 until read) {
                    floatBuf[i] = shortBuf[i] / 32768f
                }

                val slice = if (read == FRAME_SAMPLES) floatBuf else floatBuf.copyOf(read)
                val cleaned = dspSuppressor.process(slice)
                ringBuffer.write(cleaned)

                val vadResult = vad.analyzeFrame(cleaned)
                val spectral = tajweedAnalyzer.analyzeFrame(
                    samples = ringBuffer.readLatest(1024),
                    isSpeechActive = vadResult.isSpeechActive,
                    pace = currentPace
                )

                frameCount++
                // Throttle UI telemetry updates to ~15-20Hz for buttery 60fps UI
                if (frameCount % 2 == 0) {
                    val waveform = VoiceActivityDetector.computeWaveformEnvelope(
                        ringBuffer.readLatest(SAMPLE_RATE / 2),
                        44
                    ).toList()
                    _telemetry.value = AudioTelemetryState(
                        isCapturing = true,
                        sampleRateHz = SAMPLE_RATE,
                        hardwareNoiseSuppressorActive = nsActive,
                        vadState = vadResult.state,
                        isSpeechActive = vadResult.isSpeechActive,
                        rmsDb = vadResult.rmsDb,
                        noiseFloorDb = vadResult.noiseFloorDb,
                        snrDb = vadResult.snrDb,
                        activeSpeechDurationMs = vadResult.activeSpeechDurationMs,
                        waveformBars = waveform,
                        spectrumBars = spectral.spectrumBars,
                        ghunnahDb = spectral.ghunnahEnergyDb,
                        ghunnahBandRatio = spectral.ghunnahBandRatio,
                        qalqalahDetected = spectral.qalqalahBurstDetected,
                        estimatedMaddBeats = spectral.estimatedMaddBeats,
                        lastErrorArabic = null
                    )
                }
            }

            onSpeechStopped?.invoke(
                _telemetry.value.activeSpeechDurationMs,
                tajweedAnalyzer.buildSessionMetrics(pace = currentPace)
            )
        }
    }

    fun getCurrentAuxiliaryMetrics(targetMaddBeats: Int = 2): TajweedAuxiliaryMetrics {
        return tajweedAnalyzer.buildSessionMetrics(targetMaddBeats, currentPace)
    }

    fun stopCapture(): Pair<Long, TajweedAuxiliaryMetrics> {
        val duration = _telemetry.value.activeSpeechDurationMs
        val metrics = tajweedAnalyzer.buildSessionMetrics(pace = currentPace)
        captureJob?.cancel()
        captureJob = null
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null
        try {
            hwNoiseSuppressor?.release()
        } catch (_: Throwable) {
        }
        hwNoiseSuppressor = null
        _telemetry.value = _telemetry.value.copy(
            isCapturing = false,
            vadState = VadState.SILENCE,
            isSpeechActive = false
        )
        return duration to metrics
    }
}
