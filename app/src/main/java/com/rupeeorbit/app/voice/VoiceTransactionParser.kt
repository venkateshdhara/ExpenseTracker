package com.rupeeorbit.app.voice

import com.rupeeorbit.app.model.*

data class VoiceParsedTransaction(
    val type: TransactionType,
    val amount: Double?,
    val title: String,
    val note: String,
    val categoryId: Long?,
    val accountId: Long?,
    val toAccountId: Long? = null,
    val timestamp: Long? = null,
    val comment: String = "",
    val sourceLabel: String? = null
)

object VoiceTransactionParser {

    private val numberRegex = Regex("""(?i)(?:₹|rs\.?|inr|rupees?)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(k|thousand|lakh|lakhs)?""")

    private val incomeHints = listOf(
        "received", "got", "earned", "credited", "salary", "refund", "cashback",
        "income", "dividend", "sold", "bonus", "return"
    )
    private val transferHints = listOf(
        "transfer", "transferred", "moved", "top up", "topup", "self transfer"
    )

    fun parse(
        spokenText: String,
        accounts: List<Account>,
        categories: List<Category>
    ): VoiceParsedTransaction {
        val clean = spokenText.trim()
        val lower = clean.lowercase()

        // 1. Detect transaction type
        val type = when {
            transferHints.any { lower.contains(it) } -> TransactionType.TRANSFER
            incomeHints.any { lower.contains(it) } -> TransactionType.INCOME
            else -> TransactionType.EXPENSE
        }

        // 2. Extract amount (supports "30", "450", "1,250", "2.5k", "5 thousand", "1 lakh")
        var amount: Double? = null
        val match = numberRegex.find(clean)
        if (match != null) {
            val base = match.groupValues[1].replace(",", "").toDoubleOrNull()
            val unit = match.groupValues[2].lowercase()
            if (base != null && base > 0.0) {
                amount = when (unit) {
                    "k", "thousand" -> base * 1000.0
                    "lakh", "lakhs" -> base * 100000.0
                    else -> base
                }
            }
        }
        if (amount == null) {
            amount = parseSpokenNumberFallback(lower)
        }

        // 3. Score-based Account matching (e.g., "credit card ICICI Coral" -> ICICI Coral Card!)
        val scoredAccounts = accounts.map { acc ->
            var score = 0
            val accLower = acc.name.lowercase()
            if (lower.contains(accLower)) score += 10
            accLower.split(" ").filter { it.length >= 3 }.forEach { token ->
                if (lower.contains(token)) score += 4
            }
            if (acc.lastFourDigits.isNotBlank() && lower.contains(acc.lastFourDigits)) score += 10
            if (acc.type == AccountType.CREDIT_CARD && (lower.contains("credit card") || lower.contains("card"))) score += 3
            if (acc.type == AccountType.WALLET && (lower.contains("wallet") || lower.contains("paytm") || lower.contains("phonepe"))) score += 3
            if (acc.type == AccountType.CASH && lower.contains("cash")) score += 5
            if (acc.type == AccountType.BANK && lower.contains("bank")) score += 2
            acc to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }

        val accountId = scoredAccounts.firstOrNull()?.first?.id ?: accounts.firstOrNull()?.id
        val toAccountId = if (type == TransactionType.TRANSFER) {
            scoredAccounts.getOrNull(1)?.first?.id ?: accounts.firstOrNull { it.id != accountId }?.id
        } else null

        // 4. Match category (always falls back to Default Category!)
        val categoryId = if (type == TransactionType.TRANSFER) {
            null
        } else {
            val targetCatType = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            val pool = categories.filter { it.type == targetCatType }
            matchCategory(lower, pool, targetCatType)
        }

        // 5. Build clean readable title
        val matchedAccountName = accounts.firstOrNull { it.id == accountId }?.name.orEmpty()
        val matchedCategoryName = categories.firstOrNull { it.id == categoryId }?.name
        val title = buildTitle(clean, matchedAccountName, matchedCategoryName, type)

        return VoiceParsedTransaction(
            type = type,
            amount = amount,
            title = title,
            note = "Voice: \"$clean\"",
            categoryId = categoryId,
            accountId = accountId,
            toAccountId = toAccountId
        )
    }

