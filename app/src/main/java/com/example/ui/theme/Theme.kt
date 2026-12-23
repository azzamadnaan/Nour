package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class GradingColors(
    val correct: Color,
    val substituted: Color,
    val haraka: Color,
    val missing: Color,
    val extra: Color,
    val gold: Color,
    val isDark: Boolean
)

val LocalGradingColors = staticCompositionLocalOf {
    GradingColors(
        correct = GradeCorrectLight,
        substituted = GradeSubstitutedLight,
        haraka = GradeHarakaLight,
        missing = GradeMissingLight,
        extra = GradeExtraLight,
        gold = AntiqueGold,
        isDark = false
    )
}

private fun buildLightColorScheme(useFrostedCards: Boolean) = lightColorScheme(
    primary = MashafEmerald,
    onPrimary = Color.White,
    primaryContainer = if (useFrostedCards) Color(0xDDF4FAF7) else MashafEmeraldContainer,
    onPrimaryContainer = MashafOnEmeraldContainer,
    secondary = AntiqueGold,
    onSecondary = Color.White,
    secondaryContainer = if (useFrostedCards) Color(0xE8FBF3DE) else AntiqueGoldContainer,
    onSecondaryContainer = AntiqueOnGoldContainer,
    background = Color.Transparent,
    onBackground = InkPrimary,
    surface = if (useFrostedCards) Color(0xE8FFFFFF) else ParchmentSurfaceHigh,
    onSurface = InkPrimary,
    surfaceVariant = if (useFrostedCards) Color(0xDCF7F4EC) else ParchmentSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = if (useFrostedCards) Color(0xF0FFFFFF) else ParchmentSurfaceHigh,
    surfaceContainerLow = Color(0xCCFBF8F1),
    surfaceContainer = if (useFrostedCards) Color(0xE0FFFFFF) else ParchmentSurface,
    surfaceContainerHigh = if (useFrostedCards) Color(0xECFAF7F0) else ParchmentSurfaceLow,
    outline = ParchmentOutline,
    outlineVariant = Color(0x99D6CCB6),
    error = GradeSubstitutedLight,
    onError = Color.White
)

private fun buildDarkColorScheme(useFrostedCards: Boolean) = darkColorScheme(
    primary = LuminousEmerald,
    onPrimary = Color(0xFF042119),
    primaryContainer = if (useFrostedCards) Color(0xCC123D31) else LuminousEmeraldContainer,
    onPrimaryContainer = LuminousOnEmeraldContainer,
    secondary = WarmGold,
    onSecondary = Color(0xFF2B1D00),
    secondaryContainer = if (useFrostedCards) Color(0xCC423110) else WarmGoldContainer,
    onSecondaryContainer = WarmOnGoldContainer,
    background = Color.Transparent,
    onBackground = Color(0xFFFFFFFF),
    surface = if (useFrostedCards) Color(0xCC10201C) else NightSurface,
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = if (useFrostedCards) Color(0xBA142722) else NightSurfaceHigh,
    onSurfaceVariant = Color(0xFFD2E2DC),
    surfaceContainerLowest = if (useFrostedCards) Color(0xD80A1412) else NightSurfaceLow,
    surfaceContainerLow = Color(0xB80B1412),
    surfaceContainer = if (useFrostedCards) Color(0xCC11201C) else NightSurface,
    surfaceContainerHigh = if (useFrostedCards) Color(0xD9162B25) else NightSurfaceHigh,
    outline = NightOutline,
    outlineVariant = Color(0x8835574C),
    error = GradeSubstitutedDark,
    onError = Color(0xFF3E0A0A)
)

@Composable
fun MuqriTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    hasBackdropPhoto: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        buildDarkColorScheme(hasBackdropPhoto)
    } else {
        buildLightColorScheme(hasBackdropPhoto)
    }
    val gradingColors = if (darkTheme) {
        GradingColors(
            correct = GradeCorrectDark,
            substituted = GradeSubstitutedDark,
            haraka = GradeHarakaDark,
            missing = GradeMissingDark,
            extra = GradeExtraDark,
            gold = WarmGold,
            isDark = true
        )
    } else {
        GradingColors(
            correct = GradeCorrectLight,
            substituted = GradeSubstitutedLight,
            haraka = GradeHarakaLight,
            missing = GradeMissingLight,
            extra = GradeExtraLight,
            gold = AntiqueGold,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalGradingColors provides gradingColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
