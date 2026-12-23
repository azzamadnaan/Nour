package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.RecitationPace
import com.example.data.local.RecitationSessionEntity
import com.example.ui.MuqriViewModel
import com.example.ui.theme.AppLauncherIconOption
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGradingColors
import com.example.ui.theme.MosqueBackdrop
import com.example.ui.theme.NoorThemePreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ThemesAndStatsScreen(
    viewModel: MuqriViewModel,
    modifier: Modifier = Modifier
) {
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val studio by viewModel.studioState.collectAsStateWithLifecycle()
    val sessions by viewModel.recentSessions.collectAsStateWithLifecycle()
    val grading = LocalGradingColors.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomMosquePhoto(uri)
        }
    }

    val avgAccuracy = remember(sessions) {
        if (sessions.isEmpty()) 0 else sessions.map { it.primaryAccuracyPercent }.average().toInt()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Daily KPIs
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip("جلسات اليوم", appearance.dailySessionsDone.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                StatChip("متوسط الدقة", "$avgAccuracy%", grading.correct, Modifier.weight(1f))
                StatChip("السجل المحفوظ", sessions.size.toString(), grading.gold, Modifier.weight(1f))
            }
        }

        // 1) Switchable External SVG/Vector Launcher Icon
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = grading.gold)
                        Column {
                            Text("أيقونة التطبيق الخارجية (SVG Vector)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "بدّل أيقونة «نور» على الشاشة الرئيسية لهاتفك مباشرة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLauncherIconOption.entries.forEach { option ->
                            val selected = appearance.activeIcon == option
                            val bgRes = when (option) {
                                AppLauncherIconOption.EMERALD -> Color(0xFF0D3B2E)
                                AppLauncherIconOption.MIDNIGHT -> Color(0xFF0D1829)
                                AppLauncherIconOption.PEARL -> Color(0xFFF6F0E3)
                            }
                            val fgRes = when (option) {
                                AppLauncherIconOption.EMERALD -> R.drawable.ic_noor_fg_emerald
                                AppLauncherIconOption.MIDNIGHT -> R.drawable.ic_noor_fg_midnight
                                AppLauncherIconOption.PEARL -> R.drawable.ic_noor_fg_pearl
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { viewModel.switchExternalLauncherIcon(option) }
                                    .padding(vertical = 10.dp, horizontal = 6.dp)
                                    .testTag("icon_option_${option.id}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(bgRes),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = fgRes),
                                        contentDescription = option.labelArabic,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                                Text(
                                    text = option.labelArabic,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2) Theme Presets
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الثيمات الداخلية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    NoorThemePreset.entries.forEach { preset ->
                        val active = appearance.themePreset == preset
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.applyThemePreset(preset) }
                                .testTag("theme_preset_${preset.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.labelArabic, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        preset.subtitleArabic,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (active) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3) Mosque Background Gallery + Translucent White/Dark Veil Opacity + Custom Photo Picker
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("خلفية الجوامع والغطاء الشفاف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "أضف طبقة بيضاء أو داكنة باهتة فوق الجامع لتوضيح النص القرآني",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val cards = listOf(
                            MosqueBackdrop.MOSQUE_WHITE to R.drawable.img_mosque_white_1798039361428,
                            MosqueBackdrop.MOSQUE_EMERALD to R.drawable.img_mosque_emerald_1798039361219,
                            MosqueBackdrop.MOSQUE_NIGHT to R.drawable.img_mosque_night_1798039362901
                        )
                        items(cards) { (bg, resId) ->
                            val selected = appearance.backdrop == bg
                            Box(
                                modifier = Modifier
                                    .width(106.dp)
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { viewModel.selectBackdrop(bg) }
                            ) {
                                Image(
                                    painter = painterResource(id = resId),
                                    contentDescription = bg.labelArabic,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            if (appearance.useWhiteVeil) Color.White.copy(alpha = 0.25f)
                                            else Color.Black.copy(alpha = 0.35f)
                                        )
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth(),
                                    color = Color(0xBB07221B)
                                ) {
                                    Text(
                                        text = bg.labelArabic,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("اختر صورة من جهازك", style = MaterialTheme.typography.labelMedium)
                        }
                        FilterChip(
                            selected = appearance.backdrop == MosqueBackdrop.NONE,
                            onClick = { viewModel.selectBackdrop(MosqueBackdrop.NONE) },
                            label = { Text("بدون صورة") }
                        )
                    }

                    // Translucent Veil Mode toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("نوع الغطاء الشفاف فوق الجامع", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = if (appearance.useWhiteVeil) "غطاء أبيض باهت شفاف (موصى به نهاراً)"
                                else "غطاء داكن شفاف + كلام أبيض مضيء",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = appearance.useWhiteVeil,
                            onCheckedChange = { viewModel.setUseWhiteVeil(it) }
                        )
                    }

                    // Veil Opacity Slider
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("درجة شفافية الغطاء", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${(appearance.veilOpacity * 100).toInt()}%",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = appearance.veilOpacity,
                            onValueChange = { viewModel.setVeilOpacity(it) },
                            valueRange = 0.25f..0.94f,
                            modifier = Modifier.testTag("veil_opacity_slider")
                        )
                    }
                }
            }
        }

        // 4) Pace & Strict Harakat Settings
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("الفحص الصارم للحركات والإعراب الأصلي", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "رصد الفتحة والضمة والكسرة والسكون والشدّة بدقة",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = appearance.strictHarakatMode,
                            onCheckedChange = { viewModel.setStrictHarakatMode(it) }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("سرعة القراءة (لمعايرة المدود)", style = MaterialTheme.typography.labelLarge)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecitationPace.entries.forEach { pace ->
                            FilterChip(
                                selected = studio.pace == pace,
                                onClick = { viewModel.setPace(pace) },
                                label = { Text(pace.labelArabic, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 5) Recent History Header & List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("سجل التسميع الأخير", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (sessions.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearAllSessions() }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "مسح السجل")
                    }
                }
            }
        }

        if (sessions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "جرّب أي سيناريو من محاكي التلاوة في شاشة التسميع ليتم حفظ التقارير هنا.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(sessions.take(15), key = { it.id }) { s ->
                CompactHistoryRow(s)
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontFamily = JetBrainsMonoFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun CompactHistoryRow(session: RecitationSessionEntity) {
    val grading = LocalGradingColors.current
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    val accColor = if (session.primaryAccuracyPercent >= 90) grading.correct else grading.substituted

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("سورة ${session.surahNameArabic} • آية ${session.ayahNumber}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (session.confusedPairsSummary.isNotBlank()) {
                    Text(session.confusedPairsSummary, style = MaterialTheme.typography.labelSmall, color = grading.substituted)
                }
                Text(fmt.format(Date(session.timestamp)), fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accColor.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("${session.primaryAccuracyPercent}%", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = accColor)
            }
        }
    }
}
