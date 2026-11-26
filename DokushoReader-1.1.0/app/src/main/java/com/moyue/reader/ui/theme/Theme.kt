package com.moyue.reader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.moyue.reader.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = Pine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E9E1),
    onPrimaryContainer = Ink,
    secondary = Clay,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1E1D0),
    onSecondaryContainer = Color(0xFF3A2817),
    tertiary = Color(0xFF5F6F54),
    background = Paper,
    onBackground = Ink,
    surface = PaperSurface,
    onSurface = Ink,
    surfaceVariant = PaperDeep,
    onSurfaceVariant = Muted,
    outline = Color(0xFFC9C1B3),
    outlineVariant = Color(0xFFE3DACB),
    error = Danger,
)

private val DarkColors = darkColorScheme(
    primary = PineLight,
    onPrimary = Color(0xFF103128),
    primaryContainer = Color(0xFF28473D),
    onPrimaryContainer = Color(0xFFD6ECE3),
    secondary = Color(0xFFD3A374),
    onSecondary = Color(0xFF3A2817),
    secondaryContainer = Color(0xFF4A3827),
    onSecondaryContainer = Color(0xFFF5DFC7),
    tertiary = Color(0xFFAFC0A2),
    background = Night,
    onBackground = Color(0xFFE4E8E4),
    surface = NightSurface,
    onSurface = Color(0xFFE4E8E4),
    surfaceVariant = NightElevated,
    onSurfaceVariant = MutedNight,
    outline = Color(0xFF4A544D),
    outlineVariant = Color(0xFF303832),
    error = Color(0xFFF2B8B5),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
)

@Composable
fun MoYueTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content,
    )
}
