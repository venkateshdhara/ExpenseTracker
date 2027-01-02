package com.rupeeorbit.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.rupeeorbit.app.model.*

class RupeeOrbitDatabase(context: Context) :
    SQLiteOpenHelper(context, "rupee_orbit.db", null, 9) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE accounts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                balance REAL NOT NULL DEFAULT 0,
                last_four TEXT NOT NULL DEFAULT '',
                credit_limit REAL NOT NULL DEFAULT 0,
                billing_day INTEGER NOT NULL DEFAULT 15,
                due_day INTEGER NOT NULL DEFAULT 5,
                accent_hex INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE categories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                icon_key TEXT NOT NULL,
                color_hex INTEGER NOT NULL,
                is_default INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                amount REAL NOT NULL,
                title TEXT NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                comment TEXT NOT NULL DEFAULT '',
                category_id INTEGER,
                account_id INTEGER NOT NULL,
                to_account_id INTEGER,
                timestamp INTEGER NOT NULL,
                source_sms_hash TEXT UNIQUE,
                is_from_sms INTEGER NOT NULL DEFAULT 0,
                is_from_scheduled INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE debts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                person_name TEXT NOT NULL,
                type TEXT NOT NULL,
                amount REAL NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                account_id INTEGER,
                created_at INTEGER NOT NULL,
                due_date_millis INTEGER,
                reminder_enabled INTEGER NOT NULL DEFAULT 1,
                is_settled INTEGER NOT NULL DEFAULT 0,
                settled_at INTEGER
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE scheduled_transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                type TEXT NOT NULL,
                amount REAL NOT NULL,
                category_id INTEGER,
                account_id INTEGER NOT NULL,
                to_account_id INTEGER,
                frequency TEXT NOT NULL,
                next_due_millis INTEGER NOT NULL,
                auto_record INTEGER NOT NULL DEFAULT 1,
                is_active INTEGER NOT NULL DEFAULT 1,
                note TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE settings (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS dismissed_duplicates (
                pair_key TEXT PRIMARY KEY
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS resolved_sms_hashes (
                sms_hash TEXT PRIMARY KEY
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS merchant_categories (
                merchant_key TEXT NOT NULL,
                tx_type TEXT NOT NULL,
                category_id INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (merchant_key, tx_type)
            )
            """.trimIndent()
        )
        seedInitialData(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS dismissed_duplicates (
                    pair_key TEXT PRIMARY KEY
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE accounts ADD COLUMN due_day INTEGER NOT NULL DEFAULT 5")
            }
        }
        if (oldVersion < 4) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS resolved_sms_hashes (
                    sms_hash TEXT PRIMARY KEY
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 5) {
            runCatching {
                db.execSQL("ALTER TABLE transactions ADD COLUMN comment TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 6) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS merchant_categories (
                    merchant_key TEXT NOT NULL,
                    tx_type TEXT NOT NULL,
                    category_id INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    PRIMARY KEY (merchant_key, tx_type)
                )
                """.trimIndent()
            )
        }
        if (oldVersion < 7) {
            val newDefaults = listOf(
                Category(name = "Repair & Maintenance", type = CategoryType.EXPENSE, iconKey = "build", colorHex = 0xFFEA580CL),
                Category(name = "Utilities", type = CategoryType.EXPENSE, iconKey = "utilities", colorHex = 0xFF0284C7L),
                Category(name = "Others", type = CategoryType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFF64748BL)
            )
            newDefaults.forEach { cat ->
                db.rawQuery(
                    "SELECT 1 FROM categories WHERE LOWER(name) = LOWER(?) AND type = ? LIMIT 1",
                    arrayOf(cat.name, cat.type.name)
                ).use { c ->
                    if (!c.moveToFirst()) {
                        val cv = ContentValues().apply {
                            put("name", cat.name)
                            put("type", cat.type.name)
                            put("icon_key", cat.iconKey)
                            put("color_hex", cat.colorHex)
                            put("is_default", 0)
                        }
                        db.insert("categories", null, cv)
                    }
                }
            }
        }
        if (oldVersion < 8) {
            putSettingRaw(db, "theme_style", "PURE_PEARL")
        }
        if (oldVersion < 9) {
            // Clear hashes previously suppressed by user deletion so Sync SMS can re-log deleted SMS transactions
            // (surviving merged duplicates remain deduplicated via reference/body/transfer-leg matching).
            db.delete("resolved_sms_hashes", null, null)
        }
    }

    private fun seedInitialData(db: SQLiteDatabase) {
        // Seed ONLY the 19 Expense categories + 6 Income categories (clean production start — zero sample accounts/transactions/debts/EMIs)
        (DefaultSeeds.expenseCategories + DefaultSeeds.incomeCategories).forEach { cat ->
            val cv = ContentValues().apply {
                put("name", cat.name)
                put("type", cat.type.name)
                put("icon_key", cat.iconKey)
                put("color_hex", cat.colorHex)
                put("is_default", if (cat.isDefault) 1 else 0)
            }
            db.insert("categories", null, cv)
        }

        // Default settings
        putSettingRaw(db, "monthly_budget", "45000.0")
        putSettingRaw(db, "theme_style", "PURE_PEARL")
    }

    private fun putSettingRaw(db: SQLiteDatabase, key: String, value: String) {
        val cv = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db.insertWithOnConflict("settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun <T> runInTransaction(block: () -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val result = block()
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    // --- ACCOUNTS ---
    fun getAllAccounts(): List<Account> {
        val list = mutableListOf<Account>()
        readableDatabase.rawQuery("SELECT * FROM accounts ORDER BY type, name", null).use { c ->
            val dueIdx = c.getColumnIndex("due_day")
            while (c.moveToNext()) {
                list.add(
                    Account(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        type = AccountType.valueOf(c.getString(c.getColumnIndexOrThrow("type"))),
                        balance = c.getDouble(c.getColumnIndexOrThrow("balance")),
                        lastFourDigits = c.getString(c.getColumnIndexOrThrow("last_four")),
                        creditLimit = c.getDouble(c.getColumnIndexOrThrow("credit_limit")),
                        billingDay = c.getInt(c.getColumnIndexOrThrow("billing_day")),
                        dueDay = if (dueIdx >= 0) c.getInt(dueIdx) else 5,
                        accentHex = c.getLong(c.getColumnIndexOrThrow("accent_hex")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        return list
    }

    fun upsertAccount(account: Account): Long {
        val cv = ContentValues().apply {
            put("name", account.name)
            put("type", account.type.name)
            put("balance", account.balance)
            put("last_four", account.lastFourDigits.takeLast(4))
            put("credit_limit", account.creditLimit)
            put("billing_day", account.billingDay)
            put("due_day", account.dueDay)
            put("accent_hex", account.accentHex)
            put("created_at", account.createdAt)
        }
        return if (account.id == 0L) {
            writableDatabase.insert("accounts", null, cv)
        } else {
            writableDatabase.update("accounts", cv, "id = ?", arrayOf(account.id.toString()))
            account.id
        }
    }

    fun adjustAccountBalance(accountId: Long, delta: Double) {
        writableDatabase.execSQL(
            "UPDATE accounts SET balance = balance + ? WHERE id = ?",
            arrayOf<Any>(delta, accountId)
        )
    }

    fun setAccountBalance(accountId: Long, newBalance: Double) {
        writableDatabase.execSQL(
            "UPDATE accounts SET balance = ? WHERE id = ?",
            arrayOf<Any>(newBalance, accountId)
        )
    }

    fun deleteAccount(accountId: Long) {
        writableDatabase.delete("accounts", "id = ?", arrayOf(accountId.toString()))
    }

    // --- CATEGORIES ---
    fun getAllCategories(): List<Category> {
        val list = mutableListOf<Category>()
        readableDatabase.rawQuery("SELECT * FROM categories ORDER BY type, is_default DESC, name", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Category(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        type = CategoryType.valueOf(c.getString(c.getColumnIndexOrThrow("type"))),
                        iconKey = c.getString(c.getColumnIndexOrThrow("icon_key")),
                        colorHex = c.getLong(c.getColumnIndexOrThrow("color_hex")),
                        isDefault = c.getInt(c.getColumnIndexOrThrow("is_default")) == 1
                    )
                )
            }
        }
        return list
    }

    fun upsertCategory(category: Category): Long {
        val db = writableDatabase
        if (category.isDefault) {
            db.execSQL("UPDATE categories SET is_default = 0 WHERE type = ?", arrayOf(category.type.name))
        }
        val cv = ContentValues().apply {
            put("name", category.name)
            put("type", category.type.name)
            put("icon_key", category.iconKey)
            put("color_hex", category.colorHex)
            put("is_default", if (category.isDefault) 1 else 0)
        }
        return if (category.id == 0L) {
            db.insert("categories", null, cv)
        } else {
            db.update("categories", cv, "id = ?", arrayOf(category.id.toString()))
            category.id
        }
    }

    fun setDefaultCategory(categoryId: Long, type: CategoryType) {
        val db = writableDatabase
        db.execSQL("UPDATE categories SET is_default = 0 WHERE type = ?", arrayOf(type.name))
        db.execSQL("UPDATE categories SET is_default = 1 WHERE id = ?", arrayOf(categoryId))
    }

    fun deleteCategory(categoryId: Long) {
        val db = writableDatabase
        val all = getAllCategories()
        val target = all.firstOrNull { it.id == categoryId } ?: return
        val replacement = all.firstOrNull { it.type == target.type && it.id != categoryId && it.isDefault }
            ?: all.firstOrNull { it.type == target.type && it.id != categoryId }
        if (replacement != null) {
            db.execSQL("UPDATE transactions SET category_id = ? WHERE category_id = ?", arrayOf<Any>(replacement.id, categoryId))
            db.execSQL("UPDATE scheduled_transactions SET category_id = ? WHERE category_id = ?", arrayOf<Any>(replacement.id, categoryId))
            db.execSQL("UPDATE merchant_categories SET category_id = ? WHERE category_id = ?", arrayOf<Any>(replacement.id, categoryId))
            if (target.isDefault) {
                db.execSQL("UPDATE categories SET is_default = 1 WHERE id = ?", arrayOf<Any>(replacement.id))
            }
        }
        db.delete("categories", "id = ?", arrayOf(categoryId.toString()))
    }

    // --- TRANSACTIONS ---
    fun getAllTransactions(): List<Transaction> {
        val list = mutableListOf<Transaction>()
        readableDatabase.rawQuery("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC", null).use { c ->
            while (c.moveToNext()) {
                val catIdx = c.getColumnIndexOrThrow("category_id")
                val toAccIdx = c.getColumnIndexOrThrow("to_account_id")
                val hashIdx = c.getColumnIndexOrThrow("source_sms_hash")
                val commentIdx = c.getColumnIndex("comment")
                list.add(
                    Transaction(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        type = TransactionType.valueOf(c.getString(c.getColumnIndexOrThrow("type"))),
                        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        note = c.getString(c.getColumnIndexOrThrow("note")),
                        comment = if (commentIdx >= 0 && !c.isNull(commentIdx)) c.getString(commentIdx) else "",
                        categoryId = if (c.isNull(catIdx)) null else c.getLong(catIdx),
                        accountId = c.getLong(c.getColumnIndexOrThrow("account_id")),
                        toAccountId = if (c.isNull(toAccIdx)) null else c.getLong(toAccIdx),
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
                        sourceSmsHash = if (c.isNull(hashIdx)) null else c.getString(hashIdx),
                        isFromSms = c.getInt(c.getColumnIndexOrThrow("is_from_sms")) == 1,
                        isFromScheduled = c.getInt(c.getColumnIndexOrThrow("is_from_scheduled")) == 1
                    )
                )
            }
        }
        return list
    }

    fun hasSmsHash(hash: String): Boolean {
        readableDatabase.rawQuery(
            """
            SELECT 1 FROM transactions WHERE source_sms_hash = ?
            UNION
            SELECT 1 FROM resolved_sms_hashes WHERE sms_hash = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(hash, hash)
        ).use { c ->
            return c.moveToFirst()
        }
    }

    fun markSmsHashResolved(hash: String?) {
        if (hash.isNullOrBlank()) return
        val cv = ContentValues().apply { put("sms_hash", hash) }
        writableDatabase.insertWithOnConflict("resolved_sms_hashes", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun unmarkSmsHashResolved(hash: String?) {
        if (hash.isNullOrBlank()) return
        writableDatabase.delete("resolved_sms_hashes", "sms_hash = ?", arrayOf(hash))
    }

    fun hasSimilarTransaction(
        type: TransactionType,
        amount: Double,
        accountId: Long,
        title: String,
        timestamp: Long,
        windowMillis: Long = 5 * 60_000L
    ): Boolean {
        val minTs = timestamp - windowMillis
        val maxTs = timestamp + windowMillis
        readableDatabase.rawQuery(
            """
            SELECT 1 FROM transactions
            WHERE type = ? AND ABS(amount - ?) < 0.01 AND account_id = ?
              AND LOWER(TRIM(title)) = LOWER(TRIM(?))
              AND timestamp BETWEEN ? AND ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(type.name, amount.toString(), accountId.toString(), title, minTs.toString(), maxTs.toString())
        ).use { c ->
            return c.moveToFirst()
        }
    }

    fun insertTransaction(tx: Transaction): Long {
        val cv = ContentValues().apply {
            put("type", tx.type.name)
            put("amount", tx.amount)
            put("title", tx.title)
            put("note", tx.note)
            put("comment", tx.comment)
            if (tx.categoryId != null) put("category_id", tx.categoryId) else putNull("category_id")
            put("account_id", tx.accountId)
            if (tx.toAccountId != null) put("to_account_id", tx.toAccountId) else putNull("to_account_id")
            put("timestamp", tx.timestamp)
            if (tx.sourceSmsHash != null) put("source_sms_hash", tx.sourceSmsHash) else putNull("source_sms_hash")
            put("is_from_sms", if (tx.isFromSms) 1 else 0)
            put("is_from_scheduled", if (tx.isFromScheduled) 1 else 0)
        }
        return writableDatabase.insertWithOnConflict("transactions", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun updateTransaction(tx: Transaction) {
        val cv = ContentValues().apply {
            put("type", tx.type.name)
            put("amount", tx.amount)
            put("title", tx.title)
            put("note", tx.note)
            put("comment", tx.comment)
            if (tx.categoryId != null) put("category_id", tx.categoryId) else putNull("category_id")
            put("account_id", tx.accountId)
            if (tx.toAccountId != null) put("to_account_id", tx.toAccountId) else putNull("to_account_id")
            put("timestamp", tx.timestamp)
            if (tx.sourceSmsHash != null) put("source_sms_hash", tx.sourceSmsHash) else putNull("source_sms_hash")
            put("is_from_sms", if (tx.isFromSms) 1 else 0)
            put("is_from_scheduled", if (tx.isFromScheduled) 1 else 0)
        }
        writableDatabase.update("transactions", cv, "id = ?", arrayOf(tx.id.toString()))
    }

    fun deleteTransaction(id: Long) {
        writableDatabase.delete("transactions", "id = ?", arrayOf(id.toString()))
    }

    // --- DEBTS ---
    fun getAllDebts(): List<Debt> {
        val list = mutableListOf<Debt>()
        readableDatabase.rawQuery("SELECT * FROM debts ORDER BY is_settled ASC, due_date_millis ASC, id DESC", null).use { c ->
            while (c.moveToNext()) {
                val accIdx = c.getColumnIndexOrThrow("account_id")
                val dueIdx = c.getColumnIndexOrThrow("due_date_millis")
                val settledAtIdx = c.getColumnIndexOrThrow("settled_at")
                list.add(
                    Debt(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        personName = c.getString(c.getColumnIndexOrThrow("person_name")),
                        type = DebtType.valueOf(c.getString(c.getColumnIndexOrThrow("type"))),
                        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
                        note = c.getString(c.getColumnIndexOrThrow("note")),
                        accountId = if (c.isNull(accIdx)) null else c.getLong(accIdx),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
                        dueDateMillis = if (c.isNull(dueIdx)) null else c.getLong(dueIdx),
                        reminderEnabled = c.getInt(c.getColumnIndexOrThrow("reminder_enabled")) == 1,
                        isSettled = c.getInt(c.getColumnIndexOrThrow("is_settled")) == 1,
                        settledAt = if (c.isNull(settledAtIdx)) null else c.getLong(settledAtIdx)
                    )
                )
            }
        }
        return list
    }

    fun upsertDebt(debt: Debt): Long {
        val cv = ContentValues().apply {
            put("person_name", debt.personName)
            put("type", debt.type.name)
            put("amount", debt.amount)
            put("note", debt.note)
            if (debt.accountId != null) put("account_id", debt.accountId) else putNull("account_id")
            put("created_at", debt.createdAt)
            if (debt.dueDateMillis != null) put("due_date_millis", debt.dueDateMillis) else putNull("due_date_millis")
            put("reminder_enabled", if (debt.reminderEnabled) 1 else 0)
            put("is_settled", if (debt.isSettled) 1 else 0)
            if (debt.settledAt != null) put("settled_at", debt.settledAt) else putNull("settled_at")
        }
        return if (debt.id == 0L) {
            writableDatabase.insert("debts", null, cv)
        } else {
            writableDatabase.update("debts", cv, "id = ?", arrayOf(debt.id.toString()))
            debt.id
        }
    }

    fun deleteDebt(id: Long) {
        writableDatabase.delete("debts", "id = ?", arrayOf(id.toString()))
    }

    // --- SCHEDULED TRANSACTIONS ---
    fun getAllScheduledTransactions(): List<ScheduledTransaction> {
        val list = mutableListOf<ScheduledTransaction>()
        readableDatabase.rawQuery("SELECT * FROM scheduled_transactions ORDER BY is_active DESC, next_due_millis ASC", null).use { c ->
            while (c.moveToNext()) {
                val catIdx = c.getColumnIndexOrThrow("category_id")
                val toAccIdx = c.getColumnIndexOrThrow("to_account_id")
                list.add(
                    ScheduledTransaction(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        type = TransactionType.valueOf(c.getString(c.getColumnIndexOrThrow("type"))),
                        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
                        categoryId = if (c.isNull(catIdx)) null else c.getLong(catIdx),
                        accountId = c.getLong(c.getColumnIndexOrThrow("account_id")),
                        toAccountId = if (c.isNull(toAccIdx)) null else c.getLong(toAccIdx),
                        frequency = RecurrenceFrequency.valueOf(c.getString(c.getColumnIndexOrThrow("frequency"))),
                        nextDueMillis = c.getLong(c.getColumnIndexOrThrow("next_due_millis")),
                        autoRecord = c.getInt(c.getColumnIndexOrThrow("auto_record")) == 1,
                        isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) == 1,
                        note = c.getString(c.getColumnIndexOrThrow("note"))
                    )
                )
            }
        }
        return list
    }

    fun upsertScheduled(item: ScheduledTransaction): Long {
        val cv = ContentValues().apply {
            put("title", item.title)
            put("type", item.type.name)
            put("amount", item.amount)
            if (item.categoryId != null) put("category_id", item.categoryId) else putNull("category_id")
            put("account_id", item.accountId)
            if (item.toAccountId != null) put("to_account_id", item.toAccountId) else putNull("to_account_id")
            put("frequency", item.frequency.name)
            put("next_due_millis", item.nextDueMillis)
            put("auto_record", if (item.autoRecord) 1 else 0)
            put("is_active", if (item.isActive) 1 else 0)
            put("note", item.note)
        }
        return if (item.id == 0L) {
            writableDatabase.insert("scheduled_transactions", null, cv)
        } else {
            writableDatabase.update("scheduled_transactions", cv, "id = ?", arrayOf(item.id.toString()))
            item.id
        }
    }

    fun deleteScheduled(id: Long) {
        writableDatabase.delete("scheduled_transactions", "id = ?", arrayOf(id.toString()))
    }

    // --- SETTINGS ---
    fun getSetting(key: String, default: String): String {
        readableDatabase.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else default
        }
    }

    fun putSetting(key: String, value: String) {
        putSettingRaw(writableDatabase, key, value)
    }

    // --- LEARNED MERCHANT -> CATEGORY MEMORY ---
    fun upsertMerchantCategory(merchantKey: String, txType: TransactionType, categoryId: Long) {
        val cv = ContentValues().apply {
            put("merchant_key", merchantKey)
            put("tx_type", txType.name)
            put("category_id", categoryId)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("merchant_categories", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllMerchantCategories(): Map<Pair<String, TransactionType>, Long> {
        val map = mutableMapOf<Pair<String, TransactionType>, Long>()
        readableDatabase.rawQuery(
            "SELECT merchant_key, tx_type, category_id FROM merchant_categories ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0)
                val type = runCatching { TransactionType.valueOf(c.getString(1)) }.getOrNull() ?: continue
                map[key to type] = c.getLong(2)
            }
        }
        return map
    }

    // --- DISMISSED DUPLICATE PAIRS ---
    fun getDismissedDuplicatePairs(): Set<String> {
        val set = mutableSetOf<String>()
        readableDatabase.rawQuery("SELECT pair_key FROM dismissed_duplicates", null).use { c ->
            while (c.moveToNext()) set.add(c.getString(0))
        }
        return set
    }

    fun dismissDuplicatePair(idA: Long, idB: Long) {
        val key = "${minOf(idA, idB)}_${maxOf(idA, idB)}"
        val cv = ContentValues().apply { put("pair_key", key) }
        writableDatabase.insertWithOnConflict("dismissed_duplicates", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun clearAllTransactions(resetAccountBalances: Boolean = false) {
        writableDatabase.delete("transactions", null, null)
        writableDatabase.delete("dismissed_duplicates", null, null)
        writableDatabase.delete("resolved_sms_hashes", null, null)
        if (resetAccountBalances) {
            writableDatabase.delete("accounts", null, null)
            writableDatabase.delete("debts", null, null)
            writableDatabase.delete("scheduled_transactions", null, null)
        } else {
            writableDatabase.execSQL("UPDATE accounts SET balance = 0.0")
        }
    }
}
