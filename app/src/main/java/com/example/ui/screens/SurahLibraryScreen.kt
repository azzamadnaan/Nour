package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SurahEntity
import com.example.ui.MuqriViewModel
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGradingColors

private enum class SurahFilter(val labelArabic: String) {
    ALL("الكل (114)"),
    OFFLINE("متاحة أوفلاين"),
    MAKKAH("مكية"),
    MADINAH("مدنية")
}

@Composable
fun SurahLibraryScreen(
    viewModel: MuqriViewModel,
    onSurahSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val surahs by viewModel.allSurahs.collectAsStateWithLifecycle()
    val totalAyahs by viewModel.totalAyahCount.collectAsStateWithLifecycle()
    val mushafDownload by viewModel.mushafDownload.collectAsStateWithLifecycle()
    val grading = LocalGradingColors.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(SurahFilter.ALL) }

    val offlineSurahsCount = remember(surahs) { surahs.count { it.hasOfflineText } }

    val filteredSurahs = remember(surahs, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        surahs.filter { s ->
            val matchesFilter = when (selectedFilter) {
                SurahFilter.ALL -> true
                SurahFilter.OFFLINE -> s.hasOfflineText
                SurahFilter.MAKKAH -> s.revelationType == "مكية"
                SurahFilter.MADINAH -> s.revelationType == "مدنية"
            }
            val matchesQuery = q.isEmpty() ||
                s.nameArabic.contains(q) ||
                s.nameTransliteration.lowercase().contains(q) ||
                s.number.toString() == q
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Hero Banner with real generated geometric arabesque art
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .height(148.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_mashaf_banner_1798020557184),
                    contentDescription = "خلفية زخرفة هندسية إسلامية للمصحف",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xDD07221B),
                                    Color(0xBB0A2E25),
                                    Color(0xDD07221B)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "فهرس الـ 114 سورة • المصحف العثماني",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(0xFFFBEAC2),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$offlineSurahsCount من 114 سورة محفوظة أوفلاين • $totalAyahs آية مفهرسة محلياً",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFE0ECE7)
                        )
                    }

                    if (mushafDownload.active) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { mushafDownload.progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = Color(0xFFE2BC6D),
                                trackColor = Color(0x55FFFFFF)
                            )
                            Text(
                                text = mushafDownload.messageArabic,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFBEAC2)
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.downloadFullMushafOffline() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD8B25C),
                                contentColor = Color(0xFF102A22)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("download_full_mushaf_btn")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (offlineSurahsCount >= 114) "تحديث المصحف الكامل (6,236 آية)" else "تحميل المصحف الكامل أوفلاين (6,236 آية)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (!mushafDownload.active && mushafDownload.messageArabic.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = mushafDownload.messageArabic,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("ابحث باسم السورة أو رقمها...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("surah_search_input")
            )
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SurahFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.labelArabic) }
                    )
                }
            }
        }

        // Surahs List
        items(filteredSurahs, key = { it.number }) { surah ->
            SurahRowCard(
                surah = surah,
                onClick = { onSurahSelected(surah.number) },
                onDownloadClick = { viewModel.downloadSingleSurahText(surah.number) },
                offlineColor = grading.correct
            )
        }
    }
}

@Composable
private fun SurahRowCard(
    surah: SurahEntity,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    offlineColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("surah_card_${surah.number}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = surah.number.toString(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Column {
                    Text(
                        text = "سورة ${surah.nameArabic}",
                        fontFamily = AmiriFontFamily,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${surah.revelationType} • ${surah.ayahCount} آية • جزء ${surah.juzStart} • ص ${surah.pageStart}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (surah.hasOfflineText) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "متاحة أوفلاين",
                    tint = offlineColor,
                    modifier = Modifier.padding(end = 8.dp).size(22.dp)
                )
            } else {
                IconButton(onClick = onDownloadClick) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "تحميل السورة أوفلاين",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
