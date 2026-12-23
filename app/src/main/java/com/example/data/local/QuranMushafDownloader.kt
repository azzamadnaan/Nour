package com.example.data.local

import com.example.engine.ArabicPhoneticNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Downloads the complete verified Uthmani Mushaf (114 Surahs, 6,236 Ayahs) from
 * AlQuran Cloud API and stores it permanently inside local Room SQLite for 100% offline use.
 */
class QuranMushafDownloader(
    private val dao: QuranDao
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun downloadCompleteUthmaniMushaf(
        onProgress: (Float, String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.08f, "جارٍ تحميل المصحف العثماني الكامل (114 سورة / 6,236 آية)...")
            val request = Request.Builder()
                .url("https://api.alquran.cloud/v1/quran/quran-uthmani")
                .build()

            val bodyString = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("فشل تحميل المصحف (HTTP ${response.code}). تأكد من الاتصال بالإنترنت.")
                }
                response.body?.string() ?: error("استجابة فارغة من خادم المصحف.")
            }

            onProgress(0.45f, "جارٍ فهرسة النص العثماني وبناء جذور المقارنة الصوتية...")
            val root = JSONObject(bodyString)
            val data = root.getJSONObject("data")
            val surahsArray = data.getJSONArray("surahs")

            val allAyahs = mutableListOf<AyahEntity>()
            val totalSurahs = surahsArray.length()

            for (sIdx in 0 until totalSurahs) {
                val surahObj = surahsArray.getJSONObject(sIdx)
                val surahNum = surahObj.getInt("number")
                val ayahsArr = surahObj.getJSONArray("ayahs")

                for (aIdx in 0 until ayahsArr.length()) {
                    val ayahObj = ayahsArr.getJSONObject(aIdx)
                    val ayahNum = ayahObj.getInt("numberInSurah")
                    val text = ayahObj.getString("text").trim()
                    val page = ayahObj.optInt("page", 1)
                    val juz = ayahObj.optInt("juz", 1)

                    allAyahs.add(
                        AyahEntity(
                            id = surahNum * 1000 + ayahNum,
                            surahNumber = surahNum,
                            ayahNumber = ayahNum,
                            textUthmani = text,
                            textNormalized = ArabicPhoneticNormalizer.normalizeSkeleton(text),
                            page = page,
                            juz = juz
                        )
                    )
                }
                if (sIdx % 12 == 0) {
                    val prog = 0.45f + (sIdx.toFloat() / totalSurahs.toFloat()) * 0.45f
                    onProgress(prog, "فهرسة السورة ${surahNum} من 114...")
                }
            }

            onProgress(0.92f, "حفظ ${allAyahs.size} آية محلياً للعمل بدون إنترنت...")
            // Insert in chunks to stay memory-efficient and responsive
            allAyahs.chunked(500).forEach { chunk ->
                dao.insertAyahs(chunk)
            }
            for (s in 1..114) {
                dao.updateSurahOfflineFlag(s, true)
            }
            onProgress(1f, "اكتمل حفظ المصحف العثماني الكامل أوفلاين (${allAyahs.size} آية).")
            allAyahs.size
        }
    }

    suspend fun downloadSingleSurahUthmani(surahNumber: Int): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.alquran.cloud/v1/surah/$surahNumber/quran-uthmani")
                .build()

            val bodyString = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("تعذّر تحميل السورة (HTTP ${response.code}).")
                }
                response.body?.string() ?: error("استجابة فارغة.")
            }

            val data = JSONObject(bodyString).getJSONObject("data")
            val ayahsArr = data.getJSONArray("ayahs")
            val batch = mutableListOf<AyahEntity>()

            for (i in 0 until ayahsArr.length()) {
                val ayahObj = ayahsArr.getJSONObject(i)
                val ayahNum = ayahObj.getInt("numberInSurah")
                val text = ayahObj.getString("text").trim()
                batch.add(
                    AyahEntity(
                        id = surahNumber * 1000 + ayahNum,
                        surahNumber = surahNumber,
                        ayahNumber = ayahNum,
                        textUthmani = text,
                        textNormalized = ArabicPhoneticNormalizer.normalizeSkeleton(text),
                        page = ayahObj.optInt("page", 1),
                        juz = ayahObj.optInt("juz", 1)
                    )
                )
            }
            dao.insertAyahs(batch)
            dao.updateSurahOfflineFlag(surahNumber, true)
            batch.size
        }
    }
}
