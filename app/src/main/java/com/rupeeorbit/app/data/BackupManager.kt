package com.rupeeorbit.app.data

import android.content.Context
import android.net.Uri
import com.rupeeorbit.app.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupSnapshot(
    val monthlyBudget: Double,
    val categoryBudgets: Map<Long, Double> = emptyMap(),
    val accounts: List<Account>,
    val categories: List<Category>,
    val transactions: List<Transaction>,
    val debts: List<Debt>,
    val scheduled: List<ScheduledTransaction>
)

data class CsvImportedRow(
    val timestamp: Long,
    val type: TransactionType,
    val title: String,
    val categoryName: String,
    val accountName: String,
    val toAccountName: String,
    val amount: Double,
    val note: String,
    val comment: String = "",
    val isAccountSetup: Boolean = false,
    val accountTypeOverride: AccountType? = null,
    val creditLimit: Double = 0.0,
    val billingDay: Int? = null,
    val dueDay: Int? = null
)

object BackupManager {
    private val csvDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    // --- CSV EXPORT ---
    fun exportTransactionsToCsv(
        context: Context,
        uri: Uri,
        snapshot: BackupSnapshot
    ): Int {
        val accMap = snapshot.accounts.associateBy { it.id }
        val catMap = snapshot.categories.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("Date,Type,Title,Category,Account,ToAccount,Amount,Note,Source,Comment")
        for (tx in snapshot.transactions) {
            val date = csvDateFormat.format(Date(tx.timestamp))
            val catName = tx.categoryId?.let { catMap[it]?.name }.orEmpty()
            val accName = accMap[tx.accountId]?.name.orEmpty()
            val toAccName = tx.toAccountId?.let { accMap[it]?.name }.orEmpty()
            val source = when {
                tx.isFromSms -> "SMS"
                tx.isFromScheduled -> "Scheduled"
                else -> "Manual"
            }
            sb.appendLine(
                listOf(
                    csvEscape(date),
                    csvEscape(tx.type.name),
                    csvEscape(tx.title),
                    csvEscape(catName),
                    csvEscape(accName),
                    csvEscape(toAccName),
                    tx.amount.toString(),
                    csvEscape(tx.note),
                    csvEscape(source),
                    csvEscape(tx.comment)
                ).joinToString(",")
            )
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output stream")
        return snapshot.transactions.size
    }

    // --- CSV IMPORT ---
    fun parseCsvFromUri(context: Context, uri: Uri): List<CsvImportedRow> {
        val rows = mutableListOf<CsvImportedRow>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                var isFirst = true
                var line = reader.readLine()
                while (line != null) {
                    if (isFirst) {
                        isFirst = false
                        line = reader.readLine()
                        continue
                    }
                    if (line.isBlank()) {
                        line = reader.readLine()
                        continue
                    }
                    val cols = splitCsvLine(line)
                    if (cols.size >= 7) {
                        val ts = runCatching { csvDateFormat.parse(cols[0].trim())?.time }.getOrNull()
                            ?: System.currentTimeMillis()
                        val rawType = cols[1].trim().uppercase()
                        val title = cols[2].trim()
                        val catName = cols[3].trim()
                        val accName = cols[4].trim().ifBlank { "Imported Account" }
                        val toAccName = cols[5].trim()
                        val amount = cols[6].trim().replace(",", "").toDoubleOrNull() ?: 0.0
                        val note = cols.getOrNull(7)?.trim().orEmpty()
                        val comment = cols.getOrNull(9)?.trim().orEmpty()

                        if (rawType == "ACCOUNT") {
                            val accTypeOverride = runCatching { AccountType.valueOf(title.uppercase()) }.getOrNull()
                            var limit = 0.0
                            var billingDay: Int? = null
                            var dueDay: Int? = null
                            note.split(";", "|", ",").forEach { token ->
                                val parts = token.split("=", limit = 2)
                                if (parts.size == 2) {
                                    val k = parts[0].trim().lowercase()
                                    val v = parts[1].trim()
                                    when (k) {
                                        "limit", "creditlimit", "originalloan", "financed" ->
                                            limit = v.replace(",", "").toDoubleOrNull() ?: limit
                                        "billingday", "statementday", "emiday" ->
                                            billingDay = v.toIntOrNull()?.coerceIn(1, 31)
                                        "dueday", "paymentdueday" ->
                                            dueDay = v.toIntOrNull()?.coerceIn(1, 31)
                                    }
                                }
                            }
                            rows.add(
                                CsvImportedRow(
                                    timestamp = ts,
                                    type = TransactionType.INCOME,
                                    title = title,
                                    categoryName = catName,
                                    accountName = accName,
                                    toAccountName = "",
                                    amount = amount,
                                    note = note,
                                    isAccountSetup = true,
                                    accountTypeOverride = accTypeOverride,
                                    creditLimit = limit,
                                    billingDay = billingDay,
                                    dueDay = dueDay
                                )
                            )
                        } else {
                            val type = runCatching { TransactionType.valueOf(rawType) }
                                .getOrDefault(TransactionType.EXPENSE)
                            if (amount > 0.0) {
                                rows.add(
                                    CsvImportedRow(
                                        timestamp = ts,
                                        type = type,
                                        title = title.ifBlank { "Imported Entry" },
                                        categoryName = catName,
                                        accountName = accName,
                                        toAccountName = toAccName,
                                        amount = amount,
                                        note = note,
                                        comment = comment
                                    )
                                )
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        return rows
    }

    // --- GOOGLE DRIVE / CLOUD JSON BACKUP ---
    fun buildBackupJsonString(snapshot: BackupSnapshot): String {
        val root = JSONObject().apply {
            put("app", "RupeeOrbit")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("monthlyBudget", snapshot.monthlyBudget)
            put("categoryBudgets", JSONObject().apply {
                snapshot.categoryBudgets.forEach { (catId, limit) ->
                    if (limit > 0.0) put(catId.toString(), limit)
                }
            })
            put("accounts", JSONArray().apply {
                snapshot.accounts.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id); put("name", a.name); put("type", a.type.name)
                        put("balance", a.balance); put("lastFourDigits", a.lastFourDigits)
                        put("creditLimit", a.creditLimit); put("billingDay", a.billingDay)
                        put("dueDay", a.dueDay); put("accentHex", a.accentHex)
                    })
                }
            })
            put("categories", JSONArray().apply {
                snapshot.categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id); put("name", c.name); put("type", c.type.name)
                        put("iconKey", c.iconKey); put("colorHex", c.colorHex); put("isDefault", c.isDefault)
                    })
                }
            })
            put("transactions", JSONArray().apply {
                snapshot.transactions.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id); put("type", t.type.name); put("amount", t.amount)
                        put("title", t.title); put("note", t.note); put("comment", t.comment)
                        if (t.categoryId != null) put("categoryId", t.categoryId)
                        put("accountId", t.accountId)
                        if (t.toAccountId != null) put("toAccountId", t.toAccountId)
                        put("timestamp", t.timestamp)
                        if (!t.sourceSmsHash.isNullOrBlank()) put("sourceSmsHash", t.sourceSmsHash)
                        put("isFromSms", t.isFromSms); put("isFromScheduled", t.isFromScheduled)
                    })
                }
            })
            put("debts", JSONArray().apply {
                snapshot.debts.forEach { d ->
                    put(JSONObject().apply {
                        put("personName", d.personName); put("type", d.type.name)
                        put("amount", d.amount); put("note", d.note)
                        if (d.accountId != null) put("accountId", d.accountId)
                        put("createdAt", d.createdAt)
                        if (d.dueDateMillis != null) put("dueDateMillis", d.dueDateMillis)
                        put("reminderEnabled", d.reminderEnabled); put("isSettled", d.isSettled)
                    })
                }
            })
            put("scheduled", JSONArray().apply {
                snapshot.scheduled.forEach { s ->
                    put(JSONObject().apply {
                        put("title", s.title); put("type", s.type.name); put("amount", s.amount)
                        if (s.categoryId != null) put("categoryId", s.categoryId)
                        put("accountId", s.accountId); put("frequency", s.frequency.name)
                        put("nextDueMillis", s.nextDueMillis); put("autoRecord", s.autoRecord)
                        put("isActive", s.isActive); put("note", s.note)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun writeBackupToDriveCache(context: Context, snapshot: BackupSnapshot): Uri {
        val dir = java.io.File(context.cacheDir, "drive_backup").apply { mkdirs() }
        val file = java.io.File(dir, GoogleDriveApiClient.BACKUP_FILE_NAME)
        val json = buildBackupJsonString(snapshot)
        file.writeText(json, Charsets.UTF_8)
        return androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun exportFullBackupJson(context: Context, uri: Uri, snapshot: BackupSnapshot) {
        val json = buildBackupJsonString(snapshot)
        val bytes = json.toByteArray(Charsets.UTF_8)
        // Cloud DocumentProviders (like Google Drive SAF) work most reliably with "w" + explicit flush & close.
        val modes = listOf("wt", "w", null)
        var lastErr: Throwable? = null
        for (mode in modes) {
            val wrote = runCatching {
                val stream = if (mode != null) {
                    context.contentResolver.openOutputStream(uri, mode)
                } else {
                    context.contentResolver.openOutputStream(uri)
                } ?: error("Null output stream for mode=$mode")
                stream.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                true
            }.onFailure { lastErr = it }.getOrDefault(false)
            if (wrote) return
        }
        throw IllegalStateException("Unable to write to Google Drive backup: ${lastErr?.localizedMessage}", lastErr)
    }

    fun parseFullBackupJson(context: Context, uri: Uri): BackupSnapshot {
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Unable to read backup file")
        return parseFullBackupJsonString(text)
    }

    fun parseFullBackupJsonString(text: String): BackupSnapshot {
        val root = JSONObject(text)
        val accounts = mutableListOf<Account>()
        val accArr = root.optJSONArray("accounts") ?: JSONArray()
        for (i in 0 until accArr.length()) {
            val o = accArr.getJSONObject(i)
            accounts.add(
                Account(
                    id = o.optLong("id", 0L),
                    name = o.getString("name"),
                    type = AccountType.valueOf(o.getString("type")),
                    balance = o.optDouble("balance", 0.0),
                    lastFourDigits = o.optString("lastFourDigits", ""),
                    creditLimit = o.optDouble("creditLimit", 0.0),
                    billingDay = o.optInt("billingDay", 15),
                    dueDay = o.optInt("dueDay", 5),
                    accentHex = o.optLong("accentHex", 0xFF10D98EL)
                )
            )
        }
        val categories = mutableListOf<Category>()
        val catArr = root.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until catArr.length()) {
            val o = catArr.getJSONObject(i)
            categories.add(
                Category(
                    id = o.optLong("id", 0L),
                    name = o.getString("name"),
                    type = CategoryType.valueOf(o.getString("type")),
                    iconKey = o.optString("iconKey", "category"),
                    colorHex = o.optLong("colorHex", 0xFF38BDF8L),
                    isDefault = o.optBoolean("isDefault", false)
                )
            )
        }
        val transactions = mutableListOf<Transaction>()
        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txArr.length()) {
            val o = txArr.getJSONObject(i)
            transactions.add(
                Transaction(
                    id = o.optLong("id", 0L),
                    type = TransactionType.valueOf(o.getString("type")),
                    amount = o.getDouble("amount"),
                    title = o.getString("title"),
                    note = o.optString("note", ""),
                    comment = o.optString("comment", ""),
                    categoryId = if (o.has("categoryId")) o.getLong("categoryId") else null,
                    accountId = o.getLong("accountId"),
                    toAccountId = if (o.has("toAccountId")) o.getLong("toAccountId") else null,
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    sourceSmsHash = o.optString("sourceSmsHash", "").ifBlank { null },
                    isFromSms = o.optBoolean("isFromSms", false),
                    isFromScheduled = o.optBoolean("isFromScheduled", false)
                )
            )
        }
        val debts = mutableListOf<Debt>()
        val debtArr = root.optJSONArray("debts") ?: JSONArray()
        for (i in 0 until debtArr.length()) {
            val o = debtArr.getJSONObject(i)
            debts.add(
                Debt(
                    personName = o.getString("personName"),
                    type = DebtType.valueOf(o.getString("type")),
                    amount = o.getDouble("amount"),
                    note = o.optString("note", ""),
                    accountId = if (o.has("accountId")) o.getLong("accountId") else null,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    dueDateMillis = if (o.has("dueDateMillis")) o.getLong("dueDateMillis") else null,
                    reminderEnabled = o.optBoolean("reminderEnabled", true),
                    isSettled = o.optBoolean("isSettled", false)
                )
            )
        }
        val scheduled = mutableListOf<ScheduledTransaction>()
        val schArr = root.optJSONArray("scheduled") ?: JSONArray()
        for (i in 0 until schArr.length()) {
            val o = schArr.getJSONObject(i)
            scheduled.add(
                ScheduledTransaction(
                    title = o.getString("title"),
                    type = TransactionType.valueOf(o.getString("type")),
                    amount = o.getDouble("amount"),
                    categoryId = if (o.has("categoryId")) o.getLong("categoryId") else null,
                    accountId = o.getLong("accountId"),
                    frequency = RecurrenceFrequency.valueOf(o.optString("frequency", "MONTHLY")),
                    nextDueMillis = o.optLong("nextDueMillis", System.currentTimeMillis()),
                    autoRecord = o.optBoolean("autoRecord", true),
                    isActive = o.optBoolean("isActive", true),
                    note = o.optString("note", "")
                )
            )
        }
        val catBudgets = mutableMapOf<Long, Double>()
        root.optJSONObject("categoryBudgets")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull()
                val v = obj.optDouble(k, 0.0)
                if (id != null && v > 0.0) catBudgets[id] = v
            }
        }
        return BackupSnapshot(
            monthlyBudget = root.optDouble("monthlyBudget", 45000.0),
            categoryBudgets = catBudgets,
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            debts = debts,
            scheduled = scheduled
        )
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n")) "\"$clean\"" else clean
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
