/**
 * Thème Material 3 centralisé supportant Système, Clair, Sombre et Papier
 * avec un accent unique configurable et des formes épurées.
 */
package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AccentPreset
import com.example.data.prefs.ThemeMode

private val FocusShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

fun buildFocusColorScheme(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    systemDark: Boolean
): Pair<ColorScheme, Boolean> {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT, ThemeMode.PAPER -> false
    }

    val primary = accentColorFor(accentPreset, isDark)
    val onPrimary = onAccentColorFor(isDark)
    val primaryContainer = accentContainerFor(accentPreset, isDark)

    val scheme = when {
        isDark -> darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = DarkOnSurface,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = DarkSurfaceVariant,
            onSecondaryContainer = DarkOnSurface,
            background = DarkBackground,
            onBackground = DarkOnSurface,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            outlineVariant = DarkOutline.copy(alpha = 0.6f),
            error = Color(0xFFE06C75),
            onError = DarkBackground
        )
        themeMode == ThemeMode.PAPER -> lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = PaperOnSurface,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = PaperSurfaceVariant,
            onSecondaryContainer = PaperOnSurface,
            background = PaperBackground,
            onBackground = PaperOnSurface,
            surface = PaperSurface,
            onSurface = PaperOnSurface,
            surfaceVariant = PaperSurfaceVariant,
            onSurfaceVariant = PaperOnSurfaceVariant,
            outline = PaperOutline,
            outlineVariant = PaperOutline.copy(alpha = 0.7f),
            error = Color(0xFFB33A3A),
            onError = Color.White
        )
        else -> lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = LightOnSurface,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = LightSurfaceVariant,
            onSecondaryContainer = LightOnSurface,
            background = LightBackground,
            onBackground = LightOnSurface,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            outlineVariant = LightOutline.copy(alpha = 0.7f),
            error = Color(0xFFB33A3A),
            onError = Color.White
        )
    }

    return scheme to isDark
}

@Composable
fun FocusTomatoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.TERRACOTTA,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val (colorScheme, _) = buildFocusColorScheme(themeMode, accentPreset, systemDark)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = FocusShapes,
        content = content
    )
}
