package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioCapturePipeline
import com.example.audio.AudioTelemetryState
import com.example.audio.PreviewRecitationSimulator
import com.example.audio.RecitationPace
import com.example.audio.SimulationScenario
import com.example.data.local.AyahEntity
import com.example.data.local.OfflineModelEntity
import com.example.data.local.QuranRepository
import com.example.data.local.RecitationSessionEntity
import com.example.data.local.SurahEntity
import com.example.engine.AlignmentResult
import com.example.engine.ArabicPhoneticNormalizer
import com.example.engine.ForcedAlignerEngine
import com.example.engine.LetterIrabDetail
import com.example.engine.TajweedAuxiliaryMetrics
import com.example.reciter.ReciterAudioManager
import com.example.reciter.ReciterCatalog
import com.example.reciter.ReciterPlaybackState
import com.example.reciter.ReciterProfile
import com.example.ui.theme.AppLauncherIconOption
import com.example.ui.theme.AppearancePreferencesManager
import com.example.ui.theme.AppearanceSettings
import com.example.ui.theme.MosqueBackdrop
import com.example.ui.theme.NoorThemePreset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainDestination(val labelArabic: String) {
    STUDIO("التسميع"),
    LIBRARY("السور"),
    PACKS("الشيوخ"),
    THEMES("المظهر")
}

data class DownloadProgressState(
    val active: Boolean = false,
    val progress: Float = 0f,
    val messageArabic: String = "",
    val targetId: String? = null
)

data class InspectedWordState(
    val rawWord: String,
    val wordIndex: Int,
    val letters: List<LetterIrabDetail>,
    val errorNoteArabic: String? = null
)

