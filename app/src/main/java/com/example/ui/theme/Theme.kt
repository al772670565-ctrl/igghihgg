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
import com.example.domain.model.ThemeMode

private val MishkahDarkColorScheme = darkColorScheme(
    primary = DarkPrimaryGreen,
    onPrimary = DarkPrimaryBg,
    primaryContainer = DarkSecondaryBg,
    onPrimaryContainer = DarkTextPrimary,
    secondary = DarkAccentGreen,
    onSecondary = DarkTextPrimary,
    secondaryContainer = DarkSecondaryBg,
    onSecondaryContainer = DarkTextPrimary,
    background = DarkPrimaryBg,
    onBackground = DarkTextPrimary,
    surface = DarkSecondaryBg,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSecondaryBg,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkDivider
)

private val MishkahLightColorScheme = lightColorScheme(
    primary = LightPrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = LightAccentGreen,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightAccentGreen,
    onSecondary = LightTextPrimary,
    secondaryContainer = LightSecondaryBg,
    onSecondaryContainer = LightTextPrimary,
    background = LightPrimaryBg,
    onBackground = LightTextPrimary,
    surface = LightSecondaryBg,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSecondaryBg,
    onSurfaceVariant = LightTextSecondary,
    outline = LightDivider
)

@Immutable
data class MishkahMushafColors(
    val isDark: Boolean,
    val pageBackground: Color,
    val secondarySurface: Color,
    val mushafText: Color,
    val mutedText: Color,
    val accentGreen: Color,
    val selectionHighlight: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val surahBannerBg: Color,
    val surahBannerBorder: Color,
    val noteIndicator: Color,
    val divider: Color
)

val LocalMishkahColors = staticCompositionLocalOf {
    MishkahMushafColors(
        isDark = false,
        pageBackground = LightPrimaryBg,
        secondarySurface = LightSecondaryBg,
        mushafText = LightTextPrimary,
        mutedText = LightTextSecondary,
        accentGreen = LightPrimaryGreen,
        selectionHighlight = LightSelectionHighlight,
        glassSurface = LightGlassSurface,
        glassBorder = LightSurahBannerBorder,
        surahBannerBg = LightSurahBannerBg,
        surahBannerBorder = LightSurahBannerBorder,
        noteIndicator = LightPrimaryGreen,
        divider = LightDivider
    )
}

@Composable
fun MishkahTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) MishkahDarkColorScheme else MishkahLightColorScheme
    val mushafColors = if (isDark) {
        MishkahMushafColors(
            isDark = true,
            pageBackground = DarkPrimaryBg,
            secondarySurface = DarkSecondaryBg,
            mushafText = DarkTextPrimary,
            mutedText = DarkTextSecondary,
            accentGreen = DarkPrimaryGreen,
            selectionHighlight = DarkSelectionHighlight,
            glassSurface = DarkGlassSurface,
            glassBorder = DarkSurahBannerBorder,
            surahBannerBg = DarkSurahBannerBg,
            surahBannerBorder = DarkSurahBannerBorder,
            noteIndicator = DarkPrimaryGreen,
            divider = DarkDivider
        )
    } else {
        MishkahMushafColors(
            isDark = false,
            pageBackground = LightPrimaryBg,
            secondarySurface = LightSecondaryBg,
            mushafText = LightTextPrimary,
            mutedText = LightTextSecondary,
            accentGreen = LightPrimaryGreen,
            selectionHighlight = LightSelectionHighlight,
            glassSurface = LightGlassSurface,
            glassBorder = LightSurahBannerBorder,
            surahBannerBg = LightSurahBannerBg,
            surahBannerBorder = LightSurahBannerBorder,
            noteIndicator = LightPrimaryGreen,
            divider = LightDivider
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalMishkahColors provides mushafColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MishkahTypography,
            content = content
        )
    }
}
