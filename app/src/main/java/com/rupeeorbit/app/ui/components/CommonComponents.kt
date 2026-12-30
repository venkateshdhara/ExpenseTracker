package com.rupeeorbit.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitColors
import com.rupeeorbit.app.util.Formatters

val LocalAmountsHidden = compositionLocalOf { false }

@Composable
fun displayRupee(amount: Double, showDecimals: Boolean = false): String =
    if (LocalAmountsHidden.current) "₹ •••••" else Formatters.rupee(amount, showDecimals)

@Composable
fun displayCompactRupee(amount: Double): String =
    if (LocalAmountsHidden.current) "₹ ••••" else Formatters.compactRupee(amount)

@Composable
fun PrivacyEyeButton(
    hidden: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitTokens.current
    Surface(
        onClick = onToggle,
        modifier = modifier,
        shape = CircleShape,
        color = tokens.cardBg,
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
    ) {
        Icon(
            imageVector = if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (hidden) "Show amounts" else "Hide amounts",
            tint = if (hidden) tokens.spendColor else tokens.navActiveTint,
            modifier = Modifier.padding(9.dp).size(19.dp)
        )
    }
}

fun categoryIcon(iconKey: String): ImageVector = when (iconKey) {
    "restaurant" -> Icons.Rounded.Restaurant
    "shopping_bag" -> Icons.Rounded.ShoppingBag
    "flight" -> Icons.Rounded.FlightTakeoff
    "movie" -> Icons.Rounded.Movie
    "medical" -> Icons.Rounded.MedicalServices
    "spa" -> Icons.Rounded.Spa
    "school" -> Icons.Rounded.School
    "bolt" -> Icons.Rounded.Bolt
    "trending_up" -> Icons.AutoMirrored.Rounded.TrendingUp
    "home" -> Icons.Rounded.Home
    "receipt" -> Icons.AutoMirrored.Rounded.ReceiptLong
    "shield" -> Icons.Rounded.VerifiedUser
    "gift" -> Icons.Rounded.CardGiftcard
    "fitness" -> Icons.Rounded.FitnessCenter
    "bank" -> Icons.Rounded.AccountBalance
    "grocery" -> Icons.Rounded.ShoppingCart
    "phone" -> Icons.Rounded.Smartphone
    "apparel" -> Icons.Rounded.Checkroom
    "child" -> Icons.Rounded.ChildCare
    "work" -> Icons.Rounded.Work
    "coupon" -> Icons.Rounded.ConfirmationNumber
    "sell" -> Icons.Rounded.Sell
    "return_money" -> Icons.Rounded.CurrencyExchange
    "build" -> Icons.Rounded.Build
    "utilities" -> Icons.Rounded.WaterDrop
    "more_horiz" -> Icons.Rounded.MoreHoriz
    "car" -> Icons.Rounded.DirectionsCar
    "fuel" -> Icons.Rounded.LocalGasStation
    "coffee" -> Icons.Rounded.LocalCafe
    "wifi" -> Icons.Rounded.Wifi
    "pets" -> Icons.Rounded.Pets
    "savings" -> Icons.Rounded.Savings
    "subscriptions" -> Icons.Rounded.Subscriptions
    "plumbing" -> Icons.Rounded.Plumbing
    "electrical" -> Icons.Rounded.ElectricalServices
    else -> Icons.Rounded.Category
}

fun accountTypeIcon(type: AccountType): ImageVector = when (type) {
    AccountType.BANK -> Icons.Rounded.AccountBalance
    AccountType.CREDIT_CARD -> Icons.Rounded.CreditCard
    AccountType.LOAN -> Icons.Rounded.RequestQuote
    AccountType.WALLET -> Icons.Rounded.AccountBalanceWallet
    AccountType.CASH -> Icons.Rounded.Payments
}

