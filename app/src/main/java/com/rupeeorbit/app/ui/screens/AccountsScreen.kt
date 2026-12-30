package com.rupeeorbit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    BackHandler(enabled = selectedAccount != null) {
        selectedAccountId = null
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
        val creditCards = accounts.filter { it.type == AccountType.CREDIT_CARD }
        val bankAccounts = accounts.filter { it.type == AccountType.BANK }
        val loanAccounts = accounts.filter { it.type == AccountType.LOAN }
        val walletAccounts = accounts.filter { it.type == AccountType.WALLET }
        val cashAccounts = accounts.filter { it.type == AccountType.CASH }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. Editorial Vault Masthead
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PORTFOLIO",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.8.sp,
                            color = tokens.accentColor
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Accounts", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                            PrivacyEyeButton(hidden = amountsHidden, onToggle = onToggleAmountsHidden)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = onTransferClick,
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.cardBg,
                            border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, null, tint = tokens.goldAccent, modifier = Modifier.size(16.dp))
                                Text("TRANSFER", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        Surface(
                            onClick = { editingAccount = null; showAddDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.pillActiveBg,
                            border = BorderStroke(1.dp, tokens.goldAccent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = tokens.pillActiveText, modifier = Modifier.size(16.dp))
                                Text("ADD", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black, letterSpacing = 1.sp, color = tokens.pillActiveText)
                            }
                        }
                    }
                }
            }

            // 2. Sculpted Net Account Value Monolith with Asset vs Liability Ratio Bar
            item {
                HeroBannerCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("NET PORTFOLIO VALUE", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = tokens.heroContentSecondary)
                        Text(
                            text = "${accounts.size} ACCOUNTS",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.2.sp,
                            color = tokens.goldAccent
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val netColor = if (netTotal < 0.0) Color(0xFFFF3B30) else tokens.heroContentPrimary
                    Text(
                        text = displayRupee(netTotal),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 34.sp),
                        fontWeight = FontWeight.Black,
                        color = netColor
                    )
                    Spacer(Modifier.height(14.dp))

                    // Segmented Asset vs Liability Proportion Bar
                    val absAssets = liquidAssets.coerceAtLeast(0.0)
                    val absDebt = liabilities.coerceAtLeast(0.0)
                    val grossTotal = (absAssets + absDebt).coerceAtLeast(1.0)
                    val assetWeight = (absAssets / grossTotal).toFloat().coerceIn(0.05f, 0.95f)
                    if (absAssets > 0.0 || absDebt > 0.0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(tokens.heroBorderColor.copy(alpha = 0.45f)),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (absAssets > 0.0) {
                                Box(
                                    modifier = Modifier
                                        .weight(assetWeight)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(tokens.incomeColor)
                                )
                            }
                            if (absDebt > 0.0) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f - assetWeight)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(tokens.spendColor)
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.heroSubPillBg,
                            border = BorderStroke(1.dp, tokens.heroBorderColor.copy(alpha = 0.65f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tokens.incomeColor))
                                    Text("LIQUID ASSETS", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp, color = tokens.heroContentSecondary)
                                }
                                Text(displayRupee(liquidAssets), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = tokens.incomeColor)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.heroSubPillBg,
                            border = BorderStroke(1.dp, tokens.heroBorderColor.copy(alpha = 0.65f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tokens.spendColor))
                                    Text("CARDS & LOANS", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp, color = tokens.heroContentSecondary)
                                }
                                Text(
                                    text = displayRupee(liabilities),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = if (liabilities > 0.0) tokens.spendColor else tokens.incomeColor
                                )
                            }
                        }
                    }
                }
            }

            // 3. CREDIT CARD DECK — Horizontal Swipeable Metallic Physical Cards!
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val ccSum = creditCards.sumOf { it.balance }
                    VaultSectionHeader(
                        title = "CREDIT CARDS",
                        totalText = displayRupee(ccSum),
                        totalColor = if (ccSum > 0.0) Color(0xFFFF3B30) else tokens.incomeColor,
                        onAdd = { editingAccount = Account(name = "", type = AccountType.CREDIT_CARD, balance = 0.0); showAddDialog = true },
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                    if (creditCards.isEmpty()) {
                        EmptyVaultSlot(
                            label = "+ ADD CREDIT CARD",
                            modifier = Modifier.padding(horizontal = 18.dp),
                            onClick = { editingAccount = Account(name = "", type = AccountType.CREDIT_CARD, balance = 0.0); showAddDialog = true }
                        )
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(creditCards, key = { it.id }) { card ->
                                val txCount = transactions.count { it.accountId == card.id || it.toAccountId == card.id }
                                MetallicCreditCardDeckItem(
                                    account = card,
                                    txCount = txCount,
                                    onClick = { selectedAccountId = card.id },
                                    onPayBill = { onPayLoanEmiClick(card) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. BANK ACCOUNTS — 2-Column NeoPOP Bento Grid
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val bankSum = bankAccounts.sumOf { it.balance }
                    VaultSectionHeader(
                        title = "BANK ACCOUNTS",
                        totalText = displayRupee(bankSum),
                        totalColor = if (bankSum < 0.0) tokens.spendColor else tokens.incomeColor,
                        onAdd = { editingAccount = Account(name = "", type = AccountType.BANK, balance = 0.0); showAddDialog = true }
                    )
                    if (bankAccounts.isEmpty()) {
                        EmptyVaultSlot(
                            label = "+ ADD BANK ACCOUNT",
                            onClick = { editingAccount = Account(name = "", type = AccountType.BANK, balance = 0.0); showAddDialog = true }
                        )
                    } else {
                        BentoAccountGrid(
                            accounts = bankAccounts,
                            transactions = transactions,
                            onSelect = { selectedAccountId = it.id }
                        )
                    }
                }
            }

            // 5. LOAN ACCOUNTS — Sculpted Payoff Trackers
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val loanSum = loanAccounts.sumOf { it.balance }
                    VaultSectionHeader(
                        title = "LOAN ACCOUNTS",
                        totalText = displayRupee(loanSum),
                        totalColor = if (loanSum > 0.0) Color(0xFFFF3B30) else tokens.incomeColor,
                        onAdd = { editingAccount = Account(name = "", type = AccountType.LOAN, balance = 0.0); showAddDialog = true }
                    )
                    if (loanAccounts.isEmpty()) {
                        EmptyVaultSlot(
                            label = "+ ADD LOAN ACCOUNT",
                            onClick = { editingAccount = Account(name = "", type = AccountType.LOAN, balance = 0.0); showAddDialog = true }
                        )
                    } else {
                        loanAccounts.forEach { loan ->
                            val txCount = transactions.count { it.accountId == loan.id || it.toAccountId == loan.id }
                            LoanAccountTile(
                                account = loan,
                                txCount = txCount,
                                onClick = { selectedAccountId = loan.id },
                                onPayEmi = { onPayLoanEmiClick(loan) }
                            )
                        }
                    }
                }
            }

            // 6. WALLETS — 2-Column Bento Grid
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val walletSum = walletAccounts.sumOf { it.balance }
                    VaultSectionHeader(
                        title = "WALLETS & FASTAG",
                        totalText = displayRupee(walletSum),
                        totalColor = if (walletSum < 0.0) tokens.spendColor else tokens.incomeColor,
                        onAdd = { editingAccount = Account(name = "", type = AccountType.WALLET, balance = 0.0); showAddDialog = true }
                    )
                    if (walletAccounts.isEmpty()) {
                        EmptyVaultSlot(
                            label = "+ ADD WALLET",
                            onClick = { editingAccount = Account(name = "", type = AccountType.WALLET, balance = 0.0); showAddDialog = true }
                        )
                    } else {
                        BentoAccountGrid(
                            accounts = walletAccounts,
                            transactions = transactions,
                            onSelect = { selectedAccountId = it.id }
                        )
                    }
                }
            }

            // 7. CASH — Compact Vault Tile
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val cashSum = cashAccounts.sumOf { it.balance }
                    VaultSectionHeader(
                        title = "CASH IN HAND",
                        totalText = displayRupee(cashSum),
                        totalColor = if (cashSum < 0.0) tokens.spendColor else tokens.incomeColor,
                        onAdd = { editingAccount = Account(name = "", type = AccountType.CASH, balance = 0.0); showAddDialog = true }
                    )
                    if (cashAccounts.isEmpty()) {
                        EmptyVaultSlot(
                            label = "+ ADD CASH",
                            onClick = { editingAccount = Account(name = "", type = AccountType.CASH, balance = 0.0); showAddDialog = true }
                        )
                    } else {
                        BentoAccountGrid(
                            accounts = cashAccounts,
                            transactions = transactions,
                            onSelect = { selectedAccountId = it.id }
                        )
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
                                shape = RoundedCornerShape(10.dp),
                                color = tokens.accentColor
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
private fun VaultSectionHeader(
    title: String,
    totalText: String,
    totalColor: Color,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitTokens.current
    SectionOverline(
        text = title,
        modifier = modifier,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = totalText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Black,
                    color = totalColor
                )
                Surface(
                    onClick = onAdd,
                    shape = RoundedCornerShape(7.dp),
                    color = tokens.cardBg,
                    border = BorderStroke(1.dp, tokens.cardBorder)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add $title",
                        tint = tokens.goldAccent,
                        modifier = Modifier.padding(4.dp).size(15.dp)
                    )
                }
            }
        }
    )
}

