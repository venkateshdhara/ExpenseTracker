package com.rupeeorbit.app.data

import android.content.Context
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.reminders.CreditCardBillReminderScheduler
import com.rupeeorbit.app.reminders.DailyDriveBackupScheduler
import com.rupeeorbit.app.reminders.DebtReminderScheduler
import com.rupeeorbit.app.sms.ParsedBalanceUpdate
import com.rupeeorbit.app.sms.ParsedSmsTransaction
import com.rupeeorbit.app.sms.SmsParser
import com.rupeeorbit.app.util.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class DuplicateCandidate(
    val primary: Transaction,
    val duplicate: Transaction,
    val confidenceLabel: String,
    val reason: String,
    val timeDiffMinutes: Long
)

data class BalanceUpdateResult(
    val account: Account,
    val previousBalance: Double,
    val newBalance: Double,
    val reportedBalance: Double
)

data class SmsBatchImportResult(
    val importedCount: Int,
    val balanceUpdates: List<BalanceUpdateResult>
)

class RupeeOrbitRepository private constructor(private val appContext: Context) {

    private val db = RupeeOrbitDatabase(appContext)
    // Universal reference extractors (works across ALL Indian payment rails:
    // 12-digit UPI RRN / IMPS Ref, 16-22 char RBI NEFT/RTGS UTR, NACH Batch ID, Card Ref, BillPay)
    private val numericRefRegex = Regex("""\b([0-9]{10,18})\b""")
    private val alphaNumRefRegex = Regex("""\b([A-Za-z]{2,6}[0-9][A-Za-z0-9]{1,20})\b""")
    private val smsFooterSplitRegex = Regex("""(?i)\bto\s+dispute\b|\bcall\s+1800|\bif\s+not\s+done\b|\bsms\s+block\b|\bfor\s+disput|\bnot\s+you\?""")

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private val _categories = MutableStateFlow<List<Category>>(emptyList())
    val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _transactions = MutableStateFlow<List<Transaction>>(emptyList())
    val transactions: StateFlow<List<Transaction>> = _transactions.asStateFlow()

    private val _debts = MutableStateFlow<List<Debt>>(emptyList())
    val debts: StateFlow<List<Debt>> = _debts.asStateFlow()

    private val _scheduled = MutableStateFlow<List<ScheduledTransaction>>(emptyList())
    val scheduled: StateFlow<List<ScheduledTransaction>> = _scheduled.asStateFlow()

    private val _monthlyBudget = MutableStateFlow(45000.0)
    val monthlyBudget: StateFlow<Double> = _monthlyBudget.asStateFlow()

    private val _categoryBudgets = MutableStateFlow<Map<Long, Double>>(emptyMap())
    val categoryBudgets: StateFlow<Map<Long, Double>> = _categoryBudgets.asStateFlow()

    private val _themeStyle = MutableStateFlow("PURE_PEARL")
    val themeStyle: StateFlow<String> = _themeStyle.asStateFlow()

    private val _googleAccountEmail = MutableStateFlow("")
    val googleAccountEmail: StateFlow<String> = _googleAccountEmail.asStateFlow()

    private val _lastBackupTime = MutableStateFlow("Not backed up yet")
    val lastBackupTime: StateFlow<String> = _lastBackupTime.asStateFlow()

    private val _backupFileUri = MutableStateFlow("")
    val backupFileUri: StateFlow<String> = _backupFileUri.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(true)
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _amountsHidden = MutableStateFlow(false)
    val amountsHidden: StateFlow<Boolean> = _amountsHidden.asStateFlow()

    private val _hasSeenOnboarding = MutableStateFlow(true)
    val hasSeenOnboarding: StateFlow<Boolean> = _hasSeenOnboarding.asStateFlow()

    private val _potentialDuplicates = MutableStateFlow<List<DuplicateCandidate>>(emptyList())
    val potentialDuplicates: StateFlow<List<DuplicateCandidate>> = _potentialDuplicates.asStateFlow()

    init {
        reparseAndFixSmsTransactions()
        refreshAll()
        processDueScheduledTransactions()
        _accounts.value.filter { it.type == AccountType.CREDIT_CARD }.forEach {
            CreditCardBillReminderScheduler.scheduleForCard(appContext, it)
        }
        if (_autoBackupEnabled.value && _googleAccountEmail.value.isNotBlank()) {
            DailyDriveBackupScheduler.scheduleDaily8Am(appContext)
        } else {
            DailyDriveBackupScheduler.cancel(appContext)
        }
    }

    fun refreshAll() {
        _accounts.value = db.getAllAccounts()
        _categories.value = db.getAllCategories()
        val allTx = db.getAllTransactions()
        _transactions.value = allTx
        _debts.value = db.getAllDebts()
        _scheduled.value = db.getAllScheduledTransactions()
        _monthlyBudget.value = db.getSetting("monthly_budget", "45000.0").toDoubleOrNull() ?: 45000.0
        _categoryBudgets.value = parseCategoryBudgets(db.getSetting("category_budgets", "{}"))
        _themeStyle.value = db.getSetting("theme_style", "PURE_PEARL")
        _googleAccountEmail.value = db.getSetting("google_email", "")
        _lastBackupTime.value = db.getSetting("last_backup_time", "Not backed up yet")
        val rawBackupUri = db.getSetting("backup_file_uri", "")
        val validDriveUri = if (rawBackupUri.isNotBlank() &&
            GoogleDriveApiClient.isGoogleDriveDocumentUri(runCatching { android.net.Uri.parse(rawBackupUri) }.getOrNull())
        ) {
            rawBackupUri
        } else {
            if (rawBackupUri.isNotBlank()) db.putSetting("backup_file_uri", "")
            ""
        }
        _backupFileUri.value = validDriveUri
        _autoBackupEnabled.value = db.getSetting("auto_backup_enabled", "true") == "true"
        _amountsHidden.value = db.getSetting("amounts_hidden", "false") == "true"
        _hasSeenOnboarding.value = db.getSetting("has_seen_onboarding", "false") == "true"
        _potentialDuplicates.value = detectPotentialDuplicates(allTx, db.getDismissedDuplicatePairs())
    }

    fun setMonthlyBudget(amount: Double) {
        db.putSetting("monthly_budget", amount.coerceAtLeast(0.0).toString())
        refreshAll()
    }

    fun setCategoryBudget(categoryId: Long, limit: Double) {
        val updated = _categoryBudgets.value.toMutableMap()
        if (limit <= 0.0) updated.remove(categoryId) else updated[categoryId] = limit
        val json = org.json.JSONObject().apply {
            updated.forEach { (id, v) -> put(id.toString(), v) }
        }.toString()
        db.putSetting("category_budgets", json)
        refreshAll()
    }

