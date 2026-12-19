package com.jarvis.aiagent.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Core requested dark-mode palette tokens
val JarvisBackground = Color(0xFF050812)
val JarvisSurface = Color(0xFF0C1424)
val JarvisElevatedSurface = Color(0xFF142238)
val JarvisPrimaryCyan = Color(0xFF00D9FF)
val JarvisSecondaryBlue = Color(0xFF268BFF)
val JarvisAccentMagenta = Color(0xFFFF36B8)
val JarvisPrimaryText = Color(0xFFF2F7FF)
val JarvisSecondaryText = Color(0xFF8496AE)
val JarvisSuccess = Color(0xFF22D3A6)
val JarvisWarning = Color(0xFFFFB547)
val JarvisError = Color(0xFFFF526B)

// Subtle borders and overlays derived from primary tokens
val JarvisBorderDark = Color(0xFF1F3350)
val JarvisCyanBorder = Color(0x5500D9FF)
val JarvisMagentaBorder = Color(0x55FF36B8)
val JarvisCardTint = Color(0xFF0E182B)

// Light mode tokens (optional alternative; dark mode is default)
val JarvisLightBackground = Color(0xFFF3F7FC)
val JarvisLightSurface = Color(0xFFFFFFFF)
val JarvisLightElevated = Color(0xFFE7EFFA)
val JarvisLightPrimaryCyan = Color(0xFF0088B8)
val JarvisLightSecondaryBlue = Color(0xFF1A6AD4)
val JarvisLightAccentMagenta = Color(0xFFD61F94)
val JarvisLightPrimaryText = Color(0xFF0A1424)
val JarvisLightSecondaryText = Color(0xFF4F647E)
val JarvisLightBorder = Color(0xFFC5D5E8)

@Immutable
data class JarvisExtendedColors(
    val background: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val cyan: Color,
    val blue: Color,
    val magenta: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val border: Color,
    val cyanBorder: Color,
    val magentaBorder: Color,
    val isDark: Boolean
)

val DarkJarvisColors = JarvisExtendedColors(
    background = JarvisBackground,
    surface = JarvisSurface,
    elevatedSurface = JarvisElevatedSurface,
    cyan = JarvisPrimaryCyan,
    blue = JarvisSecondaryBlue,
    magenta = JarvisAccentMagenta,
    primaryText = JarvisPrimaryText,
    secondaryText = JarvisSecondaryText,
    success = JarvisSuccess,
    warning = JarvisWarning,
    error = JarvisError,
    border = JarvisBorderDark,
    cyanBorder = JarvisCyanBorder,
    magentaBorder = JarvisMagentaBorder,
    isDark = true
)

val LightJarvisColors = JarvisExtendedColors(
    background = JarvisLightBackground,
    surface = JarvisLightSurface,
    elevatedSurface = JarvisLightElevated,
    cyan = JarvisLightPrimaryCyan,
    blue = JarvisLightSecondaryBlue,
    magenta = JarvisLightAccentMagenta,
    primaryText = JarvisLightPrimaryText,
    secondaryText = JarvisLightSecondaryText,
    success = Color(0xFF0FA87E),
    warning = Color(0xFFD48806),
    error = Color(0xFFD9304C),
    border = JarvisLightBorder,
    cyanBorder = JarvisLightPrimaryCyan.copy(alpha = 0.4f),
    magentaBorder = JarvisLightAccentMagenta.copy(alpha = 0.4f),
    isDark = false
)
