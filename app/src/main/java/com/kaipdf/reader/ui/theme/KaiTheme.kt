package com.kaipdf.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IndigoDeep = Color(0xFF1E1B4B)
val IndigoPrimary = Color(0xFF4338CA)
val IndigoLight = Color(0xFF6366F1)
val SkyAccent = Color(0xFF38BDF8)
val CoralBookmark = Color(0xFFF43F5E)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF111033),
    primaryContainer = Color(0xFF2E2975),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = SkyAccent,
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF0C4A6E),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = CoralBookmark,
    background = Color(0xFF0F111A),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF161927),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF22273B),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF3B425E)
)

private val LightColors = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = CoralBookmark,
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun KaiPdfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
