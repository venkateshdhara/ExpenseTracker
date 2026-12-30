package com.rupeeorbit.app.ui.theme

import android.app.Activity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

enum class OrbitThemeStyle(val label: String, val subtitle: String) {
    OBSIDIAN_PRO("Orbit Midnight", "Modern Finance • Midnight Graphite & Cobalt"),
    PURE_PEARL("Orbit Minimal", "Editorial Alabaster • Pine Teal & Copper"),
    ROYAL_SLATE("Orbit Pine Dark", "Nocturnal Pine • Mint Teal & Copper")
}

object OrbitColors {
    val SpendingRed = Color(0xFFEF4444)
    val IncomeGreen = Color(0xFF10B981)
    val TransferBlue = Color(0xFF3B82F6)
    val AmberGold = Color(0xFFD4915D)
    val PurpleCard = Color(0xFF8B5CF6)
    val JetBlack = Color(0xFF0B1018)
}

data class OrbitThemeTokens(
    val style: OrbitThemeStyle,
    val isDark: Boolean,
    val bgColor: Color,
    val bgBrush: Brush,
    val cardBg: Color,
    val cardBorder: Color,
    val cardPlinthColor: Color,
    val cardBorderWidth: Dp,
    val surfaceElevated: Color,
    val subtleDivider: Color,
    val heroBrush: Brush,
    val heroBorderColor: Color,
    val heroContentPrimary: Color,
    val heroContentSecondary: Color,
    val heroSubPillBg: Color,
    val pillTrackBg: Color,
    val pillActiveBg: Color,
    val pillActiveText: Color,
    val fabBrush: Brush,
    val fabIconTint: Color,
    val fabBorderColor: Color,
    val navBarBg: Color,
    val navActiveTint: Color,
    val spendColor: Color,
    val incomeColor: Color,
    val accentColor: Color,
    val goldAccent: Color,
    val secondaryAccent: Color,
    val statusSuccess: Color,
    val statusWarning: Color,
    val statusError: Color,
    val statusInfo: Color
)

val LocalOrbitTokens = staticCompositionLocalOf { tokensFor(OrbitThemeStyle.OBSIDIAN_PRO) }

