package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioTelemetryState
import com.example.audio.RecitationPace
import com.example.audio.VadState
import com.example.engine.AlignmentResult
import com.example.engine.ArabicPhoneticNormalizer
import com.example.engine.CharGradeStatus
import com.example.engine.ErrorSummaryItem
import com.example.engine.TajweedAuxiliaryMetrics
import com.example.engine.WordAlignment
import com.example.engine.WordGradeStatus
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGradingColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorCodedAyahCanvas(
    ayahTextUthmani: String,
    ayahNumber: Int,
    alignment: AlignmentResult?,
    rollingCursorIndex: Int,
    showMushafText: Boolean,
    onWordClick: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val grading = LocalGradingColors.current
    val rawWords = ArabicPhoneticNormalizer.splitWords(ayahTextUthmani)
    val evaluated = alignment as? AlignmentResult.Evaluated

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = grading.gold.copy(alpha = 0.42f)
        ),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!showMushafText && evaluated == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "وضع التسميع الغيبي مُفعّل — الآية مخفية حتى تبدأ القراءة",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (evaluated != null) {
                        evaluated.words.forEach { wordAlign ->
                            AlignedWordChip(
                                wordAlign = wordAlign,
                                isCursor = wordAlign.wordIndex == rollingCursorIndex,
                                onClick = {
                                    val firstNote = wordAlign.chars.firstOrNull { it.noteArabic != null }?.noteArabic
                                    onWordClick(firstNote)
                                }
                            )
                        }
                    } else {
                        rawWords.forEachIndexed { idx, word ->
                            val isCursor = idx == rollingCursorIndex
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isCursor) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .clickable { onWordClick("كلمة «$word» — موضع رقم ${idx + 1} في الآية.") }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = word,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = 31.sp,
                                    lineHeight = 52.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Ornate golden Ayah number medallion
                    Box(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .border(1.5.dp, grading.gold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ayahNumber.toString(),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Inline legend for character colors
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ColorLegendDot(color = grading.correct, label = "صحيح")
                ColorLegendDot(color = grading.substituted, label = "مبدّل")
                ColorLegendDot(color = grading.haraka, label = "حركة")
                ColorLegendDot(color = grading.missing, label = "ناقص")
                ColorLegendDot(color = grading.extra, label = "زائد")
            }
        }
    }
}

@Composable
private fun AlignedWordChip(
    wordAlign: WordAlignment,
    isCursor: Boolean,
    onClick: () -> Unit
) {
    val grading = LocalGradingColors.current
    val bgColor = when {
        wordAlign.status == WordGradeStatus.EXTRA -> grading.extra.copy(alpha = 0.14f)
        wordAlign.status == WordGradeStatus.SKIPPED -> grading.missing.copy(alpha = 0.14f)
        isCursor -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        else -> Color.Transparent
    }
    val borderColor = when {
        isCursor -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        wordAlign.status == WordGradeStatus.HAS_ERROR -> grading.substituted.copy(alpha = 0.35f)
        else -> Color.Transparent
    }

    val annotated = buildAnnotatedString {
        if (wordAlign.status == WordGradeStatus.PENDING) {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))) {
                append(wordAlign.expectedWord)
            }
        } else {
            wordAlign.chars.forEach { ch ->
                val color = when (ch.status) {
                    CharGradeStatus.CORRECT -> grading.correct
                    CharGradeStatus.SUBSTITUTED -> grading.substituted
                    CharGradeStatus.HARAKA_ERROR -> grading.haraka
                    CharGradeStatus.MISSING -> grading.missing
                    CharGradeStatus.EXTRA -> grading.extra
                }
                val decoration = when (ch.status) {
                    CharGradeStatus.MISSING -> TextDecoration.Underline
                    CharGradeStatus.EXTRA -> TextDecoration.LineThrough
                    else -> TextDecoration.None
                }
                withStyle(SpanStyle(color = color, textDecoration = decoration)) {
                    append(if (ch.status == CharGradeStatus.EXTRA) (ch.spokenDisplay ?: ch.expectedDisplay) else ch.expectedDisplay)
                }
            }
        }
    }

    val spokenSubs = wordAlign.chars
        .filter { it.status == CharGradeStatus.SUBSTITUTED && it.spokenBase != null }
        .map { "${it.expectedBase ?: ""}←${it.spokenBase}" }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(if (borderColor != Color.Transparent) 1.dp else 0.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = annotated,
            fontFamily = AmiriFontFamily,
            fontSize = 31.sp,
            lineHeight = 50.sp
        )
        if (spokenSubs.isNotEmpty()) {
            Text(
                text = spokenSubs.joinToString(" "),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = grading.substituted
            )
        } else if (wordAlign.status == WordGradeStatus.SKIPPED) {
            Text(
                text = "متخطّاة",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = grading.missing
            )
        } else if (wordAlign.status == WordGradeStatus.EXTRA) {
            Text(
                text = "زائدة",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = grading.extra
            )
        } else if (wordAlign.isUthmaniEquivalent) {
            Text(
                text = "مطابقة عثمانية",
                fontSize = 9.sp,
                color = grading.correct
            )
        }
    }
}

