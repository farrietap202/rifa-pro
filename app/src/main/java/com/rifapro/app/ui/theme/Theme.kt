package com.rifapro.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rifapro.app.data.ThemeMode

@Immutable
data class RifaSemanticColors(
    val freeBg: Color,
    val freeFg: Color,
    val freeBorder: Color,
    val reservedBg: Color,
    val reservedFg: Color,
    val reservedBorder: Color,
    val paidBg: Color,
    val paidFg: Color,
    val paidBorder: Color,
    val requestedBg: Color,
    val requestedFg: Color,
    val gold: Color,
    val goldSoft: Color,
    val cardBorder: Color,
    val whatsapp: Color
)

private val LightSemantic = RifaSemanticColors(
    freeBg = Color(0xFFE3F5EE),
    freeFg = Color(0xFF0A4D3A),
    freeBorder = Color(0xFF7CD1B4),
    reservedBg = Color(0xFFFEF3C7),
    reservedFg = Color(0xFF92400E),
    reservedBorder = Color(0xFFF59E0B),
    paidBg = Color(0xFFFEE2E2),
    paidFg = Color(0xFF991B1B),
    paidBorder = Color(0xFFEF4444),
    requestedBg = Color(0xFFE0E7FF),
    requestedFg = Color(0xFF3730A3),
    gold = Color(0xFFD97706),
    goldSoft = Color(0xFFFEF3C7),
    cardBorder = Color(0xFFD9E3DE),
    whatsapp = Color(0xFF16A34A)
)

private val DarkSemantic = RifaSemanticColors(
    freeBg = Color(0xFF123228),
    freeFg = Color(0xFFA7F3D0),
    freeBorder = Color(0xFF287A60),
    reservedBg = Color(0xFF3A2B0D),
    reservedFg = Color(0xFFFCD34D),
    reservedBorder = Color(0xFFB48118),
    paidBg = Color(0xFF381A1C),
    paidFg = Color(0xFFFCA5A5),
    paidBorder = Color(0xFF9A343A),
    requestedBg = Color(0xFF1E2247),
    requestedFg = Color(0xFFC7D2FE),
    gold = Color(0xFFFBBF24),
    goldSoft = Color(0xFF3B2D0B),
    cardBorder = Color(0xFF253730),
    whatsapp = Color(0xFF22C55E)
)

val LocalRifaColors = staticCompositionLocalOf { LightSemantic }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0B7A5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCEF2E6),
    onPrimaryContainer = Color(0xFF04291E),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF452300),
    tertiary = Color(0xFF3B82F6),
    onTertiary = Color.White,
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF0F201A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F201A),
    surfaceVariant = Color(0xFFEAF0ED),
    onSurfaceVariant = Color(0xFF536B61),
    outline = Color(0xFFC5D3CC),
    outlineVariant = Color(0xFFDDE6E1),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF05241A),
    primaryContainer = Color(0xFF0F4A38),
    onPrimaryContainer = Color(0xFFBEF7E1),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF2B1900),
    secondaryContainer = Color(0xFF473208),
    onSecondaryContainer = Color(0xFFFDE68A),
    tertiary = Color(0xFF93C5FD),
    onTertiary = Color(0xFF072347),
    background = Color(0xFF0B110F),
    onBackground = Color(0xFFEEF6F3),
    surface = Color(0xFF141F1B),
    onSurface = Color(0xFFEEF6F3),
    surfaceVariant = Color(0xFF1D2B26),
    onSurfaceVariant = Color(0xFF94ABA2),
    outline = Color(0xFF385047),
    outlineVariant = Color(0xFF23342E),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF4A181B),
    onErrorContainer = Color(0xFFFECACA)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp
    )
)

@Composable
fun RifaProTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (isDark) DarkColorScheme else LightColorScheme
    val semantic = if (isDark) DarkSemantic else LightSemantic

    CompositionLocalProvider(LocalRifaColors provides semantic) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            content = content
        )
    }
}

object RifaTheme {
    val colors: RifaSemanticColors
        @Composable get() = LocalRifaColors.current
}
