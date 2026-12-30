package com.rupeeorbit.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import kotlin.math.max
import kotlin.math.roundToInt

enum class SpotlightTarget {
    PRIVACY_EYE,
    THEME_SWITCH,
    HOME_HERO,
    QUICK_ACTIONS,
    ADD_FAB,
    TAB_INSIGHTS,
    TAB_ACCOUNTS,
    MORE_BACKUP
}

class SpotlightRegistry {
    private val boundsMap = mutableStateMapOf<SpotlightTarget, Rect>()

    fun register(target: SpotlightTarget, rect: Rect) {
        if (rect.width > 0f && rect.height > 0f) {
            boundsMap[target] = rect
        }
    }

    fun get(target: SpotlightTarget): Rect? = boundsMap[target]
}

val LocalSpotlightRegistry = staticCompositionLocalOf { SpotlightRegistry() }

fun Modifier.spotlightTarget(target: SpotlightTarget): Modifier = composed {
    val registry = LocalSpotlightRegistry.current
    onGloballyPositioned { coords ->
        if (coords.isAttached) {
            registry.register(target, coords.boundsInRoot())
        }
    }
}

data class SpotlightStep(
    val target: SpotlightTarget,
    val tab: MainTab,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val isCircular: Boolean = false,
    val paddingDp: Float = 8f,
    val cornerRadiusDp: Float = 16f
)

val RupeeOrbitSpotlightSteps = listOf(
    SpotlightStep(
        target = SpotlightTarget.PRIVACY_EYE,
        tab = MainTab.HOME,
        title = "1-Tap Privacy Shield",
        description = "Tap the Eye icon anytime to instantly mask or reveal all balances, spending, and transaction amounts across every screen.",
        icon = Icons.Rounded.VisibilityOff,
        isCircular = true,
        paddingDp = 6f
    ),
    SpotlightStep(
        target = SpotlightTarget.THEME_SWITCH,
        tab = MainTab.HOME,
        title = "Instant Theme Switcher",
        description = "Cycle between Orbit Minimal, Orbit Midnight, and Orbit Pine Dark right from the top bar.",
        icon = Icons.Rounded.Palette,
        isCircular = false,
        paddingDp = 6f,
        cornerRadiusDp = 14f
    ),
    SpotlightStep(
        target = SpotlightTarget.HOME_HERO,
        tab = MainTab.HOME,
        title = "Monthly Orbit & Daily Pace",
        description = "Your concentric budget ring, copper calendar-pace dot, safe-to-spend allowance, and live daily burn curve update automatically.",
        icon = Icons.Rounded.DonutLarge,
        isCircular = false,
        paddingDp = 6f,
        cornerRadiusDp = 22f
    ),
    SpotlightStep(
        target = SpotlightTarget.QUICK_ACTIONS,
        tab = MainTab.HOME,
        title = "Auto-Log via SMS, UPI OCR & Voice",
        description = "Tap Sync SMS for bank alerts, Scan UPI for PhonePe/GPay/BHIM screenshots (or share straight from UPI apps), or speak expenses with Voice.",
        icon = Icons.Rounded.AutoAwesome,
        isCircular = false,
        paddingDp = 6f,
        cornerRadiusDp = 16f
    ),
    SpotlightStep(
        target = SpotlightTarget.ADD_FAB,
        tab = MainTab.HOME,
        title = "Quick Add Transaction",
        description = "Tap + from anywhere to record an Expense, Income, or Transfer — with smart merchant category memory and custom comments.",
        icon = Icons.Rounded.Add,
        isCircular = true,
        paddingDp = 7f
    ),
    SpotlightStep(
        target = SpotlightTarget.TAB_INSIGHTS,
        tab = MainTab.ANALYSIS,
        title = "Interactive Spending Insights",
        description = "Explore trend curves, bar charts, and tap any category or merchant to inspect or recategorize underlying transactions.",
        icon = Icons.Rounded.BarChart,
        isCircular = false,
        paddingDp = 6f,
        cornerRadiusDp = 14f
    ),
    SpotlightStep(
        target = SpotlightTarget.TAB_ACCOUNTS,
        tab = MainTab.ACCOUNTS,
        title = "All Accounts & Credit Cycles",
        description = "Track Bank accounts, Credit Cards (with bill-due alerts), Loans, Wallets, and Cash with statement-cycle filters.",
        icon = Icons.Rounded.CreditCard,
        isCircular = false,
        paddingDp = 6f,
        cornerRadiusDp = 14f
    ),
    SpotlightStep(
        target = SpotlightTarget.MORE_BACKUP,
        tab = MainTab.MORE,
        title = "Personal Google Drive Backup & Tools",
        description = "Link Google Drive once for silent 1-tap & daily 8:00 AM backups in 'Rupee Orbit Wallet Backup', plus Budgets, Debts, Scheduled EMIs & CSV tools below.",
        icon = Icons.Rounded.CloudDone,
        isCircular = false,
        paddingDp = 6f,
        cornerRadiusDp = 20f
    )
)

