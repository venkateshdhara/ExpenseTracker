package com.rupeeorbit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.components.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitColors
import com.rupeeorbit.app.util.Formatters
import kotlinx.coroutines.launch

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

    val startOfMonth = Formatters.startOfMonth(System.currentTimeMillis())
    val monthTxns = remember(transactions) { transactions.filter { it.timestamp >= startOfMonth } }
    val monthExpense = remember(monthTxns) { monthTxns.filter { it.countsAsExpense }.sumOf { it.amount } }
    val monthIncome = remember(monthTxns) { monthTxns.filter { it.type == TransactionType.INCOME }.sumOf { it.amount } }
    val monthNet = monthIncome - monthExpense

    val activeLent = debts.filter { !it.isSettled && it.type == DebtType.LENT }.sumOf { it.amount }
    val activeBorrowed = debts.filter { !it.isSettled && it.type == DebtType.BORROWED }.sumOf { it.amount }

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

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
        }.take(25)
    }

    val budgetProgress = if (monthlyBudget > 0) (monthExpense / monthlyBudget).toFloat().coerceIn(0f, 1f) else 0f
    val budgetPct = if (monthlyBudget > 0) ((monthExpense / monthlyBudget) * 100).toInt() else 0

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header with 1-Tap Theme Switcher & Sync SMS
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "RUPEEORBIT",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.navActiveTint,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "Overview",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrivacyEyeButton(hidden = amountsHidden, onToggle = onToggleAmountsHidden)
                    Surface(
                        onClick = onVoiceAddClick,
                        shape = CircleShape,
                        color = tokens.cardBg,
                        border = androidx.compose.foundation.BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = "Voice Add Transaction",
                            tint = tokens.spendColor,
                            modifier = Modifier.padding(10.dp).size(20.dp)
                        )
                    }
                    Surface(
                        onClick = onCycleTheme,
                        shape = CircleShape,
                        color = tokens.cardBg,
                        border = androidx.compose.foundation.BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
                    ) {
                        Icon(
                            Icons.Rounded.Palette,
                            contentDescription = "Switch Theme",
                            tint = tokens.navActiveTint,
                            modifier = Modifier.padding(10.dp).size(20.dp)
                        )
                    }
                    Surface(
                        onClick = onScanSmsClick,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            Text("Sync SMS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
        }

        // Signature Gradient Hero Net Worth & Budget Card
        item {
            HeroBannerCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "THIS MONTH CASHFLOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.heroContentSecondary,
                        letterSpacing = 1.sp
                    )
                    Surface(
                        onClick = onOpenAnalysis,
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.heroSubPillBg
                    ) {
                        Text(
                            text = "Analysis →",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.heroContentPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = displayRupee(monthNet),
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 34.sp,
                    color = tokens.heroContentPrimary
                )
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.heroSubPillBg
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("INCOME", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                            Spacer(Modifier.height(2.dp))
                            Text(if (amountsHidden) "₹ •••••" else "+${Formatters.rupee(monthIncome)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = tokens.heroContentPrimary)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.heroSubPillBg
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("SPENDING", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                            Spacer(Modifier.height(2.dp))
                            Text(if (amountsHidden) "₹ •••••" else "-${Formatters.rupee(monthExpense)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = tokens.heroContentPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Monthly Budget", style = MaterialTheme.typography.labelMedium, color = tokens.heroContentSecondary)
                    Text(if (amountsHidden) "••% of ₹ •••••" else "$budgetPct% of ${Formatters.rupee(monthlyBudget)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black, color = tokens.heroContentPrimary)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { budgetProgress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = tokens.heroContentPrimary,
                    trackColor = tokens.heroSubPillBg
                )
            }
        }

        // Duplicate Review Banner (shows whenever SMS + CSV/Manual potential duplicates exist)
        if (duplicateCount > 0) {
            item {
                SoftCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    onClick = onOpenDuplicatesInMore
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(OrbitColors.AmberGold.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MergeType, null, tint = OrbitColors.AmberGold, modifier = Modifier.size(20.dp))
                            }
                            Column {
                                Text(
                                    "$duplicateCount Possible Duplicate${if (duplicateCount == 1) "" else "s"} Found",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Tap to review & confirm merge (SMS / CSV)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text("Review →", style = MaterialTheme.typography.labelMedium, color = OrbitColors.AmberGold)
                    }
                }
            }
        }

        // Quick Debts & EMIs Bento Row (Account balances live exclusively in Accounts tab)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftCard(modifier = Modifier.weight(1f), cornerRadius = 20.dp, onClick = onOpenDebtsInMore) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Handshake, null, tint = OrbitColors.AmberGold, modifier = Modifier.size(18.dp))
                            Text("Debts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Get ${displayCompactRupee(activeLent)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = tokens.incomeColor)
                        Text("Owe ${displayCompactRupee(activeBorrowed)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = tokens.spendColor)
                    }
                }
                SoftCard(modifier = Modifier.weight(1f), cornerRadius = 20.dp, onClick = onOpenScheduledInMore) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.EventRepeat, null, tint = OrbitColors.TransferBlue, modifier = Modifier.size(18.dp))
                            Text("Scheduled EMIs", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Auto-Record", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
                        Text("Monthly EMIs & SIPs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Search & Filter Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Activity", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("${filteredTxns.size} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search merchant, category, account...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, null) }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                coroutineScope.launch { listState.animateScrollToItem(3) }
                            }
                        },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = tokens.cardBg,
                        unfocusedContainerColor = tokens.cardBg,
                        unfocusedBorderColor = tokens.cardBorder,
                        focusedBorderColor = tokens.navActiveTint
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filterType == null, onClick = { filterType = null }, label = { Text("All") })
                    FilterChip(selected = filterType == TransactionType.EXPENSE, onClick = { filterType = TransactionType.EXPENSE }, label = { Text("Spending") })
                    FilterChip(selected = filterType == TransactionType.INCOME, onClick = { filterType = TransactionType.INCOME }, label = { Text("Income") })
                    FilterChip(selected = filterType == TransactionType.TRANSFER, onClick = { filterType = TransactionType.TRANSFER }, label = { Text("Transfer") })
                }
            }
        }

        // Transactions List
        item {
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                if (filteredTxns.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        Text("No matching transactions. Tap + to add.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    filteredTxns.forEachIndexed { idx, tx ->
                        TransactionRowItem(
                            tx = tx,
                            category = tx.categoryId?.let { categoriesMap[it] },
                            account = accountsMap[tx.accountId],
                            toAccount = tx.toAccountId?.let { accountsMap[it] },
                            onClick = { onEditTransaction(tx) }
                        )
                        if (idx < filteredTxns.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = tokens.cardBorder.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSummaryPill(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    SoftCard(cornerRadius = 20.dp, onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
            }
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
