package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranDao {
    @Query("SELECT * FROM surahs ORDER BY number ASC")
    fun observeAllSurahs(): Flow<List<SurahEntity>>

    @Query("SELECT COUNT(*) FROM surahs")
    suspend fun getSurahCount(): Int

    @Query("SELECT * FROM surahs WHERE number = :surahNumber LIMIT 1")
    suspend fun getSurahByNumber(surahNumber: Int): SurahEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSurahs(surahs: List<SurahEntity>)

    @Query("UPDATE surahs SET hasOfflineText = :hasText WHERE number = :surahNumber")
    suspend fun updateSurahOfflineFlag(surahNumber: Int, hasText: Boolean)

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun observeAyahsBySurah(surahNumber: Int): Flow<List<AyahEntity>>

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    suspend fun getAyahsBySurah(surahNumber: Int): List<AyahEntity>

    @Query("SELECT COUNT(*) FROM ayahs")
    fun observeTotalAyahCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM ayahs")
    suspend fun getTotalAyahCount(): Int

    @Query("SELECT * FROM ayahs WHERE textNormalized LIKE '%' || :query || '%' LIMIT 25")
    suspend fun searchAyahsNormalized(query: String): List<AyahEntity>

    @Query("SELECT * FROM ayahs")
    suspend fun getAllAyahsOnce(): List<AyahEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAyahs(ayahs: List<AyahEntity>)

    @Query("SELECT * FROM recitation_sessions ORDER BY timestamp DESC LIMIT 100")
    fun observeRecentSessions(): Flow<List<RecitationSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: RecitationSessionEntity)

    @Query("DELETE FROM recitation_sessions")
    suspend fun clearSessions()

    @Query("SELECT * FROM offline_models ORDER BY family ASC, expectedSizeMb ASC")
    fun observeOfflineModels(): Flow<List<OfflineModelEntity>>

    @Query("SELECT COUNT(*) FROM offline_models")
    suspend fun getModelCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModels(models: List<OfflineModelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModel(model: OfflineModelEntity)

    @Query("SELECT * FROM reciter_audio_cache WHERE reciterId = :reciterId AND surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun observeCachedAudioForSurah(reciterId: String, surahNumber: Int): Flow<List<ReciterAudioCacheEntity>>

    @Query("SELECT * FROM reciter_audio_cache WHERE reciterId = :reciterId AND surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getCachedAudio(reciterId: String, surahNumber: Int, ayahNumber: Int): ReciterAudioCacheEntity?

    @Query("SELECT COUNT(*) FROM reciter_audio_cache WHERE reciterId = :reciterId")
    fun observeCachedCountByReciter(reciterId: String): Flow<Int>

    @Query("SELECT SUM(sizeBytes) FROM reciter_audio_cache")
    fun observeTotalCachedBytes(): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCachedAudio(entry: ReciterAudioCacheEntity)

    @Query("DELETE FROM reciter_audio_cache WHERE reciterId = :reciterId")
    suspend fun deleteCachedAudioForReciter(reciterId: String)
}
