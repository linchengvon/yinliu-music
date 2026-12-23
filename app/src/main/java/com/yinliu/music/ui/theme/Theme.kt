package com.yinliu.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 用户可选的界面主题；“跟随系统”由 Compose 读取系统深色设置。 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");

    companion object {
        fun fromStored(value: String?): ThemeMode = runCatching { valueOf(value.orEmpty()) }.getOrDefault(SYSTEM)
    }
}

// 保留原有英文颜色名作为深色主题 token，供旧扩展按需引用；新界面统一走 MaterialTheme.colorScheme。
val Ink = Color(0xFF0C1027)
val DeepNavy = Color(0xFF121936)
val Panel = Color(0xFF1A2246)
val PanelElevated = Color(0xFF232D58)
val Mist = Color(0xFFB8C0E4)
val Periwinkle = Color(0xFFB6B0FF)
val Aqua = Color(0xFF76E4D7)
val Amber = Color(0xFFFFD08C)
val Rose = Color(0xFFFF9CC4)
val Hairline = Color(0xFF343E70)

private val DarkColors = darkColorScheme(
    primary = Periwinkle,
    onPrimary = Color(0xFF201D5B),
    primaryContainer = Color(0xFF373783),
    onPrimaryContainer = Color(0xFFE9E5FF),
    secondary = Rose,
    onSecondary = Color(0xFF4B1230),
    secondaryContainer = Color(0xFF5A2A4C),
    onSecondaryContainer = Color(0xFFFFDAEC),
    tertiary = Aqua,
    onTertiary = Color(0xFF063C3A),
    tertiaryContainer = Color(0xFF195353),
    onTertiaryContainer = Color(0xFFC9FFF7),
    background = Ink,
    onBackground = Color(0xFFF2F0FF),
    surface = DeepNavy,
    onSurface = Color(0xFFF2F0FF),
    surfaceVariant = Panel,
    onSurfaceVariant = Mist,
    surfaceContainer = Panel,
    surfaceContainerHigh = PanelElevated,
    surfaceContainerHighest = Color(0xFF2C396A),
    surfaceContainerLow = Color(0xFF171F40),
    surfaceContainerLowest = Ink,
    outline = Color(0xFF6674B5),
    outlineVariant = Hairline,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF7A2638),
    onErrorContainer = Color(0xFFFFDAD9),
    scrim = Color(0xFF050714)
)

// 白天主题参考网易云的白底轻盈感，加入“心乐”自己的樱粉 / 鸢尾紫 / 薄荷星光。
private val LightColors = lightColorScheme(
    primary = Color(0xFF6654D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8E1FF),
    onPrimaryContainer = Color(0xFF21176A),
    secondary = Color(0xFFC2387B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDFEE),
    onSecondaryContainer = Color(0xFF4A1631),
    tertiary = Color(0xFF087F7B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC8FAF3),
    onTertiaryContainer = Color(0xFF003735),
    background = Color(0xFFFFF8FC),
    onBackground = Color(0xFF28233A),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF2D283D),
    surfaceVariant = Color(0xFFF2EBFA),
    onSurfaceVariant = Color(0xFF615A75),
    surfaceContainer = Color(0xFFFBF4FF),
    surfaceContainerHigh = Color(0xFFF4EAFC),
    surfaceContainerHighest = Color(0xFFEDE2F7),
    surfaceContainerLow = Color(0xFFFFFAFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    outline = Color(0xFF8C82A2),
    outlineVariant = Color(0xFFDED3EC),
    error = Color(0xFFBA1A3C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFD9E0),
    onErrorContainer = Color(0xFF410012),
    scrim = Color(0xFF201733)
)

@Composable
fun YinLiuTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

/** “心乐”主主题入口；保留 YinLiuTheme 兼容已有调用。 */
@Composable
fun WoleTheme(themeMode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) =
    YinLiuTheme(themeMode, content)