fun tokensFor(style: OrbitThemeStyle): OrbitThemeTokens = when (style) {
    // Concept 2 — Modern Finance Dark (Brushed Graphite, Electric Cobalt, Emerald & Brushed Copper Orbit)
    OrbitThemeStyle.OBSIDIAN_PRO -> OrbitThemeTokens(
        style = style,
        isDark = true,
        bgColor = Color(0xFF0B1018),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFF0D131D), Color(0xFF090D14))),
        cardBg = Color(0xFF141B26),
        cardBorder = Color(0xFF233044),
        cardPlinthColor = Color(0xFF06090F),
        cardBorderWidth = 1.dp,
        surfaceElevated = Color(0xFF1A2332),
        subtleDivider = Color(0xFF233044).copy(alpha = 0.6f),
        heroBrush = Brush.linearGradient(listOf(Color(0xFF192436), Color(0xFF111824), Color(0xFF131E2E))),
        heroBorderColor = Color(0xFF2A3A54),
        heroContentPrimary = Color(0xFFF3F6FA),
        heroContentSecondary = Color(0xFF8B98AD),
        heroSubPillBg = Color(0x14FFFFFF),
        pillTrackBg = Color(0xFF101620),
        pillActiveBg = Color(0xFF3B82F6),
        pillActiveText = Color(0xFFFFFFFF),
        fabBrush = Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF2563EB))),
        fabIconTint = Color(0xFFFFFFFF),
        fabBorderColor = Color(0xFF60A5FA),
        navBarBg = Color(0xFF111722),
        navActiveTint = Color(0xFF60A5FA),
        spendColor = Color(0xFFEF4444),
        incomeColor = Color(0xFF10B981),
        accentColor = Color(0xFF3B82F6),
        goldAccent = Color(0xFFD4915D),
        secondaryAccent = Color(0xFF8B5CF6),
        statusSuccess = Color(0xFF10B981),
        statusWarning = Color(0xFFF59E0B),
        statusError = Color(0xFFF87171),
        statusInfo = Color(0xFF38BDF8)
    )

    // Concept 1 — Orbit Minimal Light (Warm Alabaster, Pure White Hairlines, Deep Pine Teal & Copper Orbit)
    OrbitThemeStyle.PURE_PEARL -> OrbitThemeTokens(
        style = style,
        isDark = false,
        bgColor = Color(0xFFF6F6F3),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFFF7F7F4), Color(0xFFF1F1EC))),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFE3E3DC),
        cardPlinthColor = Color(0xFFD8D8D0),
        cardBorderWidth = 1.dp,
        surfaceElevated = Color(0xFFF4F5F1),
        subtleDivider = Color(0xFFE6E6DF),
        heroBrush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFAFBF9), Color(0xFFF3F7F5))),
        heroBorderColor = Color(0xFFDDE3DF),
        heroContentPrimary = Color(0xFF111418),
        heroContentSecondary = Color(0xFF616870),
        heroSubPillBg = Color(0xFFF3F4F0),
        pillTrackBg = Color(0xFFECECE6),
        pillActiveBg = Color(0xFF0F6B5E),
        pillActiveText = Color(0xFFFFFFFF),
        fabBrush = Brush.linearGradient(listOf(Color(0xFF0F6B5E), Color(0xFF0B5248))),
        fabIconTint = Color(0xFFFFFFFF),
        fabBorderColor = Color(0xFF0F6B5E),
        navBarBg = Color(0xFAFFFFFF),
        navActiveTint = Color(0xFF0F6B5E),
        spendColor = Color(0xFFC2413B),
        incomeColor = Color(0xFF0F766E),
        accentColor = Color(0xFF0F6B5E),
        goldAccent = Color(0xFFC87A4B),
        secondaryAccent = Color(0xFF6366F1),
        statusSuccess = Color(0xFF0D7A5F),
        statusWarning = Color(0xFFB45309),
        statusError = Color(0xFFC2413B),
        statusInfo = Color(0xFF0369A1)
    )

    // Hybrid Dark Pine — Nocturnal Pine Slate + Luminous Mint Teal & Brushed Copper
    OrbitThemeStyle.ROYAL_SLATE -> OrbitThemeTokens(
        style = style,
        isDark = true,
        bgColor = Color(0xFF081412),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFF0A1815), Color(0xFF060F0D))),
        cardBg = Color(0xFF10201D),
        cardBorder = Color(0xFF1E3934),
        cardPlinthColor = Color(0xFF040A09),
        cardBorderWidth = 1.dp,
        surfaceElevated = Color(0xFF152925),
        subtleDivider = Color(0xFF1E3934).copy(alpha = 0.65f),
        heroBrush = Brush.linearGradient(listOf(Color(0xFF132A26), Color(0xFF0D1D1A), Color(0xFF172622))),
        heroBorderColor = Color(0xFF284B44),
        heroContentPrimary = Color(0xFFF2FAF8),
        heroContentSecondary = Color(0xFF8EB0A8),
        heroSubPillBg = Color(0x14FFFFFF),
        pillTrackBg = Color(0xFF0C1A17),
        pillActiveBg = Color(0xFF14B8A6),
        pillActiveText = Color(0xFF061210),
        fabBrush = Brush.linearGradient(listOf(Color(0xFF14B8A6), Color(0xFF0D9488))),
        fabIconTint = Color(0xFF061210),
        fabBorderColor = Color(0xFF2DD4BF),
        navBarBg = Color(0xFF0C1916),
        navActiveTint = Color(0xFF2DD4BF),
        spendColor = Color(0xFFEF4444),
        incomeColor = Color(0xFF2EE59D),
        accentColor = Color(0xFF14B8A6),
        goldAccent = Color(0xFFE09662),
        secondaryAccent = Color(0xFF818CF8),
        statusSuccess = Color(0xFF2EE59D),
        statusWarning = Color(0xFFFBBF24),
        statusError = Color(0xFFF87171),
        statusInfo = Color(0xFF38BDF8)
    )
}

private val OrbitTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 27.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = (-0.1).sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.3.sp)
)

@Composable
fun RupeeOrbitTheme(
    style: OrbitThemeStyle,
    content: @Composable () -> Unit
) {
    val tokens = tokensFor(style)
    val scheme = if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.pillActiveBg,
            onPrimary = tokens.pillActiveText,
            secondary = tokens.goldAccent,
            onSecondary = Color(0xFF0B1018),
            background = tokens.bgColor,
            onBackground = Color(0xFFF3F6FA),
            surface = tokens.cardBg,
            onSurface = Color(0xFFF3F6FA),
            surfaceVariant = tokens.pillTrackBg,
            onSurfaceVariant = Color(0xFF8B98AD),
            outline = tokens.cardBorder,
            error = tokens.spendColor,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = tokens.accentColor,
            onPrimary = Color.White,
            secondary = tokens.goldAccent,
            onSecondary = Color.White,
            background = tokens.bgColor,
            onBackground = Color(0xFF111418),
            surface = Color.White,
            onSurface = Color(0xFF111418),
            surfaceVariant = tokens.pillTrackBg,
            onSurfaceVariant = Color(0xFF616870),
            outline = tokens.cardBorder,
            error = tokens.spendColor,
            onError = Color.White
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !tokens.isDark
            insetsController.isAppearanceLightNavigationBars = !tokens.isDark
        }
    }

    CompositionLocalProvider(
        LocalOrbitTokens provides tokens,
        LocalContentColor provides scheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OrbitTypography,
            content = content
        )
    }
}
