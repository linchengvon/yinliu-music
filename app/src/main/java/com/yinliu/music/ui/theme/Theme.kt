package com.yinliu.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF080D1A)
val DeepNavy = Color(0xFF0D1426)
val Panel = Color(0xFF141D33)
val PanelElevated = Color(0xFF1C2945)
val Mist = Color(0xFFA8B4D4)
val Periwinkle = Color(0xFF91A8FF)
val Aqua = Color(0xFF70DBC6)
val Amber = Color(0xFFF7C67E)
val Rose = Color(0xFFFF8FA8)
val Hairline = Color(0xFF26324E)
private val Scheme = darkColorScheme(
    primary = Periwinkle, onPrimary = Color(0xFF0A163D), primaryContainer = Color(0xFF253966), onPrimaryContainer = Color(0xFFDDE4FF),
    secondary = Aqua, onSecondary = Color(0xFF003731), secondaryContainer = Color(0xFF174B46), onSecondaryContainer = Color(0xFFB7F5E8),
    tertiary = Amber, onTertiary = Color(0xFF422C00), tertiaryContainer = Color(0xFF59401A), onTertiaryContainer = Color(0xFFFFE1B8),
    background = Ink, onBackground = Color(0xFFEEF1FF), surface = DeepNavy, onSurface = Color(0xFFEEF1FF),
    surfaceVariant = Panel, onSurfaceVariant = Mist, surfaceContainer = Panel, surfaceContainerHigh = PanelElevated,
    surfaceContainerLow = DeepNavy, surfaceContainerLowest = Ink, outline = Color(0xFF405078), outlineVariant = Hairline,
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005)
)

@Composable
fun YinLiuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
