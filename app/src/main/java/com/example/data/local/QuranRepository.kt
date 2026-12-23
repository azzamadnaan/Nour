package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.engine.LocalQuranModelManager
import com.example.engine.TarteelModelCatalog
import com.example.engine.TarteelModelDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class QuranRepository(
    context: Context,
    private val dao: QuranDao
) {
    private val mushafDownloader = QuranMushafDownloader(dao)
    val modelManager = LocalQuranModelManager(context)
    val tarteelDownloader = TarteelModelDownloader(context)

    val allSurahs: Flow<List<SurahEntity>> = dao.observeAllSurahs()
    val totalAyahCount: Flow<Int> = dao.observeTotalAyahCount()
    val recentSessions: Flow<List<RecitationSessionEntity>> = dao.observeRecentSessions()
    val offlineModels: Flow<List<OfflineModelEntity>> = dao.observeOfflineModels()
    val totalCachedAudioBytes: Flow<Long?> = dao.observeTotalCachedBytes()

    fun observeAyahs(surahNumber: Int): Flow<List<AyahEntity>> = dao.observeAyahsBySurah(surahNumber)

    fun observeCachedAudioForSurah(reciterId: String, surahNumber: Int): Flow<List<ReciterAudioCacheEntity>> =
        dao.observeCachedAudioForSurah(reciterId, surahNumber)

    fun observeCachedCountByReciter(reciterId: String): Flow<Int> =
        dao.observeCachedCountByReciter(reciterId)

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (dao.getSurahCount() < 114) {
            dao.insertSurahs(QuranSeedData.allSurahs())
        }
        if (dao.getTotalAyahCount() == 0) {
            dao.insertAyahs(QuranSeedData.bundledAyahs())
        }
        if (dao.getModelCount() == 0) {
            dao.insertModels(QuranSeedData.defaultOfflineModels())
        }
    }

    suspend fun getAyahsOnce(surahNumber: Int): List<AyahEntity> = withContext(Dispatchers.IO) {
        dao.getAyahsBySurah(surahNumber)
    }

    suspend fun getAllAyahsOnce(): List<AyahEntity> = withContext(Dispatchers.IO) {
        dao.getAllAyahsOnce()
    }

    suspend fun getSurah(surahNumber: Int): SurahEntity? = withContext(Dispatchers.IO) {
        dao.getSurahByNumber(surahNumber)
    }

    suspend fun downloadFullMushaf(onProgress: (Float, String) -> Unit): Result<Int> {
        return mushafDownloader.downloadCompleteUthmaniMushaf(onProgress)
    }

    suspend fun downloadSurahText(surahNumber: Int): Result<Int> {
        return mushafDownloader.downloadSingleSurahUthmani(surahNumber)
    }

    suspend fun recordSession(session: RecitationSessionEntity) = withContext(Dispatchers.IO) {
        dao.insertSession(session)
    }

    suspend fun clearSessions() = withContext(Dispatchers.IO) {
        dao.clearSessions()
    }

    suspend fun importOfflineModel(
        model: OfflineModelEntity,
        uri: Uri,
        onProgress: (Float) -> Unit
    ): Result<OfflineModelEntity> {
        val result = modelManager.importModelFromUri(model.modelId, uri, onProgress)
        return result.map { info ->
            val updated = model.copy(
                localFilePath = info.filePath,
                actualSizeBytes = info.sizeBytes,
                sha256Prefix = info.sha256Prefix,
                status = OfflineModelEntity.STATUS_READY
            )
            dao.upsertModel(updated)
            updated
        }
    }

    suspend fun downloadTarteelModelFromHuggingFace(
        model: OfflineModelEntity,
        onProgress: (Float, String) -> Unit
    ): Result<OfflineModelEntity> {
        val source = TarteelModelCatalog.DIRECT_SOURCES[model.modelId]
            ?: return Result.failure(IllegalArgumentException("لا يوجد رابط تنزيل مباشر لهذا النموذج — استخدم الاستيراد المحلي."))
        val result = tarteelDownloader.downloadFile(
            modelId = model.modelId,
            url = source.directUrl,
            fileName = source.fileName,
            onProgress = onProgress
        )
        return result.map { info ->
            val updated = model.copy(
                localFilePath = info.filePath,
                actualSizeBytes = info.sizeBytes,
                sha256Prefix = info.sha256Prefix,
                status = OfflineModelEntity.STATUS_READY
            )
            dao.upsertModel(updated)
            updated
        }
    }

    suspend fun removeOfflineModel(model: OfflineModelEntity) = withContext(Dispatchers.IO) {
        modelManager.deleteModelFile(model.localFilePath)
        dao.upsertModel(
            model.copy(
                localFilePath = null,
                actualSizeBytes = 0L,
                sha256Prefix = null,
                status = OfflineModelEntity.STATUS_NOT_INSTALLED
            )
        )
    }

    suspend fun saveCachedAudio(entry: ReciterAudioCacheEntity) = withContext(Dispatchers.IO) {
        dao.insertCachedAudio(entry)
    }

    suspend fun getCachedAudio(reciterId: String, surahNumber: Int, ayahNumber: Int): ReciterAudioCacheEntity? =
        withContext(Dispatchers.IO) {
            dao.getCachedAudio(reciterId, surahNumber, ayahNumber)
        }

    suspend fun clearReciterCache(reciterId: String) = withContext(Dispatchers.IO) {
        dao.deleteCachedAudioForReciter(reciterId)
    }
}
