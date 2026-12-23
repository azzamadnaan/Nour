package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.OfflineModelEntity
import com.example.reciter.ReciterCatalog
import com.example.reciter.ReciterProfile
import com.example.ui.MuqriViewModel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGradingColors

@Composable
fun PacksScreen(
    viewModel: MuqriViewModel,
    onJumpToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSegment by remember { mutableIntStateOf(0) } // 0 = Reciters, 1 = Offline ASR Models
    val studio by viewModel.studioState.collectAsStateWithLifecycle()
    val surahs by viewModel.allSurahs.collectAsStateWithLifecycle()
    val models by viewModel.offlineModels.collectAsStateWithLifecycle()
    val audioDownload by viewModel.audioDownload.collectAsStateWithLifecycle()
    val modelImport by viewModel.modelImport.collectAsStateWithLifecycle()
    val totalAudioBytes by viewModel.totalCachedAudioBytes.collectAsStateWithLifecycle()

    val currentSurah = surahs.firstOrNull { it.number == studio.selectedSurahNumber }
    var pendingMp3ReciterId by remember { mutableStateOf<String?>(null) }
    var pendingModel by remember { mutableStateOf<OfflineModelEntity?>(null) }

    val mp3Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val recId = pendingMp3ReciterId
        if (uri != null && recId != null) {
            viewModel.importLocalMp3ForCurrentAyah(recId, uri)
        }
        pendingMp3ReciterId = null
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val mdl = pendingModel
        if (uri != null && mdl != null) {
            viewModel.importOfflineModel(mdl, uri)
        }
        pendingModel = null
    }

    val grading = LocalGradingColors.current
    val totalAudioMb = totalAudioBytes / (1024f * 1024f)

    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SegmentedButton(
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(18.dp)) }
            ) {
                Text("أصوات الشيوخ أوفلاين")
            }
            SegmentedButton(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp)) }
            ) {
                Text("نماذج التعرّف المحلي")
            }
        }

        if (selectedSegment == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "تسجيلات بشرية حقيقية — بدون TTS نهائياً",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "السورة الحالية للتحميل: ${currentSurah?.nameArabic ?: "الفاتحة"} (${currentSurah?.ayahCount ?: 7} آيات)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = "${String.format("%.1f", totalAudioMb)} MB",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (audioDownload.active || audioDownload.messageArabic.isNotBlank()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(audioDownload.messageArabic, style = MaterialTheme.typography.labelMedium)
                                if (audioDownload.active) {
                                    LinearProgressIndicator(
                                        progress = { audioDownload.progress },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }

                items(ReciterCatalog.ALL_RECITERS, key = { it.id }) { reciter ->
                    val isSelected = studio.selectedReciterId == reciter.id
                    ReciterPackCard(
                        reciter = reciter,
                        isSelected = isSelected,
                        currentSurahName = currentSurah?.nameArabic ?: "الفاتحة",
                        onSelectAndListen = {
                            viewModel.selectReciter(reciter.id)
                            onJumpToStudio()
                        },
                        onDownloadSurah = {
                            if (currentSurah != null) {
                                viewModel.downloadReciterSurahOffline(reciter, currentSurah)
                            }
                        },
                        onImportLocalMp3 = {
                            pendingMp3ReciterId = reciter.id
                            mp3Picker.launch(arrayOf("audio/*"))
                        },
                        onClearCache = { viewModel.clearReciterCache(reciter.id) }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "محرك الاستدلال المحلي (Offline-First ASR)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "لا يستخدم التطبيق Web Speech API أو أي نطق آلي. استورد ملفات الأوزان (.onnx / .bin / .gguf) مباشرة إلى مساحة التطبيق الآمنة مع فحص SHA-256.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                if (modelImport.active || modelImport.messageArabic.isNotBlank()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(modelImport.messageArabic, style = MaterialTheme.typography.labelMedium)
                                if (modelImport.active) {
                                    LinearProgressIndicator(
                                        progress = { modelImport.progress },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }

                items(models, key = { it.modelId }) { model ->
                    val hasDirectUrl = com.example.engine.TarteelModelCatalog.DIRECT_SOURCES.containsKey(model.modelId)
                    OfflineModelCard(
                        model = model,
                        readyColor = grading.correct,
                        hasDirectDownload = hasDirectUrl,
                        onDirectDownloadClick = { viewModel.downloadTarteelModel(model) },
                        onImportClick = {
                            pendingModel = model
                            modelPicker.launch(arrayOf("*/*"))
                        },
                        onRemoveClick = { viewModel.removeOfflineModel(model) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReciterPackCard(
    reciter: ReciterProfile,
    isSelected: Boolean,
    currentSurahName: String,
    onSelectAndListen: () -> Unit,
    onDownloadSurah: () -> Unit,
    onImportLocalMp3: () -> Unit,
    onClearCache: () -> Unit
) {
    val grading = LocalGradingColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reciter_card_${reciter.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surface
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reciter.nameArabic,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${reciter.styleArabic} • ${reciter.bitrateLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = grading.gold
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "القارئ المختار",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = reciter.noteArabic,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSelectAndListen,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("اختيار للاستماع", style = MaterialTheme.typography.labelLarge)
                }

                if (reciter.supportsDirectAyahDownload) {
                    FilledTonalButton(
                        onClick = onDownloadSurah,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حفظ $currentSurahName", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    OutlinedButton(
                        onClick = onImportLocalMp3,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("استيراد MP3", style = MaterialTheme.typography.labelMedium)
                    }
                }

                IconButton(onClick = onClearCache) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "مسح الملفات المحفوظة لهذا القارئ",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineModelCard(
    model: OfflineModelEntity,
    readyColor: androidx.compose.ui.graphics.Color,
    hasDirectDownload: Boolean,
    onDirectDownloadClick: () -> Unit,
    onImportClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val isReady = model.status == OfflineModelEntity.STATUS_READY
    val familyBadgeColor = when (model.family) {
        "ASR" -> MaterialTheme.colorScheme.primary
        "ALIGNMENT" -> MaterialTheme.colorScheme.secondary
        else -> readyColor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${model.repoReference} • ${model.targetFormat} • ~${model.expectedSizeMb} MB",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(familyBadgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = model.family,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = familyBadgeColor
                    )
                }
            }

            Text(
                text = model.descriptionArabic,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isReady) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = readyColor, modifier = Modifier.size(18.dp))
                        Text(
                            text = "جاهز أوفلاين • ${model.actualSizeBytes / 1024} KB • SHA:${model.sha256Prefix}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = readyColor
                        )
                    }
                    IconButton(onClick = onRemoveClick) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف النموذج المحلي")
                    }
                }
            } else {
                if (hasDirectDownload) {
                    Button(
                        onClick = onDirectDownloadClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تحميل مباشر من HuggingFace (Tarteel AI)")
                    }
                }
                OutlinedButton(
                    onClick = onImportClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("استيراد ملف النموذج محلياً (.bin / .onnx / .safetensors)")
                }
            }
        }
    }
}