@Composable
private fun ColorLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun LiveAudioPipelineCard(
    telemetry: AudioTelemetryState,
    modifier: Modifier = Modifier
) {
    val grading = LocalGradingColors.current
    val vadColor by animateColorAsState(
        targetValue = when (telemetry.vadState) {
            VadState.SPEECH_ACTIVE -> grading.correct
            VadState.BREATH_OR_NOISE -> grading.missing
            VadState.SILENCE -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "vadColor"
    )
    val vadIcon = when (telemetry.vadState) {
        VadState.SPEECH_ACTIVE -> Icons.Rounded.RecordVoiceOver
        VadState.BREATH_OR_NOISE -> Icons.Rounded.GraphicEq
        VadState.SILENCE -> Icons.Rounded.MicOff
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = vadColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = vadIcon,
                            contentDescription = telemetry.vadState.labelArabic,
                            tint = vadColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = telemetry.vadState.labelArabic,
                            style = MaterialTheme.typography.labelMedium,
                            color = vadColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "16kHz PCM • SNR ${String.format("%.0f", telemetry.snrDb)}dB",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Smooth waveform Canvas
            val barColor = if (telemetry.isSpeechActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .semantics { contentDescription = "مخطط الموجة الصوتية الحية بمعدل 16 كيلوهرتز" }
            ) {
                val bars = telemetry.waveformBars
                if (bars.isEmpty()) return@Canvas
                val gap = 3.dp.toPx()
                val totalGap = gap * (bars.size - 1)
                val barW = ((size.width - totalGap) / bars.size).coerceAtLeast(2f)
                val centerY = size.height / 2f

                bars.forEachIndexed { idx, amp ->
                    val h = (amp * size.height * 1.9f).coerceIn(4.dp.toPx(), size.height)
                    val x = idx * (barW + gap)
                    drawRoundRect(
                        color = if (amp > 0.08f && telemetry.isSpeechActive) barColor else barColor.copy(alpha = 0.45f),
                        topLeft = Offset(x, centerY - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (telemetry.hardwareNoiseSuppressorActive) "عزل ضوضاء: هجين (عتاد + DSP)" else "عزل ضوضاء: مرشّح DSP 85Hz",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${telemetry.activeSpeechDurationMs} ms",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun LahnJaliReportCard(
    result: AlignmentResult.Evaluated,
    modifier: Modifier = Modifier
) {
    val grading = LocalGradingColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "التقييم الأساسي (اللحن الجلي)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "الحروف والحركات فقط • مستقل عن مؤشر التجويد",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (result.primaryAccuracyPercent >= 90) grading.correct.copy(alpha = 0.14f)
                            else grading.substituted.copy(alpha = 0.14f)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${result.primaryAccuracyPercent}%",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (result.primaryAccuracyPercent >= 90) grading.correct else grading.substituted
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ErrorCountChip("إبدال", result.letterErrorsCount, grading.substituted, Modifier.weight(1f))
                ErrorCountChip("حركة", result.harakatErrorsCount, grading.haraka, Modifier.weight(1f))
                ErrorCountChip("نقص", result.missingCount, grading.missing, Modifier.weight(1f))
                ErrorCountChip("زيادة", result.extraCount, grading.extra, Modifier.weight(1f))
            }

            if (result.errorDetails.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                result.errorDetails.take(8).forEach { err ->
                    ErrorDetailRow(err)
                    Spacer(modifier = Modifier.height(6.dp))
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "لا توجد أخطاء في الحروف أو الحركات ضمن المقطع المقارن.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = grading.correct,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ErrorCountChip(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.10f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
private fun ErrorDetailRow(item: ErrorSummaryItem) {
    val grading = LocalGradingColors.current
    val color = when (item.status) {
        CharGradeStatus.SUBSTITUTED -> grading.substituted
        CharGradeStatus.HARAKA_ERROR -> grading.haraka
        CharGradeStatus.MISSING -> grading.missing
        CharGradeStatus.EXTRA -> grading.extra
        CharGradeStatus.CORRECT -> grading.correct
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp).padding(top = 2.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.pairLabel != null) {
                    Text(
                        text = item.pairLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = color
                    )
                }
                Text(
                    text = "${item.timeMs}ms",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = item.explanationArabic,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun AuxiliaryTajweedDspCard(
    metrics: TajweedAuxiliaryMetrics,
    spectrumBars: List<Float>,
    liveGhunnahRatio: Float,
    liveQalqalah: Boolean,
    liveMaddBeats: Float,
    pace: RecitationPace,
    modifier: Modifier = Modifier
) {
    val grading = LocalGradingColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "الفحص التجويدي المساعد (DSP)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = pace.labelArabic,
                    style = MaterialTheme.typography.labelSmall,
                    color = grading.gold,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Mini 16-band FFT spectrum
            val specColor = MaterialTheme.colorScheme.secondary
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            ) {
                if (spectrumBars.isEmpty()) return@Canvas
                val gap = 4.dp.toPx()
                val bw = ((size.width - gap * (spectrumBars.size - 1)) / spectrumBars.size).coerceAtLeast(3f)
                spectrumBars.forEachIndexed { idx, v ->
                    val h = (v * size.height).coerceIn(3.dp.toPx(), size.height)
                    // Highlight 150-450Hz Ghunnah bins (indices 0..1)
                    val c = if (idx <= 1) grading.correct else specColor.copy(alpha = 0.7f)
                    drawRoundRect(
                        color = c,
                        topLeft = Offset(idx * (bw + gap), size.height - h),
                        size = Size(bw, h),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Ghunnah meter
            Text(
                text = "طاقة الغنّة (150–450Hz): ${(liveGhunnahRatio * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { liveGhunnahRatio.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                color = grading.correct,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "المدّ المقدّر: ${String.format("%.1f", liveMaddBeats)} حركة",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (liveQalqalah || metrics.qalqalahBurstDetected) "قلقلة: اندفاع مرصود" else "قلقلة: في الانتظار",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (liveQalqalah || metrics.qalqalahBurstDetected) grading.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = metrics.diagnosticDisclaimer,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
