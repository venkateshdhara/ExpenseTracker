package com.rupeeorbit.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rupeeorbit.app.data.BackupManager
import com.rupeeorbit.app.data.DuplicateCandidate
import com.rupeeorbit.app.data.GoogleDriveApiClient
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ocr.UpiScreenshotOcr
import com.rupeeorbit.app.sms.SmsInboxScanner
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
        showMessage(if (email.isBlank()) "Signed out of Google account" else "Connected: $email")
    }

    // Accounts
    fun saveAccount(account: Account) {
        repo.saveAccount(account)
        showMessage(if (account.id == 0L) "Added ${account.name}" else "Updated ${account.name}")
    }

    fun deleteAccount(account: Account) {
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
        repo.updateTransaction(oldTx, newTx)
        showMessage("Updated ${newTx.title}")
    }

    fun deleteTransaction(tx: Transaction) {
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

    // SMS (runs off the main UI thread in a single atomic batch with ONE refreshAll at the end!)
    fun scanSmsInbox() {
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Syncing bank SMS..."
            val msg = withContext(Dispatchers.IO) {
                val t0 = System.currentTimeMillis()
                val fixed = repo.reparseAndFixSmsTransactions(refresh = false)
                val count = SmsInboxScanner.scanInbox(getApplication(), repo, refreshAfter = false)
                val autoMerged = repo.runInBatch(refreshAfter = true) {
                    repo.autoMergeExactReferenceDuplicates()
                }
                android.util.Log.d("RupeeOrbitPerf", "Sync SMS completed in ${System.currentTimeMillis() - t0} ms (new=$count, fixed=$fixed, merged=$autoMerged)")
                when {
                    count < 0 -> "Grant READ_SMS permission to scan bank messages"
                    count == 0 && autoMerged > 0 -> "Auto-merged $autoMerged exact reference duplicate(s)!"
                    count == 0 && fixed > 0 -> "Updated $fixed SMS transaction(s) — inbox up to date"
                    count == 0 -> "Inbox scanned — all bank SMS up to date"
                    autoMerged > 0 -> "Imported $count new SMS & auto-merged $autoMerged exact match(es)!"
                    else -> "Imported $count new SMS & updated $fixed tag(s)!"
                }
            }
            _busyMessage.value = null
            showMessage(msg)
        }
    }

    fun simulateBankSms(sender: String, body: String) {
        val tx = repo.recordFromSms(sender, body, System.currentTimeMillis())
        if (tx != null) {
            showMessage("Auto-logged ₹${tx.amount.toLong()} • ${tx.title}")
        } else {
            showMessage("Could not parse or duplicate SMS detected")
        }
    }

    fun scanUpiScreenshot(
        imageUri: Uri,
        onParsed: (VoiceParsedTransaction) -> Unit
    ) {
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Scanning payment screenshot..."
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
        repo.saveScheduled(item)
        showMessage(if (item.id == 0L) "Scheduled ${item.title}" else "Updated ${item.title}")
    }

    fun deleteScheduled(item: ScheduledTransaction) {
        repo.deleteScheduled(item.id)
        showMessage("Removed scheduled ${item.title}")
    }

    fun runScheduledNow(item: ScheduledTransaction) {
        repo.runScheduledNow(item)
        showMessage("Recorded EMI: ${item.title}")
    }

    fun processDueScheduled() {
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

    // Prepare private cached JSON backup for direct upload via the official Google Drive Android app (no OAuth, never touches Downloads!)
    fun prepareBackupForDriveApp(onReady: (Uri) -> Unit) {
        if (_busyMessage.value != null) return
        viewModelScope.launch {
            _busyMessage.value = "Preparing backup for Google Drive..."
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val ctx = getApplication<Application>()
                    BackupManager.writeBackupToDriveCache(ctx, repo.exportSnapshot())
                }
            }
            _busyMessage.value = null
            outcome.onSuccess { uri ->
                onReady(uri)
            }.onFailure { err ->
                showMessage("Could not prepare Drive backup: ${err.localizedMessage}")
            }
        }
    }

    fun markDriveUploadSent() {
        val stamp = com.rupeeorbit.app.util.Formatters.dateTimeShort(System.currentTimeMillis())
        repo.recordBackupTimestamp("Uploaded $stamp • Drive/${GoogleDriveApiClient.BACKUP_FOLDER_NAME}")
        showMessage("Sent to Google Drive — save inside '${GoogleDriveApiClient.BACKUP_FOLDER_NAME}'")
    }

    // Direct Google Drive REST API v3 Backup -> My Drive / Rupee Orbit Wallet Backup / RupeeOrbit_Backup.json
    fun backupToGoogleDriveApi(accessToken: String) {
        if (_busyMessage.value != null) return
        val email = googleAccountEmail.value
        val folderName = GoogleDriveApiClient.BACKUP_FOLDER_NAME
        viewModelScope.launch {
            _busyMessage.value = "Backing up to Drive/$folderName..."
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val json = BackupManager.buildBackupJsonString(repo.exportSnapshot())
                    val res = GoogleDriveApiClient.uploadBackupToFolder(accessToken, json)
                    val stamp = com.rupeeorbit.app.util.Formatters.dateTimeShort(System.currentTimeMillis())
                    repo.recordBackupTimestamp("Synced $stamp • Drive/$folderName/${GoogleDriveApiClient.BACKUP_FILE_NAME}")
                    val acctLabel = if (email.isNotBlank()) " ($email)" else ""
                    when {
                        res.folderCreated -> "Created '$folderName' in Google Drive$acctLabel & saved backup!"
                        res.fileOverwritten -> "Updated backup in Google Drive/$folderName$acctLabel!"
                        else -> "Saved backup in Google Drive/$folderName$acctLabel!"
                    }
                }.getOrElse { "Google Drive backup failed: ${it.localizedMessage}" }
            }
            _busyMessage.value = null
            showMessage(msg)
        }
    }

    // Direct Google Drive REST API v3 Restore <- My Drive / Rupee Orbit Wallet Backup / RupeeOrbit_Backup.json
    fun restoreFromGoogleDriveApi(accessToken: String, onNotFoundFallback: (() -> Unit)? = null) {
        if (_busyMessage.value != null) return
        val folderName = GoogleDriveApiClient.BACKUP_FOLDER_NAME
        viewModelScope.launch {
            _busyMessage.value = "Restoring from Drive/$folderName..."
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val json = GoogleDriveApiClient.downloadBackupFromFolder(accessToken)
                    if (json == null) {
                        false to "No backup found in Google Drive/$folderName"
                    } else {
                        val snapshot = BackupManager.parseFullBackupJsonString(json)
                        val added = repo.runInBatch(refreshAfter = true) { repo.restoreFromSnapshot(snapshot) }
                        true to "Restored from Google Drive/$folderName ($added new txns)"
                    }
                }.getOrElse { false to "Google Drive restore failed: ${it.localizedMessage}" }
            }
            _busyMessage.value = null
            if (!outcome.first && outcome.second.startsWith("No backup found") && onNotFoundFallback != null) {
                showMessage("${outcome.second} — pick a backup file from Google Drive instead")
                onNotFoundFallback()
            } else {
                showMessage(outcome.second)
            }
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
