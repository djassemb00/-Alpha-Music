package com.djassemb00.alphamusic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val BrandPurple = Color(0xFF5B3DF5)
private val BrandPurpleDark = Color(0xFFB3A8FF)
private val BrandTeal = Color(0xFF00BFA6)

private val LightColors = lightColorScheme(
    primary = BrandPurple,
    onPrimary = Color.White,
    secondary = BrandTeal,
    onSecondary = Color.White,
    background = Color(0xFFFAFAFF),
    surface = Color(0xFFFAFAFF),
    onSurface = Color(0xFF1A1A2E),
    surfaceVariant = Color(0xFFECECF6),
    onSurfaceVariant = Color(0xFF55556B),
)

private val DarkColors = darkColorScheme(
    primary = BrandPurpleDark,
    onPrimary = Color(0xFF1A1040),
    secondary = BrandTeal,
    onSecondary = Color(0xFF00332C),
    background = Color(0xFF101018),
    surface = Color(0xFF101018),
    onSurface = Color(0xFFF2F2FA),
    surfaceVariant = Color(0xFF26263A),
    onSurfaceVariant = Color(0xFFB8B8CC),
)

private val AppTypography = Typography(
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = Typography().labelSmall.copy(letterSpacing = 0.4.sp),
)

/** Pure-black palette for OLED screens — the AMOLED theme option. */
private val AmoledColors = DarkColors.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF141419),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainer = Color(0xFF0A0A0C),
    surfaceContainerHigh = Color(0xFF101014),
    surfaceContainerHighest = Color(0xFF16161B),
)

@Composable
fun AlphaMusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Color? = null,
    amoled: Boolean = false,
    accentColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val base = when {
        amoled && darkTheme -> AmoledColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    // Dynamic artwork color wins, then the manual accent (#25).
    val accent = dynamicColor ?: accentColor
    val colorScheme = if (accent != null) {
        base.copy(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.45f) {
                Color(0xFF141420)
            } else {
                Color.White
            },
        )
    } else {
        base
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content,
    )
}
