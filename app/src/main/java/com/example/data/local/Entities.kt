package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "surahs")
data class SurahEntity(
    @PrimaryKey val number: Int,
    val nameArabic: String,
    val nameTransliteration: String,
    val revelationType: String, // "مكية" or "مدنية"
    val ayahCount: Int,
    val juzStart: Int,
    val pageStart: Int,
    val hasOfflineText: Boolean = false
)

@Entity(
    tableName = "ayahs",
    indices = [Index(value = ["surahNumber", "ayahNumber"], unique = true)]
)
data class AyahEntity(
    @PrimaryKey val id: Int, // surahNumber * 1000 + ayahNumber
    val surahNumber: Int,
    val ayahNumber: Int,
    val textUthmani: String,
    val textNormalized: String,
    val page: Int = 1,
    val juz: Int = 1
)

@Entity(tableName = "recitation_sessions")
data class RecitationSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahNumber: Int,
    val surahNameArabic: String,
    val ayahNumber: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val primaryAccuracyPercent: Int,
    val letterErrorsCount: Int,
    val harakatErrorsCount: Int,
    val missingCount: Int,
    val extraCount: Int,
    val confusedPairsSummary: String,
    val ghunnahAvgDb: Float,
    val qalqalahDetected: Boolean,
    val maddRatio: Float
)

@Entity(tableName = "offline_models")
data class OfflineModelEntity(
    @PrimaryKey val modelId: String,
    val displayName: String,
    val family: String, // "ASR", "ALIGNMENT", "VAD", "DENOISE"
    val targetFormat: String, // "GGML/Q5", "ONNX/INT8", "ONNX/FP16"
    val expectedSizeMb: Int,
    val localFilePath: String? = null,
    val actualSizeBytes: Long = 0L,
    val sha256Prefix: String? = null,
    val status: String = STATUS_NOT_INSTALLED,
    val repoReference: String,
    val descriptionArabic: String
) {
    companion object {
        const val STATUS_NOT_INSTALLED = "NOT_INSTALLED"
        const val STATUS_READY = "READY"
        const val STATUS_DOWNLOADING = "DOWNLOADING"
        const val STATUS_ERROR = "ERROR"
    }
}

@Entity(
    tableName = "reciter_audio_cache",
    primaryKeys = ["reciterId", "surahNumber", "ayahNumber"]
)
data class ReciterAudioCacheEntity(
    val reciterId: String,
    val surahNumber: Int,
    val ayahNumber: Int,
    val localFilePath: String,
    val sizeBytes: Long,
    val cachedAt: Long = System.currentTimeMillis()
)
