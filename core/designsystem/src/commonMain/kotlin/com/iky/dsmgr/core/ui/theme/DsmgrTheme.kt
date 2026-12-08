package com.iky.dsmgr.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class DsmgrExtendedColors(
    val headerTint: Color,
    val headerTitle: Color,
    val headerSubtitle: Color,
    val headerButtonBg: Color,
    val sheetCanvas: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val iconBadgeBg: Color,
    val iconBadgeTint: Color,
    val dockSurface: Color,
    val dockBorder: Color,
    val statusSuccess: Color,
    val statusWarning: Color,
    val statusInfo: Color,
    val progressStart: Color,
    val progressEnd: Color,
    val progressTrack: Color,
    val accentBlue: Color,
    val accentSky: Color,
    val accentGreen: Color,
    val accentAmber: Color,
    val accentPink: Color,
    val accentMagenta: Color,
    val accentViolet: Color,
    val accentTeal: Color,
    val accentSlate: Color,
    val accentBadgeAlpha: Float,
)

private val LightExtendedColors = DsmgrExtendedColors(
    headerTint = Color(0xFFDFE9FB),
    headerTitle = Color(0xFF143572),
    headerSubtitle = Color(0xFF536C96),
    headerButtonBg = Color(0xFFC9DBFA),
    sheetCanvas = Color(0xFFF5F7FC),
    cardSurface = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFE7EEF8),
    iconBadgeBg = Color(0xFFEAF1FD),
    iconBadgeTint = Color(0xFF1B438F),
    dockSurface = Color(0xFAFFFFFF),
    dockBorder = Color(0xFFDCE6F7),
    statusSuccess = Color(0xFF16A34A),
    statusWarning = Color(0xFFD97706),
    statusInfo = Color(0xFF0284C7),
    progressStart = Color(0xFF1D4ED8),
    progressEnd = Color(0xFF0EA5E9),
    progressTrack = Color(0xFFE5EEFC),
    accentBlue = Color(0xFF2563EB),
    accentSky = Color(0xFF0284C7),
    accentGreen = Color(0xFF16A34A),
    accentAmber = Color(0xFFD97706),
    accentPink = Color(0xFFEC4899),
    accentMagenta = Color(0xFFDB2777),
    accentViolet = Color(0xFF7C3AED),
    accentTeal = Color(0xFF0D9488),
    accentSlate = Color(0xFF475569),
    accentBadgeAlpha = 0.12f,
)

private val DarkExtendedColors = DsmgrExtendedColors(
    headerTint = Color(0xFF101B32),
    headerTitle = Color(0xFFE2ECFF),
    headerSubtitle = Color(0xFF8BA4CE),
    headerButtonBg = Color(0xFF1C2E52),
    sheetCanvas = Color(0xFF0B1120),
    cardSurface = Color(0xFF131D31),
    cardBorder = Color(0xFF1F2F4C),
    iconBadgeBg = Color(0xFF1B2B4A),
    iconBadgeTint = Color(0xFF8CC0FF),
    dockSurface = Color(0xF5152036),
    dockBorder = Color(0xFF253759),
    statusSuccess = Color(0xFF4ADE80),
    statusWarning = Color(0xFFFBBF24),
    statusInfo = Color(0xFF38BDF8),
    progressStart = Color(0xFF60A5FA),
    progressEnd = Color(0xFF22D3EE),
    progressTrack = Color(0xFF1E2D4A),
    accentBlue = Color(0xFF60A5FA),
    accentSky = Color(0xFF38BDF8),
    accentGreen = Color(0xFF4ADE80),
    accentAmber = Color(0xFFFBBF24),
    accentPink = Color(0xFFF472B6),
    accentMagenta = Color(0xFFE879F9),
    accentViolet = Color(0xFFA78BFA),
    accentTeal = Color(0xFF2DD4BF),
    accentSlate = Color(0xFF94A3B8),
    accentBadgeAlpha = 0.18f,
)

val LocalDsmgrColors = staticCompositionLocalOf { LightExtendedColors }

/**
 * Extra bottom padding injected by the mobile floating dock so scrollable pages never get obscured.
 */
val LocalFloatingBarBottomPadding = staticCompositionLocalOf<Dp> { 0.dp }

/**
 * True when running in compact/mobile shell where Ops tools already have an outer OpsToolTopBar.
 */
val LocalIsCompactScreen = staticCompositionLocalOf { false }

/**
 * True when a full-screen modal overlay (e.g. AI Assistant) is covering the underlying tab,
 * allowing background polling loops to pause cleanly.
 */
val LocalPollingPaused = compositionLocalOf { false }
val LocalGlobalRefreshTick = compositionLocalOf { 0 }

val dsmgrColors: DsmgrExtendedColors
    @Composable get() = LocalDsmgrColors.current

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE7FE),
    onPrimaryContainer = Color(0xFF102A63),
    secondary = Color(0xFF0E7490),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF6D28D9),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF3B0764),
    background = Color(0xFFF5F7FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEBF1FA),
    onSurfaceVariant = Color(0xFF5A6B84),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF2F6FD),
    surfaceContainerHigh = Color(0xFFE8EFFB),
    surfaceContainerHighest = Color(0xFFDDE7F8),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE6ECF5),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CB2FF),
    onPrimary = Color(0xFF07255C),
    primaryContainer = Color(0xFF17305F),
    onPrimaryContainer = Color(0xFFDCE7FE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF10354D),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF2E1065),
    tertiaryContainer = Color(0xFF311B66),
    onTertiaryContainer = Color(0xFFEDE9FE),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF131D31),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1C2A44),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF0D1424),
    surfaceContainerLow = Color(0xFF131D31),
    surfaceContainer = Color(0xFF172338),
    surfaceContainerHigh = Color(0xFF1E2D47),
    surfaceContainerHighest = Color(0xFF263858),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1F2E49),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF5B171D),
    onErrorContainer = Color(0xFFFECACA),
)

private val DsmgrShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val DsmgrTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun DsmgrTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    CompositionLocalProvider(LocalDsmgrColors provides extended) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            shapes = DsmgrShapes,
            typography = DsmgrTypography,
            content = content,
        )
    }
}
