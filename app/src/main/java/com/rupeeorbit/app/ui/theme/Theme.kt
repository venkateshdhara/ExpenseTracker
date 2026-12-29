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
    PURE_PEARL("Pure Pearl", "Crisp Play Store Light • High Contrast"),
    OBSIDIAN_PRO("Obsidian Pro", "Matte Graphite Dark • Emerald Accent"),
    ROYAL_SLATE("Royal Slate", "Tailored Midnight Navy • Champagne Gold")
}

object OrbitColors {
    val SpendingRed = Color(0xFFDC2626)
    val IncomeGreen = Color(0xFF16A34A)
    val TransferBlue = Color(0xFF2563EB)
    val AmberGold = Color(0xFFD97706)
    val PurpleCard = Color(0xFF6D28D9)
    val JetBlack = Color(0xFF111827)
}

data class OrbitThemeTokens(
    val style: OrbitThemeStyle,
    val isDark: Boolean,
    val bgColor: Color,
    val bgBrush: Brush,
    val cardBg: Color,
    val cardBorder: Color,
    val cardBorderWidth: Dp,
    val heroBrush: Brush,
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
    val accentColor: Color
)

val LocalOrbitTokens = staticCompositionLocalOf { tokensFor(OrbitThemeStyle.PURE_PEARL) }

fun tokensFor(style: OrbitThemeStyle): OrbitThemeTokens = when (style) {
    OrbitThemeStyle.PURE_PEARL -> OrbitThemeTokens(
        style = style,
        isDark = false,
        bgColor = Color(0xFFF5F7FA),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFFF5F7FA), Color(0xFFF5F7FA))),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFE5E9F0),
        cardBorderWidth = 0.8.dp,
        heroBrush = Brush.linearGradient(listOf(Color(0xFF111827), Color(0xFF1F2937))),
        heroContentPrimary = Color(0xFFFFFFFF),
        heroContentSecondary = Color(0xFF9CA3AF),
        heroSubPillBg = Color(0x1AFFFFFF),
        pillTrackBg = Color(0xFFECEFF4),
        pillActiveBg = Color(0xFFFFFFFF),
        pillActiveText = Color(0xFF111827),
        fabBrush = Brush.linearGradient(listOf(Color(0xFF111827), Color(0xFF111827))),
        fabIconTint = Color(0xFFFFFFFF),
        fabBorderColor = Color(0xFFF5F7FA),
        navBarBg = Color(0xFFFFFFFF),
        navActiveTint = Color(0xFF111827),
        spendColor = Color(0xFFDC2626),
        incomeColor = Color(0xFF16A34A),
        accentColor = Color(0xFF2563EB)
    )

    OrbitThemeStyle.OBSIDIAN_PRO -> OrbitThemeTokens(
        style = style,
        isDark = true,
        bgColor = Color(0xFF0C0E12),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFF0C0E12), Color(0xFF0C0E12))),
        cardBg = Color(0xFF161920),
        cardBorder = Color(0xFF262B36),
        cardBorderWidth = 0.8.dp,
        heroBrush = Brush.linearGradient(listOf(Color(0xFF1B232E), Color(0xFF121821))),
        heroContentPrimary = Color(0xFFF9FAFB),
        heroContentSecondary = Color(0xFF9CA3AF),
        heroSubPillBg = Color(0x14FFFFFF),
        pillTrackBg = Color(0xFF1D222C),
        pillActiveBg = Color(0xFF10B981),
        pillActiveText = Color(0xFF062017),
        fabBrush = Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF059669))),
        fabIconTint = Color(0xFF041C14),
        fabBorderColor = Color(0xFF0C0E12),
        navBarBg = Color(0xFF12151C),
        navActiveTint = Color(0xFF10B981),
        spendColor = Color(0xFFFF3B30),
        incomeColor = Color(0xFF22C55E),
        accentColor = Color(0xFF60A5FA)
    )

    OrbitThemeStyle.ROYAL_SLATE -> OrbitThemeTokens(
        style = style,
        isDark = true,
        bgColor = Color(0xFF0D1422),
        bgBrush = Brush.verticalGradient(listOf(Color(0xFF0D1422), Color(0xFF0B111E))),
        cardBg = Color(0xFF151F33),
        cardBorder = Color(0xFF23324F),
        cardBorderWidth = 0.8.dp,
        heroBrush = Brush.linearGradient(listOf(Color(0xFF1E2D4A), Color(0xFF131E34))),
        heroContentPrimary = Color(0xFFF8FAFC),
        heroContentSecondary = Color(0xFFA5B4CE),
        heroSubPillBg = Color(0x16FFFFFF),
        pillTrackBg = Color(0xFF1B2740),
        pillActiveBg = Color(0xFFE5B85C),
        pillActiveText = Color(0xFF1A1405),
        fabBrush = Brush.linearGradient(listOf(Color(0xFFE5B85C), Color(0xFFD4A03E))),
        fabIconTint = Color(0xFF1A1405),
        fabBorderColor = Color(0xFF0D1422),
        navBarBg = Color(0xFF111A2C),
        navActiveTint = Color(0xFFE5B85C),
        spendColor = Color(0xFFFF3B30),
        incomeColor = Color(0xFF22C55E),
        accentColor = Color(0xFF38BDF8)
    )
}

private val OrbitTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 10.sp, letterSpacing = 0.4.sp)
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
            secondary = tokens.accentColor,
            onSecondary = Color.White,
            background = tokens.bgColor,
            onBackground = Color(0xFFF3F4F6),
            surface = tokens.cardBg,
            onSurface = Color(0xFFF3F4F6),
            surfaceVariant = tokens.pillTrackBg,
            onSurfaceVariant = Color(0xFF9CA3AF),
            outline = tokens.cardBorder,
            error = tokens.spendColor,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF111827),
            onPrimary = Color.White,
            secondary = Color(0xFF16A34A),
            onSecondary = Color.White,
            background = tokens.bgColor,
            onBackground = Color(0xFF111827),
            surface = Color.White,
            onSurface = Color(0xFF111827),
            surfaceVariant = tokens.pillTrackBg,
            onSurfaceVariant = Color(0xFF6B7280),
            outline = tokens.cardBorder,
            error = Color(0xFFDC2626),
            onError = Color.White
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            // Crucial: Light status bar = dark icons (for light theme); Dark status bar = bright white icons (for dark themes)!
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
