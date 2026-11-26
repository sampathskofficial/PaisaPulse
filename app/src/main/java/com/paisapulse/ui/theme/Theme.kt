package com.paisapulse.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Apple-inspired system palette. Values follow the familiar iOS system colors (light / dark variants)
 * so the app reads as calm, bright and native-feeling on top of the frosted-glass surfaces.
 */
object Palette {
    // Light
    val Blue = Color(0xFF007AFF)
    val Green = Color(0xFF34C759)
    val Orange = Color(0xFFFF9500)
    val Red = Color(0xFFFF3B30)
    val Yellow = Color(0xFFFFCC00)
    val Purple = Color(0xFFAF52DE)
    val Pink = Color(0xFFFF2D55)
    val Teal = Color(0xFF30B0C7)
    val Indigo = Color(0xFF5856D6)
    val Mint = Color(0xFF00C7BE)
    val Gray = Color(0xFF8E8E93)
    val Cyan = Color(0xFF32ADE6)

    // Dark
    val BlueDark = Color(0xFF0A84FF)
    val GreenDark = Color(0xFF30D158)
    val OrangeDark = Color(0xFFFF9F0A)
    val RedDark = Color(0xFFFF453A)
    val YellowDark = Color(0xFFFFD60A)
    val PurpleDark = Color(0xFFBF5AF2)
    val PinkDark = Color(0xFFFF375F)
    val TealDark = Color(0xFF40C8E0)
    val IndigoDark = Color(0xFF5E5CE6)
    val MintDark = Color(0xFF63E6E2)
    val GrayDark = Color(0xFF98989D)
    val CyanDark = Color(0xFF64D2FF)

    val GroupedBg = Color(0xFFF2F2F7)
    val Label = Color(0xFF000000)
    val SecondaryLabel = Color(0xFF6C6C70)
    val LabelDark = Color(0xFFFFFFFF)
    val SecondaryLabelDark = Color(0xFF98989F)
}

/** Brand / glass tokens that Material's color scheme has no slot for. */
@Immutable
data class PulseColors(
    val isDark: Boolean,
    /** Interactive tint (buttons, links, selected tab). */
    val accent: Color,
    val accentSoft: Color,
    /** Positive money states (on track, refunds). */
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val aware: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    /** Hairline separators. */
    val border: Color,
    /** Opaque-ish card fallbacks (dialogs, sheets). */
    val card: Color,
    val cardHigh: Color,
    // Glass
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassEdgeTop: Color,
    val glassEdgeBottom: Color,
    val glassShine: Color,
    val glassShadow: Color,
    // Background mesh
    val backdropBase: Color,
    val blobs: List<Color>,
    val chart: List<Color>,
)

private val LightPulse = PulseColors(
    isDark = false,
    accent = Palette.Blue,
    accentSoft = Palette.Blue.copy(alpha = 0.12f),
    success = Color(0xFF1FA54A),
    successSoft = Palette.Green.copy(alpha = 0.16f),
    warning = Palette.Orange,
    warningSoft = Palette.Orange.copy(alpha = 0.14f),
    error = Palette.Red,
    errorSoft = Palette.Red.copy(alpha = 0.12f),
    aware = Color(0xFFE0A800),
    textSecondary = Palette.SecondaryLabel,
    textTertiary = Color(0xFFAEAEB2),
    border = Color(0x2E3C3C43),
    card = Color(0xFFFFFFFF),
    cardHigh = Color(0xFFF2F2F7),
    glassFill = Color(0x9EFFFFFF),
    glassFillStrong = Color(0xD9FFFFFF),
    glassEdgeTop = Color(0xF2FFFFFF),
    glassEdgeBottom = Color(0x66FFFFFF),
    glassShine = Color(0x73FFFFFF),
    glassShadow = Color(0x1A1C2440),
    backdropBase = Color(0xFFEEF1F8),
    blobs = listOf(
        Color(0xFF9EC5FF), // sky
        Color(0xFFD7C4FF), // lavender
        Color(0xFFA8EBD8), // mint
        Color(0xFFFFC9DA), // blush
        Color(0xFFFFE3B3), // peach
    ),
    chart = listOf(
        Palette.Orange, Palette.Green, Palette.Blue, Palette.Pink, Palette.Purple,
        Palette.Teal, Palette.Red, Palette.Mint, Palette.Indigo, Palette.Gray,
    ),
)

