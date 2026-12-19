package com.jarvis.aiagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalJarvisColors = staticCompositionLocalOf { DarkJarvisColors }

private val JarvisDarkColorScheme = darkColorScheme(
    primary = JarvisPrimaryCyan,
    onPrimary = JarvisBackground,
    primaryContainer = JarvisElevatedSurface,
    onPrimaryContainer = JarvisPrimaryCyan,
    secondary = JarvisSecondaryBlue,
    onSecondary = JarvisPrimaryText,
    secondaryContainer = JarvisElevatedSurface,
    onSecondaryContainer = JarvisPrimaryText,
    tertiary = JarvisAccentMagenta,
    onTertiary = Color.White,
    background = JarvisBackground,
    onBackground = JarvisPrimaryText,
    surface = JarvisSurface,
    onSurface = JarvisPrimaryText,
    surfaceVariant = JarvisElevatedSurface,
    onSurfaceVariant = JarvisSecondaryText,
    outline = JarvisBorderDark,
    outlineVariant = JarvisBorderDark.copy(alpha = 0.6f),
    error = JarvisError,
    onError = Color.White
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = JarvisLightPrimaryCyan,
    onPrimary = Color.White,
    primaryContainer = JarvisLightElevated,
    onPrimaryContainer = JarvisLightPrimaryText,
    secondary = JarvisLightSecondaryBlue,
    onSecondary = Color.White,
    tertiary = JarvisLightAccentMagenta,
    onTertiary = Color.White,
    background = JarvisLightBackground,
    onBackground = JarvisLightPrimaryText,
    surface = JarvisLightSurface,
    onSurface = JarvisLightPrimaryText,
    surfaceVariant = JarvisLightElevated,
    onSurfaceVariant = JarvisLightSecondaryText,
    outline = JarvisLightBorder,
    error = Color(0xFFD9304C),
    onError = Color.White
)

private val JarvisTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.9.sp
    )
)

object JarvisTheme {
    val colors: JarvisExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalJarvisColors.current
}

@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val extendedColors = if (darkTheme) DarkJarvisColors else LightJarvisColors
    val colorScheme = if (darkTheme) JarvisDarkColorScheme else JarvisLightColorScheme

    CompositionLocalProvider(LocalJarvisColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            content = content
        )
    }
}
