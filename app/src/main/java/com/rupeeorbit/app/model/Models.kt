package com.rupeeorbit.app.model

enum class AccountType(val label: String) {
    BANK("Bank Accounts"),
    CREDIT_CARD("Credit Cards"),
    LOAN("Loan Accounts"),
    WALLET("Wallets"),
    CASH("Cash")
}

data class Account(
    val id: Long = 0L,
    val name: String,
    val type: AccountType,
    val balance: Double, // For CREDIT_CARD, represents current outstanding due amount
    val lastFourDigits: String = "",
    val creditLimit: Double = 0.0,
    val billingDay: Int = 15, // Statement Generation Day (1-31) for Credit Cards; EMI Day for Loans
    val dueDay: Int = 5, // Payment Due Day (1-31) for Credit Cards
    val accentHex: Long = 0xFF10D98EL,
    val createdAt: Long = System.currentTimeMillis()
)

enum class CategoryType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income")
}

data class Category(
    val id: Long = 0L,
    val name: String,
    val type: CategoryType,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean = false
)

enum class TransactionType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFER("Transfer")
}

data class Transaction(
    val id: Long = 0L,
    val type: TransactionType,
    val amount: Double,
    val title: String,
    val note: String = "",
    val comment: String = "",
    val categoryId: Long? = null,
    val accountId: Long,
    val toAccountId: Long? = null, // Used for TRANSFER (From accountId -> To toAccountId)
    val timestamp: Long = System.currentTimeMillis(),
    val sourceSmsHash: String? = null,
    val isFromSms: Boolean = false,
    val isFromScheduled: Boolean = false
)

/** Transfers that the user explicitly tagged with a category (e.g. Loans EMI) count toward Expenses, Budgets & Spending Analysis. */
val Transaction.countsAsExpense: Boolean
    get() = type == TransactionType.EXPENSE || (type == TransactionType.TRANSFER && categoryId != null)

enum class DebtType(val label: String) {
    LENT("Lent"),
    BORROWED("Borrowed")
}

data class Debt(
    val id: Long = 0L,
    val personName: String,
    val type: DebtType,
    val amount: Double,
    val note: String = "",
    val accountId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val dueDateMillis: Long? = null,
    val reminderEnabled: Boolean = true,
    val isSettled: Boolean = false,
    val settledAt: Long? = null
)

enum class RecurrenceFrequency(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

data class ScheduledTransaction(
    val id: Long = 0L,
    val title: String,
    val type: TransactionType,
    val amount: Double,
    val categoryId: Long?,
    val accountId: Long,
    val toAccountId: Long? = null,
    val frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    val nextDueMillis: Long,
    val autoRecord: Boolean = true,
    val isActive: Boolean = true,
    val note: String = ""
)

enum class AnalyticsPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

object DefaultSeeds {
    val expenseCategories: List<Category> = listOf(
        Category(name = "Food & Dining", type = CategoryType.EXPENSE, iconKey = "restaurant", colorHex = 0xFFFF6B6BL, isDefault = true),
        Category(name = "Shopping", type = CategoryType.EXPENSE, iconKey = "shopping_bag", colorHex = 0xFFA855F7L),
        Category(name = "Travelling", type = CategoryType.EXPENSE, iconKey = "flight", colorHex = 0xFF38BDF8L),
        Category(name = "Entertainment", type = CategoryType.EXPENSE, iconKey = "movie", colorHex = 0xFFEC4899L),
        Category(name = "Medical", type = CategoryType.EXPENSE, iconKey = "medical", colorHex = 0xFFEF4444L),
        Category(name = "Personal Care", type = CategoryType.EXPENSE, iconKey = "spa", colorHex = 0xFFF472B6L),
        Category(name = "Education", type = CategoryType.EXPENSE, iconKey = "school", colorHex = 0xFF6366F1L),
        Category(name = "Bills & Utilities", type = CategoryType.EXPENSE, iconKey = "bolt", colorHex = 0xFFF59E0BL),
        Category(name = "Investments", type = CategoryType.EXPENSE, iconKey = "trending_up", colorHex = 0xFF10B981L),
        Category(name = "Rent", type = CategoryType.EXPENSE, iconKey = "home", colorHex = 0xFF14B8A6L),
        Category(name = "Taxes", type = CategoryType.EXPENSE, iconKey = "receipt", colorHex = 0xFF64748BL),
        Category(name = "Insurance", type = CategoryType.EXPENSE, iconKey = "shield", colorHex = 0xFF0EA5E9L),
        Category(name = "Gift & Donation", type = CategoryType.EXPENSE, iconKey = "gift", colorHex = 0xFFFB7185L),
        Category(name = "Wellness", type = CategoryType.EXPENSE, iconKey = "fitness", colorHex = 0xFF22C55EL),
        Category(name = "Loans", type = CategoryType.EXPENSE, iconKey = "bank", colorHex = 0xFFEAB308L),
        Category(name = "Groceries", type = CategoryType.EXPENSE, iconKey = "grocery", colorHex = 0xFF84CC16L),
        Category(name = "Mobile Recharge", type = CategoryType.EXPENSE, iconKey = "phone", colorHex = 0xFF06B6D4L),
        Category(name = "Apparel", type = CategoryType.EXPENSE, iconKey = "apparel", colorHex = 0xFF8B5CF6L),
        Category(name = "Baby Care", type = CategoryType.EXPENSE, iconKey = "child", colorHex = 0xFFF97316L),
        Category(name = "Repair & Maintenance", type = CategoryType.EXPENSE, iconKey = "build", colorHex = 0xFFEA580CL),
        Category(name = "Utilities", type = CategoryType.EXPENSE, iconKey = "utilities", colorHex = 0xFF0284C7L),
        Category(name = "Others", type = CategoryType.EXPENSE, iconKey = "more_horiz", colorHex = 0xFF64748BL)
    )

    val incomeCategories: List<Category> = listOf(
        Category(name = "Others", type = CategoryType.INCOME, iconKey = "category", colorHex = 0xFF38BDF8L, isDefault = true),
        Category(name = "Salary", type = CategoryType.INCOME, iconKey = "work", colorHex = 0xFF10D98EL),
        Category(name = "Coupons", type = CategoryType.INCOME, iconKey = "coupon", colorHex = 0xFFF59E0BL),
        Category(name = "Sold Items", type = CategoryType.INCOME, iconKey = "sell", colorHex = 0xFFA855F7L),
        Category(name = "Returns", type = CategoryType.INCOME, iconKey = "return_money", colorHex = 0xFF14B8A6L),
        Category(name = "Investments", type = CategoryType.INCOME, iconKey = "trending_up", colorHex = 0xFF22C55EL)
    )
}