@Composable
fun SpotlightTourOverlay(
    steps: List<SpotlightStep> = RupeeOrbitSpotlightSteps,
    onSwitchTab: (MainTab) -> Unit,
    onFinish: () -> Unit
) {
    if (steps.isEmpty()) return

    val tokens = LocalOrbitTokens.current
    val registry = LocalSpotlightRegistry.current
    val density = LocalDensity.current

    var currentIndex by remember { mutableIntStateOf(0) }
    val step = steps[currentIndex.coerceIn(0, steps.lastIndex)]
    val isFirst = currentIndex == 0
    val isLast = currentIndex == steps.lastIndex

    // Automatically switch to the step's tab so the real target renders underneath the spotlight!
    LaunchedEffect(currentIndex) {
        onSwitchTab(step.tab)
    }

    val rawRect = registry.get(step.target)
    var rootSize by remember { mutableStateOf(Size.Zero) }

    // Fallback centered rect while a freshly switched tab finishes its first layout pass (~16ms)
    val effectiveRect = remember(rawRect, rootSize, step) {
        val padPx = with(density) { step.paddingDp.dp.toPx() }
        if (rawRect != null && rawRect.width > 0f && rawRect.height > 0f) {
            Rect(
                left = (rawRect.left - padPx).coerceAtLeast(0f),
                top = (rawRect.top - padPx).coerceAtLeast(0f),
                right = (rawRect.right + padPx).coerceAtMost(max(rootSize.width, rawRect.right + padPx)),
                bottom = (rawRect.bottom + padPx).coerceAtMost(max(rootSize.height, rawRect.bottom + padPx))
            )
        } else {
            val cx = if (rootSize.width > 0f) rootSize.width / 2f else 400f
            val cy = if (rootSize.height > 0f) rootSize.height * 0.35f else 500f
            Rect(cx - 80f, cy - 40f, cx + 80f, cy + 40f)
        }
    }

    val animSpec = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    val animLeft by animateFloatAsState(effectiveRect.left, animSpec, label = "spotLeft")
    val animTop by animateFloatAsState(effectiveRect.top, animSpec, label = "spotTop")
    val animRight by animateFloatAsState(effectiveRect.right, animSpec, label = "spotRight")
    val animBottom by animateFloatAsState(effectiveRect.bottom, animSpec, label = "spotBottom")
    val animRect = Rect(animLeft, animTop, animRight, animBottom)

    val pulseTransition = rememberInfiniteTransition(label = "spotlightPulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseVal"
    )

    val goNext: () -> Unit = {
        if (isLast) onFinish() else currentIndex += 1
    }
    val goBack: () -> Unit = {
        if (!isFirst) currentIndex -= 1
    }

    BackHandler(enabled = true) {
        if (!isFirst) goBack() else onFinish()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootSize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
            }
            .pointerInput(currentIndex, animRect) {
                detectTapGestures { tapOffset ->
                    // Tapping inside the highlighted icon/card advances cleanly to the next step!
                    if (animRect.contains(tapOffset)) {
                        goNext()
                    }
                }
            }
    ) {
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val screenWidthPx = with(density) { maxWidth.toPx() }

        // 1. Dimmed Scrim + Smooth Clear Cutout + Breathing Orbital Highlight Ring
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color(0xFF05080F).copy(alpha = 0.78f))

            val rectW = (animRect.width).coerceAtLeast(1f)
            val rectH = (animRect.height).coerceAtLeast(1f)
            val haloExpand = with(density) { (12.dp.toPx()) * pulseProgress }
            val haloAlpha = (1f - pulseProgress) * 0.65f

            if (step.isCircular) {
                val radius = (max(rectW, rectH) / 2f)
                val center = animRect.center
                drawCircle(
                    color = Color.Transparent,
                    radius = radius,
                    center = center,
                    blendMode = BlendMode.Clear
                )
                // Pulsing orbital ripple
                drawCircle(
                    color = tokens.goldAccent.copy(alpha = haloAlpha),
                    radius = radius + haloExpand,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                // Crisp focus ring
                drawCircle(
                    color = tokens.goldAccent,
                    radius = radius + 1.5.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.2.dp.toPx())
                )
            } else {
                val cornerPx = with(density) { step.cornerRadiusDp.dp.toPx() }
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animRect.left, animRect.top),
                    size = Size(rectW, rectH),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear
                )
                // Pulsing orbital ripple
                drawRoundRect(
                    color = tokens.goldAccent.copy(alpha = haloAlpha),
                    topLeft = Offset(animRect.left - haloExpand, animRect.top - haloExpand),
                    size = Size(rectW + haloExpand * 2f, rectH + haloExpand * 2f),
                    cornerRadius = CornerRadius(cornerPx + haloExpand * 0.6f, cornerPx + haloExpand * 0.6f),
                    style = Stroke(width = 2.dp.toPx())
                )
                // Crisp focus ring
                drawRoundRect(
                    color = tokens.goldAccent,
                    topLeft = Offset(animRect.left - 1.dp.toPx(), animRect.top - 1.dp.toPx()),
                    size = Size(rectW + 2.dp.toPx(), rectH + 2.dp.toPx()),
                    cornerRadius = CornerRadius(cornerPx + 1.dp.toPx(), cornerPx + 1.dp.toPx()),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
        }

        // 2. Smart Auto-Positioned Floating Coachmark Callout Card
        val placeBelow = animRect.center.y < screenHeightPx * 0.52f
        val marginPx = with(density) { 18.dp.toPx() }
        val gapPx = with(density) { 14.dp.toPx() }
        val topSafePx = WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 12.dp.toPx() }
        val bottomSafePx = WindowInsets.navigationBars.getBottom(density).toFloat() + with(density) { 16.dp.toPx() }

        var cardHeightPx by remember { mutableFloatStateOf(with(density) { 210.dp.toPx() }) }
        val desiredTopPx = if (placeBelow) {
            (animRect.bottom + gapPx).coerceAtMost(screenHeightPx - bottomSafePx - cardHeightPx)
        } else {
            (animRect.top - gapPx - cardHeightPx).coerceAtLeast(topSafePx)
        }
        val clampedTopPx = desiredTopPx.coerceIn(topSafePx, max(topSafePx, screenHeightPx - bottomSafePx - cardHeightPx))
        val arrowXInCardPx = (animRect.center.x - marginPx).coerceIn(
            with(density) { 28.dp.toPx() },
            max(with(density) { 36.dp.toPx() }, screenWidthPx - marginPx * 2f - with(density) { 28.dp.toPx() })
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .offset { IntOffset(0, clampedTopPx.roundToInt()) }
                .onGloballyPositioned { coords ->
                    if (coords.size.height > 0) cardHeightPx = coords.size.height.toFloat()
                }
        ) {
            // Upward pointer triangle when callout sits below the focused target
            if (placeBelow) {
                Canvas(modifier = Modifier.fillMaxWidth().height(9.dp)) {
                    val path = Path().apply {
                        moveTo(arrowXInCardPx, 0f)
                        lineTo(arrowXInCardPx - 10.dp.toPx(), size.height + 1f)
                        lineTo(arrowXInCardPx + 10.dp.toPx(), size.height + 1f)
                        close()
                    }
                    drawPath(path, color = tokens.cardBg)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = tokens.cardBg,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 14.dp,
                border = BorderStroke(1.2.dp, tokens.goldAccent.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header row: Step pill + Skip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.accentColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "STEP ${currentIndex + 1} OF ${steps.size}",
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 1.2.sp,
                                color = tokens.accentColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        TextButton(
                            onClick = onFinish,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                text = "Skip",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Icon + Title + Explanation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.goldAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = step.icon,
                                contentDescription = null,
                                tint = tokens.goldAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = step.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    // Progress dots + Back / Next buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            steps.indices.forEach { i ->
                                val active = i == currentIndex
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .width(if (active) 18.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) tokens.accentColor
                                            else tokens.cardBorder
                                        )
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isFirst) {
                                OutlinedButton(
                                    onClick = goBack,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, tokens.cardBorder),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("Back", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Button(
                                onClick = goNext,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.pillActiveBg,
                                    contentColor = tokens.pillActiveText
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(
                                    text = if (isLast) "Done" else "Next",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!isLast) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Downward pointer triangle when callout sits above the focused target
            if (!placeBelow) {
                Canvas(modifier = Modifier.fillMaxWidth().height(9.dp)) {
                    val path = Path().apply {
                        moveTo(arrowXInCardPx, size.height)
                        lineTo(arrowXInCardPx - 10.dp.toPx(), -1f)
                        lineTo(arrowXInCardPx + 10.dp.toPx(), -1f)
                        close()
                    }
                    drawPath(path, color = tokens.cardBg)
                }
            }
        }
    }
}
