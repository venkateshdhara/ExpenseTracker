package com.rupeeorbit.app.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rupeeorbit.app.billing.SubscriptionManager
import com.rupeeorbit.app.billing.SubscriptionPlanOption
import com.rupeeorbit.app.billing.SubscriptionUiState
import com.rupeeorbit.app.data.BackupManager
import com.rupeeorbit.app.data.DuplicateCandidate
import com.rupeeorbit.app.data.GoogleDriveApiClient
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ocr.UpiScreenshotOcr
import com.rupeeorbit.app.sms.SmsInboxScanner
import com.rupeeorbit.app.util.Formatters
import com.rupeeorbit.app.voice.VoiceParsedTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupSyncStatus {
    SYNCED,
    IN_PROGRESS,
    FAILED,
    NOT_CONNECTED
}

class RupeeOrbitViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = RupeeOrbitRepository.getInstance(application)
    private val subscriptionManager = SubscriptionManager.getInstance(application)

    val subscriptionState: StateFlow<SubscriptionUiState> = subscriptionManager.uiState

    val accounts: StateFlow<List<Account>> = repo.accounts
    val categories: StateFlow<List<Category>> = repo.categories
    val transactions: StateFlow<List<Transaction>> = repo.transactions
    val debts: StateFlow<List<Debt>> = repo.debts
    val scheduled: StateFlow<List<ScheduledTransaction>> = repo.scheduled
    val monthlyBudget: StateFlow<Double> = repo.monthlyBudget
    val categoryBudgets: StateFlow<Map<Long, Double>> = repo.categoryBudgets
    val themeStyle: StateFlow<String> = repo.themeStyle
    val googleAccountEmail: StateFlow<String> = repo.googleAccountEmail
    val lastBackupTime: StateFlow<String> = repo.lastBackupTime
    val backupFileUri: StateFlow<String> = repo.backupFileUri
    val autoBackupEnabled: StateFlow<Boolean> = repo.autoBackupEnabled
    val amountsHidden: StateFlow<Boolean> = repo.amountsHidden
    val hasSeenOnboarding: StateFlow<Boolean> = repo.hasSeenOnboarding
    val potentialDuplicates: StateFlow<List<DuplicateCandidate>> = repo.potentialDuplicates

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _busyMessage = MutableStateFlow<String?>(null)
    val busyMessage: StateFlow<String?> = _busyMessage.asStateFlow()

    private val _isDriveBackupBusy = MutableStateFlow(false)
    val isDriveBackupBusy: StateFlow<Boolean> = _isDriveBackupBusy.asStateFlow()

    private val _lastBackupError = MutableStateFlow<String?>(null)
    val lastBackupError: StateFlow<String?> = _lastBackupError.asStateFlow()

    fun clearStatusBanner() { _statusBanner.value = null }
    fun showMessage(msg: String) { _statusBanner.value = msg }

    fun setMonthlyBudget(amount: Double) {
        repo.setMonthlyBudget(amount)
        showMessage("Monthly budget updated")
    }

    fun setCategoryBudget(category: Category, limit: Double) {
        repo.setCategoryBudget(category.id, limit)
        showMessage(
            if (limit > 0.0) "${category.name} budget set to ₹${limit.toLong()}/month"
            else "Removed budget limit for ${category.name}"
        )
    }

    fun markOnboardingSeen() {
        repo.markOnboardingSeen()
    }

    fun toggleAmountsHidden() {
        val next = !amountsHidden.value
        repo.setAmountsHidden(next)
        showMessage(if (next) "Balances & amounts hidden" else "Balances & amounts visible")
    }

    fun setThemeStyle(styleName: String) {
        repo.setThemeStyle(styleName)
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        repo.setAutoBackupEnabled(enabled)
        showMessage(
            if (enabled) "Daily 8:00 AM Google Drive auto-backup enabled"
            else "Daily Google Drive auto-backup paused"
        )
    }

    fun setGoogleAccountEmail(email: String) {
        repo.setGoogleAccountEmail(email)
        _lastBackupError.value = null
        subscriptionManager.onGoogleEmailChanged(email)
        showMessage(if (email.isBlank()) "Signed out of Google account" else "Connected: $email")
    }

    fun refreshSubscription() {
        subscriptionManager.recomputeAccessState()
        subscriptionManager.connectAndSync()
    }

    fun launchSubscription(activity: Activity, plan: SubscriptionPlanOption) {
        subscriptionManager.launchSubscriptionFlow(activity, plan)
    }

    fun restoreSubscriptionPurchases() {
        subscriptionManager.restorePurchases()
    }

    fun clearSubscriptionStatus() {
        subscriptionManager.clearStatusMessage()
    }

    private fun blockIfReadOnly(actionLabel: String): Boolean {
        subscriptionManager.recomputeAccessState()
        if (subscriptionManager.uiState.value.access.isAppLocked) {
            showMessage("Read-Only Mode: subscribe to $actionLabel.")
            return true
        }
        return false
    }

    // Accounts
    fun saveAccount(account: Account) {
        if (blockIfReadOnly("manage accounts")) return
        repo.saveAccount(account)
        showMessage(if (account.id == 0L) "Added ${account.name}" else "Updated ${account.name}")
    }

    fun deleteAccount(account: Account) {
        if (blockIfReadOnly("manage accounts")) return
        repo.deleteAccount(account.id)
        showMessage("Removed ${account.name}")
    }

    // Categories
    fun defaultCategoryId(type: CategoryType): Long? = repo.defaultCategoryId(type)

    fun lookupLearnedCategory(title: String, type: TransactionType): Long? =
        repo.lookupMerchantCategory(title, type)

    fun saveCategory(category: Category) {
        repo.saveCategory(category)
        showMessage(if (category.id == 0L) "Added category ${category.name}" else "Updated ${category.name}")
    }

    fun setDefaultCategory(category: Category) {
        repo.setDefaultCategory(category.id, category.type)
        showMessage("${category.name} set as default ${category.type.label} category")
    }

    fun deleteCategory(category: Category) {
        repo.deleteCategory(category.id)
        showMessage("Deleted category ${category.name}")
    }

    // Transactions
    fun addTransaction(tx: Transaction) {
        if (blockIfReadOnly("add transactions")) return
        val result = repo.addTransaction(tx)
        showMessage(
            when {
                result == -2L -> "Duplicate prevented: ${tx.title} (₹${tx.amount.toLong()}) already recorded"
                result > 0L -> "Recorded ${tx.title}"
                else -> "Already recorded"
            }
        )
    }

    fun updateTransaction(oldTx: Transaction, newTx: Transaction) {
        if (blockIfReadOnly("edit transactions")) return
        repo.updateTransaction(oldTx, newTx)
        showMessage("Updated ${newTx.title}")
    }

    fun deleteTransaction(tx: Transaction) {
        if (blockIfReadOnly("delete transactions")) return
        repo.deleteTransaction(tx)
        showMessage("Deleted ${tx.title}")
    }

    fun mergeDuplicate(candidate: DuplicateCandidate) {
        repo.mergeDuplicatePair(candidate.primary, candidate.duplicate)
        showMessage("Merged duplicate: ${candidate.primary.title} (balance adjusted)")
    }

    fun dismissDuplicate(candidate: DuplicateCandidate) {
        repo.dismissDuplicatePair(candidate.primary.id, candidate.duplicate.id)
        showMessage("Kept both transactions")
    }

    fun clearAllTransactions(resetBalances: Boolean = false) {
        repo.clearAllTransactions(resetBalances)
        showMessage(
            if (resetBalances) "Full reset complete — all transactions, accounts & EMIs cleared"
            else "All transactions erased & account balances reset to ₹0"
        )
    }

    // SMS & RCS (runs off the main UI thread in a single atomic batch with ONE refreshAll at the end!)
    fun scanSmsInbox() {
        if (blockIfReadOnly("sync bank SMS & RCS")) return
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Syncing bank SMS & RCS..."
            val msg = withContext(Dispatchers.IO) {
                val t0 = System.currentTimeMillis()
                val fixed = repo.reparseAndFixSmsTransactions(refresh = false)
                val scanResult = SmsInboxScanner.scanInbox(getApplication(), repo, refreshAfter = false)
                val autoMerged = repo.runInBatch(refreshAfter = true) {
                    repo.autoMergeExactReferenceDuplicates()
                }
                val count = scanResult?.importedCount ?: -1
                val balUpdates = scanResult?.balanceUpdates.orEmpty()
                android.util.Log.d(
                    "RupeeOrbitPerf",
                    "Sync SMS/RCS completed in ${System.currentTimeMillis() - t0} ms (new=$count, bal=${balUpdates.size}, fixed=$fixed, merged=$autoMerged)"
                )
                val balSuffix = if (balUpdates.isNotEmpty()) {
                    val lastBal = balUpdates.last()
                    if (balUpdates.size == 1) {
                        " • Balance synced: ${lastBal.account.name} → ${Formatters.rupee(lastBal.newBalance)}"
                    } else {
                        " • Synced ${balUpdates.size} account balances"
                    }
                } else {
                    ""
                }
                when {
                    count < 0 -> "Grant READ_SMS permission to scan bank SMS & RCS messages"
                    count == 0 && balUpdates.isNotEmpty() -> {
                        val lastBal = balUpdates.last()
                        if (balUpdates.size == 1) {
                            "Synced RCS/SMS balance: ${lastBal.account.name} → ${Formatters.rupee(lastBal.newBalance)}"
                        } else {
                            "Synced ${balUpdates.size} account balances from RCS/SMS!"
                        }
                    }
                    count == 0 && autoMerged > 0 -> "Auto-merged $autoMerged exact reference duplicate(s)!"
                    count == 0 && fixed > 0 -> "Updated $fixed SMS transaction(s) — inbox up to date"
                    count == 0 -> "Inbox scanned — all bank SMS & RCS up to date"
                    autoMerged > 0 -> "Imported $count new SMS/RCS & auto-merged $autoMerged match(es)!$balSuffix"
                    else -> "Imported $count new SMS/RCS & updated $fixed tag(s)!$balSuffix"
                }
            }
            _busyMessage.value = null
            showMessage(msg)
        }
    }

    fun simulateBankSms(sender: String, body: String) {
        if (blockIfReadOnly("sync bank SMS & RCS")) return
        val tx = repo.recordFromSms(sender, body, System.currentTimeMillis())
        if (tx != null) {
            showMessage("Auto-logged ₹${tx.amount.toLong()} • ${tx.title}")
        } else {
            val bal = repo.applyBalanceUpdateFromMessage(sender, body, System.currentTimeMillis(), forceEvenIfOlder = true)
            if (bal != null) {
                showMessage("Updated ${bal.account.name} balance to ${Formatters.rupee(bal.newBalance)}")
            } else {
                showMessage("Could not parse or duplicate SMS detected")
            }
        }
    }

    fun scanUpiScreenshot(
        imageUri: Uri,
        onParsed: (VoiceParsedTransaction) -> Unit
    ) {
        if (blockIfReadOnly("scan UPI screenshots")) return
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Scanning screenshot..."
            val outcome = runCatching {
                UpiScreenshotOcr.scanAndParse(
                    context = getApplication(),
                    imageUri = imageUri,
                    accounts = accounts.value,
                    categories = categories.value,
                    lookupLearnedCategory = { merchant, type -> repo.lookupMerchantCategory(merchant, type) }
                )
            }
            _busyMessage.value = null
            outcome.onSuccess { result ->
                val balUpdate = result.balanceUpdate
                if (balUpdate != null) {
                    val applied = repo.applyBalanceUpdate(balUpdate, forceEvenIfOlder = true)
                    if (applied != null) {
                        showMessage("Updated ${applied.account.name} balance to ${Formatters.rupee(applied.newBalance)}")
                    } else {
                        showMessage("Detected balance ${Formatters.rupee(balUpdate.balance)}, but no matching account was found.")
                    }
                    return@onSuccess
                }
                onParsed(result.prefill)
                val amtStr = result.prefill.amount?.let {
                    if (it == it.toLong().toDouble()) " ₹${it.toLong()}" else " ₹${"%.2f".format(it)}"
                }.orEmpty()
                showMessage("Scanned ${result.appSource.label}: ${result.prefill.title}$amtStr — review & Save")
            }.onFailure { err ->
                android.util.Log.e("RupeeOrbitOCR", "Screenshot OCR failed", err)
                showMessage("Could not scan screenshot: ${err.localizedMessage ?: "Unsupported image"}")
            }
        }
    }

    // Debts
    fun saveDebt(debt: Debt) {
        repo.saveDebt(debt)
        showMessage(if (debt.id == 0L) "Debt saved for ${debt.personName}" else "Updated debt for ${debt.personName}")
    }

    fun settleDebt(debt: Debt, logAsTransaction: Boolean = true) {
        repo.settleDebt(debt, logAsTransaction)
        showMessage("Settled with ${debt.personName}")
    }

    fun deleteDebt(debt: Debt) {
        repo.deleteDebt(debt.id)
        showMessage("Deleted debt for ${debt.personName}")
    }

    // Scheduled EMIs
    fun saveScheduled(item: ScheduledTransaction) {
        if (blockIfReadOnly("manage scheduled payments")) return
        repo.saveScheduled(item)
        showMessage(if (item.id == 0L) "Scheduled ${item.title}" else "Updated ${item.title}")
    }

    fun deleteScheduled(item: ScheduledTransaction) {
        if (blockIfReadOnly("manage scheduled payments")) return
        repo.deleteScheduled(item.id)
        showMessage("Removed scheduled ${item.title}")
    }

    fun runScheduledNow(item: ScheduledTransaction) {
        if (blockIfReadOnly("record scheduled transactions")) return
        repo.runScheduledNow(item)
        showMessage("Recorded EMI: ${item.title}")
    }

    fun processDueScheduled() {
        if (blockIfReadOnly("record scheduled transactions")) return
        val count = repo.processDueScheduledTransactions()
        showMessage(if (count > 0) "Auto-recorded $count due scheduled transaction(s)" else "All scheduled EMIs are up to date")
    }

    // CSV Export & Import (runs off main thread in a single atomic SQLite batch — zero UI freeze!)
    fun exportCsv(uri: Uri) {
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Exporting CSV..."
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val n = BackupManager.exportTransactionsToCsv(getApplication(), uri, repo.exportSnapshot())
                    "Exported $n transactions to CSV"
                }.getOrElse { "CSV Export failed: ${it.localizedMessage}" }
            }
            _busyMessage.value = null
            showMessage(msg)
        }
    }

    fun importCsv(uri: Uri) {
        if (blockIfReadOnly("import CSV transactions")) return
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Importing CSV transactions..."
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val t0 = System.currentTimeMillis()
                    val rows = BackupManager.parseCsvFromUri(getApplication(), uri)
                    val count = repo.importCsvTransactions(rows)
                    android.util.Log.d("RupeeOrbitPerf", "CSV import completed in ${System.currentTimeMillis() - t0} ms (rows=${rows.size}, imported=$count)")
                    "Imported $count transaction(s) from CSV"
                }.getOrElse { "CSV Import failed: ${it.localizedMessage}" }
            }
            _busyMessage.value = null
            showMessage(msg)
        }
    }

    // Strict Google Drive SAF backup: NEVER allows saving to local Downloads or local phone storage!
    fun backupToGoogleDrive(uri: Uri, persistPermission: Boolean = true, onNeedPicker: (() -> Unit)? = null) {
        if (_busyMessage.value != null) return
        if (!GoogleDriveApiClient.isGoogleDriveDocumentUri(uri)) {
            // Delete the empty placeholder created in local storage/Downloads if Android just created one
            runCatching {
                android.provider.DocumentsContract.deleteDocument(getApplication<Application>().contentResolver, uri)
            }
            val errMsg = "Blocked saving to local Downloads. Please select Google Drive (☰ → Drive → My Drive → ${GoogleDriveApiClient.BACKUP_FOLDER_NAME})."
            _lastBackupError.value = "Local Downloads blocked — choose Google Drive"
            showMessage(errMsg)
            return
        }
        viewModelScope.launch {
            _isDriveBackupBusy.value = true
            _lastBackupError.value = null
            _busyMessage.value = "Syncing backup to Google Drive..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val ctx = getApplication<Application>()
                    if (persistPermission) {
                        runCatching {
                            ctx.contentResolver.takePersistableUriPermission(
                                uri,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        }
                        repo.setBackupFileUri(uri.toString())
                    }
                    BackupManager.exportFullBackupJson(ctx, uri, repo.exportSnapshot())
                    repo.recordBackupTimestamp("Synced ${com.rupeeorbit.app.util.Formatters.dateTimeShort(System.currentTimeMillis())} • Drive/${GoogleDriveApiClient.BACKUP_FOLDER_NAME}")
                    true to if (persistPermission) {
                        "Google Drive file linked & backed up! Future backups will sync silently."
                    } else {
                        "Backed up silently to Google Drive/${GoogleDriveApiClient.BACKUP_FOLDER_NAME}!"
                    }
                }.getOrElse {
                    if (!persistPermission) {
                        repo.setBackupFileUri("")
                        false to null
                    } else {
                        false to "Google Drive backup failed: ${it.localizedMessage}"
                    }
                }
            }
            _isDriveBackupBusy.value = false
            _busyMessage.value = null
            if (!result.first) {
                _lastBackupError.value = result.second ?: "Linked Drive file expired — re-link to sync"
            } else {
                _lastBackupError.value = null
            }
            if (!result.first && !persistPermission && onNeedPicker != null) {
                onNeedPicker()
            } else {
                result.second?.let { showMessage(it) }
            }
        }
    }

    /**
     * Automatically finds the linked Google Drive backup file ("RupeeOrbit_Backup.json")
     * from either the saved Drive URI or Android's persisted Drive URI grants (zero picker!).
     */
    fun findAutoRestoreDriveUri(): Uri? {
        val ctx = getApplication<Application>()
        val saved = repo.backupFileUri.value.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (saved != null && GoogleDriveApiClient.isGoogleDriveDocumentUri(saved)) {
            return saved
        }
        // Search persisted Google Drive URI grants by filename "RupeeOrbit_Backup.json"
        val targetName = GoogleDriveApiClient.BACKUP_FILE_NAME
        return runCatching {
            val persisted = ctx.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission && GoogleDriveApiClient.isGoogleDriveDocumentUri(it.uri) }
            val exactMatch = persisted.firstOrNull { perm ->
                val displayName = queryDisplayName(ctx, perm.uri)
                displayName.equals(targetName, ignoreCase = true) ||
                    (displayName.contains("rupeeorbit", ignoreCase = true) && displayName.endsWith(".json", ignoreCase = true))
            }
            exactMatch?.uri ?: persisted.firstOrNull()?.uri
        }.getOrNull()
    }

    private fun queryDisplayName(ctx: Application, uri: Uri): String {
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    fun restoreFromGoogleDrive(uri: Uri, onNeedPicker: (() -> Unit)? = null) {
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Restoring ${GoogleDriveApiClient.BACKUP_FILE_NAME} from Google Drive..."
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val ctx = getApplication<Application>()
                    val snapshot = BackupManager.parseFullBackupJson(ctx, uri)
                    val added = repo.runInBatch(refreshAfter = true) { repo.restoreFromSnapshot(snapshot) }
                    if (GoogleDriveApiClient.isGoogleDriveDocumentUri(uri)) {
                        runCatching {
                            ctx.contentResolver.takePersistableUriPermission(
                                uri,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                            repo.setBackupFileUri(uri.toString())
                        }
                    }
                    true to "Auto-restored ${GoogleDriveApiClient.BACKUP_FILE_NAME} from Google Drive ($added new txns)"
                }.getOrElse { false to "Restore failed: ${it.localizedMessage}" }
            }
            _busyMessage.value = null
            if (!outcome.first && onNeedPicker != null) {
                showMessage("Could not read linked Drive file — select ${GoogleDriveApiClient.BACKUP_FILE_NAME} in Google Drive")
                onNeedPicker()
            } else {
                showMessage(outcome.second)
            }
        }
    }
}