@Composable
fun OrbitBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    val tokens = LocalOrbitTokens.current
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension * 0.42f
        val innerR = this.size.minDimension * 0.20f
        val strokeW = (this.size.minDimension * 0.085f).coerceAtLeast(1.5.dp.toPx())

        // Outer Orbit Ring
        drawCircle(
            color = tokens.accentColor,
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW)
        )
        // Inner Core Ring
        drawCircle(
            color = tokens.goldAccent,
            radius = innerR,
            center = Offset(cx, cy),
            style = Stroke(width = strokeW * 0.8f)
        )
        // Orbiting Planet Dot (top-right at -42 deg)
        val angleRad = Math.toRadians(-42.0)
        val dotX = cx + (outerR * cos(angleRad)).toFloat()
        val dotY = cy + (outerR * sin(angleRad)).toFloat()
        drawCircle(
            color = tokens.goldAccent,
            radius = strokeW * 1.35f,
            center = Offset(dotX, dotY)
        )
    }
}

@Composable
fun OrbitPaceRing(
    spendProgress: Float,
    monthPace: Float,
    centerValue: String,
    centerCaption: String = "ORBIT",
    ringColor: Color,
    modifier: Modifier = Modifier.size(104.dp)
) {
    val tokens = LocalOrbitTokens.current
    val trackOuter = if (tokens.isDark) Color.White.copy(alpha = 0.09f) else Color(0xFFE7EAE8)
    val trackInner = tokens.goldAccent.copy(alpha = if (tokens.isDark) 0.22f else 0.26f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val outerStroke = 7.dp.toPx()
            val outerInset = outerStroke / 2f
            val outerSize = Size(size.width - outerStroke, size.height - outerStroke)
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer budget track & active spend arc
            drawArc(
                color = trackOuter,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(outerInset, outerInset),
                size = outerSize,
                style = Stroke(width = outerStroke, cap = StrokeCap.Round)
            )
            val sweep = (spendProgress.coerceIn(0f, 1f) * 360f).coerceAtLeast(if (spendProgress > 0f) 6f else 0f)
            if (sweep > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(outerInset, outerInset),
                    size = outerSize,
                    style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                )
            }

            // Inner concentric calendar-pace orbit ring + Copper planet dot
            val innerR = (size.minDimension / 2f) - outerStroke - 7.dp.toPx()
            if (innerR > 10f) {
                drawCircle(
                    color = trackInner,
                    radius = innerR,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                val paceAngleDeg = -90.0 + (monthPace.coerceIn(0f, 1f) * 360.0)
                val paceRad = Math.toRadians(paceAngleDeg)
                val dotCenter = Offset(
                    x = center.x + (innerR * cos(paceRad)).toFloat(),
                    y = center.y + (innerR * sin(paceRad)).toFloat()
                )
                drawCircle(
                    color = tokens.goldAccent.copy(alpha = 0.28f),
                    radius = 6.5.dp.toPx(),
                    center = dotCenter
                )
                drawCircle(
                    color = tokens.goldAccent,
                    radius = 3.5.dp.toPx(),
                    center = dotCenter
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = tokens.heroContentPrimary
            )
            Text(
                text = centerCaption,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 8.sp,
                letterSpacing = 1.4.sp,
                color = tokens.heroContentSecondary
            )
        }
    }
}

@Composable
fun CashflowSparkline(
    values: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(42.dp)
) {
    val safeValues = remember(values) {
        when {
            values.isEmpty() -> listOf(0.0, 0.0, 0.0, 0.0)
            values.size == 1 -> listOf(0.0, values.first())
            else -> values
        }
    }
    Canvas(modifier = modifier) {
        val maxV = safeValues.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        val padTop = 5.dp.toPx()
        val padBottom = 4.dp.toPx()
        val usableH = (size.height - padTop - padBottom).coerceAtLeast(4f)
        val stepX = if (safeValues.size > 1) size.width / (safeValues.size - 1).toFloat() else size.width

        val pts = safeValues.mapIndexed { idx, v ->
            val x = idx * stepX
            val y = padTop + usableH * (1f - (v / maxV).toFloat().coerceIn(0f, 1f))
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val curr = pts[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(pts.last().x, size.height)
            lineTo(pts.first().x, size.height)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f))
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val last = pts.last()
        drawCircle(color = lineColor.copy(alpha = 0.25f), radius = 5.5.dp.toPx(), center = last)
        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = last)
    }
}

