package com.rupeeorbit.app.ui.sheets

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.components.PillSegmentedControl
import com.rupeeorbit.app.ui.components.categoryIcon
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.util.Formatters
import com.rupeeorbit.app.voice.VoiceParsedTransaction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionSheet(
    accounts: List<Account>,
    categories: List<Category>,
    existing: Transaction? = null,
    voicePrefill: VoiceParsedTransaction? = null,
    initialType: TransactionType = TransactionType.EXPENSE,
    initialToAccountId: Long? = null,
    initialTitle: String = "",
    lookupMerchantCategory: (String, TransactionType) -> Long? = { _, _ -> null },
    onVoiceRecordClick: () -> Unit,
    onScanScreenshotClick: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (Transaction) -> Unit,
    onDelete: ((Transaction) -> Unit)? = null
) {
    val tokens = LocalOrbitTokens.current
    var txType by remember(voicePrefill) { mutableStateOf(existing?.type ?: voicePrefill?.type ?: initialType) }
    var amountText by remember(voicePrefill) {
        mutableStateOf(
            existing?.amount?.toString()
                ?: voicePrefill?.amount?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
                ?: ""
        )
    }
    var title by remember(voicePrefill, initialTitle) { mutableStateOf(existing?.title ?: voicePrefill?.title ?: initialTitle) }
    var note by remember(voicePrefill) { mutableStateOf(existing?.note ?: voicePrefill?.note ?: "") }
    var comment by remember(existing, voicePrefill) { mutableStateOf(existing?.comment ?: voicePrefill?.comment ?: "") }
    var includeTransferCategory by remember(existing, voicePrefill) {
        mutableStateOf(
            if (existing != null && existing.type == TransactionType.TRANSFER) existing.categoryId != null else true
        )
    }
    var timestamp by remember(existing, voicePrefill) {
        mutableLongStateOf(existing?.timestamp ?: voicePrefill?.timestamp ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val expenseCats = remember(categories) { categories.filter { it.type == CategoryType.EXPENSE } }
    val incomeCats = remember(categories) { categories.filter { it.type == CategoryType.INCOME } }
    val activeCats = if (txType == TransactionType.INCOME) incomeCats else expenseCats

    val defaultExpId = remember(expenseCats) { expenseCats.firstOrNull { it.isDefault }?.id ?: expenseCats.firstOrNull()?.id }
    val defaultIncId = remember(incomeCats) { incomeCats.firstOrNull { it.isDefault }?.id ?: incomeCats.firstOrNull()?.id }

    var userPickedCategory by remember(existing, voicePrefill) { mutableStateOf(false) }
    var autoMatchedFromMerchant by remember(existing, voicePrefill) { mutableStateOf(false) }

    var selectedCategoryId by remember(txType, voicePrefill) {
        mutableStateOf(
            when {
                existing != null && existing.type == txType && existing.categoryId != null -> existing.categoryId
                voicePrefill != null && voicePrefill.type == txType && voicePrefill.categoryId != null -> voicePrefill.categoryId
                txType == TransactionType.INCOME -> defaultIncId
                else -> defaultExpId
            }
        )
    }

    // Auto-apply previously used category whenever typing a repeated merchant name on a new transaction!
    LaunchedEffect(title, txType) {
        if (existing == null && !userPickedCategory && title.trim().length >= 2) {
            val learned = lookupMerchantCategory(title, txType)
            if (learned != null && activeCats.any { it.id == learned }) {
                selectedCategoryId = learned
                autoMatchedFromMerchant = true
            } else {
                autoMatchedFromMerchant = false
            }
        }
    }

    var selectedAccountId by remember(voicePrefill, initialToAccountId) {
        mutableLongStateOf(
            existing?.accountId
                ?: voicePrefill?.accountId
                ?: accounts.firstOrNull { it.type == AccountType.BANK && it.id != initialToAccountId }?.id
                ?: accounts.firstOrNull { it.id != initialToAccountId }?.id
                ?: accounts.firstOrNull()?.id
                ?: 0L
        )
    }
    var selectedToAccountId by remember(voicePrefill, initialToAccountId) {
        mutableStateOf(
            existing?.toAccountId
                ?: voicePrefill?.toAccountId
                ?: initialToAccountId
                ?: accounts.firstOrNull { it.id != selectedAccountId }?.id
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.cardBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (existing != null) "Edit Transaction" else "New Transaction",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (existing == null) {
                        FilledTonalButton(
                            onClick = onScanScreenshotClick,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.DocumentScanner, null, tint = tokens.goldAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan", fontWeight = FontWeight.Bold)
                        }
                    }
                    FilledTonalButton(
                        onClick = onVoiceRecordClick,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, null, tint = tokens.spendColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Speak", fontWeight = FontWeight.Bold)
                    }
                    if (existing != null && onDelete != null) {
                        TextButton(onClick = { onDelete(existing) }) {
                            Text("Delete", color = tokens.spendColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (existing == null && !voicePrefill?.sourceLabel.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.goldAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, tokens.goldAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, null, tint = tokens.goldAccent, modifier = Modifier.size(16.dp))
                        Text(
                            text = voicePrefill?.sourceLabel.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            PillSegmentedControl(
                options = listOf("Expense", "Income", "Transfer"),
                selectedIndex = when (txType) {
                    TransactionType.EXPENSE -> 0
                    TransactionType.INCOME -> 1
                    TransactionType.TRANSFER -> 2
                },
                onSelect = { idx ->
                    txType = when (idx) {
                        0 -> TransactionType.EXPENSE
                        1 -> TransactionType.INCOME
                        else -> TransactionType.TRANSFER
                    }
                }
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(if (txType == TransactionType.TRANSFER) "Transfer Label (e.g., Card Bill / Top-up)" else "Merchant / Title") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Account Selector (From Account)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (txType == TransactionType.TRANSFER) "From Account" else "Account",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (accounts.isEmpty()) {
                    Text(
                        text = "No accounts yet — add a Bank, Card, Wallet, or Cash in the Accounts tab first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(accounts) { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
            }

            // To Account Selector + Optional Transfer Category Checkbox (ONLY for Transfer, enabled by default!)
            if (txType == TransactionType.TRANSFER) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("To Account", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(accounts.filter { it.id != selectedAccountId }) { acc ->
                            FilterChip(
                                selected = selectedToAccountId == acc.id,
                                onClick = { selectedToAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }

                Surface(
                    onClick = { includeTransferCategory = !includeTransferCategory },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.pillTrackBg,
                    border = BorderStroke(0.8.dp, tokens.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = includeTransferCategory,
                            onCheckedChange = { includeTransferCategory = it }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add category to this transfer",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Optional tag (e.g. Loans, Bills, Investments)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (txType != TransactionType.TRANSFER || includeTransferCategory) {
                // Category Selector (1-tap card -> 3-column Visual Icon Grid with Search, zero horizontal scrolling!)
                var showCategoryGrid by remember { mutableStateOf(false) }
                val selectedCat = activeCats.firstOrNull { it.id == selectedCategoryId } ?: activeCats.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (txType == TransactionType.TRANSFER) "Transfer Category" else "Category",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val defName = activeCats.firstOrNull { it.isDefault }?.name
                        if (autoMatchedFromMerchant) {
                            Text("Matched from previous", style = MaterialTheme.typography.labelSmall, color = tokens.incomeColor)
                        } else if (defName != null) {
                            Text("Default: $defName", style = MaterialTheme.typography.labelSmall, color = tokens.navActiveTint)
                        }
                    }
                    Surface(
                        onClick = { showCategoryGrid = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.pillTrackBg,
                        border = BorderStroke(1.dp, tokens.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                val catColor = selectedCat?.let { Color(it.colorHex) } ?: tokens.accentColor
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(catColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = categoryIcon(selectedCat?.iconKey ?: "category"),
                                        contentDescription = null,
                                        tint = catColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = selectedCat?.name ?: "Select Category",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tap to browse all ${activeCats.size} categories",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Change Category",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (showCategoryGrid) {
                    CategoryGridPickerDialog(
                        categories = activeCats,
                        selectedCategoryId = selectedCategoryId,
                        onSelect = { cat ->
                            selectedCategoryId = cat.id
                            userPickedCategory = true
                            autoMatchedFromMerchant = false
                            showCategoryGrid = false
                        },
                        onDismiss = { showCategoryGrid = false }
                    )
                }
            }

            // Date & Time Row + Note
            val context = LocalContext.current
            val timeFormatted = remember(timestamp) {
                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestamp))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CalendarToday, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Formatters.dateMedium(timestamp))
                }
                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
                        TimePickerDialog(
                            context,
                            { _, hourOfDay, minute ->
                                val updated = Calendar.getInstance().apply {
                                    timeInMillis = timestamp
                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                    set(Calendar.MINUTE, minute)
                                    set(Calendar.SECOND, 0)
                                }
                                timestamp = updated.timeInMillis
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            false
                        ).show()
                    },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.AccessTime, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(timeFormatted)
                }
            }
            if (existing?.isFromSms == true && existing.note.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.pillTrackBg,
                    border = BorderStroke(0.8.dp, tokens.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Sms, null, tint = tokens.accentColor, modifier = Modifier.size(16.dp))
                            Text("ORIGINAL BANK SMS", style = MaterialTheme.typography.labelSmall, color = tokens.accentColor)
                        }
                        Text(
                            text = existing.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment (optional)") },
                placeholder = { Text("Add your personal comment or memo...") },
                minLines = 1,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(if (existing?.isFromSms == true) "SMS / Reference Note" else "Note (optional)") },
                minLines = if (existing?.isFromSms == true) 2 else 1,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val amount = amountText.replace(",", "").toDoubleOrNull() ?: return@Button
                    if (amount <= 0.0 || selectedAccountId == 0L) return@Button
                    val fallbackTitle = when (txType) {
                        TransactionType.TRANSFER -> "Self Transfer"
                        else -> activeCats.firstOrNull { it.id == selectedCategoryId }?.name ?: txType.label
                    }
                    onSave(
                        Transaction(
                            id = existing?.id ?: 0L,
                            type = txType,
                            amount = amount,
                            title = title.trim().ifBlank { fallbackTitle },
                            note = note.trim(),
                            comment = comment.trim(),
                            categoryId = if (txType == TransactionType.TRANSFER && !includeTransferCategory) null else selectedCategoryId,
                            accountId = selectedAccountId,
                            toAccountId = if (txType == TransactionType.TRANSFER) selectedToAccountId else null,
                            timestamp = timestamp,
                            sourceSmsHash = existing?.sourceSmsHash,
                            isFromSms = existing?.isFromSms ?: false,
                            isFromScheduled = existing?.isFromScheduled ?: false
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(if (existing != null) "Update Transaction" else "Save Transaction", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = timestamp)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { pickedDate ->
                        val oldCal = Calendar.getInstance().apply { timeInMillis = timestamp }
                        val newCal = Calendar.getInstance().apply {
                            timeInMillis = pickedDate
                            set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
                            set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))
                        }
                        timestamp = newCal.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun CategoryGridPickerDialog(
    categories: List<Category>,
    selectedCategoryId: Long?,
    onSelect: (Category) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(categories, query) {
        val q = query.trim()
        if (q.isBlank()) categories else categories.filter { it.name.contains(q, ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.76f),
            shape = RoundedCornerShape(26.dp),
            color = tokens.cardBg,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Choose Category", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search category...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    gridItems(filtered, key = { it.id }) { cat ->
                        val isSelected = cat.id == selectedCategoryId
                        val catColor = Color(cat.colorHex)
                        Surface(
                            onClick = { onSelect(cat) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) catColor.copy(alpha = 0.16f) else tokens.pillTrackBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.6.dp else 0.8.dp,
                                color = if (isSelected) catColor else tokens.cardBorder
                            )
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp)) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = catColor,
                                        modifier = Modifier.size(15.dp).align(Alignment.TopEnd)
                                    )
                                } else if (cat.isDefault) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = "Default",
                                        tint = catColor.copy(alpha = 0.7f),
                                        modifier = Modifier.size(13.dp).align(Alignment.TopEnd)
                                    )
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(catColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(cat.iconKey),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 14.sp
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