private val DarkPulse = PulseColors(
    isDark = true,
    accent = Palette.BlueDark,
    accentSoft = Palette.BlueDark.copy(alpha = 0.20f),
    success = Palette.GreenDark,
    successSoft = Palette.GreenDark.copy(alpha = 0.18f),
    warning = Palette.OrangeDark,
    warningSoft = Palette.OrangeDark.copy(alpha = 0.18f),
    error = Palette.RedDark,
    errorSoft = Palette.RedDark.copy(alpha = 0.18f),
    aware = Palette.YellowDark,
    textSecondary = Palette.SecondaryLabelDark,
    textTertiary = Color(0xFF636366),
    border = Color(0x33FFFFFF),
    card = Color(0xFF1C1C1E),
    cardHigh = Color(0xFF2C2C2E),
    glassFill = Color(0x1FFFFFFF),
    glassFillStrong = Color(0xB31C1C1E),
    glassEdgeTop = Color(0x52FFFFFF),
    glassEdgeBottom = Color(0x0FFFFFFF),
    glassShine = Color(0x1AFFFFFF),
    glassShadow = Color(0x66000000),
    backdropBase = Color(0xFF05060A),
    blobs = listOf(
        Color(0xFF1D3A8A), // deep blue
        Color(0xFF4B2A85), // violet
        Color(0xFF0D5A57), // teal
        Color(0xFF6B1F4F), // plum
        Color(0xFF6A3B12), // amber
    ),
    chart = listOf(
        Palette.OrangeDark, Palette.GreenDark, Palette.BlueDark, Palette.PinkDark, Palette.PurpleDark,
        Palette.TealDark, Palette.RedDark, Palette.MintDark, Palette.IndigoDark, Palette.GrayDark,
    ),
)

val LocalPulseColors = staticCompositionLocalOf { LightPulse }

private val LightScheme = lightColorScheme(
    primary = Palette.Blue,
    onPrimary = Color.White,
    primaryContainer = Palette.Blue.copy(alpha = 0.12f),
    onPrimaryContainer = Palette.Blue,
    secondary = Palette.Green,
    onSecondary = Color.White,
    secondaryContainer = Palette.Blue.copy(alpha = 0.12f),
    onSecondaryContainer = Palette.Blue,
    background = Palette.GroupedBg,
    onBackground = Palette.Label,
    surface = Color.White,
    onSurface = Palette.Label,
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Palette.SecondaryLabel,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFF2F2F7),
    surfaceContainerLow = Color(0xFFF9F9FB),
    surfaceContainerLowest = Color.White,
    outline = Color(0xFFC6C6C8),
    outlineVariant = Color(0x2E3C3C43),
    error = Palette.Red,
    onError = Color.White,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.BlueDark,
    onPrimary = Color.White,
    primaryContainer = Palette.BlueDark.copy(alpha = 0.22f),
    onPrimaryContainer = Color(0xFF9CCBFF),
    secondary = Palette.GreenDark,
    onSecondary = Color.Black,
    secondaryContainer = Palette.BlueDark.copy(alpha = 0.22f),
    onSecondaryContainer = Color(0xFF9CCBFF),
    background = Color.Black,
    onBackground = Palette.LabelDark,
    surface = Color(0xFF1C1C1E),
    onSurface = Palette.LabelDark,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Palette.SecondaryLabelDark,
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF3A3A3C),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainerLowest = Color.Black,
    outline = Color(0xFF545458),
    outlineVariant = Color(0x33FFFFFF),
    error = Palette.RedDark,
    onError = Color.White,
)

private val Sans = FontFamily.SansSerif

/**
 * iOS-style type ramp (Large Title 34 / Title 28-20 / Headline 17 / Body 17 / Subhead 15 / Footnote 13 /
 * Caption 12) mapped onto Material slots. Big money figures are bold with tight tracking and tabular digits.
 */
val PulseTypography = Typography(
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 58.sp, letterSpacing = (-1.6).sp, fontFeatureSettings = "tnum"),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.1).sp, fontFeatureSettings = "tnum"),
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp, fontFeatureSettings = "tnum"),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 41.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 41.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.4).sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-0.4).sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.2).sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = (-0.08).sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.2).sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = (-0.08).sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 13.sp, letterSpacing = 0.07.sp),
)

/** Continuous-looking large radii, as on iOS. */
val PulseShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

/** 4-pt spacing scale. */
object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screen = 16.dp
    /** Space reserved under scrolling content for the floating tab bar. */
    val tabBarClearance = 112.dp
}

@Composable
fun PaisaPulseTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    CompositionLocalProvider(LocalPulseColors provides if (darkTheme) DarkPulse else LightPulse) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = PulseTypography,
            shapes = PulseShapes,
            content = content,
        )
    }
}

object PulseTheme {
    val colors: PulseColors @Composable get() = LocalPulseColors.current
}