@Composable
fun SectionOverline(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val tokens = LocalOrbitTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tokens.goldAccent)
            )
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun NeoPopButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null
) {
    val tokens = LocalOrbitTokens.current
    val bg = containerColor ?: tokens.pillActiveBg
    val fg = contentColor ?: tokens.pillActiveText
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = shape,
        color = if (enabled) bg else bg.copy(alpha = 0.4f),
        shadowElevation = if (enabled && !tokens.isDark) 2.dp else 0.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (tokens.isDark) Color.White.copy(alpha = 0.14f) else bg.copy(alpha = 0.15f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val sculptedRadius = cornerRadius.coerceAtMost(18.dp)
    val shape = RoundedCornerShape(sculptedRadius)
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor ?: tokens.cardBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = tokens.cardBorderWidth,
            color = tokens.cardBorder
        )
    ) {
        Column(content = content)
    }
}

@Composable
fun HeroBannerCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val sculptedRadius = cornerRadius.coerceAtMost(20.dp)
    val shape = RoundedCornerShape(sculptedRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(tokens.heroBrush)
            .border(
                width = 1.dp,
                color = tokens.heroBorderColor,
                shape = shape
            )
    ) {
        // Subtle RupeeOrbit concentric orbital telemetry arcs (adapts cleanly to Light & Dark!)
        Canvas(modifier = Modifier.matchParentSize()) {
            val arcAlpha = if (tokens.isDark) 0.12f else 0.10f
            val center = Offset(size.width * 0.94f, size.height * 0.10f)
            drawCircle(
                color = tokens.accentColor.copy(alpha = arcAlpha),
                radius = size.minDimension * 0.66f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = tokens.goldAccent.copy(alpha = arcAlpha * 1.1f),
                radius = size.minDimension * 0.42f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), content = content)
    }
}