    private fun matchCategory(lower: String, pool: List<Category>, type: CategoryType): Long? {
        if (pool.isEmpty()) return null
        // Direct category name or word match first
        pool.firstOrNull { cat ->
            lower.contains(cat.name.lowercase()) ||
                cat.name.lowercase().split("&", " ").filter { it.length >= 4 }.any { lower.contains(it) }
        }?.let { return it.id }

        val keywords: List<Pair<String, List<String>>> = if (type == CategoryType.EXPENSE) {
            listOf(
                "Food & Dining" to listOf("food", "lunch", "dinner", "breakfast", "coffee", "tea", "biryani", "swiggy", "zomato", "pizza", "snack", "hotel", "restaurant", "cafe", "dining"),
                "Groceries" to listOf("grocery", "groceries", "vegetables", "fruits", "milk", "dmart", "bigbasket", "blinkit", "zepto", "supermarket"),
                "Travelling" to listOf("uber", "ola", "auto", "cab", "bus", "train", "flight", "petrol", "diesel", "fuel", "metro", "travel", "trip", "ticket"),
                "Entertainment" to listOf("movie", "cinema", "netflix", "spotify", "prime", "concert", "game", "pvr"),
                "Medical" to listOf("medicine", "pharmacy", "doctor", "hospital", "tablet", "clinic", "health", "apollo"),
                "Personal Care" to listOf("haircut", "salon", "spa", "grooming", "skincare", "cosmetics"),
                "Education" to listOf("course", "book", "books", "school", "college", "tuition", "fee", "exam"),
                "Bills & Utilities" to listOf("electricity", "power", "water", "gas", "bill", "wifi", "broadband", "internet"),
                "Investments" to listOf("sip", "stock", "stocks", "mutual", "gold", "invest", "zerodha", "groww"),
                "Rent" to listOf("rent", "pg", "hostel", "house rent"),
                "Taxes" to listOf("tax", "gst", "challan"),
                "Insurance" to listOf("insurance", "lic", "premium", "policy"),
                "Gift & Donation" to listOf("gift", "donation", "charity", "temple", "birthday"),
                "Wellness" to listOf("gym", "yoga", "fitness", "workout", "cult"),
                "Loans" to listOf("emi", "loan", "installment"),
                "Mobile Recharge" to listOf("recharge", "jio", "airtel", "mobile", "dth"),
                "Apparel" to listOf("shirt", "shoes", "clothes", "dress", "jeans", "myntra", "jacket"),
                "Baby Care" to listOf("baby", "diaper", "firstcry", "pampers"),
                "Shopping" to listOf("amazon", "flipkart", "shopping", "mall", "bought", "order")
            )
        } else {
            listOf(
                "Salary" to listOf("salary", "payroll", "paycheck", "stipend"),
                "Coupons" to listOf("coupon", "cashback", "reward", "voucher", "bonus"),
                "Sold Items" to listOf("sold", "olx", "resale", "sell"),
                "Returns" to listOf("refund", "return", "returned", "repaid"),
                "Investments" to listOf("dividend", "interest", "profit", "stock", "mutual")
            )
        }

        for ((catName, words) in keywords) {
            if (words.any { lower.contains(it) }) {
                pool.firstOrNull { it.name.equals(catName, ignoreCase = true) }?.let { return it.id }
            }
        }
        return pool.firstOrNull { it.isDefault }?.id ?: pool.first().id
    }

    private fun buildTitle(raw: String, accountName: String, categoryName: String?, type: TransactionType): String {
        var cleaned = raw
        accountName.split(" ").filter { it.length >= 3 }.forEach { w ->
            cleaned = cleaned.replace(Regex("(?i)\\b${Regex.escape(w)}\\b"), " ")
        }
        cleaned = cleaned
            .replace(Regex("""(?i)\b(i|spent|paid|received|got|add|record|transaction|expense|income|category|credit|card|account|bank|wallet|rupees|rs\.?|inr|for|on|from|to|via|using|in|by|of|a|an|the)\b"""), " ")
            .replace(Regex("""[₹0-9,]+(\.[0-9]+)?\s*(k|thousand|lakh|lakhs)?""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return if (cleaned.length >= 2) {
            cleaned.split(" ").take(4).joinToString(" ") { w ->
                w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        } else {
            categoryName ?: type.label
        }
    }

    private fun parseSpokenNumberFallback(lower: String): Double? {
        val map = mapOf(
            "thirty" to 30.0, "fifty" to 50.0, "hundred" to 100.0, "two hundred" to 200.0,
            "three hundred" to 300.0, "four hundred" to 400.0, "five hundred" to 500.0,
            "thousand" to 1000.0, "two thousand" to 2000.0, "five thousand" to 5000.0
        )
        return map.entries.firstOrNull { lower.contains(it.key) }?.value
    }
}
