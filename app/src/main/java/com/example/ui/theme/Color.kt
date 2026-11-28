/**
 * Palettes de couleurs sobres inspirées d'Obsidian : thèmes Clair, Sombre et Papier,
 * avec un accent unique configurable (Terracotta, Violet ardoise, Vert sauge, Bleu encre).
 */
package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.prefs.AccentPreset

// Fondations Sombre (Obsidian / iOS Dark)
val DarkBackground = Color(0xFF0E0F12)
val DarkSurface = Color(0xFF1A1C21)
val DarkSurfaceVariant = Color(0xFF252830)
val DarkOutline = Color(0xFF343842)
val DarkOnSurface = Color(0xFFF2F3F5)
val DarkOnSurfaceVariant = Color(0xFF989EA9)

// Fondations Clair (iOS Grouped Light)
val LightBackground = Color(0xFFF2F2F7)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE5E5EA)
val LightOutline = Color(0xFFC6C6C8)
val LightOnSurface = Color(0xFF141416)
val LightOnSurfaceVariant = Color(0xFF6C6C70)

// Fondations Papier
val PaperBackground = Color(0xFFF4EFE6)
val PaperSurface = Color(0xFFFAF6EE)
val PaperSurfaceVariant = Color(0xFFEAE2D3)
val PaperOutline = Color(0xFFD2C8B6)
val PaperOnSurface = Color(0xFF231F1A)
val PaperOnSurfaceVariant = Color(0xFF6B6256)

// Accents uniques sobres
fun accentColorFor(preset: AccentPreset, isDark: Boolean): Color = when (preset) {
    AccentPreset.TERRACOTTA -> if (isDark) Color(0xFFD4715D) else Color(0xFFB8523E)
    AccentPreset.OBSIDIAN -> if (isDark) Color(0xFF9382F3) else Color(0xFF6654C7)
    AccentPreset.SAGE -> if (isDark) Color(0xFF6FA388) else Color(0xFF426D58)
    AccentPreset.INK -> if (isDark) Color(0xFF6595C4) else Color(0xFF335C85)
}

fun onAccentColorFor(isDark: Boolean): Color =
    if (isDark) Color(0xFF121316) else Color(0xFFFFFFFF)

fun accentContainerFor(preset: AccentPreset, isDark: Boolean): Color = when (preset) {
    AccentPreset.TERRACOTTA -> if (isDark) Color(0xFF3A221E) else Color(0xFFF6E3DF)
    AccentPreset.OBSIDIAN -> if (isDark) Color(0xFF282342) else Color(0xFFEBE8FA)
    AccentPreset.SAGE -> if (isDark) Color(0xFF1E3027) else Color(0xFFE1ECE6)
    AccentPreset.INK -> if (isDark) Color(0xFF1E2D3D) else Color(0xFFE1EAF3)
}