@Composable
fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitTokens.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = tokens.pillTrackBg,
        border = BorderStroke(0.8.dp, tokens.cardBorder.copy(alpha = if (tokens.isDark) 0.9f else 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val active = idx == selectedIndex
                Surface(
                    onClick = { onSelect(idx) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) tokens.pillActiveBg else Color.Transparent,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 0.9.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (active) tokens.pillActiveText else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

data class PieSlice(
    val label: String,
    val amount: Double,
    val percent: Float,
    val color: Color,
    val iconKey: String = "category"
)

@Composable
fun CategoryDonutChart(
    slices: List<PieSlice>,
    centerTitle: String,
    centerValue: String,
    modifier: Modifier = Modifier.size(164.dp)
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = 22.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            if (slices.isEmpty()) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
            } else {
                var startAngle = -90f
                slices.forEach { slice ->
                    val sweep = (slice.percent / 100f) * 360f
                    if (sweep > 0.5f) {
                        drawArc(
                            color = slice.color,
                            startAngle = startAngle,
                            sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += sweep
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(centerValue, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

data class TrendPoint(
    val label: String,
    val value: Double,
    val fullDateLabel: String = label
)

@Composable
fun ExpenseTrendChart(
    points: List<TrendPoint>,
    lineColor: Color,
    showBars: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    val tokens = LocalOrbitTokens.current
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    if (points.isEmpty()) {
        Box(modifier = modifier.height(160.dp), contentAlignment = Alignment.Center) {
            Text("No trend data for this period", style = MaterialTheme.typography.bodySmall, color = labelColor)
        }
        return
    }

    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
    val maxVal = remember(points) { points.maxOf { it.value }.coerceAtLeast(100.0) }
    val avgVal = remember(points) { points.map { it.value }.average() }
    val peakPoint = remember(points) { points.maxByOrNull { it.value } }
    val activePoint = selectedIdx?.let { points.getOrNull(it) } ?: peakPoint

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Interactive Callout Header (updates live when tapping or dragging on the chart!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.pillTrackBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (selectedIdx != null) "SELECTED • ${activePoint?.fullDateLabel.orEmpty()}" else "PEAK • ${peakPoint?.fullDateLabel.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor
                )
                Text(
                    text = Formatters.rupee(activePoint?.value ?: 0.0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = lineColor
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("AVERAGE", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(
                    text = Formatters.rupee(avgVal),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Main Chart Row: Y-Axis Labels + Interactive Canvas
        Row(
            modifier = Modifier.fillMaxWidth().height(175.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Y-Axis Rupee Scale
            Column(
                modifier = Modifier.fillMaxHeight().padding(end = 6.dp, top = 4.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(Formatters.compactRupee(maxVal), fontSize = 9.sp, color = labelColor)
                Text(Formatters.compactRupee(maxVal / 2.0), fontSize = 9.sp, color = labelColor)
                Text("₹0", fontSize = 9.sp, color = labelColor)
            }

            // Interactive Canvas (Tap or Drag horizontally to inspect any day!)
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.size == 1) {
                                selectedIdx = 0
                            } else if (size.width > 0) {
                                val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                selectedIdx = (fraction * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            }
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (points.size > 1 && size.width > 0) {
                                    val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    selectedIdx = (fraction * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                                }
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height

                // Horizontal guide grid lines
                for (i in 0..2) {
                    val y = h * (i / 2f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }

                // Dashed Average Reference Line
                val avgY = (h - ((avgVal / maxVal).toFloat() * h)).coerceIn(0f, h)
                drawLine(
                    color = lineColor.copy(alpha = 0.45f),
                    start = Offset(0f, avgY),
                    end = Offset(w, avgY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                val stepX = if (points.size > 1) w / (points.size - 1) else 0f
                val offsets = points.mapIndexed { idx, p ->
                    val x = if (points.size > 1) idx * stepX else w / 2f
                    val y = h - ((p.value / maxVal).toFloat() * h).coerceIn(0f, h)
                    Offset(x, y)
                }

                if (showBars) {
                    val slotW = w / points.size.coerceAtLeast(1)
                    val barW = (slotW * 0.56f).coerceIn(6.dp.toPx(), 24.dp.toPx())
                    points.forEachIndexed { idx, p ->
                        val cx = if (points.size > 1) idx * stepX else w / 2f
                        val barH = ((p.value / maxVal).toFloat() * h).coerceIn(if (p.value > 0) 4.dp.toPx() else 0f, h)
                        val isActive = selectedIdx == idx || (selectedIdx == null && p == peakPoint)
                        drawRoundRect(
                            color = if (isActive) lineColor else lineColor.copy(alpha = 0.42f),
                            topLeft = Offset((cx - barW / 2f).coerceIn(0f, w - barW), h - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                } else {
                    // Smooth Cubic Bezier Curve + Soft Gradient Area Fill
                    if (offsets.size >= 2) {
                        val curvePath = Path().apply {
                            moveTo(offsets.first().x, offsets.first().y)
                            for (i in 0 until offsets.lastIndex) {
                                val p0 = offsets[i]
                                val p1 = offsets[i + 1]
                                val midX = (p0.x + p1.x) / 2f
                                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                        }
                        val areaPath = Path().apply {
                            addPath(curvePath)
                            lineTo(offsets.last().x, h)
                            lineTo(offsets.first().x, h)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.01f))
                            )
                        )
                        drawPath(
                            path = curvePath,
                            color = lineColor,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Active Scrubbing Cursor & Point Dots
                    val activeIndex = selectedIdx ?: points.indexOfFirst { it == peakPoint }.takeIf { it >= 0 }
                    activeIndex?.let { idx ->
                        val pt = offsets[idx]
                        drawLine(
                            color = lineColor.copy(alpha = 0.35f),
                            start = Offset(pt.x, 0f),
                            end = Offset(pt.x, h),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        drawCircle(color = lineColor.copy(alpha = 0.22f), radius = 10.dp.toPx(), center = pt)
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 3.5.dp.toPx(), center = pt)
                    }

                    // Subtle markers for non-zero days when <= 16 points
                    if (points.size <= 16) {
                        offsets.forEachIndexed { idx, pt ->
                            if (idx != activeIndex && points[idx].value > 0.0) {
                                drawCircle(color = lineColor, radius = 2.4.dp.toPx(), center = pt)
                            }
                        }
                    }
                }
            }
        }

        // Bottom X-Axis Labels + Touch Hint
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 36.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val step = (points.size / 5).coerceAtLeast(1)
            points.forEachIndexed { idx, p ->
                if (idx % step == 0 || idx == points.lastIndex) {
                    Text(
                        text = p.label,
                        fontSize = 10.sp,
                        color = if (selectedIdx == idx) lineColor else labelColor,
                        fontWeight = if (selectedIdx == idx) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        Text(
            text = "Tap or slide across the chart to inspect any day",
            fontSize = 10.sp,
            color = labelColor.copy(alpha = 0.8f),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
fun TransactionRowItem(
    tx: Transaction,
    category: Category?,
    account: Account?,
    toAccount: Account?,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val accent = when (tx.type) {
        TransactionType.INCOME -> tokens.incomeColor
        TransactionType.EXPENSE -> tokens.spendColor
        TransactionType.TRANSFER -> tokens.accentColor
    }
    val iconColor = category?.let { Color(it.colorHex) } ?: accent
    val iconVec = when (tx.type) {
        TransactionType.TRANSFER -> Icons.Rounded.SwapHoriz
        else -> categoryIcon(category?.iconKey ?: "category")
    }
    val categoryLine = when (tx.type) {
        TransactionType.TRANSFER -> if (category != null) "Transfer • ${category.name}" else "Transfer"
        else -> category?.name ?: "General"
    }
    val accountLine = when (tx.type) {
        TransactionType.TRANSFER -> "${account?.name ?: "Account"} → ${toAccount?.name ?: "Account"}"
        else -> account?.name ?: "Account"
    }
    val prefix = when (tx.type) {
        TransactionType.INCOME -> "+"
        TransactionType.EXPENSE -> "-"
        TransactionType.TRANSFER -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconColor.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = iconVec, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tx.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tx.isFromSms) SmallTagChip("SMS", OrbitColors.TransferBlue)
                else if (tx.isFromScheduled) SmallTagChip("EMI", OrbitColors.PurpleCard)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = categoryLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = accountLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.dateTimeShort(tx.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1
            )
            if (tx.comment.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tx.comment,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.navActiveTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (LocalAmountsHidden.current) "₹ ••••" else "$prefix${Formatters.rupee(tx.amount)}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
fun SmallTagChip(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(5.dp), color = color.copy(alpha = 0.12f)) {
        Text(
            text = text,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.SpaceDashboard),
    ANALYSIS("Insights", Icons.Rounded.DonutLarge),
    ACCOUNTS("Accounts", Icons.Rounded.CreditCard),
    MORE("More", Icons.Rounded.GridView)
}

@Composable
fun RupeeOrbitBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onAddClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val dockShape = RoundedCornerShape(if (tokens.isDark) 16.dp else 28.dp)
    val fabShape = RoundedCornerShape(if (tokens.isDark) 16.dp else 28.dp)

    // Hybrid Orbit Minimal (frosted capsule + circle +) x Modern Finance (precision dock + glowing bar + squircle +)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = dockShape,
            color = tokens.navBarBg,
            shadowElevation = if (tokens.isDark) 6.dp else 8.dp,
            border = BorderStroke(1.dp, tokens.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    val tabModifier = when (tab) {
                        MainTab.ANALYSIS -> Modifier.weight(1f).spotlightTarget(SpotlightTarget.TAB_INSIGHTS)
                        MainTab.ACCOUNTS -> Modifier.weight(1f).spotlightTarget(SpotlightTarget.TAB_ACCOUNTS)
                        else -> Modifier.weight(1f)
                    }
                    BottomNavItem(tab, selectedTab == tab, tabModifier) { onSelectTab(tab) }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(54.dp)
                .spotlightTarget(SpotlightTarget.ADD_FAB)
                .shadow(if (tokens.isDark) 8.dp else 6.dp, fabShape, ambientColor = tokens.accentColor.copy(alpha = 0.4f))
                .clip(fabShape)
                .background(tokens.fabBrush)
                .clickable(onClick = onAddClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add Transaction", tint = tokens.fabIconTint, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: MainTab,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val color = if (selected) tokens.navActiveTint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = tab.icon, contentDescription = tab.label, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = tab.label,
            fontSize = 9.sp,
            letterSpacing = 0.8.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 16.dp else 0.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (selected) tokens.accentColor else Color.Transparent)
        )
    }
}
