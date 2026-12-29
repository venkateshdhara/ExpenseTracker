package com.rupeeorbit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.components.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.util.Formatters
import java.util.Calendar

@Composable
fun AccountsScreen(
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    amountsHidden: Boolean = false,
    onToggleAmountsHidden: () -> Unit = {},
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    onEditTransaction: (Transaction) -> Unit,
    onTransferClick: () -> Unit,
    onPayLoanEmiClick: (Account) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedAccount = remember(accounts, selectedAccountId) {
        selectedAccountId?.let { id -> accounts.firstOrNull { it.id == id } }
    }

    if (selectedAccount != null) {
        AccountDetailScreen(
            account = selectedAccount,
            allAccounts = accounts,
            categories = categories,
            transactions = transactions,
            onBack = { selectedAccountId = null },
            onEditAccount = {
                editingAccount = selectedAccount
                showAddDialog = true
            },
            onDeleteAccount = {
                onDeleteAccount(selectedAccount)
                selectedAccountId = null
            },
            onPayLoanEmi = { onPayLoanEmiClick(selectedAccount) },
            onEditTransaction = onEditTransaction
        )
    } else {
        val liquidAssets = accounts.filter { it.type != AccountType.CREDIT_CARD && it.type != AccountType.LOAN }.sumOf { it.balance }
        val liabilities = accounts.filter { it.type == AccountType.CREDIT_CARD || it.type == AccountType.LOAN }.sumOf { it.balance }
        val netTotal = liquidAssets - liabilities

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Accounts", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                        PrivacyEyeButton(hidden = amountsHidden, onToggle = onToggleAmountsHidden)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = onTransferClick,
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.cardBg,
                            border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.SwapHoriz, null, tint = tokens.accentColor, modifier = Modifier.size(16.dp))
                                Text("Transfer", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Surface(
                            onClick = { editingAccount = null; showAddDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                Text("Add", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }

            // Net Worth Overview Card
            item {
                HeroBannerCard(modifier = Modifier.fillMaxWidth()) {
                    Text("NET ACCOUNT VALUE", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                    Spacer(Modifier.height(4.dp))
                    val netColor = if (netTotal < 0.0) Color(0xFFFF3B30) else tokens.heroContentPrimary
                    Text(displayRupee(netTotal), style = MaterialTheme.typography.headlineLarge, color = netColor)
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = tokens.heroSubPillBg) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("TOTAL ASSETS", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                                Text(displayRupee(liquidAssets), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.heroContentPrimary)
                            }
                        }
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), color = tokens.heroSubPillBg) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("CARDS & LOANS", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                                Text(displayRupee(liabilities), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.heroContentPrimary)
                            }
                        }
                    }
                }
            }

            // All 4 Account Categories: Bank Accounts, Credit Cards, Wallets, Cash
            AccountType.entries.forEach { accType ->
                val group = accounts.filter { it.type == accType }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(accType.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                                IconButton(
                                    onClick = {
                                        editingAccount = Account(name = "", type = accType, balance = 0.0)
                                        showAddDialog = true
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Add ${accType.label}", tint = tokens.navActiveTint, modifier = Modifier.size(20.dp))
                                }
                            }
                            val groupSum = group.sumOf { it.balance }
                            val isLiability = accType == AccountType.LOAN || accType == AccountType.CREDIT_CARD
                            val headerColor = if (isLiability) {
                                if (groupSum > 0.0) tokens.spendColor else tokens.incomeColor
                            } else {
                                if (groupSum < 0.0) tokens.spendColor else tokens.incomeColor
                            }
                            Text(
                                text = displayRupee(groupSum),
                                style = MaterialTheme.typography.labelMedium,
                                color = headerColor
                            )
                        }
                        if (group.isEmpty()) {
                            SoftCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 16.dp,
                                onClick = { editingAccount = Account(name = "", type = accType, balance = 0.0); showAddDialog = true }
                            ) {
                                Text(
                                    "+ Add ${accType.label.removeSuffix("s")}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            group.forEach { acc ->
                                val txCount = transactions.count { it.accountId == acc.id || it.toAccountId == acc.id }
                                when (acc.type) {
                                    AccountType.CREDIT_CARD -> CreditCardTile(
                                        account = acc,
                                        txCount = txCount,
                                        onClick = { selectedAccountId = acc.id }
                                    )
                                    AccountType.LOAN -> LoanAccountTile(
                                        account = acc,
                                        txCount = txCount,
                                        onClick = { selectedAccountId = acc.id }
                                    )
                                    else -> StandardAccountTile(
                                        account = acc,
                                        txCount = txCount,
                                        onClick = { selectedAccountId = acc.id }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AccountEditorDialog(
            initial = editingAccount,
            onDismiss = { showAddDialog = false },
            onSave = {
                onSaveAccount(it)
                showAddDialog = false
            },
            onDelete = { acc ->
                onDeleteAccount(acc)
                if (selectedAccountId == acc.id) selectedAccountId = null
                showAddDialog = false
            }
        )
    }
}

private enum class AccountDateRange(val label: String) {
    CYCLE("Cycle"),
    ALL("All"),
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    CUSTOM("Custom")
}

private fun daySuffix(day: Int): String {
    val d = day.coerceIn(1, 31)
    if (d in 11..13) return "${d}th"
    return when (d % 10) {
        1 -> "${d}st"
        2 -> "${d}nd"
        3 -> "${d}rd"
        else -> "${d}th"
    }
}

private fun computeBillingCycleBounds(statementDay: Int, offset: Int): Triple<Long, Long, String> {
    val today = Calendar.getInstance()
    val stmtDay = statementDay.coerceIn(1, 28)
    val startCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (today.get(Calendar.DAY_OF_MONTH) <= stmtDay) {
            add(Calendar.MONTH, -1)
        }
        set(Calendar.DAY_OF_MONTH, stmtDay)
        add(Calendar.DAY_OF_MONTH, 1) // Cycle starts the day after statement generation
        add(Calendar.MONTH, offset)
    }
    val endCal = Calendar.getInstance().apply {
        timeInMillis = startCal.timeInMillis
        add(Calendar.MONTH, 1)
        add(Calendar.MILLISECOND, -1)
    }
    val s = startCal.timeInMillis
    val e = endCal.timeInMillis
    return Triple(s, e, "${Formatters.dateShort(s)} – ${Formatters.dateShort(e)}")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDetailScreen(
    account: Account,
    allAccounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    onBack: () -> Unit,
    onEditAccount: () -> Unit,
    onDeleteAccount: () -> Unit,
    onPayLoanEmi: () -> Unit,
    onEditTransaction: (Transaction) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val availableRanges = remember(account.type) {
        if (account.type == AccountType.CREDIT_CARD) AccountDateRange.entries
        else AccountDateRange.entries.filter { it != AccountDateRange.CYCLE }
    }
    // 0 = All, 1 = Expense, 2 = Income, 3 = Transfers
    var selectedFilter by remember { mutableIntStateOf(0) }
    var dateRange by remember(account.id) {
        mutableStateOf(if (account.type == AccountType.CREDIT_CARD) AccountDateRange.CYCLE else AccountDateRange.MONTH)
    }
    var periodOffset by remember(account.id, account.billingDay) {
        val initialOffset = if (account.type == AccountType.CREDIT_CARD) {
            val (curS, curE, _) = computeBillingCycleBounds(account.billingDay, 0)
            val hasCurrent = transactions.any { (it.accountId == account.id || it.toAccountId == account.id) && it.timestamp in curS..curE }
            if (!hasCurrent) {
                val (prevS, prevE, _) = computeBillingCycleBounds(account.billingDay, -1)
                val hasPrev = transactions.any { (it.accountId == account.id || it.toAccountId == account.id) && it.timestamp in prevS..prevE }
                if (hasPrev) -1 else 0
            } else 0
        } else 0
        mutableIntStateOf(initialOffset)
    }
    var customStartMillis by remember { mutableLongStateOf(Formatters.advanceDate(Formatters.startOfDay(System.currentTimeMillis()), days = -14)) }
    var customEndMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDateRangePicker by remember { mutableStateOf(false) }

    val (rangeStart, rangeEnd, rangeLabel) = remember(dateRange, periodOffset, customStartMillis, customEndMillis, account.billingDay) {
        val cal = Calendar.getInstance()
        when (dateRange) {
            AccountDateRange.CYCLE -> computeBillingCycleBounds(account.billingDay, periodOffset)
            AccountDateRange.ALL -> Triple(0L, Long.MAX_VALUE, "All Time")
            AccountDateRange.WEEK -> {
                cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                cal.add(Calendar.WEEK_OF_YEAR, periodOffset)
                val s = Formatters.startOfDay(cal.timeInMillis)
                val e = Formatters.advanceDate(s, days = 7) - 1L
                Triple(s, e, "${Formatters.dateShort(s)} – ${Formatters.dateShort(e)}")
            }
            AccountDateRange.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, periodOffset)
                val s = Formatters.startOfDay(cal.timeInMillis)
                val e = Formatters.advanceDate(s, months = 1) - 1L
                Triple(s, e, Formatters.monthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH)))
            }
            AccountDateRange.YEAR -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.YEAR, periodOffset)
                val s = Formatters.startOfDay(cal.timeInMillis)
                val e = Formatters.advanceDate(s, years = 1) - 1L
                Triple(s, e, "${cal.get(Calendar.YEAR)}")
            }
            AccountDateRange.CUSTOM -> {
                val s = minOf(customStartMillis, customEndMillis)
                val e = maxOf(customStartMillis, customEndMillis)
                Triple(s, e, "${Formatters.dateShort(s)} – ${Formatters.dateShort(e)}")
            }
        }
    }

    val accountTxns = remember(transactions, account.id, rangeStart, rangeEnd) {
        transactions.filter {
            (it.accountId == account.id || it.toAccountId == account.id) &&
                it.timestamp in rangeStart..rangeEnd
        }
    }
    val totalIncome = remember(accountTxns, account.id) {
        accountTxns.filter { it.type == TransactionType.INCOME && it.accountId == account.id }.sumOf { it.amount }
    }
    val totalExpense = remember(accountTxns, account.id) {
        accountTxns.filter { it.countsAsExpense && it.accountId == account.id }.sumOf { it.amount }
    }
    val filteredTxns = remember(accountTxns, selectedFilter, account.id) {
        when (selectedFilter) {
            1 -> accountTxns.filter { it.countsAsExpense && it.accountId == account.id }
            2 -> accountTxns.filter { it.type == TransactionType.INCOME }
            3 -> accountTxns.filter { it.type == TransactionType.TRANSFER }
            else -> accountTxns
        }
    }
    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(allAccounts) { allAccounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header with Back + Account Title (weighted so long names never push Edit/Delete off-screen!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        append(account.type.label.removeSuffix("s"))
                        if (account.lastFourDigits.isNotBlank()) append(" • •••• ${account.lastFourDigits}")
                    }
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onEditAccount) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Account")
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Account", tint = tokens.spendColor)
                }
            }
        }

        // Date Range Filter: All | Week | Month | Year | Custom + Period Navigator
        item {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillSegmentedControl(
                    options = availableRanges.map { it.label },
                    selectedIndex = availableRanges.indexOf(dateRange).coerceAtLeast(0),
                    onSelect = { idx ->
                        dateRange = availableRanges[idx]
                        periodOffset = 0
                        if (dateRange == AccountDateRange.CUSTOM) showDateRangePicker = true
                    }
                )
                if (dateRange != AccountDateRange.ALL) {
                    SoftCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        onClick = if (dateRange == AccountDateRange.CUSTOM) ({ showDateRangePicker = true }) else null
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = {
                                if (dateRange == AccountDateRange.CUSTOM) showDateRangePicker = true else periodOffset--
                            }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous") }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(rangeLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${accountTxns.size} TRANSACTION${if (accountTxns.size == 1) "" else "S"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                if (dateRange == AccountDateRange.CUSTOM) showDateRangePicker = true
                                else if (periodOffset < 0) periodOffset++
                            }) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next") }
                        }
                    }
                }
            }
        }

        // Top Summary Card with Clickable Income & Expense Cards!
        item {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroBannerCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (account.type) {
                                    AccountType.CREDIT_CARD -> "CURRENT OUTSTANDING"
                                    AccountType.LOAN -> "REMAINING LOAN BALANCE"
                                    else -> "CURRENT BALANCE"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.heroContentSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            val isLiability = account.type == AccountType.LOAN || account.type == AccountType.CREDIT_CARD
                            val detailBalColor = if (isLiability) {
                                if (account.balance > 0.0) Color(0xFFFF3B30) else Color(0xFF22C55E)
                            } else {
                                if (account.balance < 0.0) Color(0xFFFF3B30) else Color(0xFF22C55E)
                            }
                            Text(
                                text = displayRupee(account.balance),
                                style = MaterialTheme.typography.headlineLarge,
                                color = detailBalColor
                            )
                        }
                        if (account.type == AccountType.LOAN || account.type == AccountType.CREDIT_CARD) {
                            Surface(
                                onClick = onPayLoanEmi,
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = if (account.type == AccountType.LOAN) "Pay EMI" else "Pay Bill",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    if (account.type == AccountType.CREDIT_CARD) {
                        Spacer(Modifier.height(6.dp))
                        val (_, _, curCycleLabel) = computeBillingCycleBounds(account.billingDay, 0)
                        val limitPart = if (account.creditLimit > 0.0) "  •  Limit: ${displayRupee(account.creditLimit)}" else ""
                        Text(
                            text = "Statement: ${daySuffix(account.billingDay)}  •  Payment Due: ${daySuffix(account.dueDay)}$limitPart  •  Cycle: $curCycleLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.heroContentSecondary
                        )
                    } else if (account.type == AccountType.LOAN) {
                        Spacer(Modifier.height(6.dp))
                        val origPart = if (account.creditLimit > 0.0) "  •  Original Loan: ${displayRupee(account.creditLimit)}" else ""
                        Text(
                            text = "EMI Due: ${daySuffix(account.billingDay)}$origPart",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.heroContentSecondary
                        )
                    }
                    Spacer(Modifier.height(14.dp))

                    // Clickable Expense & Income Stat Boxes — tap to filter transactions directly!
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val expActive = selectedFilter == 1
                        val incActive = selectedFilter == 2
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (expActive) 1.5.dp else 0.dp,
                                    color = if (expActive) tokens.spendColor else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedFilter = if (expActive) 0 else 1 },
                            shape = RoundedCornerShape(14.dp),
                            color = if (expActive) tokens.spendColor.copy(alpha = 0.24f) else tokens.heroSubPillBg
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("EXPENSE", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (LocalAmountsHidden.current) "₹ •••••" else "-${Formatters.rupee(totalExpense)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.heroContentPrimary
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (incActive) 1.5.dp else 0.dp,
                                    color = if (incActive) tokens.incomeColor else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedFilter = if (incActive) 0 else 2 },
                            shape = RoundedCornerShape(14.dp),
                            color = if (incActive) tokens.incomeColor.copy(alpha = 0.24f) else tokens.heroSubPillBg
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("INCOME", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (LocalAmountsHidden.current) "₹ •••••" else "+${Formatters.rupee(totalIncome)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.heroContentPrimary
                                )
                            }
                        }
                    }
                }

                // Segmented Filter Pills: All | Expense | Income | Transfer
                PillSegmentedControl(
                    options = listOf("All", "Expense", "Income", "Transfer"),
                    selectedIndex = selectedFilter,
                    onSelect = { selectedFilter = it }
                )
            }
        }

        // Filtered Transactions List
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val heading = when (selectedFilter) {
                    1 -> "Expense Transactions"
                    2 -> "Income Transactions"
                    3 -> "Transfers"
                    else -> "All Transactions"
                }
                Text(heading, style = MaterialTheme.typography.titleMedium)
                Text("${filteredTxns.size} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (filteredTxns.isEmpty()) {
            item {
                SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 18.dp) {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        Text("No transactions in this filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            item {
                SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 18.dp) {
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
                                color = tokens.cardBorder.copy(alpha = 0.45f)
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

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove ${account.name}?", fontWeight = FontWeight.Bold) },
            text = { Text("This will remove ${account.name} from your ${account.type.label}.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StandardAccountTile(account: Account, txCount: Int, onClick: () -> Unit) {
    val tokens = LocalOrbitTokens.current
    val tint = Color(account.accentHex)
    SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(accountTypeIcon(account.type), null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        if (account.lastFourDigits.isNotBlank()) append("•••• ${account.lastFourDigits} • ")
                        append("$txCount txn${if (txCount == 1) "" else "s"}")
                    }
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = displayRupee(account.balance),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (account.balance < 0.0) tokens.spendColor else tokens.incomeColor
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun LoanAccountTile(account: Account, txCount: Int, onClick: () -> Unit) {
    val paidRatio = if (account.creditLimit > 0.0) {
        ((account.creditLimit - account.balance) / account.creditLimit).toFloat().coerceIn(0f, 1f)
    } else 0f
    SoftCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        containerColor = Color.Transparent,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF78350F), Color(0xFF451A03), Color(0xFF1C1917))))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LOAN ACCOUNT • $txCount TXNS", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
                        Text(account.name, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("REMAINING", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.36f)
                        ) {
                            Text(
                                text = displayRupee(account.balance),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (account.balance > 0.0) Color(0xFFFF3B30) else Color(0xFF22C55E),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (account.creditLimit > 0.0) {
                    LinearProgressIndicator(
                        progress = { paidRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = Color(0xFFFBBF24),
                        trackColor = Color.White.copy(alpha = 0.16f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "${if (account.lastFourDigits.isNotBlank()) "•••• ${account.lastFourDigits} • " else ""}EMI Day: ${account.billingDay}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFEF3C7)
                    )
                    Text(
                        text = if (account.creditLimit > 0) "Loan ${displayRupee(account.creditLimit)} (${(paidRatio * 100).toInt()}% paid)" else "Tap for EMIs →",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFEF3C7)
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditCardTile(account: Account, txCount: Int, onClick: () -> Unit) {
    val usedPct = if (account.creditLimit > 0.0) (account.balance / account.creditLimit).toFloat().coerceIn(0f, 1f) else 0f
    SoftCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        containerColor = Color.Transparent,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF312E81), Color(0xFF1E1B4B), Color(0xFF0F172A))))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CREDIT CARD • $txCount TXNS", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC7D2FE))
                        Text(account.name, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("OUTSTANDING", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC7D2FE))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.36f)
                        ) {
                            Text(
                                text = displayRupee(account.balance),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (account.balance > 0.0) Color(0xFFFF3B30) else Color(0xFF22C55E),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { usedPct },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Color(0xFFA5B4FC),
                    trackColor = Color.White.copy(alpha = 0.16f)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "${if (account.lastFourDigits.isNotBlank()) "•••• ${account.lastFourDigits} • " else ""}Stmt ${daySuffix(account.billingDay)} • Due ${daySuffix(account.dueDay)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE0E7FF)
                    )
                    Text(
                        text = if (account.creditLimit > 0) "Limit ${displayCompactRupee(account.creditLimit)}" else "Tap for cycle →",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE0E7FF)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountEditorDialog(
    initial: Account?,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit,
    onDelete: (Account) -> Unit
) {
    val isEditing = initial != null && initial.id != 0L
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.BANK) }
    var balanceText by remember { mutableStateOf(if (initial != null && initial.balance != 0.0) initial.balance.toString() else "") }
    var lastFour by remember { mutableStateOf(initial?.lastFourDigits.orEmpty()) }
    var limitText by remember { mutableStateOf(if (initial != null && initial.creditLimit > 0) initial.creditLimit.toString() else "") }
    var billingDayText by remember { mutableStateOf((initial?.billingDay ?: 15).toString()) }
    var dueDayText by remember { mutableStateOf((initial?.dueDay ?: 5).toString()) }

    val colorOptions = listOf(0xFF10B981L, 0xFF2563EBL, 0xFF7C3AEDL, 0xFFD97706L, 0xFFDC2626L, 0xFF06B6D4L)
    var selectedColor by remember { mutableLongStateOf(initial?.accentHex ?: colorOptions.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Account" else "New Account", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AccountType.entries) { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = {
                                Text(
                                    when (t) {
                                        AccountType.BANK -> "Bank"
                                        AccountType.CREDIT_CARD -> "Card"
                                        AccountType.LOAN -> "Loan"
                                        AccountType.WALLET -> "Wallet"
                                        AccountType.CASH -> "Cash"
                                    }
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(
                            when (type) {
                                AccountType.LOAN -> "Loan Name (e.g., Home Loan 87)"
                                AccountType.CREDIT_CARD -> "Card Name (e.g., ICICI Coral 2008)"
                                else -> "Account Name (e.g., ICICI Bank 9012)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = {
                        Text(
                            when (type) {
                                AccountType.CREDIT_CARD -> "Current Outstanding Due (₹)"
                                AccountType.LOAN -> "Remaining Loan Balance (₹)"
                                else -> "Current Balance (₹)"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == AccountType.BANK || type == AccountType.CREDIT_CARD || type == AccountType.LOAN) {
                    OutlinedTextField(
                        value = lastFour,
                        onValueChange = { if (it.length <= 4) lastFour = it.filter(Char::isDigit) },
                        label = { Text("Last 2-4 Digits (for SMS Auto-Matching)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (type == AccountType.CREDIT_CARD) {
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Credit Limit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = billingDayText,
                            onValueChange = { billingDayText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Statement Gen Day") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDayText,
                            onValueChange = { dueDayText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Payment Due Day") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else if (type == AccountType.LOAN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = limitText,
                            onValueChange = { limitText = it },
                            label = { Text("Original Loan Amt (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = billingDayText,
                            onValueChange = { billingDayText = it.filter(Char::isDigit).take(2) },
                            label = { Text("EMI Day") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(96.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(
                            Account(
                                id = initial?.id ?: 0L,
                                name = trimmed,
                                type = type,
                                balance = balanceText.toDoubleOrNull() ?: 0.0,
                                lastFourDigits = lastFour,
                                creditLimit = limitText.toDoubleOrNull() ?: 0.0,
                                billingDay = (billingDayText.toIntOrNull() ?: 15).coerceIn(1, 31),
                                dueDay = (dueDayText.toIntOrNull() ?: 5).coerceIn(1, 31),
                                accentHex = selectedColor,
                                createdAt = initial?.createdAt ?: System.currentTimeMillis()
                            )
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEditing) {
                    TextButton(onClick = { onDelete(initial) }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
