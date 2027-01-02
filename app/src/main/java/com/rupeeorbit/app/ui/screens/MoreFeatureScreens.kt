package com.rupeeorbit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.data.DuplicateCandidate
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.components.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitColors
import com.rupeeorbit.app.util.Formatters

// --- 1. CATEGORIES MANAGER (All 19 Expense + 6 Income defaults, Add/Edit/Delete/Set Default!) ---
@Composable
fun CategoriesManagerScreen(
    categories: List<Category>,
    onSave: (Category) -> Unit,
    onSetDefault: (Category) -> Unit,
    onDelete: (Category) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Expense, 1 = Income
    val currentType = if (tab == 0) CategoryType.EXPENSE else CategoryType.INCOME
    val filtered = remember(categories, currentType) { categories.filter { it.type == currentType } }
    var editingCat by remember { mutableStateOf<Category?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Categories",
                onBack = onBack,
                trailing = {
                    Button(
                        onClick = { editingCat = null; showDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text("+ Add", fontWeight = FontWeight.Black) }
                }
            )
        }
        item {
            PillSegmentedControl(
                options = listOf("Expense (${categories.count { it.type == CategoryType.EXPENSE }})", "Income (${categories.count { it.type == CategoryType.INCOME }})"),
                selectedIndex = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }
        item {
            Text(
                "Tap ★ to set the Default Category, or tap any category to Edit / Delete it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        items(filtered, key = { it.id }) { cat ->
            val col = Color(cat.colorHex)
            SoftCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                cornerRadius = 18.dp,
                onClick = { editingCat = cat; showDialog = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(col.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(categoryIcon(cat.iconKey), null, tint = col, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(cat.name, style = MaterialTheme.typography.titleMedium)
                            if (cat.isDefault) {
                                Text("Default ${cat.type.label} Category", style = MaterialTheme.typography.labelSmall, color = tokens.navActiveTint)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onSetDefault(cat) }) {
                            Icon(
                                imageVector = if (cat.isDefault) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Set Default",
                                tint = if (cat.isDefault) OrbitColors.AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { editingCat = cat; showDialog = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        CategoryEditorDialog(
            initial = editingCat,
            defaultType = currentType,
            onDismiss = { showDialog = false },
            onSave = { onSave(it); showDialog = false },
            onDelete = { onDelete(it); showDialog = false }
        )
    }
}

@Composable
private fun CategoryEditorDialog(
    initial: Category?,
    defaultType: CategoryType,
    onDismiss: () -> Unit,
    onSave: (Category) -> Unit,
    onDelete: (Category) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val isEditing = initial != null && initial.id != 0L
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var isDefault by remember { mutableStateOf(initial?.isDefault ?: false) }
    val colors = listOf(
        0xFFFF6B6BL, 0xFFEA580CL, 0xFFF59E0BL, 0xFF84CC16L, 0xFF10D98EL,
        0xFF06B6D4L, 0xFF0284C7L, 0xFF38BDF8L, 0xFF6366F1L, 0xFFA855F7L,
        0xFFEC4899L, 0xFF64748BL
    )
    var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: colors.first()) }
    val iconKeys = listOf(
        "build", "utilities", "more_horiz", "restaurant", "grocery", "shopping_bag",
        "bolt", "home", "medical", "flight", "car", "fuel",
        "movie", "coffee", "wifi", "phone", "apparel", "spa",
        "school", "bank", "trending_up", "savings", "subscriptions", "plumbing",
        "electrical", "pets", "gift", "fitness", "shield", "work",
        "coupon", "sell", "return_money", "category"
    )
    var iconKey by remember { mutableStateOf(initial?.iconKey ?: "category") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Category" else "New ${defaultType.label} Category", fontWeight = FontWeight.Black) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Color", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(colors) { hex ->
                        val selected = colorHex == hex
                        Surface(
                            onClick = { colorHex = hex },
                            shape = CircleShape,
                            color = Color(hex),
                            border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                            modifier = Modifier.size(30.dp)
                        ) {}
                    }
                }
                Text("Choose Icon", style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    iconKeys.chunked(6).forEach { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowKeys.forEach { key ->
                                val selected = iconKey == key
                                val tint = Color(colorHex)
                                Surface(
                                    onClick = { iconKey = key },
                                    modifier = Modifier.weight(1f).aspectRatio(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) tint.copy(alpha = 0.2f) else tokens.pillTrackBg,
                                    border = BorderStroke(
                                        width = if (selected) 1.6.dp else 0.8.dp,
                                        color = if (selected) tint else tokens.cardBorder
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = categoryIcon(key),
                                            contentDescription = key,
                                            tint = if (selected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            repeat(6 - rowKeys.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Set as Default Category")
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val clean = name.trim()
                if (clean.isNotEmpty()) {
                    onSave(
                        Category(
                            id = initial?.id ?: 0L,
                            name = clean,
                            type = initial?.type ?: defaultType,
                            iconKey = iconKey,
                            colorHex = colorHex,
                            isDefault = isDefault
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial) }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

// --- 2. DEBTS (LEND & BORROW + DUE DATE REMINDERS) ---
@Composable
fun DebtsManagerScreen(
    debts: List<Debt>,
    accounts: List<Account>,
    onSave: (Debt) -> Unit,
    onSettle: (Debt) -> Unit,
    onDelete: (Debt) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var filterTab by remember { mutableIntStateOf(0) } // 0 = Active, 1 = Settled
    var editingDebt by remember { mutableStateOf<Debt?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val totalLent = debts.filter { !it.isSettled && it.type == DebtType.LENT }.sumOf { it.amount }
    val totalBorrowed = debts.filter { !it.isSettled && it.type == DebtType.BORROWED }.sumOf { it.amount }
    val visible = debts.filter { if (filterTab == 0) !it.isSettled else it.isSettled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Debts & Reminders",
                onBack = onBack,
                trailing = {
                    Button(
                        onClick = { editingDebt = null; showDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text("+ Add", fontWeight = FontWeight.Black) }
                }
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftCard(modifier = Modifier.weight(1f), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("TO RECEIVE (LENT)", style = MaterialTheme.typography.labelSmall, color = tokens.incomeColor)
                        Spacer(Modifier.height(4.dp))
                        Text(Formatters.rupee(totalLent), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = tokens.incomeColor)
                    }
                }
                SoftCard(modifier = Modifier.weight(1f), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("TO PAY (BORROWED)", style = MaterialTheme.typography.labelSmall, color = tokens.spendColor)
                        Spacer(Modifier.height(4.dp))
                        Text(Formatters.rupee(totalBorrowed), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = tokens.spendColor)
                    }
                }
            }
        }
        item {
            PillSegmentedControl(
                options = listOf("Active (${debts.count { !it.isSettled }})", "Settled (${debts.count { it.isSettled }})"),
                selectedIndex = filterTab,
                onSelect = { filterTab = it },
                modifier = Modifier.padding(horizontal = 18.dp)
            )
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    "No ${if (filterTab == 0) "active" else "settled"} debts yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            items(visible, key = { it.id }) { debt ->
                val accent = if (debt.type == DebtType.LENT) tokens.incomeColor else tokens.spendColor
                SoftCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    cornerRadius = 20.dp,
                    onClick = { editingDebt = debt; showDialog = true }
                ) {
                    Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(debt.personName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                    SmallTagChip(debt.type.label.uppercase(), accent)
                                }
                                if (debt.note.isNotBlank()) {
                                    Text(debt.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(Formatters.rupee(debt.amount), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = accent)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    imageVector = if (debt.reminderEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                    contentDescription = null,
                                    tint = if (debt.reminderEnabled) OrbitColors.AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = debt.dueDateMillis?.let { "Due ${Formatters.dateMedium(it)}" } ?: "No due date",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!debt.isSettled) {
                                Button(
                                    onClick = { onSettle(debt) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.18f), contentColor = accent),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("Mark Settled", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            } else {
                                SmallTagChip("SETTLED", tokens.incomeColor)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        DebtEditorDialog(
            initial = editingDebt,
            accounts = accounts,
            onDismiss = { showDialog = false },
            onSave = { onSave(it); showDialog = false },
            onDelete = { onDelete(it); showDialog = false }
        )
    }
}

@Composable
private fun DebtEditorDialog(
    initial: Debt?,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onSave: (Debt) -> Unit,
    onDelete: (Debt) -> Unit
) {
    val isEditing = initial != null && initial.id != 0L
    var personName by remember { mutableStateOf(initial?.personName.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: DebtType.LENT) }
    var amountText by remember { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var dueDaysAhead by remember { mutableStateOf("7") }
    var reminderEnabled by remember { mutableStateOf(initial?.reminderEnabled ?: true) }
    val accId = initial?.accountId ?: accounts.firstOrNull()?.id

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Debt" else "Add Debt (Lend / Borrow)", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == DebtType.LENT, onClick = { type = DebtType.LENT }, label = { Text("Lent to Friend") })
                    FilterChip(selected = type == DebtType.BORROWED, onClick = { type = DebtType.BORROWED }, label = { Text("Borrowed") })
                }
                OutlinedTextField(value = personName, onValueChange = { personName = it }, label = { Text("Friend / Person Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Reason / Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dueDaysAhead, onValueChange = { dueDaysAhead = it.filter(Char::isDigit).take(3) }, label = { Text("Remind after (days)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Enable Notification Reminder")
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: return@Button
                if (personName.isBlank() || amt <= 0.0) return@Button
                val days = (dueDaysAhead.toIntOrNull() ?: 7).coerceAtLeast(1)
                val due = initial?.dueDateMillis ?: Formatters.advanceDate(System.currentTimeMillis(), days = days)
                onSave(
                    Debt(
                        id = initial?.id ?: 0L,
                        personName = personName.trim(),
                        type = type,
                        amount = amt,
                        note = note.trim(),
                        accountId = accId,
                        createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                        dueDateMillis = due,
                        reminderEnabled = reminderEnabled,
                        isSettled = initial?.isSettled ?: false,
                        settledAt = initial?.settledAt
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

// --- 3. SCHEDULED TRANSACTIONS (MONTHLY EMIs & RECURRING AUTO-RECORD) ---
@Composable
fun ScheduledTransactionsScreen(
    scheduled: List<ScheduledTransaction>,
    accounts: List<Account>,
    categories: List<Category>,
    onSave: (ScheduledTransaction) -> Unit,
    onDelete: (ScheduledTransaction) -> Unit,
    onRunNow: (ScheduledTransaction) -> Unit,
    onProcessDue: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var editingItem by remember { mutableStateOf<ScheduledTransaction?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    val accMap = remember(accounts) { accounts.associateBy { it.id } }
    val catMap = remember(categories) { categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Scheduled EMIs",
                onBack = onBack,
                trailing = {
                    Button(
                        onClick = { editingItem = null; showDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) { Text("+ Add EMI", fontWeight = FontWeight.Black) }
                }
            )
        }
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Record Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        Text("Due EMIs & bills record automatically without manual entry.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onProcessDue, shape = RoundedCornerShape(12.dp)) { Text("Check Due") }
                }
            }
        }
        items(scheduled, key = { it.id }) { item ->
            SoftCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                cornerRadius = 20.dp,
                onClick = { editingItem = item; showDialog = true }
            ) {
                Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                SmallTagChip(item.frequency.label, OrbitColors.TransferBlue)
                            }
                            Text(
                                "${catMap[item.categoryId]?.name ?: "General"} • ${accMap[item.accountId]?.name ?: "Account"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            Formatters.rupee(item.amount),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            color = if (item.type == TransactionType.INCOME) tokens.incomeColor else tokens.spendColor
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Next due: ${Formatters.dateMedium(item.nextDueMillis)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onRunNow(item) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) { Text("Record Now", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        ScheduledEditorDialog(
            initial = editingItem,
            accounts = accounts,
            categories = categories,
            onDismiss = { showDialog = false },
            onSave = { onSave(it); showDialog = false },
            onDelete = { onDelete(it); showDialog = false }
        )
    }
}

@Composable
private fun ScheduledEditorDialog(
    initial: ScheduledTransaction?,
    accounts: List<Account>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (ScheduledTransaction) -> Unit,
    onDelete: (ScheduledTransaction) -> Unit
) {
    val isEditing = initial != null && initial.id != 0L
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var amountText by remember { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var txType by remember { mutableStateOf(initial?.type ?: TransactionType.EXPENSE) }
    var frequency by remember { mutableStateOf(initial?.frequency ?: RecurrenceFrequency.MONTHLY) }
    var accountId by remember { mutableLongStateOf(initial?.accountId ?: accounts.firstOrNull { it.type == AccountType.BANK }?.id ?: accounts.firstOrNull()?.id ?: 0L) }
    var toAccountId by remember { mutableStateOf(initial?.toAccountId ?: accounts.firstOrNull { it.type == AccountType.LOAN }?.id ?: accounts.firstOrNull { it.id != accountId }?.id) }
    val expenseCats = remember(categories) { categories.filter { it.type == CategoryType.EXPENSE } }
    var categoryId by remember { mutableStateOf(initial?.categoryId ?: expenseCats.firstOrNull { it.name == "Loans" }?.id ?: expenseCats.firstOrNull { it.isDefault }?.id) }
    var autoRecord by remember { mutableStateOf(initial?.autoRecord ?: true) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Scheduled EMI" else "New Scheduled EMI", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = txType == TransactionType.EXPENSE, onClick = { txType = TransactionType.EXPENSE }, label = { Text("Expense") })
                    FilterChip(selected = txType == TransactionType.TRANSFER, onClick = { txType = TransactionType.TRANSFER }, label = { Text("EMI Transfer → Loan") })
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("EMI / Bill Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(RecurrenceFrequency.entries) { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f.label) })
                    }
                }
                Text(if (txType == TransactionType.TRANSFER) "From Account (Bank)" else "Account", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(accounts) { a ->
                        FilterChip(selected = accountId == a.id, onClick = { accountId = a.id }, label = { Text(a.name) })
                    }
                }
                if (txType == TransactionType.TRANSFER) {
                    Text("To Loan / Card Account", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts.filter { it.id != accountId }) { a ->
                            FilterChip(selected = toAccountId == a.id, onClick = { toAccountId = a.id }, label = { Text(a.name) })
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Record on Due Date")
                    Switch(checked = autoRecord, onCheckedChange = { autoRecord = it })
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: return@Button
                if (title.isBlank() || amt <= 0.0 || accountId == 0L) return@Button
                onSave(
                    ScheduledTransaction(
                        id = initial?.id ?: 0L,
                        title = title.trim(),
                        type = txType,
                        amount = amt,
                        categoryId = if (txType == TransactionType.TRANSFER) null else categoryId,
                        accountId = accountId,
                        toAccountId = if (txType == TransactionType.TRANSFER) toAccountId else null,
                        frequency = frequency,
                        nextDueMillis = initial?.nextDueMillis ?: Formatters.advanceDate(System.currentTimeMillis(), months = 1),
                        autoRecord = autoRecord,
                        isActive = true,
                        note = note.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

// --- 4. SMS AUTO-READER CENTER + LIVE BANK SMS TESTER ---
@Composable
fun SmsAutoReaderScreen(
    hasPermission: Boolean,
    hasNotificationAccess: Boolean = false,
    smsTransactions: List<Transaction>,
    accounts: List<Account>,
    categories: List<Category>,
    onRequestPermission: () -> Unit,
    onOpenNotificationAccess: () -> Unit = {},
    onScanInbox: () -> Unit,
    onSimulateSms: (String, String) -> Unit,
    onEditTransaction: (Transaction) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val catMap = remember(categories) { categories.associateBy { it.id } }
    val accMap = remember(accounts) { accounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubScreenHeader("SMS & RCS Auto-Reader", onBack = onBack) }
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (hasPermission) Icons.Rounded.CheckCircle else Icons.Rounded.Sms,
                            null,
                            tint = if (hasPermission) tokens.incomeColor else OrbitColors.AmberGold
                        )
                        Text(
                            if (hasPermission) "SMS Auto-Tracking Active" else "SMS Permission Needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Text(
                        "Automatically reads Bank, UPI & Credit Card SMS to extract Amount, Debited/Credited type, Account last 4 digits, Merchant, and Balance updates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!hasPermission) {
                            Button(
                                onClick = onRequestPermission,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                            ) { Text("Grant SMS Permission", fontWeight = FontWeight.Black) }
                        }
                        Button(
                            onClick = onScanInbox,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text("Scan & Fix SMS Tags", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (hasNotificationAccess) Icons.Rounded.CheckCircle else Icons.Rounded.NotificationsActive,
                            null,
                            tint = if (hasNotificationAccess) tokens.incomeColor else tokens.accentColor
                        )
                        Text(
                            if (hasNotificationAccess) "RCS & Balance Sync Active" else "Enable RCS & Balance Sync",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Text(
                        "Android isolates RCS Business messages (like HDFC Bank RCS Account Balance cards in Google Messages) from standard SMS. Enable Notification Access so RupeeOrbit automatically syncs live RCS balances and alerts — or share an RCS screenshot directly to RupeeOrbit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenNotificationAccess,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasNotificationAccess) tokens.pillTrackBg else MaterialTheme.colorScheme.primary,
                            contentColor = if (hasNotificationAccess) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            if (hasNotificationAccess) "Manage Notification Access" else "Enable RCS Notification Access",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            Text(
                "Auto-Recorded from SMS (${smsTransactions.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        items(smsTransactions, key = { it.id }) { tx ->
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 18.dp) {
                TransactionRowItem(
                    tx = tx,
                    category = tx.categoryId?.let { catMap[it] },
                    account = accMap[tx.accountId],
                    toAccount = tx.toAccountId?.let { accMap[it] },
                    onClick = { onEditTransaction(tx) }
                )
            }
        }
    }
}

// --- 5. DUPLICATE REVIEW & MERGE CONFIRMATION SCREEN ---
@Composable
fun DuplicatesMergeScreen(
    candidates: List<DuplicateCandidate>,
    accounts: List<Account>,
    categories: List<Category>,
    onConfirmMerge: (DuplicateCandidate) -> Unit,
    onKeepBoth: (DuplicateCandidate) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val accMap = remember(accounts) { accounts.associateBy { it.id } }
    val catMap = remember(categories) { categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SubScreenHeader("Merge Duplicates (${candidates.size})", onBack = onBack) }

        if (candidates.isEmpty()) {
            item {
                SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = tokens.incomeColor, modifier = Modifier.size(40.dp))
                        Text("All Clean! No Duplicates Detected", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "RupeeOrbit compares transaction dates, exact times, amounts, and sources (SMS vs CSV) to catch duplicates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    "Review each pair below. Merging keeps the exact SMS timestamp, combines notes, removes the duplicate, and adjusts your account balance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            items(candidates, key = { "${it.primary.id}_${it.duplicate.id}" }) { cand ->
                SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SmallTagChip(cand.confidenceLabel, OrbitColors.AmberGold)
                            Text(
                                Formatters.rupee(cand.primary.amount),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (cand.primary.type == TransactionType.INCOME) tokens.incomeColor else tokens.spendColor
                            )
                        }
                        Text(cand.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        // Primary Entry Preview
                        DuplicateEntryCard(
                            badge = if (cand.primary.isFromSms) "SMS (Primary • Exact Time)" else "Primary Entry",
                            badgeColor = tokens.incomeColor,
                            tx = cand.primary,
                            accountName = accMap[cand.primary.accountId]?.name ?: "Account",
                            categoryName = cand.primary.categoryId?.let { catMap[it]?.name } ?: "Transfer"
                        )

                        // Duplicate Entry Preview
                        DuplicateEntryCard(
                            badge = if (cand.duplicate.isFromSms) "SMS (Duplicate)" else "CSV / Manual (Duplicate)",
                            badgeColor = tokens.spendColor,
                            tx = cand.duplicate,
                            accountName = accMap[cand.duplicate.accountId]?.name ?: "Account",
                            categoryName = cand.duplicate.categoryId?.let { catMap[it]?.name } ?: "Transfer"
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onKeepBoth(cand) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Keep Both") }
                            Button(
                                onClick = { onConfirmMerge(cand) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.MergeType, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Merge")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateEntryCard(
    badge: String,
    badgeColor: Color,
    tx: Transaction,
    accountName: String,
    categoryName: String
) {
    val tokens = LocalOrbitTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = tokens.pillTrackBg
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SmallTagChip(badge, badgeColor)
            Text(tx.title, style = MaterialTheme.typography.titleMedium)
            Text(
                categoryName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                accountName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                Formatters.dateTimeShort(tx.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
            if (tx.note.isNotBlank()) {
                Text(tx.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
            }
        }
    }
}
