package com.rupeeorbit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.components.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitColors
import com.rupeeorbit.app.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class AnalysisRange(val label: String) {
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    CUSTOM("Custom")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    categoryBudgets: Map<Long, Double> = emptyMap(),
    initialCustomMode: Boolean = false,
    amountsHidden: Boolean = false,
    onToggleAmountsHidden: () -> Unit = {},
    onExportCsvClick: () -> Unit,
    onEditTransaction: (Transaction) -> Unit = {}
) {
    val tokens = LocalOrbitTokens.current
    var selectedRange by remember(initialCustomMode) { mutableStateOf(if (initialCustomMode) AnalysisRange.CUSTOM else AnalysisRange.MONTH) }
    var periodOffset by remember { mutableIntStateOf(0) }
    var compareEnabled by remember { mutableStateOf(false) }

    var customStartMillis by remember { mutableLongStateOf(Formatters.advanceDate(Formatters.startOfDay(System.currentTimeMillis()), days = -14)) }
    var customEndMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDateRangePicker by remember { mutableStateOf(false) }

    var categoryTab by remember { mutableIntStateOf(0) } // 0 = Spending, 1 = Income
    var selectedCategoryBreakdown by remember { mutableStateOf<CategoryBreakdownRow?>(null) }
    var merchantTab by remember { mutableIntStateOf(0) } // 0 = Spending, 1 = Income
    var showAllMerchants by remember { mutableStateOf(false) }
    var selectedMerchantBreakdown by remember { mutableStateOf<MerchantBreakdownRow?>(null) }
    var trendTab by remember { mutableIntStateOf(0) } // 0 = Spending, 1 = Income
    var trendAsBars by remember { mutableStateOf(false) } // Smooth Curve vs Bar Chart toggle!
    var paymentModeTab by remember { mutableIntStateOf(0) } // 0 = Spending, 1 = Income, 2 = Transfers

    val bounds = remember(selectedRange, periodOffset, customStartMillis, customEndMillis) {
        computeBounds(selectedRange, periodOffset, customStartMillis, customEndMillis)
    }

    val periodTxns = remember(transactions, bounds) {
        transactions.filter { it.timestamp in bounds.start..bounds.end }
    }
    val prevTxns = remember(transactions, bounds) {
        transactions.filter { it.timestamp in bounds.prevStart..bounds.prevEnd }
    }

    val totalSpending = remember(periodTxns) { periodTxns.filter { it.countsAsExpense }.sumOf { it.amount } }
    val totalIncome = remember(periodTxns) { periodTxns.filter { it.type == TransactionType.INCOME }.sumOf { it.amount } }
    val netBalance = totalIncome - totalSpending

    val prevSpending = remember(prevTxns) { prevTxns.filter { it.countsAsExpense }.sumOf { it.amount } }
    val prevIncome = remember(prevTxns) { prevTxns.filter { it.type == TransactionType.INCOME }.sumOf { it.amount } }

    val daysInPeriod = max(1L, ((minOf(bounds.end, System.currentTimeMillis()) - bounds.start) / 86_400_000L) + 1L)
    val totalDaysFullPeriod = max(1L, ((bounds.end - bounds.start) / 86_400_000L) + 1L)
    val predictedSpending = if (totalSpending > 0.0) (totalSpending / daysInPeriod.toDouble()) * totalDaysFullPeriod.toDouble() else 0.0

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    val catTxType = if (categoryTab == 0) TransactionType.EXPENSE else TransactionType.INCOME
    val catBreakdowns = remember(periodTxns, catTxType, categoriesMap) {
        val list = periodTxns.filter { if (catTxType == TransactionType.EXPENSE) it.countsAsExpense else it.type == catTxType }
        val total = list.sumOf { it.amount }
        if (total <= 0.0) emptyList()
        else list.groupBy { it.categoryId }
            .map { (catId, txs) ->
                val cat = catId?.let { categoriesMap[it] }
                val sum = txs.sumOf { it.amount }
                CategoryBreakdownRow(
                    categoryId = catId,
                    slice = PieSlice(
                        label = cat?.name ?: "Other",
                        amount = sum,
                        percent = ((sum / total) * 100.0).toFloat(),
                        color = cat?.let { Color(it.colorHex) } ?: OrbitColors.TransferBlue,
                        iconKey = cat?.iconKey ?: "category"
                    ),
                    transactions = txs.sortedByDescending { it.timestamp }
                )
            }
            .sortedByDescending { it.slice.amount }
    }
    val catGrouped = remember(catBreakdowns) { catBreakdowns.map { it.slice } }
    // Keep open sheet live-synced if user edits/recategorizes a transaction inside it
    val activeCategorySheet = remember(selectedCategoryBreakdown, catBreakdowns) {
        val sel = selectedCategoryBreakdown ?: return@remember null
        catBreakdowns.firstOrNull { it.categoryId == sel.categoryId && it.slice.label == sel.slice.label }
    }

    val merchantTxType = if (merchantTab == 0) TransactionType.EXPENSE else TransactionType.INCOME
    val merchantPalette = remember {
        listOf(
            Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFF0EA5E9), Color(0xFF10B981),
            Color(0xFFF59E0B), Color(0xFFEC4899), Color(0xFFEF4444), Color(0xFF06B6D4)
        )
    }
    val merchantBreakdowns = remember(periodTxns, merchantTxType) {
        val list = periodTxns.filter { if (merchantTxType == TransactionType.EXPENSE) it.countsAsExpense else it.type == merchantTxType }
        val total = list.sumOf { it.amount }
        if (total <= 0.0) emptyList()
        else list.groupBy { it.title.trim().ifBlank { "Unnamed" }.lowercase() }
            .values
            .map { txs ->
                val displayName = txs.first().title.trim().ifBlank { "Unnamed" }
                val sum = txs.sumOf { it.amount }
                MerchantBreakdownRow(
                    merchantKey = displayName.lowercase(),
                    name = displayName,
                    amount = sum,
                    percent = ((sum / total) * 100.0).toFloat(),
                    color = Color.Unspecified,
                    transactions = txs.sortedByDescending { it.timestamp }
                )
            }
            .sortedByDescending { it.amount }
            .mapIndexed { idx, row -> row.copy(color = merchantPalette[idx % merchantPalette.size]) }
    }
    val activeMerchantSheet = remember(selectedMerchantBreakdown, merchantBreakdowns) {
        val sel = selectedMerchantBreakdown ?: return@remember null
        merchantBreakdowns.firstOrNull { it.merchantKey == sel.merchantKey }
    }

    val trendType = if (trendTab == 0) TransactionType.EXPENSE else TransactionType.INCOME
    val trendPoints = remember(periodTxns, trendType, selectedRange) {
        buildTrendPoints(
            periodTxns.filter { if (trendType == TransactionType.EXPENSE) it.countsAsExpense else it.type == trendType },
            selectedRange
        )
    }

    val pmType = when (paymentModeTab) {
        0 -> TransactionType.EXPENSE
        1 -> TransactionType.INCOME
        else -> TransactionType.TRANSFER
    }
    val paymentModeRows = remember(periodTxns, pmType, accountsMap) {
        periodTxns.filter { if (pmType == TransactionType.EXPENSE) it.countsAsExpense else it.type == pmType }
            .groupBy { it.accountId }
            .map { (accId, txs) -> Pair(accountsMap[accId], txs.sumOf { it.amount }) }
            .sortedByDescending { it.second }
    }

    val spendingTxCount = periodTxns.count { it.countsAsExpense }
    val incomeTxCount = periodTxns.count { it.type == TransactionType.INCOME }
    val avgSpendPerDay = totalSpending / daysInPeriod.toDouble()
    val avgSpendPerTx = if (spendingTxCount > 0) totalSpending / spendingTxCount else 0.0
    val avgIncomePerDay = totalIncome / daysInPeriod.toDouble()
    val avgIncomePerTx = if (incomeTxCount > 0) totalIncome / incomeTxCount else 0.0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Masthead + Export CSV Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "FINANCIAL INSIGHTS",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.sp,
                        color = tokens.goldAccent
                    )
                    Text("Insights", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrivacyEyeButton(hidden = amountsHidden, onToggle = onToggleAmountsHidden)
                    Surface(
                        onClick = onExportCsvClick,
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.cardBg,
                        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "Export CSV",
                            tint = tokens.goldAccent,
                            modifier = Modifier.padding(10.dp).size(19.dp)
                        )
                    }
                }
            }
        }

        // Week | Month | Year | Custom
        item {
            PillSegmentedControl(
                options = AnalysisRange.entries.map { it.label },
                selectedIndex = AnalysisRange.entries.indexOf(selectedRange),
                onSelect = { idx ->
                    selectedRange = AnalysisRange.entries[idx]
                    periodOffset = 0
                    if (selectedRange == AnalysisRange.CUSTOM) showDateRangePicker = true
                }
            )
        }

        // Date Navigator Card
        item {
            SoftCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                onClick = if (selectedRange == AnalysisRange.CUSTOM) ({ showDateRangePicker = true }) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        if (selectedRange == AnalysisRange.CUSTOM) showDateRangePicker = true else periodOffset--
                    }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous") }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(bounds.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${periodTxns.size} TRANSACTION${if (periodTxns.size == 1) "" else "S"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        if (selectedRange == AnalysisRange.CUSTOM) showDateRangePicker = true
                        else if (periodOffset < 0) periodOffset++
                    }) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next") }
                }
            }
        }

        // Compare with Previous Period
        if (selectedRange != AnalysisRange.CUSTOM) {
            item {
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, tint = tokens.navActiveTint, modifier = Modifier.size(18.dp))
                                Text(
                                    text = buildAnnotatedString {
                                        append("Compare with ")
                                        withStyle(SpanStyle(textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) {
                                            append(bounds.prevLabel)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = compareEnabled, onCheckedChange = { compareEnabled = it })
                        }
                        if (compareEnabled) {
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Prev Spending: ${Formatters.rupee(prevSpending)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = tokens.spendColor)
                                Text("Prev Income: ${Formatters.rupee(prevIncome)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = tokens.incomeColor)
                            }
                        }
                    }
                }
            }
        }

        // SPENDING / INCOME + Net Balance Sculpted Monolith with Delta Pill
        item {
            val spendDeltaPct = if (prevSpending > 0.0) (((totalSpending - prevSpending) / prevSpending) * 100.0).roundToInt() else null
            HeroBannerCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TOTAL SPENT", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.6.sp, color = tokens.heroContentSecondary)
                        Text(
                            text = displayRupee(totalSpending),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = tokens.heroContentPrimary
                        )
                        if (spendDeltaPct != null && selectedRange != AnalysisRange.CUSTOM) {
                            val up = spendDeltaPct > 0
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = (if (up) Color(0xFFFF3B30) else Color(0xFF00D084)).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${if (up) "▲ +" else "▼ "}${spendDeltaPct}% vs prev",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (up) Color(0xFFFF6961) else Color(0xFF00D084),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TOTAL EARNED", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.6.sp, color = tokens.heroContentSecondary)
                        Text(
                            text = displayRupee(totalIncome),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = tokens.incomeColor
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.heroSubPillBg,
                    border = BorderStroke(1.dp, tokens.heroBorderColor.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("NET CASHFLOW", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.6.sp, color = tokens.heroContentSecondary)
                        Text(
                            text = displayRupee(netBalance),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = if (netBalance < 0.0) Color(0xFFFF3B30) else tokens.incomeColor
                        )
                    }
                }
            }
        }

        // Smart Predicted Spending Card
        item {
            SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFFA855F7)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = buildAnnotatedString {
                            append("Based on your past trends, your predicted total spending for this period is ")
                            withStyle(SpanStyle(fontWeight = FontWeight.Black, color = tokens.navActiveTint)) {
                                append(Formatters.rupee(predictedSpending))
                            }
                            append(".")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Categories Pie Chart Card
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(
                    text = "CATEGORIES",
                    trailing = if (catBreakdowns.isNotEmpty()) ({
                        Text(
                            text = "${catBreakdowns.size} ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }) else null
                )
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PillSegmentedControl(
                            options = listOf("Spending", "Income"),
                            selectedIndex = categoryTab,
                            onSelect = { categoryTab = it },
                            modifier = Modifier.width(220.dp)
                        )
                        if (catGrouped.isEmpty()) {
                            Text(
                                text = if (categoryTab == 0) "No spending in this period" else "No income in this period",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 22.dp)
                            )
                        } else {
                            // Stacked Multi-Color Category Proportion Ribbon
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                catGrouped.take(8).forEach { slice ->
                                    val w = (slice.percent / 100f).coerceAtLeast(0.03f)
                                    Box(
                                        modifier = Modifier
                                            .weight(w)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(slice.color)
                                    )
                                }
                            }
                            CategoryDonutChart(
                                slices = catGrouped,
                                centerTitle = if (categoryTab == 0) "Spent" else "Income",
                                centerValue = displayCompactRupee(if (categoryTab == 0) totalSpending else totalIncome)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                catBreakdowns.forEach { breakdown ->
                                    val slice = breakdown.slice
                                    val txCount = breakdown.transactions.size
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedCategoryBreakdown = breakdown }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(slice.color.copy(alpha = 0.16f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(categoryIcon(slice.iconKey), null, tint = slice.color, modifier = Modifier.size(16.dp))
                                                }
                                                Column {
                                                    Text(slice.label, style = MaterialTheme.typography.titleMedium)
                                                    val catBudget = if (categoryTab == 0 && selectedRange == AnalysisRange.MONTH) {
                                                        breakdown.categoryId?.let { categoryBudgets[it] }?.takeIf { it > 0.0 }
                                                    } else null
                                                    val subText = if (catBudget != null) {
                                                        val bPct = ((slice.amount / catBudget) * 100).roundToInt()
                                                        if (slice.amount > catBudget) "$txCount txns • Over ${Formatters.compactRupee(catBudget)} budget ($bPct%)"
                                                        else "$txCount txns • $bPct% of ${Formatters.compactRupee(catBudget)} budget"
                                                    } else {
                                                        "$txCount txn${if (txCount == 1) "" else "s"} • Tap to view"
                                                    }
                                                    Text(
                                                        text = subText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (catBudget != null && slice.amount > catBudget) tokens.spendColor else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(displayRupee(slice.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                                Text("${slice.percent.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = slice.color)
                                                Icon(
                                                    Icons.Rounded.ChevronRight,
                                                    contentDescription = "View ${slice.label} transactions",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { (slice.percent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                                            color = slice.color,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Merchants Breakdown Card (Tap any merchant to inspect all its transactions!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(
                    text = "TOP MERCHANTS",
                    trailing = if (merchantBreakdowns.isNotEmpty()) ({
                        Text(
                            text = "${merchantBreakdowns.size} MERCHANT${if (merchantBreakdowns.size == 1) "" else "S"}",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }) else null
                )
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PillSegmentedControl(
                            options = listOf("Spending", "Income"),
                            selectedIndex = merchantTab,
                            onSelect = {
                                merchantTab = it
                                showAllMerchants = false
                            },
                            modifier = Modifier.width(220.dp)
                        )
                        if (merchantBreakdowns.isEmpty()) {
                            Text(
                                text = if (merchantTab == 0) "No merchant spending in this period" else "No income sources in this period",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        } else {
                            val visibleMerchants = if (showAllMerchants) merchantBreakdowns else merchantBreakdowns.take(8)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                visibleMerchants.forEachIndexed { mIdx, merchant ->
                                    val txCount = merchant.transactions.size
                                    val badgeText = if (mIdx < 3) "#${mIdx + 1}" else (merchant.name.firstOrNull()?.uppercaseChar()?.toString() ?: "M")
                                    val badgeColor = when (mIdx) {
                                        0 -> tokens.goldAccent
                                        1 -> Color(0xFFC4C7D0)
                                        2 -> Color(0xFFCD8B5B)
                                        else -> merchant.color
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedMerchantBreakdown = merchant }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(badgeColor.copy(alpha = 0.16f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = badgeText,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Black,
                                                        color = badgeColor
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = merchant.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "$txCount txn${if (txCount == 1) "" else "s"} • Tap to view",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(displayRupee(merchant.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                                Text("${merchant.percent.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = merchant.color)
                                                Icon(
                                                    Icons.Rounded.ChevronRight,
                                                    contentDescription = "View ${merchant.name} transactions",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { (merchant.percent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                            color = merchant.color,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                }
                            }
                            if (merchantBreakdowns.size > 8) {
                                TextButton(onClick = { showAllMerchants = !showAllMerchants }) {
                                    Text(
                                        text = if (showAllMerchants) "Show top 8 merchants" else "Show all ${merchantBreakdowns.size} merchants",
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.navActiveTint
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Trends Day-Wise Card (Interactive Curve / Bar Chart with Touch Scrubbing!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(
                    text = "CASHFLOW TRENDS",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !trendAsBars,
                                onClick = { trendAsBars = false },
                                label = { Text("Curve") }
                            )
                            FilterChip(
                                selected = trendAsBars,
                                onClick = { trendAsBars = true },
                                label = { Text("Bars") }
                            )
                        }
                    }
                )
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PillSegmentedControl(
                            options = listOf("Spending", "Income"),
                            selectedIndex = trendTab,
                            onSelect = { trendTab = it },
                            modifier = Modifier.width(220.dp)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total in Period", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = displayRupee(if (trendTab == 0) totalSpending else totalIncome),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (trendTab == 0) tokens.spendColor else tokens.incomeColor
                            )
                        }
                        ExpenseTrendChart(
                            points = trendPoints,
                            lineColor = if (trendTab == 0) tokens.spendColor else tokens.incomeColor,
                            showBars = trendAsBars
                        )
                    }
                }
            }
        }

        // Payment Modes
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "PAYMENT MODES")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        PillSegmentedControl(
                            options = listOf("Spending", "Income", "Transfers"),
                            selectedIndex = paymentModeTab,
                            onSelect = { paymentModeTab = it }
                        )
                        if (paymentModeRows.isEmpty()) {
                            Text(
                                text = "No transactions in this mode",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp)
                            )
                        } else {
                            paymentModeRows.forEach { (acc, amt) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        val tint = acc?.let { Color(it.accentHex) } ?: OrbitColors.TransferBlue
                                        Box(
                                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(accountTypeIcon(acc?.type ?: AccountType.BANK), null, tint = tint, modifier = Modifier.size(18.dp))
                                        }
                                        Text(acc?.name ?: "Account", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(displayRupee(amt), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Stats (AVERAGE SPENDING & AVERAGE INCOME)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "VELOCITY METRICS")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("AVERAGE SPENDING", style = MaterialTheme.typography.labelMedium, color = tokens.spendColor)
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Per day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(2.dp))
                                    Text(Formatters.rupee(avgSpendPerDay, showDecimals = true), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Per transaction", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(2.dp))
                                    Text(Formatters.rupee(avgSpendPerTx, showDecimals = false), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.4f))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("AVERAGE INCOME", style = MaterialTheme.typography.labelMedium, color = tokens.incomeColor)
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Per day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(2.dp))
                                    Text(Formatters.rupee(avgIncomePerDay, showDecimals = true), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Per transaction", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(2.dp))
                                    Text(Formatters.rupee(avgIncomePerTx, showDecimals = true), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeCategorySheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedCategoryBreakdown = null },
            sheetState = sheetState,
            containerColor = tokens.cardBg
        ) {
            val slice = activeCategorySheet.slice
            val txns = activeCategorySheet.transactions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(slice.color.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(categoryIcon(slice.iconKey), null, tint = slice.color, modifier = Modifier.size(22.dp))
                        }
                        Column {
                            Text(slice.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${bounds.label} • ${txns.size} transaction${if (txns.size == 1) "" else "s"} (${slice.percent.roundToInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = Formatters.rupee(slice.amount),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (categoryTab == 0) tokens.spendColor else tokens.incomeColor
                    )
                }

                HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.5f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(txns, key = { _, tx -> tx.id }) { idx, tx ->
                        TransactionRowItem(
                            tx = tx,
                            category = tx.categoryId?.let { categoriesMap[it] },
                            account = accountsMap[tx.accountId],
                            toAccount = tx.toAccountId?.let { accountsMap[it] },
                            onClick = {
                                // Keep the Category drill-down sheet open so after updating a transaction you stay right in this category list!
                                onEditTransaction(tx)
                            }
                        )
                        if (idx < txns.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = tokens.cardBorder.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (activeMerchantSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedMerchantBreakdown = null },
            sheetState = sheetState,
            containerColor = tokens.cardBg
        ) {
            val txns = activeMerchantSheet.transactions
            val initial = activeMerchantSheet.name.firstOrNull()?.uppercaseChar()?.toString() ?: "M"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(activeMerchantSheet.color.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = activeMerchantSheet.color
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeMerchantSheet.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${bounds.label} • ${txns.size} transaction${if (txns.size == 1) "" else "s"} (${activeMerchantSheet.percent.roundToInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = Formatters.rupee(activeMerchantSheet.amount),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (merchantTab == 0) tokens.spendColor else tokens.incomeColor
                    )
                }

                HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.5f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(txns, key = { _, tx -> tx.id }) { idx, tx ->
                        TransactionRowItem(
                            tx = tx,
                            category = tx.categoryId?.let { categoriesMap[it] },
                            account = accountsMap[tx.accountId],
                            toAccount = tx.toAccountId?.let { accountsMap[it] },
                            onClick = {
                                // Keep the Merchant drill-down sheet open so after updating a transaction you stay right in this merchant list!
                                onEditTransaction(tx)
                            }
                        )
                        if (idx < txns.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = tokens.cardBorder.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDateRangePicker) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = customStartMillis,
            initialSelectedEndDateMillis = customEndMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedStartDateMillis?.let { customStartMillis = Formatters.startOfDay(it) }
                    state.selectedEndDateMillis?.let { customEndMillis = Formatters.startOfDay(it) + 86_399_999L }
                    showDateRangePicker = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(state = state, modifier = Modifier.height(420.dp))
        }
    }
}

private data class CategoryBreakdownRow(
    val categoryId: Long?,
    val slice: PieSlice,
    val transactions: List<Transaction>
)

private data class MerchantBreakdownRow(
    val merchantKey: String,
    val name: String,
    val amount: Double,
    val percent: Float,
    val color: Color,
    val transactions: List<Transaction>
)

private data class BoundsResult(
    val start: Long,
    val end: Long,
    val label: String,
    val prevLabel: String,
    val prevStart: Long,
    val prevEnd: Long
)

private fun computeBounds(range: AnalysisRange, offset: Int, customStart: Long, customEnd: Long): BoundsResult {
    val cal = Calendar.getInstance()
    return when (range) {
        AnalysisRange.WEEK -> {
            cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
            cal.add(Calendar.WEEK_OF_YEAR, offset)
            val s = Formatters.startOfDay(cal.timeInMillis)
            val e = Formatters.advanceDate(s, days = 7) - 1L
            val ps = Formatters.advanceDate(s, days = -7)
            val pe = s - 1L
            BoundsResult(s, e, "${Formatters.dateShort(s)} – ${Formatters.dateShort(e)}", "${Formatters.dateShort(ps)} – ${Formatters.dateShort(pe)}", ps, pe)
        }
        AnalysisRange.MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, offset)
            val s = Formatters.startOfDay(cal.timeInMillis)
            val label = Formatters.monthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
            val e = Formatters.advanceDate(s, months = 1) - 1L
            val prevCal = Calendar.getInstance().apply { timeInMillis = s; add(Calendar.MONTH, -1) }
            val ps = Formatters.startOfDay(prevCal.timeInMillis)
            val pe = s - 1L
            val pLabel = Formatters.monthYear(prevCal.get(Calendar.YEAR), prevCal.get(Calendar.MONTH))
            BoundsResult(s, e, label, pLabel, ps, pe)
        }
        AnalysisRange.YEAR -> {
            cal.set(Calendar.MONTH, Calendar.JANUARY)
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.YEAR, offset)
            val y = cal.get(Calendar.YEAR)
            val s = Formatters.startOfDay(cal.timeInMillis)
            val e = Formatters.advanceDate(s, years = 1) - 1L
            val ps = Formatters.advanceDate(s, years = -1)
            val pe = s - 1L
            BoundsResult(s, e, "$y", "${y - 1}", ps, pe)
        }
        AnalysisRange.CUSTOM -> {
            val s = minOf(customStart, customEnd)
            val e = maxOf(customStart, customEnd)
            val span = (e - s).coerceAtLeast(86_400_000L)
            BoundsResult(s, e, "${Formatters.dateShort(s)} – ${Formatters.dateShort(e)}", "Previous Range", s - span, s - 1L)
        }
    }
}

private fun buildTrendPoints(txns: List<Transaction>, range: AnalysisRange): List<TrendPoint> {
    if (txns.isEmpty()) return emptyList()
    return if (range == AnalysisRange.YEAR) {
        val monthFmt = SimpleDateFormat("MMM", Locale.getDefault())
        val monthFullFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        txns.groupBy {
            Calendar.getInstance().apply { timeInMillis = it.timestamp }.get(Calendar.MONTH)
        }.toSortedMap().map { (monthIdx, list) ->
            val c = Calendar.getInstance().apply { timeInMillis = list.first().timestamp; set(Calendar.MONTH, monthIdx); set(Calendar.DAY_OF_MONTH, 1) }
            TrendPoint(
                label = monthFmt.format(c.time),
                value = list.sumOf { it.amount },
                fullDateLabel = monthFullFmt.format(c.time)
            )
        }
    } else {
        val dayFmt = SimpleDateFormat("dd", Locale.getDefault())
        val fullFmt = SimpleDateFormat("dd MMM", Locale.getDefault())
        val grouped = txns.groupBy { Formatters.startOfDay(it.timestamp) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val minDay = grouped.keys.minOrNull() ?: return emptyList()
        val maxDay = grouped.keys.maxOrNull() ?: return emptyList()
        val spanDays = ((maxDay - minDay) / 86_400_000L).toInt()
        if (spanDays in 1..31) {
            // Fill every calendar day in the range (including ₹0 days) so the daily trend curve is truthful!
            (0..spanDays).map { offset ->
                val dayStart = Formatters.advanceDate(minDay, days = offset)
                TrendPoint(
                    label = dayFmt.format(Date(dayStart)),
                    value = grouped[dayStart] ?: 0.0,
                    fullDateLabel = fullFmt.format(Date(dayStart))
                )
            }
        } else {
            grouped.toSortedMap().map { (dayStart, sum) ->
                TrendPoint(
                    label = dayFmt.format(Date(dayStart)),
                    value = sum,
                    fullDateLabel = fullFmt.format(Date(dayStart))
                )
            }
        }
    }
}