    private fun parseCategoryBudgets(raw: String): Map<Long, Double> {
        val map = mutableMapOf<Long, Double>()
        runCatching {
            val obj = org.json.JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull()
                val v = obj.optDouble(k, 0.0)
                if (id != null && v > 0.0) map[id] = v
            }
        }
        return map
    }

    fun markOnboardingSeen() {
        db.putSetting("has_seen_onboarding", "true")
        _hasSeenOnboarding.value = true
    }

    fun setAmountsHidden(hidden: Boolean) {
        db.putSetting("amounts_hidden", hidden.toString())
        _amountsHidden.value = hidden
    }

    fun setThemeStyle(styleName: String) {
        db.putSetting("theme_style", styleName)
        refreshAll()
    }

    fun setGoogleAccountEmail(email: String) {
        val previous = db.getSetting("google_email", "")
        db.putSetting("google_email", email)
        if (!previous.equals(email, ignoreCase = true)) {
            db.putSetting("backup_file_uri", "")
        }
        if (email.isBlank()) {
            db.putSetting("auto_backup_enabled", "false")
            DailyDriveBackupScheduler.cancel(appContext)
        } else if (db.getSetting("auto_backup_enabled", "true") == "true") {
            DailyDriveBackupScheduler.scheduleDaily8Am(appContext)
        }
        refreshAll()
    }

    fun recordBackupTimestamp(label: String) {
        db.putSetting("last_backup_time", label)
        refreshAll()
    }

    fun setBackupFileUri(uriString: String) {
        db.putSetting("backup_file_uri", uriString)
        if (uriString.isNotBlank() && _autoBackupEnabled.value && _googleAccountEmail.value.isNotBlank()) {
            DailyDriveBackupScheduler.scheduleDaily8Am(appContext)
        }
        refreshAll()
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        val effective = enabled && _googleAccountEmail.value.isNotBlank()
        db.putSetting("auto_backup_enabled", effective.toString())
        if (effective) {
            DailyDriveBackupScheduler.scheduleDaily8Am(appContext)
        } else {
            DailyDriveBackupScheduler.cancel(appContext)
        }
        refreshAll()
    }

    // --- ACCOUNTS ---
    fun saveAccount(account: Account): Long {
        val autoDigits = account.lastFourDigits.ifBlank {
            Regex("""\b([0-9]{3,4})\b""").find(account.name)?.groupValues?.get(1).orEmpty()
        }
        val toSave = account.copy(lastFourDigits = autoDigits)
        val id = db.upsertAccount(toSave)
        val saved = toSave.copy(id = id)
        if (saved.type == AccountType.CREDIT_CARD) {
            CreditCardBillReminderScheduler.scheduleForCard(appContext, saved)
        } else {
            CreditCardBillReminderScheduler.cancelForCard(appContext, id)
        }
        refreshAll()
        return id
    }

    fun deleteAccount(accountId: Long) {
        CreditCardBillReminderScheduler.cancelForCard(appContext, accountId)
        db.deleteAccount(accountId)
        refreshAll()
    }

    // --- CATEGORIES ---
    fun defaultCategoryId(type: CategoryType): Long? {
        val list = _categories.value.filter { it.type == type }
        return list.firstOrNull { it.isDefault }?.id ?: list.firstOrNull()?.id
    }

    fun saveCategory(category: Category) {
        db.upsertCategory(category)
        refreshAll()
    }

    fun setDefaultCategory(categoryId: Long, type: CategoryType) {
        db.setDefaultCategory(categoryId, type)
        refreshAll()
    }

    fun deleteCategory(categoryId: Long) {
        db.deleteCategory(categoryId)
        refreshAll()
    }

    // --- SMART MERCHANT CATEGORY MEMORY ---
    private val genericMerchantKeys = setOf(
        "bank debit", "bank credit", "bank transaction", "self transfer", "imported entry",
        "expense", "income", "transfer", "icici debit", "icici credit", "hdfc debit", "hdfc credit",
        "sbi debit", "sbi credit", "axis debit", "axis credit", "idfc debit", "idfc credit",
        "rbl debit", "rbl credit", "opening balance", "opening cash balance"
    )

    fun normalizeMerchantKey(raw: String): String? {
        val clean = raw.trim().lowercase().replace(Regex("""\s+"""), " ")
        if (clean.length < 2 || clean in genericMerchantKeys) return null
        return clean
    }

    private fun rememberMerchantCategory(title: String, type: TransactionType, categoryId: Long?) {
        if (categoryId == null) return
        val key = normalizeMerchantKey(title) ?: return
        db.upsertMerchantCategory(key, type, categoryId)
    }

    /**
     * Looks up the previously used category for the same merchant:
     * 1) Explicit learned memory table (merchant_categories) — exact or >=6-char bank-truncation prefix match
     * 2) Most recent past transaction with the same merchant & type (works immediately for all existing history!)
     */
    fun lookupMerchantCategory(
        title: String,
        type: TransactionType,
        merchantMapCache: Map<Pair<String, TransactionType>, Long>? = null,
        existingTxns: List<Transaction>? = null,
        validCategoryIds: Set<Long>? = null
    ): Long? {
        val key = normalizeMerchantKey(title) ?: return null
        val allowedTypes = if (type == TransactionType.TRANSFER) {
            listOf(TransactionType.TRANSFER, TransactionType.EXPENSE)
        } else {
            listOf(type)
        }
        val validIds = validCategoryIds ?: _categories.value
            .filter { cat ->
                if (type == TransactionType.INCOME) cat.type == CategoryType.INCOME
                else cat.type == CategoryType.EXPENSE
            }
            .map { it.id }
            .toSet()

        fun isValid(id: Long?): Boolean = id != null && (validIds.isEmpty() || id in validIds)

        // 1. Learned merchant_categories memory (exact first, then >=6-char prefix for truncated statement/SMS names)
        val mem = merchantMapCache ?: db.getAllMerchantCategories()
        for (t in allowedTypes) {
            val exact = mem[key to t]
            if (isValid(exact)) return exact
        }
        if (key.length >= 6) {
            for (t in allowedTypes) {
                val pref = mem.entries.firstOrNull { (pair, cid) ->
                    pair.second == t && isValid(cid) &&
                        pair.first.length >= 6 &&
                        (pair.first.startsWith(key) || key.startsWith(pair.first))
                }?.value
                if (pref != null) return pref
            }
        }

        // 2. Fallback to most recent past transaction for this merchant (already sorted newest-first)
        val history = existingTxns ?: _transactions.value.ifEmpty { db.getAllTransactions() }
        val exactTx = history.firstOrNull { tx ->
            tx.type in allowedTypes && isValid(tx.categoryId) &&
                normalizeMerchantKey(tx.title) == key
        }
        if (exactTx != null) return exactTx.categoryId

        if (key.length >= 6) {
            val prefixTx = history.firstOrNull { tx ->
                tx.type in allowedTypes && isValid(tx.categoryId) &&
                    normalizeMerchantKey(tx.title)?.let { k ->
                        k.length >= 6 && (k.startsWith(key) || key.startsWith(k))
                    } == true
            }
            if (prefixTx != null) return prefixTx.categoryId
        }

        return null
    }

    // --- TRANSACTIONS (with Duplicate Protection) ---
    fun addTransaction(
        tx: Transaction,
        allowDuplicate: Boolean = false,
        refresh: Boolean = true,
        accountsCache: Map<Long, Account>? = null,
        learnMerchant: Boolean = true
    ): Long {
        if (!allowDuplicate && db.hasSimilarTransaction(tx.type, tx.amount, tx.accountId, tx.title, tx.timestamp)) {
            return -2L // Duplicate prevented
        }
        val resolvedCategoryId = when (tx.type) {
            TransactionType.EXPENSE -> tx.categoryId ?: lookupMerchantCategory(tx.title, tx.type) ?: defaultCategoryId(CategoryType.EXPENSE)
            TransactionType.INCOME -> tx.categoryId ?: lookupMerchantCategory(tx.title, tx.type) ?: defaultCategoryId(CategoryType.INCOME)
            TransactionType.TRANSFER -> tx.categoryId
        }
        val toInsert = tx.copy(categoryId = resolvedCategoryId)
        val id = db.insertTransaction(toInsert)
        if (id > 0L) {
            applyBalanceEffect(toInsert, reverse = false, accountsCache = accountsCache)
            if (learnMerchant && !tx.isFromSms) {
                rememberMerchantCategory(toInsert.title, toInsert.type, toInsert.categoryId)
            }
            if (refresh) refreshAll()
        }
        return id
    }

    fun <T> runInBatch(refreshAfter: Boolean = true, block: () -> T): T {
        val result = db.runInTransaction(block)
        if (refreshAfter) refreshAll()
        return result
    }

    fun updateTransaction(oldTx: Transaction, newTx: Transaction) {
        applyBalanceEffect(oldTx, reverse = true)
        val resolvedCategoryId = when (newTx.type) {
            TransactionType.EXPENSE -> newTx.categoryId ?: defaultCategoryId(CategoryType.EXPENSE)
            TransactionType.INCOME -> newTx.categoryId ?: defaultCategoryId(CategoryType.INCOME)
            TransactionType.TRANSFER -> newTx.categoryId
        }
        val updated = newTx.copy(id = oldTx.id, categoryId = resolvedCategoryId)
        db.updateTransaction(updated)
        rememberMerchantCategory(updated.title, updated.type, updated.categoryId)
        applyBalanceEffect(updated, reverse = false)
        refreshAll()
    }

    fun deleteTransaction(tx: Transaction) {
        applyBalanceEffect(tx, reverse = true)
        // Allow deleted SMS transactions to be re-logged when the user taps Sync SMS
        db.unmarkSmsHashResolved(tx.sourceSmsHash)
        db.deleteTransaction(tx.id)
        refreshAll()
    }

    private fun applyBalanceEffect(tx: Transaction, reverse: Boolean, accountsCache: Map<Long, Account>? = null) {
        val sign = if (reverse) -1.0 else 1.0
        val accountsById = accountsCache ?: db.getAllAccounts().associateBy { it.id }
        val fromAcc = accountsById[tx.accountId] ?: return

        when (tx.type) {
            TransactionType.EXPENSE -> {
                // Credit Card spending increases due; Loan EMI payment reduces remaining loan balance; Bank/Wallet/Cash reduces balance
                val delta = when (fromAcc.type) {
                    AccountType.CREDIT_CARD -> +tx.amount * sign
                    AccountType.LOAN -> -tx.amount * sign
                    else -> -tx.amount * sign
                }
                db.adjustAccountBalance(fromAcc.id, delta)
            }
            TransactionType.INCOME -> {
                val delta = when (fromAcc.type) {
                    AccountType.CREDIT_CARD -> -tx.amount * sign
                    AccountType.LOAN -> -tx.amount * sign
                    else -> +tx.amount * sign
                }
                db.adjustAccountBalance(fromAcc.id, delta)
            }
            TransactionType.TRANSFER -> {
                val fromDelta = if (fromAcc.type == AccountType.CREDIT_CARD) +tx.amount * sign else -tx.amount * sign
                db.adjustAccountBalance(fromAcc.id, fromDelta)
                tx.toAccountId?.let { toId ->
                    val toAcc = accountsById[toId]
                    if (toAcc != null) {
                        // Transferring into a Credit Card or Loan pays down its balance/due
                        val toDelta = if (toAcc.type == AccountType.CREDIT_CARD || toAcc.type == AccountType.LOAN) -tx.amount * sign else +tx.amount * sign
                        db.adjustAccountBalance(toAcc.id, toDelta)
                    }
                }
            }
        }
    }

    // --- UNIVERSAL REFERENCE EXTRACTION & DOUBLE-ENTRY TRANSFER MATCHING ---
    private fun stripDisputeFooter(text: String): String =
        text.substringBefore("|").split(smsFooterSplitRegex).first().trim()

    private fun extractNumericRefs(text: String): Set<String> {
        val clean = stripDisputeFooter(text)
        return numericRefRegex.findAll(clean)
            .map { it.groupValues[1] }
            .filter { !it.startsWith("1800") && !it.startsWith("022") && !it.startsWith("91") }
            .toSet()
    }

    private val monthYearRegex = Regex("""^(?:JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)[0-9]{2,4}$""")

    /** Extracts bank alphanumeric reference codes (NEFT/IMPS UTR, BillPay INFT IDs, etc.) excluding masked accounts, dates, & vehicle plates. */
    private fun extractAlphaNumRefs(text: String): Set<String> {
        val clean = stripDisputeFooter(text).replace('*', ' ').replace('/', ' ').replace('-', ' ')
        return alphaNumRefRegex.findAll(clean)
            .map { it.groupValues[1].uppercase() }
            .filter { token ->
                token.length >= 4 &&
                    !token.startsWith("XX") &&
                    !token.startsWith("INR") &&
                    !token.startsWith("RS") &&
                    !monthYearRegex.matches(token) &&
                    !token.matches(Regex("""^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$""")) // ignore vehicle reg numbers like TG08BL5574
            }
            .toSet()
    }

    /** Mathematical distinctness invariant: if BOTH entries carry numeric bank ref IDs and none overlap, they are provably distinct transactions. */
    private fun hasDisjointNumericRefs(noteA: String, noteB: String): Boolean {
        val numA = extractNumericRefs(noteA)
        val numB = extractNumericRefs(noteB)
        return numA.isNotEmpty() && numB.isNotEmpty() && numA.intersect(numB).isEmpty()
    }

    private fun hasExactReferenceMatch(noteA: String, noteB: String): Boolean {
        val numA = extractNumericRefs(noteA)
        val numB = extractNumericRefs(noteB)
        if (numA.isNotEmpty() && numB.isNotEmpty()) {
            return numA.intersect(numB).isNotEmpty()
        }

        val alphaA = extractAlphaNumRefs(noteA)
        val alphaB = extractAlphaNumRefs(noteB)
        if (alphaA.isEmpty() || alphaB.isEmpty()) return false
        return alphaA.any { a ->
            alphaB.any { b ->
                (a == b && a.length >= 6) ||
                    (minOf(a.length, b.length) >= 4 && maxOf(a.length, b.length) >= 7 && (a.startsWith(b) || b.startsWith(a)))
            }
        }
    }

    /**
     * Universal exact SMS-body match: detects when an incoming or duplicate SMS carries the exact same
     * bank alert text as an already-recorded (e.g., restored from backup or merged into a Transfer) transaction,
     * even when the bank SMS has no 10-digit numeric reference (such as ICICI BillPay or ATM SMS).
     */
    private fun hasIdenticalSmsBodyMatch(noteA: String, noteB: String): Boolean {
        fun segments(raw: String): List<String> = raw
            .split(" || ")
            .map { it.trim().replace(Regex("""\s+"""), " ").lowercase() }
            .filter { it.length >= 28 }
        val segA = segments(noteA)
        val segB = segments(noteB)
        if (segA.isEmpty() || segB.isEmpty()) return false
        return segA.any { a ->
            segB.any { b -> a == b || a.startsWith(b) || b.startsWith(a) }
        }
    }

    /**
     * Double-entry transfer reconciliation:
     * A TRANSFER (Account A -> Account B, amount X) naturally produces TWO bank alerts in the real world:
     *   1) Source leg: EXPENSE / debit SMS on Account A (same calendar day, cross-source)
     *   2) Destination leg: INCOME / payment-received / EMI-received SMS on Account B (within 48h settlement window)
     * Strictly enforces:
     *   - Disjoint numeric bank refs NEVER match
     *   - Only reconciles an incoming/unmerged SMS leg against a Transfer (never merges two already-merged SMS+Statement entries)
     */
    private fun isTransferLegMatch(
        transfer: Transaction,
        otherType: TransactionType,
        otherAccountId: Long,
        otherAmount: Double,
        otherTimestamp: Long,
        otherNote: String,
        otherIsFromSms: Boolean,
        otherAccountType: AccountType?
    ): Boolean {
        if (transfer.type != TransactionType.TRANSFER) return false
        if (abs(transfer.amount - otherAmount) >= 0.01) return false
        if (hasDisjointNumericRefs(transfer.note, otherNote)) return false
        // Only match an unmerged bank SMS alert against a Transfer (never merge two distinct statement entries!)
        if (!otherIsFromSms || otherNote.contains(" || ")) return false

        val diffMs = abs(transfer.timestamp - otherTimestamp)
        val sameDay = Formatters.dayKey(transfer.timestamp) == Formatters.dayKey(otherTimestamp)

        // Source leg: unlinked statement Transfer + same-day bank debit SMS on the transfer's FROM account
        val isSourceDebitLeg = !transfer.isFromSms &&
            otherType == TransactionType.EXPENSE &&
            otherAccountId == transfer.accountId &&
            sameDay

        // Destination leg: credit/payment-received (or Loan EMI confirmation) SMS on the transfer's TO account (within 48h settlement)
        val isDestinationCreditLeg = transfer.toAccountId != null &&
            otherAccountId == transfer.toAccountId &&
            diffMs <= 48L * 3600_000L &&
            (otherType == TransactionType.INCOME || otherAccountType == AccountType.LOAN)

        return isSourceDebitLeg || isDestinationCreditLeg
    }

    /** High-speed batch SMS & RCS ingestion: single SQLite transaction + in-memory indices (zero per-message full-table scans!). */
    fun recordBatchFromSms(messages: List<Triple<String, String, Long>>, refresh: Boolean = true): SmsBatchImportResult {
        val result = db.runInTransaction {
            val allCategories = db.getAllCategories()
            val validExpIds = allCategories.filter { it.type == CategoryType.EXPENSE }.map { it.id }.toSet()
            val validIncIds = allCategories.filter { it.type == CategoryType.INCOME }.map { it.id }.toSet()
            val learnedMap = db.getAllMerchantCategories()
            val accountsList = db.getAllAccounts().toMutableList()
            val accountsById = accountsList.associateBy { it.id }.toMutableMap()
            val allExistingTxns = db.getAllTransactions().toMutableList()
            val txnsByCents = allExistingTxns
                .groupBy { Math.round(it.amount * 100.0) }
                .mapValues { it.value.toMutableList() }
                .toMutableMap()
            val seenHashes = mutableSetOf<String>()

            var count = 0
            val pendingBalanceUpdates = mutableListOf<ParsedBalanceUpdate>()
            // Process oldest -> newest so chronological merchant category inheritance stays accurate
            for ((sender, body, ts) in messages.sortedBy { it.third }) {
                val parsed = SmsParser.parse(sender, body, ts)
                if (parsed == null) {
                    SmsParser.parseBalanceUpdate(sender, body, ts)?.let { pendingBalanceUpdates.add(it) }
                    continue
                }
                if (parsed.smsHash in seenHashes || db.hasSmsHash(parsed.smsHash)) continue
                seenHashes.add(parsed.smsHash)

                val account = matchOrCreateAccountForSms(parsed, accountsList, accountsById)
                val effectiveTimestamp = parsed.parsedTimestampMillis ?: ts
                val cents = Math.round(parsed.amount * 100.0)
                val candidates = txnsByCents[cents].orEmpty()

                val existingMatch = candidates.firstOrNull { ex ->
                    if (abs(ex.timestamp - effectiveTimestamp) > 48L * 3600_000L) return@firstOrNull false
                    if (hasDisjointNumericRefs(ex.note, parsed.rawBody)) return@firstOrNull false
                    val transferLeg = isTransferLegMatch(
                        transfer = ex,
                        otherType = parsed.type,
                        otherAccountId = account.id,
                        otherAmount = parsed.amount,
                        otherTimestamp = effectiveTimestamp,
                        otherNote = parsed.rawBody,
                        otherIsFromSms = true,
                        otherAccountType = account.type
                    )
                    if (transferLeg) return@firstOrNull true
                    val compatibleType = ex.type == parsed.type ||
                        (ex.type == TransactionType.TRANSFER && parsed.type == TransactionType.EXPENSE && ex.accountId == account.id)
                    compatibleType && (hasExactReferenceMatch(ex.note, parsed.rawBody) || hasIdenticalSmsBodyMatch(ex.note, parsed.rawBody))
                }

                if (existingMatch != null) {
                    val mergedNote = listOf(parsed.rawBody.trim(), existingMatch.note.trim())
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" || ")
                        .take(600)
                    val updatedTs = if (existingMatch.type == TransactionType.TRANSFER && account.id == existingMatch.toAccountId) {
                        existingMatch.timestamp
                    } else {
                        effectiveTimestamp
                    }
                    val updated = existingMatch.copy(
                        timestamp = updatedTs,
                        note = mergedNote,
                        sourceSmsHash = existingMatch.sourceSmsHash ?: parsed.smsHash,
                        isFromSms = true
                    )
                    db.updateTransaction(updated)
                    // Only mark the absorbed secondary SMS hash as resolved when the primary already holds a different hash
                    if (existingMatch.sourceSmsHash != null && existingMatch.sourceSmsHash != parsed.smsHash) {
                        db.markSmsHashResolved(parsed.smsHash)
                    }
                    // Update in-memory list so subsequent messages in the same batch see the merged state
                    val list = txnsByCents[cents]
                    if (list != null) {
                        val idx = list.indexOfFirst { it.id == existingMatch.id }
                        if (idx >= 0) list[idx] = updated
                    }
                    continue
                }

                val validIds = if (parsed.type == TransactionType.INCOME) validIncIds else validExpIds
                val catId = lookupMerchantCategory(
                    title = parsed.merchant,
                    type = parsed.type,
                    merchantMapCache = learnedMap,
                    existingTxns = allExistingTxns,
                    validCategoryIds = validIds
                ) ?: SmsParser.inferCategoryId(parsed, allCategories)
                val tx = Transaction(
                    type = parsed.type,
                    amount = parsed.amount,
                    title = parsed.merchant,
                    note = parsed.rawBody.trim(),
                    categoryId = catId,
                    accountId = account.id,
                    timestamp = effectiveTimestamp,
                    sourceSmsHash = parsed.smsHash,
                    isFromSms = true
                )
                val id = addTransaction(tx, refresh = false, accountsCache = accountsById, learnMerchant = false)
                if (id > 0L) {
                    val inserted = tx.copy(id = id)
                    txnsByCents.getOrPut(cents) { mutableListOf() }.add(inserted)
                    allExistingTxns.add(0, inserted)
                    count++
                }
            }
            val appliedBalances = mutableListOf<BalanceUpdateResult>()
            for (balUpdate in pendingBalanceUpdates.sortedBy { it.timestampMillis }) {
                applyBalanceUpdateInternal(
                    update = balUpdate,
                    forceEvenIfOlder = false,
                    existingCache = accountsList,
                    byIdCache = accountsById,
                    existingTxns = allExistingTxns
                )?.let { appliedBalances.add(it) }
            }
            SmsBatchImportResult(importedCount = count, balanceUpdates = appliedBalances)
        }
        if (refresh) refreshAll()
        return result
    }

    fun applyBalanceUpdateFromMessage(
        sender: String,
        body: String,
        timestamp: Long = System.currentTimeMillis(),
        forceEvenIfOlder: Boolean = false,
        refresh: Boolean = true
    ): BalanceUpdateResult? {
        val parsed = SmsParser.parseBalanceUpdate(sender, body, timestamp) ?: return null
        return applyBalanceUpdate(parsed, forceEvenIfOlder = forceEvenIfOlder, refresh = refresh)
    }

    fun applyBalanceUpdate(
        update: ParsedBalanceUpdate,
        forceEvenIfOlder: Boolean = false,
        refresh: Boolean = true
    ): BalanceUpdateResult? {
        val result = db.runInTransaction {
            applyBalanceUpdateInternal(update, forceEvenIfOlder = forceEvenIfOlder)
        }
        if (result != null && refresh) refreshAll()
        return result
    }

    private fun applyBalanceUpdateInternal(
        update: ParsedBalanceUpdate,
        forceEvenIfOlder: Boolean,
        existingCache: MutableList<Account>? = null,
        byIdCache: MutableMap<Long, Account>? = null,
        existingTxns: List<Transaction>? = null
    ): BalanceUpdateResult? {
        val existing = existingCache ?: db.getAllAccounts().toMutableList()
        val digits = update.accountLastFour
        val bankHint = update.bankHint

        fun matchesDigits(acc: Account, targetDigits: String): Boolean {
            val stored = acc.lastFourDigits
            val fromName = Regex("""\b([0-9]{3,4})\b""").find(acc.name)?.groupValues?.get(1).orEmpty()
            return (stored.isNotBlank() && (stored.endsWith(targetDigits) || targetDigits.endsWith(stored))) ||
                (fromName.isNotBlank() && (fromName.endsWith(targetDigits) || targetDigits.endsWith(fromName)))
        }

        var account: Account? = null
        if (!digits.isNullOrBlank()) {
            val digitMatches = existing.filter { matchesDigits(it, digits) }
            account = digitMatches.firstOrNull { acc ->
                acc.type == update.inferredAccountType &&
                    (bankHint.isNullOrBlank() || acc.name.contains(bankHint, ignoreCase = true))
            } ?: digitMatches.firstOrNull { it.type == update.inferredAccountType }
                ?: digitMatches.firstOrNull { bankHint != null && it.name.contains(bankHint, ignoreCase = true) }
                ?: digitMatches.firstOrNull()
        } else if (!bankHint.isNullOrBlank()) {
            val bankMatches = existing.filter {
                it.type == update.inferredAccountType && it.name.contains(bankHint, ignoreCase = true)
            }
            if (bankMatches.size == 1) account = bankMatches.first()
        }

        if (account == null && !digits.isNullOrBlank()) {
            val label = buildString {
                if (!bankHint.isNullOrBlank()) {
                    append(bankHint)
                    append(" ")
                }
                append(
                    when (update.inferredAccountType) {
                        AccountType.CREDIT_CARD -> "Credit Card"
                        AccountType.LOAN -> "Loan Account"
                        AccountType.WALLET -> "Wallet"
                        else -> "Bank"
                    }
                )
                append(" ")
                append(digits)
            }.trim()
            val created = Account(
                name = label,
                type = update.inferredAccountType,
                balance = update.balance,
                lastFourDigits = digits,
                accentHex = when (update.inferredAccountType) {
                    AccountType.CREDIT_CARD -> 0xFF7C3AEDL
                    AccountType.LOAN -> 0xFFD97706L
                    AccountType.WALLET -> 0xFF06B6D4L
                    else -> 0xFF0EA5E9L
                }
            )
            val newId = db.upsertAccount(created)
            val saved = created.copy(id = newId)
            existingCache?.add(saved)
            byIdCache?.put(newId, saved)
            db.putSetting("bal_sync_ts_$newId", update.timestampMillis.toString())
            db.putSetting("bal_sync_hash_$newId", update.updateHash)
            return BalanceUpdateResult(
                account = saved,
                previousBalance = 0.0,
                newBalance = update.balance,
                reportedBalance = update.balance
            )
        }

        val target = account ?: return null
        val tsKey = "bal_sync_ts_${target.id}"
        val hashKey = "bal_sync_hash_${target.id}"

        if (!forceEvenIfOlder) {
            if (db.getSetting(hashKey, "") == update.updateHash) return null
            val lastSyncTs = db.getSetting(tsKey, "").toLongOrNull() ?: 0L
            if (lastSyncTs > 0L && update.timestampMillis < lastSyncTs) return null
        }

        // Reconcile any transactions strictly AFTER the balance message timestamp (+60s grace) so balance stays exact
        val txns = existingTxns ?: db.getAllTransactions()
        var postDelta = 0.0
        val cutoffTs = update.timestampMillis + 60_000L
        for (tx in txns) {
            if (tx.timestamp <= cutoffTs) continue
            if (tx.accountId == target.id) {
                postDelta += when (tx.type) {
                    TransactionType.EXPENSE -> if (target.type == AccountType.CREDIT_CARD) +tx.amount else -tx.amount
                    TransactionType.INCOME -> if (target.type == AccountType.CREDIT_CARD || target.type == AccountType.LOAN) -tx.amount else +tx.amount
                    TransactionType.TRANSFER -> if (target.type == AccountType.CREDIT_CARD) +tx.amount else -tx.amount
                }
            }
            if (tx.type == TransactionType.TRANSFER && tx.toAccountId == target.id) {
                postDelta += if (target.type == AccountType.CREDIT_CARD || target.type == AccountType.LOAN) -tx.amount else +tx.amount
            }
        }

        val reconciledBalance = update.balance + postDelta
        db.setAccountBalance(target.id, reconciledBalance)
        db.putSetting(tsKey, update.timestampMillis.toString())
        db.putSetting(hashKey, update.updateHash)

        val updatedAccount = target.copy(balance = reconciledBalance)
        existingCache?.let { list ->
            val idx = list.indexOfFirst { it.id == target.id }
            if (idx >= 0) list[idx] = updatedAccount
        }
        byIdCache?.put(target.id, updatedAccount)

        return BalanceUpdateResult(
            account = updatedAccount,
            previousBalance = target.balance,
            newBalance = reconciledBalance,
            reportedBalance = update.balance
        )
    }

    fun recordFromSms(sender: String, body: String, timestamp: Long = System.currentTimeMillis(), refresh: Boolean = true): Transaction? {
        val parsed = SmsParser.parse(sender, body, timestamp) ?: return null
        return recordParsedSms(parsed, timestamp, refresh)
    }

    fun recordParsedSms(parsed: ParsedSmsTransaction, timestamp: Long = System.currentTimeMillis(), refresh: Boolean = true): Transaction? {
        if (db.hasSmsHash(parsed.smsHash)) return null
        val account = matchOrCreateAccountForSms(parsed)
        val catId = lookupMerchantCategory(parsed.merchant, parsed.type)
            ?: SmsParser.inferCategoryId(parsed, db.getAllCategories())
        val effectiveTimestamp = parsed.parsedTimestampMillis ?: timestamp

        // Universal auto-merge:
        // 1) 100% Exact Reference match (UPI RRN, NEFT/IMPS UTR, BillPay Ref, NACH/ACH Ref)
        // 2) Either source-debit leg OR destination-credit/EMI leg of an existing TRANSFER
        val existingMatch = db.getAllTransactions().firstOrNull { ex ->
            if (abs(ex.amount - parsed.amount) >= 0.01) return@firstOrNull false
            if (abs(ex.timestamp - effectiveTimestamp) > 48L * 3600_000L) return@firstOrNull false
            if (hasDisjointNumericRefs(ex.note, parsed.rawBody)) return@firstOrNull false

            val transferLeg = isTransferLegMatch(
                transfer = ex,
                otherType = parsed.type,
                otherAccountId = account.id,
                otherAmount = parsed.amount,
                otherTimestamp = effectiveTimestamp,
                otherNote = parsed.rawBody,
                otherIsFromSms = true,
                otherAccountType = account.type
            )
            if (transferLeg) return@firstOrNull true

            val compatibleType = ex.type == parsed.type ||
                (ex.type == TransactionType.TRANSFER && parsed.type == TransactionType.EXPENSE && ex.accountId == account.id)
            compatibleType && (hasExactReferenceMatch(ex.note, parsed.rawBody) || hasIdenticalSmsBodyMatch(ex.note, parsed.rawBody))
        }
        if (existingMatch != null) {
            val mergedNote = listOf(parsed.rawBody.trim(), existingMatch.note.trim())
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" || ")
                .take(600)
            // Keep source-leg SMS clock time when updating a Transfer; don't overwrite Transfer's debit timestamp with a delayed destination-leg settlement SMS
            val updatedTs = if (existingMatch.type == TransactionType.TRANSFER && account.id == existingMatch.toAccountId) {
                existingMatch.timestamp
            } else {
                effectiveTimestamp
            }
            val updated = existingMatch.copy(
                timestamp = updatedTs,
                note = mergedNote,
                sourceSmsHash = existingMatch.sourceSmsHash ?: parsed.smsHash,
                isFromSms = true
            )
            db.updateTransaction(updated)
            if (existingMatch.sourceSmsHash != null && existingMatch.sourceSmsHash != parsed.smsHash) {
                db.markSmsHashResolved(parsed.smsHash)
            }
            if (refresh) refreshAll()
            return null
        }

        val tx = Transaction(
            type = parsed.type,
            amount = parsed.amount,
            title = parsed.merchant,
            note = parsed.rawBody.trim(),
            categoryId = catId,
            accountId = account.id,
            timestamp = effectiveTimestamp,
            sourceSmsHash = parsed.smsHash,
            isFromSms = true
        )
        val id = addTransaction(tx, refresh = refresh)
        return if (id > 0L) tx.copy(id = id) else null
    }

    // Re-parses all existing SMS transactions using the upgraded parser to fix wrong account tags & merchant titles!
    fun reparseAndFixSmsTransactions(refresh: Boolean = true): Int {
        val fixed = db.runInTransaction {
            // First backfill lastFourDigits on existing accounts that have digits in their name (e.g., "ICICI Bank 9012" -> "9012")
            db.getAllAccounts().forEach { acc ->
                if (acc.lastFourDigits.isBlank()) {
                    val digits = Regex("""\b([0-9]{3,4})\b""").find(acc.name)?.groupValues?.get(1)
                    if (!digits.isNullOrBlank()) {
                        db.upsertAccount(acc.copy(lastFourDigits = digits))
                    }
                }
            }
            val allCats = db.getAllCategories()
            var count = 0
            db.getAllTransactions().filter { it.isFromSms && it.note.isNotBlank() }.forEach { oldTx ->
                // Never overwrite or delete already-merged SMS+Statement entries or Transfers during SMS re-sync!
                if (oldTx.type == TransactionType.TRANSFER || oldTx.note.contains(" || ") || oldTx.note.contains(" | UPI/")) {
                    return@forEach
                }
                val parsed = SmsParser.parse("", oldTx.note, oldTx.timestamp)
                if (parsed == null) {
                    // Remove previously misclassified promotional / spam / non-transactional SMS entries & reverse their balance!
                    applyBalanceEffect(oldTx, reverse = true)
                    oldTx.sourceSmsHash?.let { db.markSmsHashResolved(it) }
                    db.deleteTransaction(oldTx.id)
                    count++
                    return@forEach
                }
                val targetAcc = matchOrCreateAccountForSms(parsed)
                val newCat = SmsParser.inferCategoryId(parsed, allCats) ?: oldTx.categoryId
                val newTs = parsed.parsedTimestampMillis ?: oldTx.timestamp
                val changed = oldTx.accountId != targetAcc.id ||
                    oldTx.title != parsed.merchant ||
                    oldTx.type != parsed.type ||
                    oldTx.categoryId != newCat ||
                    oldTx.timestamp != newTs
                if (changed) {
                    applyBalanceEffect(oldTx, reverse = true)
                    val updated = oldTx.copy(
                        type = parsed.type,
                        title = parsed.merchant,
                        accountId = targetAcc.id,
                        categoryId = newCat,
                        timestamp = newTs
                    )
                    db.updateTransaction(updated)
                    applyBalanceEffect(updated, reverse = false)
                    count++
                }
            }
            count + autoMergeExactReferenceDuplicates()
        }
        if (refresh) refreshAll()
        return fixed
    }

    /**
     * Automatically merges:
     * 1) Any pair sharing an identical numeric or alphanumeric bank reference ID (UPI, NEFT, IMPS, BillPay, NACH, Card Ref)
     * 2) Any double-entry Transfer leg (source debit SMS or destination credit/EMI SMS) matching an existing TRANSFER
     */
    fun autoMergeExactReferenceDuplicates(): Int {
        var mergedCount = 0
        val accountsById = db.getAllAccounts().associateBy { it.id }
        val txns = db.getAllTransactions().sortedByDescending { it.timestamp }
        val removedIds = mutableSetOf<Long>()
        for (i in txns.indices) {
            val a = txns[i]
            if (a.id in removedIds) continue
            for (j in (i + 1) until txns.size) {
                val b = txns[j]
                if (b.id in removedIds) continue
                if (abs(a.timestamp - b.timestamp) > 48L * 3600_000L) break
                if (abs(a.amount - b.amount) >= 0.01) continue
                if (hasDisjointNumericRefs(a.note, b.note)) continue

                val transferLegMatch =
                    (a.type == TransactionType.TRANSFER && b.type != TransactionType.TRANSFER &&
                        isTransferLegMatch(a, b.type, b.accountId, b.amount, b.timestamp, b.note, b.isFromSms, accountsById[b.accountId]?.type)) ||
                    (b.type == TransactionType.TRANSFER && a.type != TransactionType.TRANSFER &&
                        isTransferLegMatch(b, a.type, a.accountId, a.amount, a.timestamp, a.note, a.isFromSms, accountsById[a.accountId]?.type))

                val sameAccountTransferDebit =
                    (a.type == TransactionType.TRANSFER && b.type == TransactionType.EXPENSE && a.accountId == b.accountId) ||
                    (b.type == TransactionType.TRANSFER && a.type == TransactionType.EXPENSE && b.accountId == a.accountId)
                val identicalSmsBody = (a.type == b.type || sameAccountTransferDebit) && hasIdenticalSmsBodyMatch(a.note, b.note)

                val compatibleTypes = a.type == b.type || transferLegMatch || identicalSmsBody
                if (!compatibleTypes) continue

                val exactRef = hasExactReferenceMatch(a.note, b.note)
                if (exactRef || transferLegMatch || identicalSmsBody) {
                    // Always preserve TRANSFER as primary (keeps destination link); otherwise prefer SMS (real-time clock)
                    val (primary, dup) = when {
                        a.type == TransactionType.TRANSFER && b.type != TransactionType.TRANSFER -> a to b
                        b.type == TransactionType.TRANSFER && a.type != TransactionType.TRANSFER -> b to a
                        a.isFromSms && !b.isFromSms -> a to b
                        b.isFromSms && !a.isFromSms -> b to a
                        else -> a to b
                    }
                    mergeDuplicatePairInternal(primary, dup)
                    removedIds.add(dup.id)
                    mergedCount++
                    break
                }
            }
        }
        return mergedCount
    }

    private fun matchOrCreateAccountForSms(
        parsed: ParsedSmsTransaction,
        existingCache: MutableList<Account>? = null,
        byIdCache: MutableMap<Long, Account>? = null
    ): Account {
        val existing = existingCache ?: db.getAllAccounts()
        val parsedDigits = parsed.accountLastFour
        if (!parsedDigits.isNullOrBlank()) {
            // 1. Exact/suffix match on BOTH type + digits (e.g. XX012 -> "ICICI Bank 9012", XX2008 -> "Credit Card 2008")
            existing.firstOrNull { acc ->
                val stored = acc.lastFourDigits
                val fromName = Regex("""\b([0-9]{3,4})\b""").find(acc.name)?.groupValues?.get(1).orEmpty()
                val digitMatch = (stored.isNotBlank() && (stored.endsWith(parsedDigits) || parsedDigits.endsWith(stored))) ||
                    (fromName.isNotBlank() && (fromName.endsWith(parsedDigits) || parsedDigits.endsWith(fromName)))
                digitMatch && acc.type == parsed.inferredAccountType
            }?.let { return it }

            // 2. Digit match across any account type
            existing.firstOrNull { acc ->
                val stored = acc.lastFourDigits
                val fromName = Regex("""\b([0-9]{3,4})\b""").find(acc.name)?.groupValues?.get(1).orEmpty()
                (stored.isNotBlank() && (stored.endsWith(parsedDigits) || parsedDigits.endsWith(stored))) ||
                    (fromName.isNotBlank() && (fromName.endsWith(parsedDigits) || parsedDigits.endsWith(fromName)))
            }?.let { return it }
        }

        // 3. Only match by bank name if NO distinct digits were in the SMS (otherwise create the distinct card/account!)
        if (parsedDigits.isNullOrBlank() && !parsed.bankHint.isNullOrBlank()) {
            existing.firstOrNull {
                it.type == parsed.inferredAccountType && it.name.contains(parsed.bankHint, ignoreCase = true)
            }?.let { return it }
        }

        // 4. Create dedicated matching account (e.g., "Home Loan 87", "RBL Credit Card 4471", "ICICI Prepaid Card 2524")
        val label = buildString {
            if (parsed.inferredAccountType == AccountType.LOAN) {
                val loanKind = when {
                    parsed.rawBody.contains("home loan", true) -> "Home Loan"
                    parsed.rawBody.contains("car loan", true) -> "Car Loan"
                    parsed.rawBody.contains("personal loan", true) -> "Personal Loan"
                    else -> "Loan Account"
                }
                append(loanKind)
            } else {
                append(parsed.bankHint ?: "")
                if (isNotEmpty()) append(" ")
                append(
                    when {
                        parsed.rawBody.contains("prepaid card", true) -> "Prepaid Card"
                        parsed.inferredAccountType == AccountType.CREDIT_CARD -> "Credit Card"
                        parsed.inferredAccountType == AccountType.WALLET -> "Wallet"
                        else -> "Bank"
                    }
                )
            }
            if (!parsedDigits.isNullOrBlank()) append(" $parsedDigits")
        }.trim()
        val newAcc = Account(
            name = label,
            type = parsed.inferredAccountType,
            balance = parsed.availableBalance ?: 0.0,
            lastFourDigits = parsedDigits.orEmpty(),
            accentHex = when (parsed.inferredAccountType) {
                AccountType.CREDIT_CARD -> 0xFF7C3AEDL
                AccountType.LOAN -> 0xFFD97706L
                AccountType.WALLET -> 0xFF06B6D4L
                else -> 0xFF0EA5E9L
            }
        )
        val newId = db.upsertAccount(newAcc)
        val created = newAcc.copy(id = newId)
        existingCache?.add(created)
        byIdCache?.put(newId, created)
        return created
    }

    // --- DEBTS (LEND & BORROW + REMINDERS) ---
    fun saveDebt(debt: Debt): Long {
        val id = db.upsertDebt(debt)
        val saved = debt.copy(id = id)
        if (saved.reminderEnabled && !saved.isSettled && saved.dueDateMillis != null) {
            DebtReminderScheduler.schedule(appContext, saved)
        } else {
            DebtReminderScheduler.cancel(appContext, id)
        }
        refreshAll()
        return id
    }

    fun settleDebt(debt: Debt, logAsTransaction: Boolean = true) {
        val settled = debt.copy(isSettled = true, settledAt = System.currentTimeMillis(), reminderEnabled = false)
        db.upsertDebt(settled)
        DebtReminderScheduler.cancel(appContext, debt.id)

        if (logAsTransaction) {
            val accId = debt.accountId ?: _accounts.value.firstOrNull()?.id
            if (accId != null) {
                val txType = if (debt.type == DebtType.LENT) TransactionType.INCOME else TransactionType.EXPENSE
                val catId = if (txType == TransactionType.INCOME) {
                    _categories.value.firstOrNull { it.type == CategoryType.INCOME && it.name.equals("Returns", true) }?.id
                        ?: defaultCategoryId(CategoryType.INCOME)
                } else {
                    _categories.value.firstOrNull { it.type == CategoryType.EXPENSE && it.name.equals("Loans", true) }?.id
                        ?: defaultCategoryId(CategoryType.EXPENSE)
                }
                addTransaction(
                    Transaction(
                        type = txType,
                        amount = debt.amount,
                        title = if (debt.type == DebtType.LENT) "Repaid by ${debt.personName}" else "Paid back ${debt.personName}",
                        note = debt.note.ifBlank { "Debt settled" },
                        categoryId = catId,
                        accountId = accId
                    )
                )
                return
            }
        }
        refreshAll()
    }

    fun deleteDebt(debtId: Long) {
        DebtReminderScheduler.cancel(appContext, debtId)
        db.deleteDebt(debtId)
        refreshAll()
    }

    // --- SCHEDULED TRANSACTIONS (EMIs & RECURRING) ---
    fun saveScheduled(item: ScheduledTransaction) {
        db.upsertScheduled(item)
        refreshAll()
    }

    fun deleteScheduled(id: Long) {
        db.deleteScheduled(id)
        refreshAll()
    }

    fun runScheduledNow(item: ScheduledTransaction) {
        addTransaction(
            Transaction(
                type = item.type,
                amount = item.amount,
                title = item.title,
                note = item.note.ifBlank { "Scheduled (${item.frequency.label})" },
                categoryId = item.categoryId,
                accountId = item.accountId,
                toAccountId = item.toAccountId,
                timestamp = System.currentTimeMillis(),
                isFromScheduled = true
            )
        )
        val nextDue = computeNextDue(item.nextDueMillis, item.frequency)
        db.upsertScheduled(item.copy(nextDueMillis = nextDue))
        refreshAll()
    }

    fun processDueScheduledTransactions(): Int {
        val now = System.currentTimeMillis()
        var recorded = 0
        val dueItems = db.getAllScheduledTransactions().filter { it.isActive && it.autoRecord && it.nextDueMillis <= now }
        for (item in dueItems) {
            var next = item.nextDueMillis
            var guard = 0
            while (next <= now && guard < 12) {
                addTransaction(
                    Transaction(
                        type = item.type,
                        amount = item.amount,
                        title = item.title,
                        note = item.note.ifBlank { "Auto EMI / Scheduled" },
                        categoryId = item.categoryId,
                        accountId = item.accountId,
                        toAccountId = item.toAccountId,
                        timestamp = next,
                        isFromScheduled = true
                    )
                )
                next = computeNextDue(next, item.frequency)
                recorded++
                guard++
            }
            db.upsertScheduled(item.copy(nextDueMillis = next))
        }
        if (recorded > 0) refreshAll()
        return recorded
    }

    private fun computeNextDue(fromMillis: Long, frequency: RecurrenceFrequency): Long = when (frequency) {
        RecurrenceFrequency.DAILY -> Formatters.advanceDate(fromMillis, days = 1)
        RecurrenceFrequency.WEEKLY -> Formatters.advanceDate(fromMillis, weeks = 1)
        RecurrenceFrequency.MONTHLY -> Formatters.advanceDate(fromMillis, months = 1)
        RecurrenceFrequency.YEARLY -> Formatters.advanceDate(fromMillis, years = 1)
    }

    // --- BACKUP RESTORE HELPERS ---
    fun exportSnapshot(): BackupSnapshot = BackupSnapshot(
        monthlyBudget = _monthlyBudget.value,
        categoryBudgets = _categoryBudgets.value,
        accounts = _accounts.value,
        categories = _categories.value,
        transactions = _transactions.value,
        debts = _debts.value,
        scheduled = _scheduled.value
    )

    // --- TIME-AWARE DUPLICATE DETECTION & MERGE ---
    private fun detectPotentialDuplicates(
        txns: List<Transaction>,
        dismissed: Set<String>
    ): List<DuplicateCandidate> {
        val accountsById = db.getAllAccounts().associateBy { it.id }
        val results = mutableListOf<DuplicateCandidate>()
        val usedIds = mutableSetOf<Long>()
        val sorted = txns.sortedByDescending { it.timestamp }
        for (i in sorted.indices) {
            val a = sorted[i]
            if (a.id in usedIds) continue
            for (j in (i + 1) until sorted.size) {
                val b = sorted[j]
                if (b.id in usedIds) continue
                val diffMs = abs(a.timestamp - b.timestamp)
                if (diffMs > 48L * 3600_000L) break // Sorted desc, no closer matches beyond 48h
                if (hasDisjointNumericRefs(a.note, b.note)) continue

                val transferLeg =
                    (a.type == TransactionType.TRANSFER && b.type != TransactionType.TRANSFER &&
                        isTransferLegMatch(a, b.type, b.accountId, b.amount, b.timestamp, b.note, b.isFromSms, accountsById[b.accountId]?.type)) ||
                    (b.type == TransactionType.TRANSFER && a.type != TransactionType.TRANSFER &&
                        isTransferLegMatch(b, a.type, a.accountId, a.amount, a.timestamp, a.note, a.isFromSms, accountsById[a.accountId]?.type))

                val compatibleType = a.type == b.type || transferLeg
                if (!compatibleType) continue
                if (abs(a.amount - b.amount) >= 0.01) continue

                val pairKey = "${minOf(a.id, b.id)}_${maxOf(a.id, b.id)}"
                if (pairKey in dismissed) continue

                val diffMins = diffMs / 60_000L
                val sameDay = Formatters.dayKey(a.timestamp) == Formatters.dayKey(b.timestamp)
                val crossSource = (a.isFromSms != b.isFromSms) || (a.isFromScheduled != b.isFromScheduled)
                val similarTitle = a.title.trim().equals(b.title.trim(), ignoreCase = true) ||
                    a.title.lowercase().contains(b.title.lowercase().take(5)) ||
                    b.title.lowercase().contains(a.title.lowercase().take(5))

                val exactRefMatch = hasExactReferenceMatch(a.note, b.note)

                val (confidence, reason) = when {
                    exactRefMatch ->
                        "100% Exact Ref Match" to "Identical bank/UPI reference ID"
                    transferLeg ->
                        "Transfer Leg Match" to "Bank alert matches existing Transfer"
                    diffMins <= 15L && (crossSource || similarTitle || a.accountId == b.accountId) ->
                        "Exact Time Match" to "Same amount within $diffMins min"
                    sameDay && crossSource ->
                        "SMS + Statement Match" to "Same day & amount from different sources"
                    sameDay && similarTitle && a.accountId == b.accountId ->
                        "Same Day Match" to "Same merchant, account & amount"
                    diffMins <= 120L && a.accountId == b.accountId ->
                        "Near Time Match" to "Same account & amount (${diffMins}m apart)"
                    else -> continue
                }

                // Prefer TRANSFER (preserves destination account), otherwise prefer SMS (exact real-time clock)
                val (primary, dup) = when {
                    a.type == TransactionType.TRANSFER && b.type != TransactionType.TRANSFER -> a to b
                    b.type == TransactionType.TRANSFER && a.type != TransactionType.TRANSFER -> b to a
                    a.isFromSms && !b.isFromSms -> a to b
                    b.isFromSms && !a.isFromSms -> b to a
                    else -> a to b
                }
                results.add(DuplicateCandidate(primary, dup, confidence, reason, diffMins))
                usedIds.add(a.id)
                usedIds.add(b.id)
                break
            }
        }
        return results
    }

    fun mergeDuplicatePair(primary: Transaction, duplicate: Transaction) {
        mergeDuplicatePairInternal(primary, duplicate)
        refreshAll()
    }

    private fun mergeDuplicatePairInternal(primary: Transaction, duplicate: Transaction) {
        // Combine best fields: preserve TRANSFER if one is a transfer, keep exact SMS clock timestamp, richer note, and non-default category
        val categoriesById = db.getAllCategories().associateBy { it.id }
        val primaryCat = primary.categoryId?.let { categoriesById[it] }
        val dupCat = duplicate.categoryId?.let { categoriesById[it] }
        val bestCategoryId = when {
            primary.type == TransactionType.TRANSFER -> primary.categoryId ?: duplicate.categoryId
            primaryCat != null && !primaryCat.isDefault -> primary.categoryId
            dupCat != null && !dupCat.isDefault -> duplicate.categoryId
            else -> primary.categoryId ?: duplicate.categoryId
        }
        val bestTitle = if (duplicate.title.length > primary.title.length && !duplicate.title.startsWith("Bank ")) {
            duplicate.title
        } else {
            primary.title
        }
        val bestTimestamp = when {
            primary.isFromSms -> primary.timestamp
            duplicate.isFromSms -> duplicate.timestamp
            else -> primary.timestamp
        }
        val mergedNote = listOf(primary.note, duplicate.note)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" || ")
            .take(600)
        val mergedComment = listOf(primary.comment, duplicate.comment)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")

        // Only suppress the absorbed duplicate's SMS hash (if distinct from the kept primary hash)
        // so Sync SMS won't recreate the merged duplicate, while deleting the primary still allows re-sync.
        val keptHash = primary.sourceSmsHash ?: duplicate.sourceSmsHash
        if (duplicate.sourceSmsHash != null && duplicate.sourceSmsHash != keptHash) {
            db.markSmsHashResolved(duplicate.sourceSmsHash)
        }
        val merged = primary.copy(
            title = bestTitle,
            categoryId = bestCategoryId,
            note = mergedNote,
            comment = mergedComment,
            timestamp = bestTimestamp,
            sourceSmsHash = keptHash,
            isFromSms = primary.isFromSms || duplicate.isFromSms,
            isFromScheduled = primary.isFromScheduled || duplicate.isFromScheduled
        )

        // Delete duplicate & reverse its balance impact FIRST (frees UNIQUE constraint on source_sms_hash before updating primary!)
        applyBalanceEffect(duplicate, reverse = true)
        db.deleteTransaction(duplicate.id)
        db.updateTransaction(merged)
    }

    fun dismissDuplicatePair(idA: Long, idB: Long) {
        db.dismissDuplicatePair(idA, idB)
        refreshAll()
    }

    fun clearAllTransactions(resetAccountBalances: Boolean = false) {
        db.clearAllTransactions(resetAccountBalances)
        refreshAll()
    }

    fun importCsvTransactions(rows: List<CsvImportedRow>): Int {
        val cardsToSchedule = mutableListOf<Account>()
        val imported = db.runInTransaction {
            var count = 0
            val accountsMap = db.getAllAccounts().associateBy { it.name.lowercase() }.toMutableMap()
            val categoriesList = db.getAllCategories()
            val existingTxAccountIds = db.getAllTransactions().flatMap { listOfNotNull(it.accountId, it.toAccountId) }.toSet()

            fun inferAccType(name: String): AccountType = when {
                name.contains("loan", true) -> AccountType.LOAN
                name.contains("card", true) -> AccountType.CREDIT_CARD
                name.contains("cash", true) -> AccountType.CASH
                name.contains("wallet", true) || name.contains("fastag", true) -> AccountType.WALLET
                else -> AccountType.BANK
            }

            fun accentFor(type: AccountType): Long = when (type) {
                AccountType.CREDIT_CARD -> 0xFF7C3AEDL
                AccountType.LOAN -> 0xFFD97706L
                AccountType.WALLET -> 0xFF06B6D4L
                AccountType.CASH -> 0xFF10B981L
                AccountType.BANK -> 0xFF0EA5E9L
            }

            // Pass 1: Process explicit ACCOUNT setup rows (exact type, opening balance/principal, statement cycle, due day, credit limit)
            for (row in rows.filter { it.isAccountSetup }) {
                val accNameClean = row.accountName.ifBlank { "Imported Account" }
                val key = accNameClean.lowercase()
                val accDigits = Regex("""\b([0-9]{3,4})\b""").find(accNameClean)?.groupValues?.get(1).orEmpty()
                val resolvedType = row.accountTypeOverride ?: inferAccType(accNameClean)
                val existing = accountsMap[key]
                val savedAcc = if (existing == null) {
                    val created = Account(
                        name = accNameClean,
                        type = resolvedType,
                        balance = row.amount,
                        lastFourDigits = accDigits,
                        creditLimit = row.creditLimit,
                        billingDay = (row.billingDay ?: 15).coerceIn(1, 31),
                        dueDay = (row.dueDay ?: 5).coerceIn(1, 31),
                        accentHex = accentFor(resolvedType)
                    )
                    val newId = db.upsertAccount(created)
                    created.copy(id = newId)
                } else {
                    val hasNoExistingTxns = existing.id !in existingTxAccountIds
                    val updated = existing.copy(
                        type = row.accountTypeOverride ?: existing.type,
                        balance = if (hasNoExistingTxns) row.amount else existing.balance,
                        lastFourDigits = existing.lastFourDigits.ifBlank { accDigits },
                        creditLimit = if (row.creditLimit > 0.0) row.creditLimit else existing.creditLimit,
                        billingDay = row.billingDay?.coerceIn(1, 31) ?: existing.billingDay,
                        dueDay = row.dueDay?.coerceIn(1, 31) ?: existing.dueDay
                    )
                    db.upsertAccount(updated)
                    updated
                }
                accountsMap[key] = savedAcc
                if (savedAcc.type == AccountType.CREDIT_CARD) {
                    cardsToSchedule.add(savedAcc)
                }
            }

            // Pass 2: Process transaction rows in ONE atomic transaction with cached account map & deferred refresh!
            val learnedMap = db.getAllMerchantCategories()
            val existingHistory = db.getAllTransactions()
            val validExpIds = categoriesList.filter { it.type == CategoryType.EXPENSE }.map { it.id }.toSet()
            val validIncIds = categoriesList.filter { it.type == CategoryType.INCOME }.map { it.id }.toSet()
            val accountsById = accountsMap.values.associateBy { it.id }.toMutableMap()
            for (row in rows.filter { !it.isAccountSetup }) {
                var acc = accountsMap[row.accountName.lowercase()]
                if (acc == null) {
                    val accNameClean = row.accountName.ifBlank { "Imported Account" }
                    val accDigits = Regex("""\b([0-9]{3,4})\b""").find(accNameClean)?.groupValues?.get(1).orEmpty()
                    val inferredAccType = inferAccType(accNameClean)
                    val created = Account(name = accNameClean, type = inferredAccType, balance = 0.0, lastFourDigits = accDigits, accentHex = accentFor(inferredAccType))
                    val createdId = db.upsertAccount(created)
                    acc = created.copy(id = createdId)
                    accountsMap[acc.name.lowercase()] = acc
                    accountsById[acc.id] = acc
                }
                var toAccId: Long? = null
                if (row.type == TransactionType.TRANSFER && row.toAccountName.isNotBlank()) {
                    var toAcc = accountsMap[row.toAccountName.lowercase()]
                    if (toAcc == null) {
                        val toDigits = Regex("""\b([0-9]{3,4})\b""").find(row.toAccountName)?.groupValues?.get(1).orEmpty()
                        val inferredType = inferAccType(row.toAccountName)
                        val createdTo = Account(name = row.toAccountName, type = inferredType, balance = 0.0, lastFourDigits = toDigits, accentHex = accentFor(inferredType))
                        val createdToId = db.upsertAccount(createdTo)
                        toAcc = createdTo.copy(id = createdToId)
                        accountsMap[toAcc.name.lowercase()] = toAcc
                        accountsById[toAcc.id] = toAcc
                    }
                    toAccId = toAcc.id
                }
                val learnedCatId = lookupMerchantCategory(
                    title = row.title,
                    type = row.type,
                    merchantMapCache = learnedMap,
                    existingTxns = existingHistory,
                    validCategoryIds = if (row.type == TransactionType.INCOME) validIncIds else validExpIds
                )
                val catId = when (row.type) {
                    TransactionType.TRANSFER -> learnedCatId ?: if (row.categoryName.isNotBlank()) {
                        categoriesList.firstOrNull { it.name.equals(row.categoryName, ignoreCase = true) }?.id
                    } else null
                    TransactionType.INCOME -> learnedCatId ?: categoriesList.firstOrNull {
                        it.type == CategoryType.INCOME && it.name.equals(row.categoryName, ignoreCase = true)
                    }?.id ?: defaultCategoryId(CategoryType.INCOME)
                    TransactionType.EXPENSE -> learnedCatId ?: categoriesList.firstOrNull {
                        it.type == CategoryType.EXPENSE && it.name.equals(row.categoryName, ignoreCase = true)
                    }?.id ?: defaultCategoryId(CategoryType.EXPENSE)
                }
                val id = addTransaction(
                    Transaction(
                        type = row.type,
                        amount = row.amount,
                        title = row.title,
                        note = row.note,
                        comment = row.comment,
                        categoryId = catId,
                        accountId = acc.id,
                        toAccountId = toAccId,
                        timestamp = row.timestamp
                    ),
                    refresh = false,
                    accountsCache = accountsById,
                    learnMerchant = false
                )
                if (id > 0L) count++
            }
            autoMergeExactReferenceDuplicates()
            count
        }
        cardsToSchedule.forEach { CreditCardBillReminderScheduler.scheduleForCard(appContext, it) }
        refreshAll()
        return imported
    }

    fun restoreFromSnapshot(snapshot: BackupSnapshot): Int {
        db.putSetting("monthly_budget", snapshot.monthlyBudget.toString())
        val existingAccNames = db.getAllAccounts().associateBy { it.name.lowercase() }
        val idRemapAcc = mutableMapOf<Long, Long>()
        for (acc in snapshot.accounts) {
            val match = existingAccNames[acc.name.lowercase()]
            val targetId = if (match != null) {
                db.upsertAccount(acc.copy(id = match.id))
            } else {
                db.upsertAccount(acc.copy(id = 0L))
            }
            idRemapAcc[acc.id] = targetId
        }
        val existingCats = db.getAllCategories().associateBy { "${it.type.name}:${it.name.lowercase()}" }
        val idRemapCat = mutableMapOf<Long, Long>()
        for (cat in snapshot.categories) {
            val key = "${cat.type.name}:${cat.name.lowercase()}"
            val match = existingCats[key]
            val targetId = if (match != null) match.id else db.upsertCategory(cat.copy(id = 0L))
            idRemapCat[cat.id] = targetId
        }
        var count = 0
        for (tx in snapshot.transactions) {
            val mappedAcc = idRemapAcc[tx.accountId] ?: db.getAllAccounts().firstOrNull()?.id ?: continue
            val mappedTo = tx.toAccountId?.let { idRemapAcc[it] }
            val mappedCat = tx.categoryId?.let { idRemapCat[it] }
            val hash = tx.sourceSmsHash ?: "restore_${tx.timestamp}_${tx.amount}_${tx.title.hashCode()}"
            if (!db.hasSmsHash(hash)) {
                db.insertTransaction(
                    tx.copy(
                        id = 0L,
                        accountId = mappedAcc,
                        toAccountId = mappedTo,
                        categoryId = mappedCat,
                        sourceSmsHash = hash
                    )
                )
                count++
            }
        }
        for (debt in snapshot.debts) {
            val mappedAcc = debt.accountId?.let { idRemapAcc[it] }
            db.upsertDebt(debt.copy(id = 0L, accountId = mappedAcc))
        }
        for (sch in snapshot.scheduled) {
            val mappedAcc = idRemapAcc[sch.accountId] ?: continue
            val mappedCat = sch.categoryId?.let { idRemapCat[it] }
            db.upsertScheduled(sch.copy(id = 0L, accountId = mappedAcc, categoryId = mappedCat))
        }
        if (snapshot.categoryBudgets.isNotEmpty()) {
            val merged = _categoryBudgets.value.toMutableMap()
            snapshot.categoryBudgets.forEach { (oldCatId, limit) ->
                val mappedId = idRemapCat[oldCatId] ?: oldCatId
                if (limit > 0.0) merged[mappedId] = limit
            }
            val json = org.json.JSONObject().apply {
                merged.forEach { (id, v) -> put(id.toString(), v) }
            }.toString()
            db.putSetting("category_budgets", json)
        }
        refreshAll()
        return count
    }

    companion object {
        @Volatile
        private var instance: RupeeOrbitRepository? = null

        fun getInstance(context: Context): RupeeOrbitRepository =
            instance ?: synchronized(this) {
                instance ?: RupeeOrbitRepository(context.applicationContext).also { instance = it }
            }
    }
}