data class StudioUiState(
    val selectedSurahNumber: Int = 1,
    val selectedAyahNumber: Int = 1,
    val selectedReciterId: String = "husary_muallim",
    val pace: RecitationPace = RecitationPace.TADWIR,
    val rollingCursorWordIndex: Int = 0,
    val lastAlignment: AlignmentResult? = null,
    val lastAuxiliaryTajweed: TajweedAuxiliaryMetrics = TajweedAuxiliaryMetrics(),
    val statusBannerArabic: String? = null,
    val isErrorBanner: Boolean = false,
    val showMushafText: Boolean = true,
    val inspectedWord: InspectedWordState? = null,
    val testTranscriptInput: String = "",
    val isSimulationMode: Boolean = true,
    val isSimulatingStream: Boolean = false,
    val activeScenarioTitle: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MuqriViewModel(
    private val repository: QuranRepository,
    val audioPipeline: AudioCapturePipeline,
    val reciterAudioManager: ReciterAudioManager,
    private val appearancePrefs: AppearancePreferencesManager
) : ViewModel() {

    private val _studioState = MutableStateFlow(StudioUiState())
    val studioState: StateFlow<StudioUiState> = _studioState.asStateFlow()

    private val _appearance = MutableStateFlow(appearancePrefs.load())
    val appearance: StateFlow<AppearanceSettings> = _appearance.asStateFlow()

    private val _simulatedTelemetry = MutableStateFlow(AudioTelemetryState())
    val simulatedTelemetry: StateFlow<AudioTelemetryState> = _simulatedTelemetry.asStateFlow()

    private val _mushafDownload = MutableStateFlow(DownloadProgressState())
    val mushafDownload: StateFlow<DownloadProgressState> = _mushafDownload.asStateFlow()

    private val _audioDownload = MutableStateFlow(DownloadProgressState())
    val audioDownload: StateFlow<DownloadProgressState> = _audioDownload.asStateFlow()

    private val _modelImport = MutableStateFlow(DownloadProgressState())
    val modelImport: StateFlow<DownloadProgressState> = _modelImport.asStateFlow()

    private val _selectedSurahFlow = MutableStateFlow(1)
    private var simulationJob: Job? = null

    val allSurahs: StateFlow<List<SurahEntity>> = repository.allSurahs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalAyahCount: StateFlow<Int> = repository.totalAyahCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val currentSurahAyahs: StateFlow<List<AyahEntity>> = _selectedSurahFlow
        .flatMapLatest { surahNum -> repository.observeAyahs(surahNum) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentSessions: StateFlow<List<RecitationSessionEntity>> = repository.recentSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val offlineModels: StateFlow<List<OfflineModelEntity>> = repository.offlineModels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalCachedAudioBytes: StateFlow<Long> = repository.totalCachedAudioBytes
        .combine(_selectedSurahFlow) { bytes, _ -> bytes ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    val audioTelemetry: StateFlow<AudioTelemetryState> = combine(
        _studioState,
        audioPipeline.telemetry,
        _simulatedTelemetry
    ) { st, real, sim ->
        if (st.isSimulationMode) sim else real
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AudioTelemetryState())

    val reciterPlayback: StateFlow<ReciterPlaybackState> = reciterAudioManager.playbackState

    val currentSurahCachedAyahNumbers: StateFlow<Set<Int>> = combine(
        _studioState,
        _selectedSurahFlow
    ) { st, sNum -> st.selectedReciterId to sNum }
        .flatMapLatest { (recId, sNum) -> repository.observeCachedAudioForSurah(recId, sNum) }
        .combine(_selectedSurahFlow) { list, _ -> list.map { it.ayahNumber }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    // --- Appearance / Themes / Mosque Backdrop / External Launcher Icons ---

    fun applyThemePreset(preset: NoorThemePreset) {
        val next = _appearance.value.copy(
            themePreset = preset,
            backdrop = preset.defaultBackdrop,
            veilOpacity = preset.defaultVeilOpacity,
            useWhiteVeil = preset.defaultWhiteVeil,
            whiteInkOverMosque = preset.isDarkPalette
        )
        _appearance.value = next
        appearancePrefs.save(next)
    }

    fun selectBackdrop(backdrop: MosqueBackdrop) {
        val next = _appearance.value.copy(backdrop = backdrop)
        _appearance.value = next
        appearancePrefs.save(next)
    }

    fun setVeilOpacity(opacity: Float) {
        val next = _appearance.value.copy(veilOpacity = opacity.coerceIn(0.25f, 0.94f))
        _appearance.value = next
        appearancePrefs.save(next)
    }

    fun setUseWhiteVeil(whiteVeil: Boolean) {
        val next = _appearance.value.copy(
            useWhiteVeil = whiteVeil,
            whiteInkOverMosque = !whiteVeil
        )
        _appearance.value = next
        appearancePrefs.save(next)
    }

    fun toggleDarkVeilQuick() {
        val cur = _appearance.value
        val target = if (cur.themePreset.isDarkPalette) {
            NoorThemePreset.FROSTED_WHITE_MOSQUE
        } else {
            NoorThemePreset.NIGHT_MINARET
        }
        applyThemePreset(target)
    }

    fun setStrictHarakatMode(enabled: Boolean) {
        val next = _appearance.value.copy(strictHarakatMode = enabled)
        _appearance.value = next
        appearancePrefs.save(next)
    }

    fun setRepeatTarget(count: Int) {
        val next = _appearance.value.copy(repeatTarget = count.coerceIn(1, 10))
        _appearance.value = next
        appearancePrefs.save(next)
    }

    fun importCustomMosquePhoto(uri: Uri) {
        viewModelScope.launch {
            val res = appearancePrefs.saveCustomBackdropFromUri(uri)
            res.onSuccess { path ->
                val next = _appearance.value.copy(
                    customPhotoPath = path,
                    backdrop = MosqueBackdrop.CUSTOM_PHOTO
                )
                _appearance.value = next
                appearancePrefs.save(next)
                _studioState.value = _studioState.value.copy(
                    statusBannerArabic = "تم تعيين صورتك خلفيةً للتطبيق بنجاح مع غطاء التباين الشفاف.",
                    isErrorBanner = false
                )
            }.onFailure { err ->
                _studioState.value = _studioState.value.copy(
                    statusBannerArabic = err.localizedMessage ?: "تعذّر حفظ الصورة المختارة.",
                    isErrorBanner = true
                )
            }
        }
    }

    fun switchExternalLauncherIcon(option: AppLauncherIconOption) {
        val res = appearancePrefs.applyExternalLauncherIcon(option)
        res.onSuccess {
            _appearance.value = _appearance.value.copy(activeIcon = option)
            _studioState.value = _studioState.value.copy(
                statusBannerArabic = "تم تغيير أيقونة التطبيق الخارجية إلى «${option.labelArabic}» (قد يستغرق المشغّل بضع ثوانٍ للتحديث).",
                isErrorBanner = false
            )
        }.onFailure { err ->
            _studioState.value = _studioState.value.copy(
                statusBannerArabic = "تعذّر تبديل الأيقونة: ${err.localizedMessage ?: ""}",
                isErrorBanner = true
            )
        }
    }

    // --- Navigation & Ayah Controls ---

    fun selectSurah(surahNumber: Int, targetAyah: Int = 1) {
        stopSimulation()
        _selectedSurahFlow.value = surahNumber
        reciterAudioManager.stop()
        _studioState.value = _studioState.value.copy(
            selectedSurahNumber = surahNumber,
            selectedAyahNumber = targetAyah,
            rollingCursorWordIndex = 0,
            lastAlignment = null,
            inspectedWord = null,
            testTranscriptInput = "",
            statusBannerArabic = null
        )
        viewModelScope.launch {
            val local = repository.getAyahsOnce(surahNumber)
            if (local.isEmpty()) {
                _studioState.value = _studioState.value.copy(
                    statusBannerArabic = "نص هذه السورة غير محفوظ أوفلاين بعد — اضغط «تحميل السورة» أو حمّل المصحف الكامل.",
                    isErrorBanner = false
                )
            }
        }
    }

    fun selectAyah(ayahNumber: Int) {
        stopSimulation()
        reciterAudioManager.stop()
        _studioState.value = _studioState.value.copy(
            selectedAyahNumber = ayahNumber,
            rollingCursorWordIndex = 0,
            lastAlignment = null,
            inspectedWord = null,
            testTranscriptInput = ""
        )
    }

    fun stepAyah(delta: Int, maxAyah: Int) {
        val current = _studioState.value.selectedAyahNumber
        val next = (current + delta).coerceIn(1, maxAyah.coerceAtLeast(1))
        if (next != current) selectAyah(next)
    }

    fun selectReciter(reciterId: String) {
        _studioState.value = _studioState.value.copy(selectedReciterId = reciterId)
    }

    fun setPace(pace: RecitationPace) {
        audioPipeline.currentPace = pace
        _studioState.value = _studioState.value.copy(pace = pace)
    }

    fun toggleMushafVisibility() {
        _studioState.value = _studioState.value.copy(showMushafText = !_studioState.value.showMushafText)
    }

    fun updateTestTranscript(text: String) {
        _studioState.value = _studioState.value.copy(testTranscriptInput = text)
        val currentAyah = currentSurahAyahs.value.firstOrNull { it.ayahNumber == _studioState.value.selectedAyahNumber }
        if (currentAyah != null && text.isNotBlank()) {
            val fastCursor = ForcedAlignerEngine.computeResponsiveCursor(currentAyah.textUthmani, text)
            val liveResult = ForcedAlignerEngine.alignAyah(
                expectedUthmaniText = currentAyah.textUthmani,
                recitedText = text,
                isSpeechActive = true,
                previousCursorIndex = _studioState.value.rollingCursorWordIndex,
                currentSurahNumber = currentAyah.surahNumber,
                currentAyahNumber = currentAyah.ayahNumber,
                auxiliaryTajweed = _studioState.value.lastAuxiliaryTajweed
            )
            _studioState.value = _studioState.value.copy(
                rollingCursorWordIndex = fastCursor,
                lastAlignment = liveResult,
                isErrorBanner = false
            )
        } else if (text.isBlank()) {
            _studioState.value = _studioState.value.copy(
                rollingCursorWordIndex = 0,
                lastAlignment = null
            )
        }
    }

    fun inspectWord(rawWord: String, wordIndex: Int, errorNote: String? = null) {
        if (rawWord.isBlank()) {
            _studioState.value = _studioState.value.copy(inspectedWord = null)
            return
        }
        val breakdown = ArabicPhoneticNormalizer.getWordIrabBreakdown(rawWord)
        _studioState.value = _studioState.value.copy(
            inspectedWord = InspectedWordState(
                rawWord = rawWord,
                wordIndex = wordIndex,
                letters = breakdown,
                errorNoteArabic = errorNote
            )
        )
    }

    fun dismissInspectedWord() {
        _studioState.value = _studioState.value.copy(inspectedWord = null)
    }

    fun dismissBanner() {
        _studioState.value = _studioState.value.copy(statusBannerArabic = null, isErrorBanner = false)
    }

    // --- Real Hardware Mic vs Emulator-Safe Preview Simulator ---

    fun setSimulationMode(enabled: Boolean) {
        if (enabled) {
            audioPipeline.stopCapture()
        } else {
            stopSimulation()
        }
        _studioState.value = _studioState.value.copy(
            isSimulationMode = enabled,
            statusBannerArabic = if (enabled) {
                "وضع محاكاة المعاينة نشط — جرّب جميع السيناريوهات الصوتية مباشرة في المحاكي."
            } else {
                "وضع الميكروفون الحقيقي (16kHz PCM) — مثالي بعد بناء APK وتثبيته على هاتفك."
            },
            isErrorBanner = false
        )
    }

    fun startMicrophoneCapture() {
        reciterAudioManager.stop()
        if (_studioState.value.isSimulationMode) {
            // Stream live simulated reading of current ayah!
            val current = currentSurahAyahs.value.firstOrNull { it.ayahNumber == _studioState.value.selectedAyahNumber }
            val text = current?.textUthmani ?: "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"
            runSimulatedRecitationStream(
                title = "محاكاة تلاوة كاملة للآية الحالية",
                transcript = text,
                isSilence = false
            )
            return
        }
        audioPipeline.currentPace = _studioState.value.pace
        audioPipeline.startCapture()
        _studioState.value = _studioState.value.copy(
            statusBannerArabic = "الميكروفون الحقيقي نشط (16kHz PCM) — في المحاكي السحابي يمكنك التبديل لوضع محاكاة المعاينة.",
            isErrorBanner = false
        )
    }

    fun stopMicrophoneCapture() {
        if (_studioState.value.isSimulationMode) {
            stopSimulation()
            return
        }
        val (durationMs, dspMetrics) = audioPipeline.stopCapture()
        val msg = if (durationMs < 250L) {
            "لم يُرصد صوت تلاوة فعلي — إذا كنت على محاكي الهاتف ففعّل «وضع محاكاة المعاينة»."
        } else {
            "تم التقاط ${durationMs}ms صوتاً وتحليل الغنة والقلقلة والمدود محلياً."
        }
        _studioState.value = _studioState.value.copy(
            lastAuxiliaryTajweed = dspMetrics,
            statusBannerArabic = msg,
            isErrorBanner = false
        )
    }

    fun runScenario(scenario: SimulationScenario) {
        viewModelScope.launch {
            if (_studioState.value.selectedSurahNumber != scenario.targetSurah ||
                _studioState.value.selectedAyahNumber != scenario.targetAyah
            ) {
                selectSurah(scenario.targetSurah, scenario.targetAyah)
                delay(80)
            }
            _studioState.value = _studioState.value.copy(
                isSimulationMode = true,
                testTranscriptInput = scenario.spokenTranscript
            )
            runSimulatedRecitationStream(
                title = scenario.titleArabic,
                transcript = scenario.spokenTranscript,
                isSilence = scenario.isSilenceScenario
            )
        }
    }

    private fun runSimulatedRecitationStream(
        title: String,
        transcript: String,
        isSilence: Boolean
    ) {
        stopSimulation()
        simulationJob = viewModelScope.launch {
            _studioState.value = _studioState.value.copy(
                isSimulatingStream = true,
                activeScenarioTitle = title,
                statusBannerArabic = "جارٍ التشغيل في محاكي المعاينة: $title",
                isErrorBanner = false
            )

            if (isSilence) {
                for (step in 1..6) {
                    _simulatedTelemetry.value = PreviewRecitationSimulator.generateSimulatedTelemetry(
                        step = step,
                        active = true,
                        isBreathPhase = step % 2 == 0,
                        pace = _studioState.value.pace
                    )
                    delay(140)
                }
                _simulatedTelemetry.value = PreviewRecitationSimulator.generateSimulatedTelemetry(0, false, false, _studioState.value.pace)
                _studioState.value = _studioState.value.copy(isSimulatingStream = false)
                evaluateTranscript("", simulateSilence = true)
                return@launch
            }

            val words = ArabicPhoneticNormalizer.splitWords(transcript)
            val cumulative = StringBuilder()
            var step = 1
            for (word in words) {
                if (cumulative.isNotEmpty()) cumulative.append(" ")
                cumulative.append(word)
                _simulatedTelemetry.value = PreviewRecitationSimulator.generateSimulatedTelemetry(
                    step = step++,
                    active = true,
                    isBreathPhase = false,
                    pace = _studioState.value.pace
                )
                evaluateTranscriptInternal(
                    recitedText = cumulative.toString(),
                    simulateSilence = false,
                    saveToHistory = (step - 1 == words.size),
                    auxMetrics = PreviewRecitationSimulator.buildSimulatedMetrics(_studioState.value.pace)
                )
                delay(240)
            }
            _simulatedTelemetry.value = PreviewRecitationSimulator.generateSimulatedTelemetry(0, false, false, _studioState.value.pace)
            _studioState.value = _studioState.value.copy(
                isSimulatingStream = false,
                lastAuxiliaryTajweed = PreviewRecitationSimulator.buildSimulatedMetrics(_studioState.value.pace)
            )
        }
    }

    fun stopSimulation() {
        simulationJob?.cancel()
        simulationJob = null
        _simulatedTelemetry.value = PreviewRecitationSimulator.generateSimulatedTelemetry(
            step = 0,
            active = false,
            isBreathPhase = false,
            pace = _studioState.value.pace
        )
        _studioState.value = _studioState.value.copy(isSimulatingStream = false)
    }

    fun evaluateTranscript(
        recitedText: String,
        simulateSilence: Boolean = false
    ) {
        val liveMetrics = audioPipeline.getCurrentAuxiliaryMetrics()
        val effective = if (_studioState.value.isSimulationMode) {
            PreviewRecitationSimulator.buildSimulatedMetrics(_studioState.value.pace)
        } else if (liveMetrics.ghunnahAvgDb > -59f) {
            liveMetrics
        } else {
            _studioState.value.lastAuxiliaryTajweed
        }
        viewModelScope.launch {
            evaluateTranscriptInternal(
                recitedText = recitedText,
                simulateSilence = simulateSilence,
                saveToHistory = !simulateSilence,
                auxMetrics = effective
            )
        }
    }

    private suspend fun evaluateTranscriptInternal(
        recitedText: String,
        simulateSilence: Boolean,
        saveToHistory: Boolean,
        auxMetrics: TajweedAuxiliaryMetrics
    ) {
        val currentAyah = currentSurahAyahs.value.firstOrNull { it.ayahNumber == _studioState.value.selectedAyahNumber }
            ?: repository.getAyahsOnce(_studioState.value.selectedSurahNumber)
                .firstOrNull { it.ayahNumber == _studioState.value.selectedAyahNumber }
            ?: return

        val allLocal = repository.getAllAyahsOnce()
        val result = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = currentAyah.textUthmani,
            recitedText = recitedText,
            isSpeechActive = !simulateSilence,
            speechDurationMs = audioTelemetry.value.activeSpeechDurationMs.takeIf { it > 0L } ?: 0L,
            previousCursorIndex = _studioState.value.rollingCursorWordIndex,
            allLocalAyahs = allLocal,
            currentSurahNumber = currentAyah.surahNumber,
            currentAyahNumber = currentAyah.ayahNumber,
            auxiliaryTajweed = auxMetrics
        )

        when (result) {
            is AlignmentResult.BlockedSilence -> {
                _studioState.value = _studioState.value.copy(
                    lastAlignment = result,
                    statusBannerArabic = result.reasonArabic,
                    isErrorBanner = true
                )
            }
            is AlignmentResult.Evaluated -> {
                _studioState.value = _studioState.value.copy(
                    lastAlignment = result,
                    rollingCursorWordIndex = result.rollingCursorWordIndex,
                    lastAuxiliaryTajweed = auxMetrics,
                    statusBannerArabic = if (result.backtrackDetected) {
                        "تم رصد تراجع لتصحيح كلمة سابقة — المؤشر تراجع معك."
                    } else null,
                    isErrorBanner = false
                )
                if (saveToHistory) {
                    val surahName = allSurahs.value.firstOrNull { it.number == currentAyah.surahNumber }?.nameArabic
                        ?: "سورة ${currentAyah.surahNumber}"
                    val confusedSummary = result.errorDetails
                        .mapNotNull { it.pairLabel }
                        .distinct()
                        .take(4)
                        .joinToString("، ")

                    repository.recordSession(
                        RecitationSessionEntity(
                            surahNumber = currentAyah.surahNumber,
                            surahNameArabic = surahName,
                            ayahNumber = currentAyah.ayahNumber,
                            primaryAccuracyPercent = result.primaryAccuracyPercent,
                            letterErrorsCount = result.letterErrorsCount,
                            harakatErrorsCount = result.harakatErrorsCount,
                            missingCount = result.missingCount,
                            extraCount = result.extraCount,
                            confusedPairsSummary = confusedSummary,
                            ghunnahAvgDb = auxMetrics.ghunnahAvgDb,
                            qalqalahDetected = auxMetrics.qalqalahBurstDetected,
                            maddRatio = auxMetrics.maddRatio
                        )
                    )
                    val updated = _appearance.value.copy(dailySessionsDone = _appearance.value.dailySessionsDone + 1)
                    _appearance.value = updated
                    appearancePrefs.save(updated)
                }
            }
        }
    }

    // --- Real Human Reciters & Offline Downloads ---

    fun playCurrentAyahAudio() {
        val st = _studioState.value
        val reciter = ReciterCatalog.findById(st.selectedReciterId)
        viewModelScope.launch {
            reciterAudioManager.playAyah(
                reciter = reciter,
                surahNumber = st.selectedSurahNumber,
                ayahNumber = st.selectedAyahNumber
            )
        }
    }

    fun stopReciterAudio() {
        reciterAudioManager.stop()
    }

    fun toggleReciterLoop() {
        reciterAudioManager.toggleLoop()
    }

    fun downloadFullMushafOffline() {
        if (_mushafDownload.value.active) return
        viewModelScope.launch {
            _mushafDownload.value = DownloadProgressState(true, 0.05f, "بدء تحميل المصحف العثماني...")
            val res = repository.downloadFullMushaf { p, msg ->
                _mushafDownload.value = DownloadProgressState(true, p, msg)
            }
            res.onSuccess { count ->
                _mushafDownload.value = DownloadProgressState(false, 1f, "تم حفظ المصحف العثماني الكامل أوفلاين ($count آية).")
            }.onFailure { err ->
                _mushafDownload.value = DownloadProgressState(false, 0f, err.localizedMessage ?: "تعذّر تحميل المصحف.")
            }
        }
    }

    fun downloadSingleSurahText(surahNumber: Int) {
        viewModelScope.launch {
            _mushafDownload.value = DownloadProgressState(true, 0.3f, "جارٍ تحميل نص السورة $surahNumber...")
            val res = repository.downloadSurahText(surahNumber)
            res.onSuccess { count ->
                _mushafDownload.value = DownloadProgressState(false, 1f, "تم حفظ $count آية من السورة أوفلاين.")
            }.onFailure { err ->
                _mushafDownload.value = DownloadProgressState(false, 0f, err.localizedMessage ?: "فشل تحميل السورة.")
            }
        }
    }

    fun downloadReciterSurahOffline(reciter: ReciterProfile, surah: SurahEntity) {
        if (_audioDownload.value.active) return
        viewModelScope.launch {
            _audioDownload.value = DownloadProgressState(true, 0f, "تحضير تحميل سورة ${surah.nameArabic}...", reciter.id)
            val res = reciterAudioManager.downloadSurahOffline(reciter, surah.number, surah.ayahCount) { p, msg ->
                _audioDownload.value = DownloadProgressState(true, p, msg, reciter.id)
            }
            res.onSuccess { count ->
                _audioDownload.value = DownloadProgressState(false, 1f, "اكتمل حفظ $count آية محلياً أوفلاين.", reciter.id)
            }.onFailure { err ->
                _audioDownload.value = DownloadProgressState(false, 0f, err.localizedMessage ?: "تعذّر التحميل.", reciter.id)
            }
        }
    }

    fun importLocalMp3ForCurrentAyah(reciterId: String, uri: Uri) {
        val st = _studioState.value
        viewModelScope.launch {
            val res = reciterAudioManager.importLocalMp3ForAyah(reciterId, st.selectedSurahNumber, st.selectedAyahNumber, uri)
            res.onSuccess {
                _studioState.value = _studioState.value.copy(
                    statusBannerArabic = "تم استيراد التلاوة المحلية أوفلاين.",
                    isErrorBanner = false
                )
            }.onFailure { err ->
                _studioState.value = _studioState.value.copy(
                    statusBannerArabic = err.localizedMessage ?: "تعذّر استيراد ملف MP3.",
                    isErrorBanner = true
                )
            }
        }
    }

    fun clearReciterCache(reciterId: String) {
        viewModelScope.launch {
            reciterAudioManager.deleteReciterCacheFiles(reciterId)
            _audioDownload.value = DownloadProgressState(false, 0f, "تم مسح الملفات المحفوظة لهذا القارئ.")
        }
    }

    fun importOfflineModel(model: OfflineModelEntity, uri: Uri) {
        if (_modelImport.value.active) return
        viewModelScope.launch {
            _modelImport.value = DownloadProgressState(true, 0.05f, "جارٍ التحقق من ${model.displayName}...", model.modelId)
            val res = repository.importOfflineModel(model, uri) { p ->
                _modelImport.value = DownloadProgressState(true, p, "استيراد ${model.displayName}: ${(p * 100).toInt()}%", model.modelId)
            }
            res.onSuccess { updated ->
                _modelImport.value = DownloadProgressState(false, 1f, "تم تفعيل ${updated.displayName} أوفلاين (SHA: ${updated.sha256Prefix}).", model.modelId)
            }.onFailure { err ->
                _modelImport.value = DownloadProgressState(false, 0f, err.localizedMessage ?: "تعذّر الاستيراد.", model.modelId)
            }
        }
    }

    fun downloadTarteelModel(model: OfflineModelEntity) {
        if (_modelImport.value.active) return
        viewModelScope.launch {
            _modelImport.value = DownloadProgressState(true, 0.05f, "الاتصال بمستودع Tarteel AI على HuggingFace...", model.modelId)
            val res = repository.downloadTarteelModelFromHuggingFace(model) { p, msg ->
                _modelImport.value = DownloadProgressState(true, p, msg, model.modelId)
            }
            res.onSuccess { updated ->
                _modelImport.value = DownloadProgressState(
                    false, 1f,
                    "تم حفظ ${updated.displayName} أوفلاين بنجاح (SHA: ${updated.sha256Prefix}).",
                    model.modelId
                )
            }.onFailure { err ->
                _modelImport.value = DownloadProgressState(
                    false, 0f,
                    err.localizedMessage ?: "تعذّر التحميل المباشر — جرّب الاستيراد المحلي.",
                    model.modelId
                )
            }
        }
    }

    fun removeOfflineModel(model: OfflineModelEntity) {
        viewModelScope.launch {
            repository.removeOfflineModel(model)
        }
    }

    fun clearAllSessions() {
        viewModelScope.launch {
            repository.clearSessions()
        }
    }

    override fun onCleared() {
        stopSimulation()
        audioPipeline.stopCapture()
        reciterAudioManager.stop()
        super.onCleared()
    }

    class Factory(
        private val repository: QuranRepository,
        private val audioPipeline: AudioCapturePipeline,
        private val reciterAudioManager: ReciterAudioManager,
        private val appearancePrefs: AppearancePreferencesManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MuqriViewModel(repository, audioPipeline, reciterAudioManager, appearancePrefs) as T
        }
    }
}
