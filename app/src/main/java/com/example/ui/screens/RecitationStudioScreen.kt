package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.PreviewRecitationSimulator
import com.example.engine.AlignmentResult
import com.example.engine.ArabicPhoneticNormalizer
import com.example.engine.HarakaType
import com.example.reciter.ReciterCatalog
import com.example.ui.InspectedWordState
import com.example.ui.MuqriViewModel
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGradingColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecitationStudioScreen(
    viewModel: MuqriViewModel,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val studio by viewModel.studioState.collectAsStateWithLifecycle()
    val surahs by viewModel.allSurahs.collectAsStateWithLifecycle()
    val ayahs by viewModel.currentSurahAyahs.collectAsStateWithLifecycle()
    val telemetry by viewModel.audioTelemetry.collectAsStateWithLifecycle()
    val playback by viewModel.reciterPlayback.collectAsStateWithLifecycle()
    val cachedAyahs by viewModel.currentSurahCachedAyahNumbers.collectAsStateWithLifecycle()
    val grading = LocalGradingColors.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startMicrophoneCapture()
        }
    }

    val currentSurah = surahs.firstOrNull { it.number == studio.selectedSurahNumber }
    val currentAyah = ayahs.firstOrNull { it.ayahNumber == studio.selectedAyahNumber }
    val currentReciter = ReciterCatalog.findById(studio.selectedReciterId)
    val isAyahCachedOffline = studio.selectedAyahNumber in cachedAyahs
    val eval = studio.lastAlignment as? AlignmentResult.Evaluated

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Surah picker + Mushaf visibility toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, grading.gold.copy(alpha = 0.45f)),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenLibrary)
                    .testTag("open_surah_picker")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "سورة ${currentSurah?.nameArabic ?: "الفاتحة"}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${currentSurah?.revelationType ?: "مكية"} • آية ${studio.selectedAyahNumber} من ${currentSurah?.ayahCount ?: 7}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = "اختر سورة",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            FilledTonalIconButton(
                onClick = { viewModel.toggleMushafVisibility() },
                modifier = Modifier.testTag("toggle_mushaf_visibility")
            ) {
                Icon(
                    imageVector = if (studio.showMushafText) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = if (studio.showMushafText) "إخفاء النص للتسميع الغيبي" else "إظهار النص"
                )
            }
        }

        // Audio Source Mode Selector (Emulator Simulator vs Hardware 16kHz Mic)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = studio.isSimulationMode,
                onClick = { viewModel.setSimulationMode(true) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("محاكاة المعاينة", style = MaterialTheme.typography.labelMedium)
            }
            SegmentedButton(
                selected = !studio.isSimulationMode,
                onClick = { viewModel.setSimulationMode(false) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp)) }
            ) {
                Text("ميكروفون الهاتف (16kHz)", style = MaterialTheme.typography.labelMedium)
            }
        }

        // Status / Error Banner
        AnimatedVisibility(visible = studio.statusBannerArabic != null || playback.errorArabic != null || telemetry.lastErrorArabic != null) {
            val text = studio.statusBannerArabic ?: playback.errorArabic ?: telemetry.lastErrorArabic ?: ""
            val isErr = studio.isErrorBanner || playback.errorArabic != null || telemetry.lastErrorArabic != null
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isErr) grading.substituted.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isErr) grading.substituted else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            viewModel.dismissBanner()
                            viewModel.reciterAudioManager.clearError()
                        }
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "إغلاق", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Core Color-Coded Uthmani Ayah Canvas (frosted over mosque backdrop!)
        if (currentAyah != null) {
            ColorCodedAyahCanvas(
                ayahTextUthmani = currentAyah.textUthmani,
                ayahNumber = currentAyah.ayahNumber,
                alignment = studio.lastAlignment,
                rollingCursorIndex = studio.rollingCursorWordIndex,
                showMushafText = studio.showMushafText,
                onWordClick = { rawNote ->
                    // Fallback word breakdown handled by inspecting raw words
                    val words = ArabicPhoneticNormalizer.splitWords(currentAyah.textUthmani)
                    val idx = studio.rollingCursorWordIndex.coerceIn(0, words.lastIndex.coerceAtLeast(0))
                    val target = words.firstOrNull { rawNote?.contains(it) == true } ?: words.getOrNull(idx) ?: ""
                    viewModel.inspectWord(target, idx, rawNote)
                }
            )
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("نص سورة ${currentSurah?.nameArabic ?: ""} غير محمّل محلياً بعد", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { viewModel.downloadSingleSurahText(studio.selectedSurahNumber) }) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تحميل نص السورة أوفلاين")
                    }
                }
            }
        }

        // Interactive Per-Letter Harakat & I'rab Inspector Card!
        AnimatedVisibility(visible = studio.inspectedWord != null) {
            studio.inspectedWord?.let { inspected ->
                WordIrabInspectorCard(
                    state = inspected,
                    onClose = { viewModel.dismissInspectedWord() }
                )
            }
        }

        // Ayah Stepper + Real Human Sheikh Recitation Bar (ZERO TTS!)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { viewModel.stepAyah(-1, currentSurah?.ayahCount ?: 1) },
                    enabled = studio.selectedAyahNumber > 1
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "الآية السابقة")
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    FilledTonalButton(
                        onClick = {
                            if (playback.isPlaying || playback.isBuffering) viewModel.stopReciterAudio()
                            else viewModel.playCurrentAyahAudio()
                        },
                        modifier = Modifier.weight(1f).testTag("play_reciter_audio")
                    ) {
                        if (playback.isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (playback.isPlaying) "إيقاف" else currentReciter.nameArabic.substringBefore(" ("),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (isAyahCachedOffline) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "محفوظة أوفلاين",
                            tint = grading.correct,
                            modifier = Modifier.padding(start = 6.dp).size(16.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.toggleReciterLoop() }) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = "تكرار الآية",
                            tint = if (playback.isLoopingAyah) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.stepAyah(1, currentSurah?.ayahCount ?: 1) },
                    enabled = studio.selectedAyahNumber < (currentSurah?.ayahCount ?: 1)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "الآية التالية")
                }
            }
        }

        // Primary Recitation Action Button (Runs Simulator in Preview Mode or Real Mic on Device!)
        val isActive = telemetry.isCapturing || studio.isSimulatingStream
        Button(
            onClick = {
                if (isActive) {
                    viewModel.stopMicrophoneCapture()
                } else if (studio.isSimulationMode) {
                    viewModel.startMicrophoneCapture()
                } else {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.startMicrophoneCapture()
                    else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("mic_capture_button"),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isActive) grading.substituted else MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(
                imageVector = if (isActive) Icons.Rounded.Stop else if (studio.isSimulationMode) Icons.Rounded.PlayArrow else Icons.Rounded.Mic,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    isActive -> "إيقاف القراءة الجارية"
                    studio.isSimulationMode -> "تشغيل محاكاة تلاوة الآية كاملة (معاينة)"
                    else -> "بدء التسميع عبر الميكروفون الحقيقي"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Live 16kHz Audio Pipeline Telemetry Card
        LiveAudioPipelineCard(telemetry = telemetry)

        // One-Tap Phonetic & Harakat / I'rab Simulation Scenarios (Always Visible & Instant!)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = grading.gold, modifier = Modifier.size(20.dp))
                    Text(
                        text = "تجربة فورية لكشف الحروف وعلامات الإعراب",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PreviewRecitationSimulator.SCENARIOS, key = { it.id }) { sc ->
                        AssistChip(
                            onClick = { viewModel.runScenario(sc) },
                            label = { Text(sc.titleArabic, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                OutlinedTextField(
                    value = studio.testTranscriptInput,
                    onValueChange = { viewModel.updateTestTranscript(it) },
                    label = { Text("اكتب أي قراءة عربية بالتشكيل أو بدونه لفحصها بدقة 100%") },
                    placeholder = { Text("مثال: بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ") },
                    modifier = Modifier.fillMaxWidth().testTag("phonetic_lab_input"),
                    shape = RoundedCornerShape(14.dp),
                    maxLines = 2
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.evaluateTranscript(studio.testTranscriptInput) },
                        modifier = Modifier.weight(1f).testTag("run_aligner_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("فحص الحروف والإعراب")
                    }
                    OutlinedButton(
                        onClick = { viewModel.evaluateTranscript("", simulateSilence = true) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("حجب الصمت")
                    }
                }
            }
        }

        // Lahn Jali Report Card
        if (eval != null) {
            LahnJaliReportCard(result = eval)
        }

        // Auxiliary DSP Tajweed Analysis Card
        AuxiliaryTajweedDspCard(
            metrics = eval?.auxiliaryTajweed ?: studio.lastAuxiliaryTajweed,
            spectrumBars = telemetry.spectrumBars,
            liveGhunnahRatio = telemetry.ghunnahBandRatio,
            liveQalqalah = telemetry.qalqalahDetected,
            liveMaddBeats = telemetry.estimatedMaddBeats,
            pace = studio.pace
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordIrabInspectorCard(
    state: InspectedWordState,
    onClose: () -> Unit
) {
    val grading = LocalGradingColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, grading.gold.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = state.rawWord,
                        fontFamily = AmiriFontFamily,
                        fontSize = 26.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "تحليل الحروف وعلامات الإعراب الأصلية",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "إغلاق المحلل", modifier = Modifier.size(18.dp))
                }
            }

            if (!state.errorNoteArabic.isNullOrBlank()) {
                Text(
                    text = state.errorNoteArabic,
                    style = MaterialTheme.typography.bodyMedium,
                    color = grading.substituted,
                    fontWeight = FontWeight.SemiBold
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.letters.forEach { l ->
                    val badgeColor = when (l.haraka) {
                        HarakaType.FATHA, HarakaType.FATHATAN -> grading.missing
                        HarakaType.DAMMA, HarakaType.DAMMATAN -> grading.correct
                        HarakaType.KASRA, HarakaType.KASRATAN -> grading.haraka
                        HarakaType.SUKUN -> MaterialTheme.colorScheme.primary
                        HarakaType.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgeColor.copy(alpha = 0.11f))
                            .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = l.displayText, fontFamily = AmiriFontFamily, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = if (l.hasShadda) "شدّة + ${l.haraka.arabicName}" else l.haraka.arabicName,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = l.makhrajArabic,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
