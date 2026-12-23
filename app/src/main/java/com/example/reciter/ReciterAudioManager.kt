package com.example.reciter

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.example.data.local.QuranRepository
import com.example.data.local.ReciterAudioCacheEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class ReciterPlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentReciterId: String = "husary_muallim",
    val currentSurahNumber: Int = 1,
    val currentAyahNumber: Int = 1,
    val isLoopingAyah: Boolean = false,
    val playingOfflineFile: Boolean = false,
    val errorArabic: String? = null
)

/**
 * Plays real human Quranic MP3 recordings (local offline cache first, optional HTTPS streaming),
 * downloads complete Surah audio packs into app-private storage, and imports local MP3 files via SAF.
 * ZERO TextToSpeech usage anywhere.
 */
class ReciterAudioManager(
    private val context: Context,
    private val repository: QuranRepository
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val rootDir: File by lazy {
        File(context.filesDir, "reciters").apply { mkdirs() }
    }

    private var mediaPlayer: MediaPlayer? = null

    private val _playbackState = MutableStateFlow(ReciterPlaybackState())
    val playbackState: StateFlow<ReciterPlaybackState> = _playbackState.asStateFlow()

    private fun localFileFor(reciterId: String, surahNumber: Int, ayahNumber: Int): File {
        val dir = File(rootDir, reciterId).apply { mkdirs() }
        return File(dir, "%03d%03d.mp3".format(surahNumber, ayahNumber))
    }

    suspend fun playAyah(
        reciter: ReciterProfile,
        surahNumber: Int,
        ayahNumber: Int,
        loop: Boolean = _playbackState.value.isLoopingAyah
    ) {
        stop()
        _playbackState.value = ReciterPlaybackState(
            isBuffering = true,
            currentReciterId = reciter.id,
            currentSurahNumber = surahNumber,
            currentAyahNumber = ayahNumber,
            isLoopingAyah = loop
        )

        val cached = withContext(Dispatchers.IO) {
            val direct = localFileFor(reciter.id, surahNumber, ayahNumber)
            if (direct.exists() && direct.length() > 1024L) {
                direct
            } else {
                val entry = repository.getCachedAudio(reciter.id, surahNumber, ayahNumber)
                entry?.let { File(it.localFilePath) }?.takeIf { it.exists() && it.length() > 1024L }
            }
        }

        val dataSource: String?
        val offline: Boolean

        if (cached != null) {
            dataSource = cached.absolutePath
            offline = true
        } else {
            val remote = reciter.ayahMp3Url(surahNumber, ayahNumber)
            if (remote == null) {
                _playbackState.value = _playbackState.value.copy(
                    isBuffering = false,
                    isPlaying = false,
                    errorArabic = "لا يوجد ملف MP3 محلي لهذا القارئ في هذه الآية — استورد ملفاً محلياً أو اختر قارئاً آخر."
                )
                return
            }
            dataSource = remote
            offline = false
        }

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(dataSource)
                isLooping = loop
                setOnPreparedListener { mp ->
                    mp.start()
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = true,
                        isBuffering = false,
                        playingOfflineFile = offline,
                        errorArabic = null
                    )
                }
                setOnCompletionListener {
                    if (!loop) {
                        _playbackState.value = _playbackState.value.copy(
                            isPlaying = false,
                            isBuffering = false
                        )
                    }
                }
                setOnErrorListener { _, _, _ ->
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorArabic = "تعذّر تشغيل التلاوة — حمّل السورة أوفلاين أو تحقق من الاتصال."
                    )
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (t: Throwable) {
            _playbackState.value = _playbackState.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorArabic = "خطأ في تشغيل الصوت: ${t.localizedMessage ?: ""}"
            )
        }
    }

    fun toggleLoop() {
        val next = !_playbackState.value.isLoopingAyah
        mediaPlayer?.isLooping = next
        _playbackState.value = _playbackState.value.copy(isLoopingAyah = next)
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Throwable) {
        }
        mediaPlayer = null
        _playbackState.value = _playbackState.value.copy(
            isPlaying = false,
            isBuffering = false
        )
    }

    suspend fun downloadSurahOffline(
        reciter: ReciterProfile,
        surahNumber: Int,
        ayahCount: Int,
        onProgress: (Float, String) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!reciter.supportsDirectAyahDownload) {
                error("هذا القارئ يعتمد على استيراد ملفات MP3 المحلية.")
            }
            var savedCount = 0
            for (ayah in 1..ayahCount) {
                val dest = localFileFor(reciter.id, surahNumber, ayah)
                if (dest.exists() && dest.length() > 1024L) {
                    repository.saveCachedAudio(
                        ReciterAudioCacheEntity(
                            reciterId = reciter.id,
                            surahNumber = surahNumber,
                            ayahNumber = ayah,
                            localFilePath = dest.absolutePath,
                            sizeBytes = dest.length()
                        )
                    )
                    savedCount++
                    onProgress(ayah.toFloat() / ayahCount.toFloat(), "متوفرة محلياً: آية $ayah/$ayahCount")
                    continue
                }
                val url = reciter.ayahMp3Url(surahNumber, ayah) ?: continue
                onProgress((ayah - 1).toFloat() / ayahCount.toFloat(), "جارٍ حفظ الآية $ayah من $ayahCount...")
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("تعذّر تحميل الآية $ayah (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: error("ملف صوتي فارغ للآية $ayah")
                    dest.outputStream().use { out ->
                        body.byteStream().copyTo(out)
                    }
                }
                repository.saveCachedAudio(
                    ReciterAudioCacheEntity(
                        reciterId = reciter.id,
                        surahNumber = surahNumber,
                        ayahNumber = ayah,
                        localFilePath = dest.absolutePath,
                        sizeBytes = dest.length()
                    )
                )
                savedCount++
                onProgress(ayah.toFloat() / ayahCount.toFloat(), "تم حفظ $savedCount من $ayahCount آية")
            }
            savedCount
        }
    }

    suspend fun importLocalMp3ForAyah(
        reciterId: String,
        surahNumber: Int,
        ayahNumber: Int,
        uri: Uri
    ): Result<ReciterAudioCacheEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = localFileFor(reciterId, surahNumber, ayahNumber)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("تعذّر فتح الملف الصوتي المختار.")
            val entry = ReciterAudioCacheEntity(
                reciterId = reciterId,
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
                localFilePath = dest.absolutePath,
                sizeBytes = dest.length()
            )
            repository.saveCachedAudio(entry)
            entry
        }
    }

    suspend fun deleteReciterCacheFiles(reciterId: String) = withContext(Dispatchers.IO) {
        val dir = File(rootDir, reciterId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        repository.clearReciterCache(reciterId)
    }

    fun clearError() {
        _playbackState.value = _playbackState.value.copy(errorArabic = null)
    }
}
