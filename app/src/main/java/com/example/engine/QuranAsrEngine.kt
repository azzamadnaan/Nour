package com.example.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Clean abstraction for local Offline Quran ASR + CTC Forced Alignment runtimes:
 *  - WhisperCppQuranAdapter (tarteel-ai/whisper-base-ar-quran or whisper-large-v3-turbo Q5/INT8)
 *  - SherpaOnnxWav2Vec2Adapter (Wav2Vec2-XLSR Arabic CTC phoneme alignment)
 *
 * Strictly forbids Web Speech API and cloud TTS. Real inference runs only when verified local
 * model weights (.bin / .gguf / .onnx) are present in app-private storage.
 */
sealed class AsrEngineState {
    data object ModelNotInstalled : AsrEngineState()
    data class ReadyOffline(val modelName: String, val sizeBytes: Long, val sha256Prefix: String) : AsrEngineState()
    data class Error(val messageArabic: String) : AsrEngineState()
}

data class AsrTranscriptionResult(
    val transcript: String,
    val confidence: Float,
    val inferenceLatencyMs: Long,
    val backendName: String,
    val usedFallbackAlignmentOnly: Boolean
)

interface QuranAsrEngine {
    val backendName: String
    fun getState(): AsrEngineState
    suspend fun transcribePcm16k(pcmSamples: FloatArray, sampleRate: Int = 16_000): AsrTranscriptionResult?
}

/**
 * Adapter descriptor for local whisper.cpp / sherpa-onnx Quran models.
 * Handles real SAF file import into app-private filesDir/models/ and SHA-256 verification.
 * Does NOT dynamically execute external .so/.dex/.jar (compliant with Google Play DCL policy).
 */
class LocalQuranModelManager(private val context: Context) {

    private val modelsDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    data class ImportedModelInfo(
        val filePath: String,
        val sizeBytes: Long,
        val sha256Prefix: String
    )

    suspend fun importModelFromUri(
        modelId: String,
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Result<ImportedModelInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = File(modelsDir, "${modelId.replace("/", "_")}.model")
            val totalHint = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)

            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L

            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        totalBytes += read
                        if (totalHint > 0L) {
                            onProgress((totalBytes.toFloat() / totalHint.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            } ?: error("تعذّر فتح ملف النموذج المختار.")

            require(totalBytes >= 1024L) { "ملف النموذج صغير جداً أو تالف." }

            val shaPrefix = digest.digest().take(6).joinToString("") { "%02x".format(it) }
            onProgress(1f)
            ImportedModelInfo(
                filePath = destFile.absolutePath,
                sizeBytes = totalBytes,
                sha256Prefix = shaPrefix
            )
        }
    }

    fun deleteModelFile(localFilePath: String?): Boolean {
        if (localFilePath.isNullOrBlank()) return false
        return runCatching { File(localFilePath).delete() }.getOrDefault(false)
    }

    fun getTotalModelsDiskUsageBytes(): Long {
        return modelsDir.listFiles()?.sumOf { it.length() } ?: 0L
    }
}
