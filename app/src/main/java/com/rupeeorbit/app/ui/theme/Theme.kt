package com.rupeeorbit.app.ui.theme

import android.app.Activity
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
    OBSIDIAN_PRO("NeoPOP Carbon", "CRED-Inspired Matte Black • Brass Gold"),
    PURE_PEARL("NeoPOP Ivory", "Editorial Warm Ivory • Obsidian Ink"),
    ROYAL_SLATE("Club Emerald", "Deep Velvet Emerald • Champagne Gold")
}

object OrbitColors {
    val SpendingRed = Color(0xFFFF3B30)
    val IncomeGreen = Color(0xFF00D084)
    val TransferBlue = Color(0xFF38BDF8)
    val AmberGold = Color(0xFFE5C07B)
    val PurpleCard = Color(0xFF8B5CF6)
    val JetBlack = Color(0xFF0D0D0D)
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
    val goldAccent: Color
)

val LocalOrbitTokens = staticCompositionLocalOf { tokensFor(OrbitThemeStyle.OBSIDIAN_PRO) }

fun tokensFor(style: OrbitThemeStyle): OrbitThemeTokens = when (style) {
    OrbitThemeStyle.OBSIDIAN_PRO -> OrbitThemeTokens(
        style = style,
        isDark = true,
        bgColor = Color(0xFF0B0B0D),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFF0D0D10), Color(0xFF09090B))),
        cardBg = Color(0xFF16161A),
        cardBorder = Color(0xFF2B2B33),
        cardPlinthColor = Color(0xFF000000),
        cardBorderWidth = 1.dp,
        heroBrush = Brush.linearGradient(listOf(Color(0xFF1E1E24), Color(0xFF111115), Color(0xFF1A1710))),
        heroBorderColor = Color(0xFF3A3424),
        heroContentPrimary = Color(0xFFF8F8FA),
        heroContentSecondary = Color(0xFF9A9CA6),
        heroSubPillBg = Color(0xFF222229),
        pillTrackBg = Color(0xFF131317),
        pillActiveBg = Color(0xFFF5F5F7),
        pillActiveText = Color(0xFF0B0B0D),
        fabBrush = Brush.linearGradient(listOf(Color(0xFFF7F7FA), Color(0xFFE6E4DC))),
        fabIconTint = Color(0xFF0B0B0D),
        fabBorderColor = Color(0xFF0B0B0D),
        navBarBg = Color(0xFF121215),
        navActiveTint = Color(0xFFE5C07B),
        spendColor = Color(0xFFFF3B30),
        incomeColor = Color(0xFF00D084),
        accentColor = Color(0xFF60A5FA),
        goldAccent = Color(0xFFE5C07B)
    )

    OrbitThemeStyle.PURE_PEARL -> OrbitThemeTokens(
        style = style,
        isDark = false,
        bgColor = Color(0xFFF3F0E9),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFFF5F2EB), Color(0xFFEEEAE1))),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFF19191D),
        cardPlinthColor = Color(0xFF19191D),
        cardBorderWidth = 1.dp,
        heroBrush = Brush.linearGradient(listOf(Color(0xFF161619), Color(0xFF0D0D10), Color(0xFF1F1C14))),
        heroBorderColor = Color(0xFF332D20),
        heroContentPrimary = Color(0xFFFFFFFF),
        heroContentSecondary = Color(0xFFA6A8B2),
        heroSubPillBg = Color(0x1CFFFFFF),
        pillTrackBg = Color(0xFFE6E2D8),
        pillActiveBg = Color(0xFF121215),
        pillActiveText = Color(0xFFFFFFFF),
        fabBrush = Brush.linearGradient(listOf(Color(0xFF121215), Color(0xFF232329))),
        fabIconTint = Color(0xFFE5C07B),
        fabBorderColor = Color(0xFFF3F0E9),
        navBarBg = Color(0xFFFFFFFF),
        navActiveTint = Color(0xFF121215),
        spendColor = Color(0xFFE11D48),
        incomeColor = Color(0xFF059669),
        accentColor = Color(0xFF2563EB),
        goldAccent = Color(0xFFB48832)
    )

    OrbitThemeStyle.ROYAL_SLATE -> OrbitThemeTokens(
        style = style,
        isDark = true,
        bgColor = Color(0xFF071310),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFF081713), Color(0xFF050F0C))),
        cardBg = Color(0xFF0E211C),
        cardBorder = Color(0xFF1F3E35),
        cardPlinthColor = Color(0xFF030907),
        cardBorderWidth = 1.dp,
        heroBrush = Brush.linearGradient(listOf(Color(0xFF122C25), Color(0xFF0B1C17), Color(0xFF1A241A))),
        heroBorderColor = Color(0xFF2D594B),
        heroContentPrimary = Color(0xFFF4FAF7),
        heroContentSecondary = Color(0xFF8FB4A8),
        heroSubPillBg = Color(0x18FFFFFF),
        pillTrackBg = Color(0xFF0B1B16),
        pillActiveBg = Color(0xFFE8C26E),
        pillActiveText = Color(0xFF0A1410),
        fabBrush = Brush.linearGradient(listOf(Color(0xFFE8C26E), Color(0xFFD1A447))),
        fabIconTint = Color(0xFF0A1410),
        fabBorderColor = Color(0xFF071310),
        navBarBg = Color(0xFF0B1B17),
        navActiveTint = Color(0xFFE8C26E),
        spendColor = Color(0xFFFF3B30),
        incomeColor = Color(0xFF2EE59D),
        accentColor = Color(0xFF38BDF8),
        goldAccent = Color(0xFFE8C26E)
    )
}

private val OrbitTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.Black, fontSize = 28.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = (-0.1).sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.4.sp)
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
            onSecondary = Color(0xFF0B0B0D),
            background = tokens.bgColor,
            onBackground = Color(0xFFF6F6F8),
            surface = tokens.cardBg,
            onSurface = Color(0xFFF6F6F8),
            surfaceVariant = tokens.pillTrackBg,
            onSurfaceVariant = Color(0xFF9497A1),
            outline = tokens.cardBorder,
            error = tokens.spendColor,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF121215),
            onPrimary = Color.White,
            secondary = Color(0xFF059669),
            onSecondary = Color.White,
            background = tokens.bgColor,
            onBackground = Color(0xFF121215),
            surface = Color.White,
            onSurface = Color(0xFF121215),
            surfaceVariant = tokens.pillTrackBg,
            onSurfaceVariant = Color(0xFF5D5F66),
            outline = tokens.cardBorder,
            error = Color(0xFFE11D48),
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

    CompositionLocalProvider(LocalOrbitTokens provides tokens) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OrbitTypography,
            content = content
        )
    }
}
