package com.rupeeorbit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.components.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitColors
import com.rupeeorbit.app.util.Formatters
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    debts: List<Debt>,
    monthlyBudget: Double,
    duplicateCount: Int,
    amountsHidden: Boolean = false,
    onToggleAmountsHidden: () -> Unit = {},
    onCycleTheme: () -> Unit,
    onVoiceAddClick: () -> Unit,
    onScanSmsClick: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenAnalysis: () -> Unit,
    onOpenDuplicatesInMore: () -> Unit,
    onOpenDebtsInMore: () -> Unit,
    onOpenScheduledInMore: () -> Unit,
    onEditTransaction: (Transaction) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<TransactionType?>(null) }

    val now = System.currentTimeMillis()
    val monthHeader = remember { SimpleDateFormat("MMMM yyyy", Locale.US).format(Date(now)).uppercase() }
    val startOfMonth = Formatters.startOfMonth(now)
    val monthTxns = remember(transactions) { transactions.filter { it.timestamp >= startOfMonth } }
    val monthExpense = remember(monthTxns) { monthTxns.filter { it.countsAsExpense }.sumOf { it.amount } }
    val monthIncome = remember(monthTxns) { monthTxns.filter { it.type == TransactionType.INCOME }.sumOf { it.amount } }
    val monthNet = monthIncome - monthExpense

    val dayOfMonth = remember { Calendar.getInstance().get(Calendar.DAY_OF_MONTH).coerceAtLeast(1) }
    val dailyBurn = monthExpense / dayOfMonth.toDouble()

    val activeLent = debts.filter { !it.isSettled && it.type == DebtType.LENT }.sumOf { it.amount }
    val activeBorrowed = debts.filter { !it.isSettled && it.type == DebtType.BORROWED }.sumOf { it.amount }

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    // Top Spending Category Spotlight for the Bento Cockpit
    val topCategory = remember(monthTxns, categoriesMap) {
        monthTxns.filter { it.countsAsExpense }
            .groupBy { it.categoryId }
            .map { (cid, list) -> Pair(cid?.let { categoriesMap[it] }, list.sumOf { it.amount }) }
            .maxByOrNull { it.second }
    }

    val filteredTxns = remember(transactions, searchQuery, filterType) {
        transactions.filter { tx ->
            val matchType = when (filterType) {
                null -> true
                TransactionType.EXPENSE -> tx.countsAsExpense
                else -> tx.type == filterType
            }
            val q = searchQuery.trim().lowercase()
            val catName = tx.categoryId?.let { categoriesMap[it]?.name.orEmpty() }.orEmpty()
            val accName = accountsMap[tx.accountId]?.name.orEmpty()
            val matchQuery = q.isEmpty() ||
                tx.title.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.comment.lowercase().contains(q) ||
                catName.lowercase().contains(q) ||
                accName.lowercase().contains(q)
            matchType && matchQuery
        }.take(35)
    }

    // Group transactions by Date for the editorial Ledger Feed
    val groupedByDay = remember(filteredTxns) {
        val todayKey = Formatters.dayKey(System.currentTimeMillis())
        val yestKey = Formatters.dayKey(System.currentTimeMillis() - 86_400_000L)
        filteredTxns.groupBy { Formatters.dayKey(it.timestamp) }.entries.map { (key, list) ->
            val label = when (key) {
                todayKey -> "TODAY"
                yestKey -> "YESTERDAY"
                else -> Formatters.dateShort(list.first().timestamp).uppercase()
            }
            val daySpend = list.filter { it.countsAsExpense }.sumOf { it.amount }
            Triple(label, daySpend, list)
        }
    }

    val budgetProgress = if (monthlyBudget > 0) (monthExpense / monthlyBudget).toFloat().coerceIn(0f, 1f) else 0f
    val budgetPct = if (monthlyBudget > 0) ((monthExpense / monthlyBudget) * 100).toInt() else 0
    val budgetBarColor = when {
        budgetPct >= 100 -> tokens.spendColor
        budgetPct >= 80 -> tokens.goldAccent
        else -> tokens.incomeColor
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 126.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Editorial Masthead (CRED-inspired luxury header with RupeeOrbit identity)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = monthHeader,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.2.sp,
                        color = tokens.goldAccent
                    )
                    Text(
                        text = "RupeeOrbit",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrivacyEyeButton(hidden = amountsHidden, onToggle = onToggleAmountsHidden)
                    HeaderSquareIcon(
                        icon = Icons.Rounded.Mic,
                        tint = tokens.goldAccent,
                        desc = "Voice Log",
                        onClick = onVoiceAddClick
                    )
                    HeaderSquareIcon(
                        icon = Icons.Rounded.Palette,
                        tint = MaterialTheme.colorScheme.onSurface,
                        desc = "Switch Theme",
                        onClick = onCycleTheme
                    )
                }
            }
        }

        // 2. Sculpted Monolith Spend & Budget Vault Card
        item {
            HeroBannerCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MONTHLY SPENDING",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.sp,
                        color = tokens.heroContentSecondary
                    )
                    Surface(
                        onClick = onOpenAnalysis,
                        shape = RoundedCornerShape(8.dp),
                        color = tokens.goldAccent.copy(alpha = 0.16f),
                        border = BorderStroke(0.8.dp, tokens.goldAccent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "INSIGHTS →",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            letterSpacing = 1.4.sp,
                            color = tokens.goldAccent,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = displayRupee(monthExpense),
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 36.sp,
                    letterSpacing = (-1.2).sp,
                    color = tokens.heroContentPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (amountsHidden) "Burn rate • ₹ •••/day" else "Burn rate • ${Formatters.rupee(dailyBurn)}/day",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.heroContentSecondary
                )

                Spacer(Modifier.height(16.dp))

                // Segmented 12-Block NeoPOP Budget Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "BUDGET LIMIT",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        letterSpacing = 1.6.sp,
                        color = tokens.heroContentSecondary
                    )
                    Text(
                        text = if (amountsHidden) "••%  •  ₹ •••••" else "$budgetPct%  •  ${Formatters.rupee(monthlyBudget)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = budgetBarColor
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val totalBlocks = 16
                    val filledBlocks = (budgetProgress * totalBlocks).toInt().coerceIn(0, totalBlocks)
                    for (i in 0 until totalBlocks) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i < filledBlocks) budgetBarColor else Color.White.copy(alpha = 0.12f))
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Spacer(Modifier.height(12.dp))

                // Crisp 2-Column Inflow & Net Cashflow Ticker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "INFLOW",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            letterSpacing = 1.5.sp,
                            color = tokens.heroContentSecondary
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (amountsHidden) "₹ •••••" else "+${Formatters.rupee(monthIncome)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = tokens.incomeColor
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 16.dp)
                    ) {
                        Text(
                            text = "NET CASHFLOW",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            letterSpacing = 1.5.sp,
                            color = tokens.heroContentSecondary
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = displayRupee(monthNet),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (monthNet >= 0.0) tokens.heroContentPrimary else tokens.spendColor
                        )
                    }
                }
            }
        }

        // 3. Asymmetric Bento Cockpit: Sync SMS + Top Spend Category Spotlight
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left: Primary NeoPOP Sync SMS & Voice Action Stack
                Column(
                    modifier = Modifier.weight(1.05f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoPopButton(
                        text = "SYNC SMS",
                        icon = Icons.Rounded.Sms,
                        onClick = onScanSmsClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SoftCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 12.dp,
                        onClick = onOpenAccounts
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CreditCard, null, tint = tokens.goldAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${accounts.size} Vault Accounts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(Icons.Rounded.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                        }
                    }
                }

                // Right: Top Spending Category Spotlight Card
                SoftCard(
                    modifier = Modifier.weight(0.95f),
                    cornerRadius = 12.dp,
                    onClick = onOpenAnalysis
                ) {
                    val topCat = topCategory?.first
                    val topAmt = topCategory?.second ?: 0.0
                    val topPct = if (monthExpense > 0.0) ((topAmt / monthExpense) * 100).toInt() else 0
                    val topColor = topCat?.let { Color(it.colorHex) } ?: tokens.goldAccent
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOP SPEND",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                letterSpacing = 1.4.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(topColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    categoryIcon(topCat?.iconKey ?: "category"),
                                    null,
                                    tint = topColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Text(
                            text = topCat?.name ?: "No spend yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (topAmt > 0.0) "${displayCompactRupee(topAmt)} • $topPct%" else "Start tracking",
                            style = MaterialTheme.typography.labelMedium,
                            color = topColor
                        )
                    }
                }
            }
        }

        // 4. Compact Debts & Scheduled EMIs Strip
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactBentoPill(
                    label = "DEBTS",
                    value = "Get ${displayCompactRupee(activeLent)} · Owe ${displayCompactRupee(activeBorrowed)}",
                    icon = Icons.Rounded.Handshake,
                    tint = tokens.goldAccent,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDebtsInMore
                )
                CompactBentoPill(
                    label = "AUTO EMIs",
                    value = "Scheduled Rules",
                    icon = Icons.Rounded.EventRepeat,
                    tint = OrbitColors.TransferBlue,
                    modifier = Modifier.weight(0.72f),
                    onClick = onOpenScheduledInMore
                )
            }
        }

        // 5. High-Contrast Duplicate Review Alert Strip
        if (duplicateCount > 0) {
            item {
                SoftCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 12.dp,
                    containerColor = tokens.goldAccent.copy(alpha = if (tokens.isDark) 0.12f else 0.16f),
                    onClick = onOpenDuplicatesInMore
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.CallMerge, null, tint = tokens.goldAccent, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "$duplicateCount Potential Duplicate${if (duplicateCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap to 1-click merge SMS & statement entries",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text("MERGE →", style = MaterialTheme.typography.labelSmall, color = tokens.goldAccent)
                    }
                }
            }
        }

        // 6. Ledger Header + Sharp Search + Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(
                    text = "ACTIVITY LEDGER",
                    trailing = {
                        Text(
                            text = "${filteredTxns.size} ENTRIES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search merchant, comment, account...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(19.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(18.dp)) }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                coroutineScope.launch { listState.animateScrollToItem(4) }
                            }
                        },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = tokens.cardBg,
                        unfocusedContainerColor = tokens.cardBg,
                        unfocusedBorderColor = tokens.cardBorder.copy(alpha = if (tokens.isDark) 1f else 0.25f),
                        focusedBorderColor = tokens.goldAccent
                    )
                )
                PillSegmentedControl(
                    options = listOf("All", "Spend", "Income", "Transfer"),
                    selectedIndex = when (filterType) {
                        null -> 0
                        TransactionType.EXPENSE -> 1
                        TransactionType.INCOME -> 2
                        TransactionType.TRANSFER -> 3
                    },
                    onSelect = { idx ->
                        filterType = when (idx) {
                            1 -> TransactionType.EXPENSE
                            2 -> TransactionType.INCOME
                            3 -> TransactionType.TRANSFER
                            else -> null
                        }
                    }
                )
            }
        }

        // 7. Date-Grouped Editorial Ledger Cards (with Daily Spend Subtotals!)
        if (groupedByDay.isEmpty()) {
            item {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
                        Text("No matching transactions. Tap + to record.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            groupedByDay.forEach { (dateLabel, daySpend, dayTxns) ->
                item(key = "day_$dateLabel") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 1.8.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (daySpend > 0.0) {
                                Text(
                                    text = if (amountsHidden) "₹ ••••" else "-${Formatters.rupee(daySpend)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.spendColor
                                )
                            }
                        }
                        SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
                            dayTxns.forEachIndexed { idx, tx ->
                                TransactionRowItem(
                                    tx = tx,
                                    category = tx.categoryId?.let { categoriesMap[it] },
                                    account = accountsMap[tx.accountId],
                                    toAccount = tx.toAccountId?.let { accountsMap[it] },
                                    onClick = { onEditTransaction(tx) }
                                )
                                if (idx < dayTxns.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = tokens.cardBorder.copy(alpha = if (tokens.isDark) 0.55f else 0.14f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderSquareIcon(
    icon: ImageVector,
    tint: Color,
    desc: String,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = tokens.cardBg,
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorder.copy(alpha = if (tokens.isDark) 1f else 0.22f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = tint,
            modifier = Modifier.padding(9.dp).size(19.dp)
        )
    }
}

@Composable
private fun CompactBentoPill(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    SoftCard(modifier = modifier, cornerRadius = 12.dp, onClick = onClick) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
