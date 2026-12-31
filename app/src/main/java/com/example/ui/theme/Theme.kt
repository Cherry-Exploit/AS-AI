package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class EngineColors(
    val astra: Color,
    val astraContainer: Color,
    val opus: Color,
    val opusContainer: Color,
    val codeBackground: Color,
    val codeHeader: Color,
    val codeText: Color,
    val subtleBorder: Color,
    val heroBg: Color,
    val userBubble: Color,
    val isDark: Boolean
)

val DarkEngineColors = EngineColors(
    astra = AstraCyan,
    astraContainer = AstraCyanContainerDark,
    opus = OpusAmber,
    opusContainer = OpusAmberContainerDark,
    codeBackground = ObsidianCodeBg,
    codeHeader = ObsidianSurfaceHigh,
    codeText = Color(0xFFE2E8F0),
    subtleBorder = ObsidianBorder,
    heroBg = ObsidianBg,
    userBubble = ObsidianSurfaceHighest,
    isDark = true
)

val LightEngineColors = EngineColors(
    astra = AstraCyanLight,
    astraContainer = AstraCyanContainerLight,
    opus = OpusAmberLight,
    opusContainer = OpusAmberContainerLight,
    codeBackground = AtelierCodeBg,
    codeHeader = Color(0xFF1A2030),
    codeText = Color(0xFFE2E8F0),
    subtleBorder = AtelierBorder,
    heroBg = AtelierBg,
    userBubble = AtelierSurfaceHigh,
    isDark = false
)

val LocalEngineColors = staticCompositionLocalOf { DarkEngineColors }

private val DarkColorScheme = darkColorScheme(
    primary = AstraCyan,
    onPrimary = ObsidianBg,
    primaryContainer = AstraCyanContainerDark,
    onPrimaryContainer = AstraCyan,
    secondary = OpusAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = OpusAmberContainerDark,
    onSecondaryContainer = OpusAmber,
    tertiary = Color(0xFF9EE8D0),
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2B3248),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1F2433),
    error = SignalErrorDark,
    onError = ObsidianBg,
    errorContainer = SignalErrorContainerDark,
    onErrorContainer = SignalErrorDark
)

private val LightColorScheme = lightColorScheme(
    primary = AstraCyanLight,
    onPrimary = Color.White,
    primaryContainer = AstraCyanContainerLight,
    onPrimaryContainer = Color(0xFF004B52),
    secondary = OpusAmberLight,
    onSecondary = Color.White,
    secondaryContainer = OpusAmberContainerLight,
    onSecondaryContainer = Color(0xFF6B3C05),
    tertiary = Color(0xFF1D6B5D),
    background = AtelierBg,
    onBackground = AtelierTextPrimary,
    surface = AtelierSurface,
    onSurface = AtelierTextPrimary,
    surfaceVariant = AtelierSurfaceHigh,
    onSurfaceVariant = AtelierTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AtelierBg,
    surfaceContainer = AtelierSurfaceHigh,
    surfaceContainerHigh = AtelierSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD8DEE9),
    outline = AtelierBorder,
    outlineVariant = Color(0xFFE5E9F1),
    error = SignalErrorLight,
    onError = Color.White,
    errorContainer = SignalErrorContainerLight,
    onErrorContainer = SignalErrorLight
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AstraOpusTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val engineColors = if (darkTheme) DarkEngineColors else LightEngineColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalEngineColors provides engineColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