@Composable
private fun EmptyVaultSlot(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tokens = LocalOrbitTokens.current
    SoftCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(Icons.Rounded.Add, null, tint = tokens.goldAccent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun BentoAccountGrid(
    accounts: List<Account>,
    transactions: List<Transaction>,
    onSelect: (Account) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        accounts.chunked(2).forEach { pair ->
            if (pair.size == 1) {
                val acc = pair.first()
                val txCount = transactions.count { it.accountId == acc.id || it.toAccountId == acc.id }
                StandardAccountTile(account = acc, txCount = txCount, onClick = { onSelect(acc) })
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { acc ->
                        val txCount = transactions.count { it.accountId == acc.id || it.toAccountId == acc.id }
                        BentoAccountCard(
                            account = acc,
                            txCount = txCount,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(acc) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoAccountCard(
    account: Account,
    txCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val tint = Color(account.accentHex)
    SoftCard(modifier = modifier, cornerRadius = 14.dp, onClick = onClick) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(accountTypeIcon(account.type), null, tint = tint, modifier = Modifier.size(18.dp))
                }
                if (account.lastFourDigits.isNotBlank()) {
                    Text(
                        text = "•• ${account.lastFourDigits}",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "${txCount}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = displayRupee(account.balance),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (account.balance < 0.0) tokens.spendColor else tokens.incomeColor
                )
                Text(
                    text = "$txCount txn${if (txCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StandardAccountTile(account: Account, txCount: Int, onClick: () -> Unit) {
    val tokens = LocalOrbitTokens.current
    val tint = Color(account.accentHex)
    SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 14.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(accountTypeIcon(account.type), null, tint = tint, modifier = Modifier.size(19.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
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
                    fontWeight = FontWeight.Black,
                    color = if (account.balance < 0.0) tokens.spendColor else tokens.incomeColor
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun LoanAccountTile(
    account: Account,
    txCount: Int,
    onClick: () -> Unit,
    onPayEmi: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val paidRatio = if (account.creditLimit > 0.0) {
        ((account.creditLimit - account.balance) / account.creditLimit).toFloat().coerceIn(0f, 1f)
    } else 0f
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1F1610), Color(0xFF151210), Color(0xFF0E0E10))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(tokens.goldAccent.copy(alpha = 0.55f), Color(0xFF2B2622))),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("HOME LOAN", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.8.sp, color = tokens.goldAccent)
                        if (account.creditLimit > 0.0) {
                            Surface(shape = RoundedCornerShape(4.dp), color = tokens.goldAccent.copy(alpha = 0.16f)) {
                                Text(
                                    text = "${(paidRatio * 100).toInt()}% PAID",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.goldAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("PRINCIPAL LEFT", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp, color = Color(0xFFA8A29E))
                    Text(
                        text = displayRupee(account.balance),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = if (account.balance > 0.0) Color(0xFFFF3B30) else Color(0xFF00D084)
                    )
                }
            }

            if (account.creditLimit > 0.0) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    LinearProgressIndicator(
                        progress = { paidRatio },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = tokens.goldAccent,
                        trackColor = Color.White.copy(alpha = 0.10f)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Original ${displayCompactRupee(account.creditLimit)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA8A29E)
                        )
                        Text(
                            text = "$txCount EMI txn${if (txCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA8A29E)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (account.lastFourDigits.isNotBlank()) "•••• ${account.lastFourDigits} • " else ""}EMI Day ${daySuffix(account.billingDay)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD6D3D1)
                )
                Surface(
                    onClick = onPayEmi,
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF5F3EE)
                ) {
                    Text(
                        text = "PAY EMI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFF0B0B0D),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetallicCreditCardDeckItem(
    account: Account,
    txCount: Int,
    onClick: () -> Unit,
    onPayBill: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val usedPct = if (account.creditLimit > 0.0) (account.balance / account.creditLimit).toFloat().coerceIn(0f, 1f) else 0f
    val accent = Color(account.accentHex)
    val shape = RoundedCornerShape(16.dp)
    val cardPalette = remember(account.id, account.accentHex) {
        when ((account.id % 4L).toInt()) {
            0 -> listOf(Color(0xFF1A1D2B), Color(0xFF11131D), Color(0xFF0A0B0F))
            1 -> listOf(Color(0xFF231B2E), Color(0xFF15101D), Color(0xFF0B0A10))
            2 -> listOf(Color(0xFF102420), Color(0xFF0B1816), Color(0xFF080E0D))
            else -> listOf(Color(0xFF24201A), Color(0xFF161411), Color(0xFF0C0B0A))
        }
    }

    Box(
        modifier = Modifier
            .width(296.dp)
            .clip(shape)
            .background(Brush.linearGradient(cardPalette))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(tokens.goldAccent.copy(alpha = 0.65f), accent.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))),
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        // Subtle RupeeOrbit Orbital Arc watermark
        Canvas(modifier = Modifier.matchParentSize()) {
            val arcCenter = Offset(size.width * 0.92f, size.height * 0.12f)
            drawCircle(
                color = tokens.goldAccent.copy(alpha = 0.08f),
                radius = size.minDimension * 0.68f,
                center = arcCenter,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = 0.09f),
                radius = size.minDimension * 0.44f,
                center = arcCenter,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Row: Gold EMV Chip + Card Name + Last 4 Digits
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Bespoke Metallic Gold EMV Chip
                    Canvas(modifier = Modifier.size(width = 30.dp, height = 22.dp)) {
                        drawRoundRect(
                            brush = Brush.linearGradient(listOf(Color(0xFFF0D59B), Color(0xFFB58E43))),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                        val lineColor = Color(0xFF5A4315).copy(alpha = 0.55f)
                        drawLine(lineColor, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 0.8.dp.toPx())
                        drawLine(lineColor, Offset(size.width * 0.35f, 0f), Offset(size.width * 0.35f, size.height), strokeWidth = 0.8.dp.toPx())
                        drawLine(lineColor, Offset(size.width * 0.68f, 0f), Offset(size.width * 0.68f, size.height), strokeWidth = 0.8.dp.toPx())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (account.lastFourDigits.isNotBlank()) "••••  ••••  ${account.lastFourDigits}" else "$txCount TXNS",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.4.sp,
                            color = Color(0xFFB4B4BE)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }

            // Middle: Prominent Vivid Red Outstanding Due + Utilization Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "TOTAL DUE",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.6.sp,
                            color = Color(0xFF9C9CA8)
                        )
                        Text(
                            text = displayRupee(account.balance),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Black,
                            color = if (account.balance > 0.0) Color(0xFFFF3B30) else Color(0xFF00D084)
                        )
                    }
                    if (account.creditLimit > 0.0) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "LIMIT",
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 1.2.sp,
                                color = Color(0xFF9C9CA8)
                            )
                            Text(
                                text = displayCompactRupee(account.creditLimit),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE5E5EC)
                            )
                        }
                    }
                }

                // Utilization Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(usedPct)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (usedPct > 0.7f) Color(0xFFFF3B30) else tokens.goldAccent)
                    )
                }
            }

            // Footer: Statement / Due Date + Stark PAY BILL Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "STMT ${daySuffix(account.billingDay)} • DUE ${daySuffix(account.dueDay)}",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.sp,
                        color = Color(0xFFC8C8D2)
                    )
                    Text(
                        text = "$txCount txn${if (txCount == 1) "" else "s"} in history",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8A8A96)
                    )
                }
                Surface(
                    onClick = onPayBill,
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFF5F3EE)
                ) {
                    Text(
                        text = "PAY BILL",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFF0B0B0D),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
