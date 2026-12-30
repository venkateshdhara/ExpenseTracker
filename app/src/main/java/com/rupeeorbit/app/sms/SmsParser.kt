package com.rupeeorbit.app.sms

import com.rupeeorbit.app.model.AccountType
import com.rupeeorbit.app.model.Category
import com.rupeeorbit.app.model.CategoryType
import com.rupeeorbit.app.model.TransactionType
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

data class ParsedSmsTransaction(
    val type: TransactionType,
    val amount: Double,
    val merchant: String,
    val accountLastFour: String?,
    val inferredAccountType: AccountType,
    val bankHint: String?,
    val availableBalance: Double?,
    val parsedTimestampMillis: Long?,
    val referenceNumber: String?,
    val smsHash: String,
    val rawBody: String
)

object SmsParser {
    private val amountRegex = Regex(
        """(?i)(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val altAmountRegex = Regex(
        """(?i)(?:debited|credited|spent|paid|received)\s+(?:by|for|with|of)?\s*(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val debitKeywords = listOf(
        "debited", "spent", "paid", "withdrawn", "purchase", "purchased",
        "deducted", "charged", "txn of", "transferred to"
    )
    private val creditKeywords = listOf(
        "credited", "received", "deposited", "refunded", "reversed", "salary credited"
    )
    private val wordBoundaryDrRegex = Regex("""(?i)\bdr\.?\s*(?:rs\.?|inr|₹|[0-9])""")
    private val wordBoundaryCrRegex = Regex("""(?i)\bcr\.?\s*(?:rs\.?|inr|₹|[0-9])""")
    private val moneySentRegex = Regex(
        """(?i)(?:(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+(?:is\s+|has\s+been\s+)?sent\s+to|\bsent\s+(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+to)"""
    )

    // Strict promotional, telecom recharge, coupon/offer, OTP, failed/pending, & reminder blocklist
    private val ignoreKeywords = listOf(
        // OTP & Security
        "otp", "one time password", "verification code", "do not share",
        // Bill/Statement/Due reminders (not completed payments)
        "minimum due", "min due", "minimum of rs", "minimum of inr", "total amount due",
        "statement generated", "statement is ready", "statement is sent", "statement has been sent",
        "statement sent", "e-statement", "bill is generated", "bill generated",
        "payment due", "due date", "is due on", "is due by", "reminder",
        "will be debited", "will be auto-debited", "scheduled to be debited", "upcoming emi",
        "mandate created", "mandate registered", "mandate modified", "autopay setup", "autopay set up",
        "has requested", "payment request", "collect request", "request for rs",
        // Failed / Declined / Reversed attempts
        "declined", "failed", "unsuccessful", "could not be processed",
        "insufficient balance", "insufficient funds",
        // Telecom / Recharge / Data plan spam
        "plan expired", "plan expiring", "plan expires", "pack expired", "pack expires",
        "recharge now", "recharge today", "recharge with", "recharge your", "validity expired",
        "gb/day", "mb/day", "unlimited calls", "daily data", "data quota", "data pack",
        // Offers / Cashback promos / Coupons / Marketing
        "use code", "promo code", "coupon code", "get upto", "get up to", "win upto", "win up to",
        "assured cashback", "cashback upto", "cashback up to", "% cashback", "% off",
        "flat rs", "flat inr", "flat ₹", "offer valid", "limited period", "exclusive offer",
        "special offer", "hurry", "click here", "tap here", "shop now", "order now",
        "book now", "avail now", "claim now", "unlock now", "upgrade now", "activate now",
        "subscribe now", "renew now", "download app", "install now",
        // Loan / Card / KYC sales spam
        "pre-approved", "pre approved", "apply now", "instant loan", "loan upto", "loan up to",
        "credit limit increase", "lifetime free", "emi starting", "you are eligible",
        "eligible for", "kyc pending", "update kyc", "complete kyc", "congratulations"
    )

    // Past-tense completed transaction verb proof (prevents informational statements, alerts, promos, & future-tense notices from EVER slipping through)
    private val completedTxnVerbRegex = Regex(
        """(?i)\b(?:is|has\s+been|was|have)?\s*(?:debited|credited|withdrawn|deducted|charged|refunded|reversed|deposited)\b|\bspent\s+(?:at|on)\b|\bpaid\s+(?:to|at|for|via|rs\.?|inr|₹)\b|\breceived\s+(?:emi|rs\.?|inr|₹|payment\s+of|from)\b|\btransferred\s+(?:rs\.?|inr|₹|to|from)\b|\btxn\s+of\b"""
    )

    // Informational statement/bill-summary structural detector (catches ANY bank's statement/bill-due notice regardless of wording)
    private val statementSummaryRegex = Regex(
        """(?i)\b(?:e-?statement|statement|bill)\b.{0,80}\b(?:sent\s+to|generated|ready|due\s+(?:by|on|date)|minimum\s+(?:of|due|amt)|total\s+(?:of|amount)\s*(?:rs\.?|inr|₹|due))"""
    )

    // Matches ALL Indian bank/card account masks:
    // "Account XX012", "Acct XX012", "Acc XX012", "a/c X2618", "Credit Card XX2008",
    // "credit card (4471)", "Prepaid Card 2524", "loan account no XXXX87"
    private val accountMaskRegex = Regex(
        """(?i)(?:savings\s+account|loan\s+account(?:\s+no\.?)?|account|acct|acc|a/c|credit\s+card|debit\s+card|prepaid\s+card|card)\s*(?:no\.?)?\s*[:\-]?\s*(?:ending(?:\s+with)?\s+)?(?:\(([0-9]{3,4})\)|[xX\*]+([0-9]{2,4})|([0-9]{4}))\b"""
    )
    private val fallbackMaskRegex = Regex(
        """(?i)\b[xX\*]{1,4}([0-9]{3,4})\b"""
    )
    private val avlBalRegex = Regex(
        """(?i)(?:avl\.?\s*bal|avail\.?\s*bal|available\s+balance|bal(?:ance)?)\s*(?:is|:)?\s*(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    // Real Indian Bank merchant extraction patterns (priority order!)
    // 1. "ICICI Bank Acct XX012 debited for Rs 100.00 on 05-Dec-26; DOMALA SAIKIRAN credited."
    private val semicolonCreditedRegex = Regex(
        """(?i);\s*([A-Za-z0-9&._\- ]{2,40}?)\s+credited\b"""
    )
    // 2. "for payment to VANKUDOTHU SHAN from UPI App"
    private val paymentToRegex = Regex(
        """(?i)(?:for\s+payment\s+to|paid\s+to|transferred\s+to|via\s+upi\s+to)\s+([A-Za-z0-9&._\- ]{2,40}?)(?=\s+(?:from|via|on|ref|upi\s+ref|call|to\s+dispute)\b|\.|,|\||$)"""
    )
    // 3. "for UPI-310878183606-Google"
    private val upiDashMerchantRegex = Regex(
        """(?i)for\s+UPI[-/]([0-9]{6,18})[-/]([A-Za-z0-9&._\- ]{2,40}?)(?=\.|,|\||\s+to\s+dispute|\s+call\b|$)"""
    )
    // 4. "spent at MEDPLUS HEALTH SERVICE on RBL Bank..."
    private val spentAtRegex = Regex(
        """(?i)(?:spent|used|debited)\s+at\s+([A-Za-z0-9&._\- ]{2,40}?)(?=\s+(?:on|via|using|from)\b|\.|,|\||$)"""
    )
    // 5. "towards HOME LOAN loan account..."
    private val towardsRegex = Regex(
        """(?i)towards\s+([A-Za-z0-9&._\- ]{2,36}?)(?=\s+(?:loan\s+account|a/c|acct|on|ref)\b|\.|,|\||$)"""
    )
    // 6. "InfoBIL*INFT*FLD9" or "Info: ..."
    private val infoTagRegex = Regex(
        """(?i)\bInfo[:\s]*([A-Za-z0-9*_\-/ ]{3,32}?)(?=\.|,|\s+avl|\s+call|$)"""
    )
    // 7. Generic fallback
    private val genericMerchantRegex = Regex(
        """(?i)(?:at|vpa|merchant)\s+([A-Za-z][A-Za-z0-9@._\-& ]{1,36}?)(?=\s+(?:from|via|on|ref|avl|call|to\s+dispute)\b|\.|,|\||$)"""
    )

    private val upiRefRegex = Regex(
        """(?i)(?:upi\s*ref\.?\s*(?:no\.?)?[:\s\-]*|upi[:\-/])([0-9]{9,18})\b"""
    )
    private val dateTimeRegex1 = Regex(
        """(?i)on\s+([0-9]{1,2}-[A-Za-z]{3}-[0-9]{2,4})\s+at\s+([0-9]{2}:[0-9]{2}:[0-9]{2})"""
    )
    private val dateTimeRegex2 = Regex(
        """(?i)on\s+([0-9]{1,2}[A-Za-z]{3}[0-9]{2,4})\s+([0-9]{2}:[0-9]{2})"""
    )

    fun parse(sender: String, body: String, timestamp: Long = System.currentTimeMillis()): ParsedSmsTransaction? {
        // Strip security/dispute/mandate footer FIRST so numbers like "SMS BLOCK 012 to 9215676766" never corrupt parsing!
        val primaryText = body
            .substringBefore("|")
            .split(Regex("""(?i)\bto\s+dispute\b|\bcall\s+1800|\bif\s+not\s+done\b|\bsms\s+block\b|\bfor\s+disput"""))
            .first()
            .trim()
        val lower = primaryText.lowercase()
        if (ignoreKeywords.any { lower.contains(it) }) return null
        if (statementSummaryRegex.containsMatchIn(primaryText)) return null

        val hasDrToken = wordBoundaryDrRegex.containsMatchIn(primaryText)
        val hasCrToken = wordBoundaryCrRegex.containsMatchIn(primaryText)
        val hasMoneySent = moneySentRegex.containsMatchIn(primaryText)
        val hasDebit = debitKeywords.any { lower.contains(it) } || hasDrToken || hasMoneySent
        val hasCredit = creditKeywords.any { lower.contains(it) } || hasCrToken
        if (!hasDebit && !hasCredit) return null

        // Mandatory Completed-Transaction Verb Gate:
        // Even if an account/card mask is present, the SMS MUST describe a completed financial movement
        // (debited/credited/spent/withdrawn/paid/received/Dr/Cr/money-sent) — never a statement, balance, limit, or reminder!
        val hasCompletedVerb = completedTxnVerbRegex.containsMatchIn(primaryText) || hasDrToken || hasCrToken || hasMoneySent
        if (!hasCompletedVerb) return null

        // Special Indian Bank rule: "we have received EMI INR 3901 towards HOME LOAN" is ALWAYS an EXPENSE!
        val isEmiConfirmation = lower.contains("received emi") || lower.contains("emi inr") || lower.contains("emi rs")
        val type = when {
            isEmiConfirmation -> TransactionType.EXPENSE
            hasCredit && !hasDebit -> TransactionType.INCOME
            hasDebit && !hasCredit -> TransactionType.EXPENSE
            else -> {
                val dIdx = debitKeywords.mapNotNull { k -> lower.indexOf(k).takeIf { it >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                val cIdx = creditKeywords.mapNotNull { k -> lower.indexOf(k).takeIf { it >= 0 } }.minOrNull() ?: Int.MAX_VALUE
                if (cIdx < dIdx) TransactionType.INCOME else TransactionType.EXPENSE
            }
        }

        val amountStr = amountRegex.find(primaryText)?.groupValues?.get(1)
            ?: altAmountRegex.find(primaryText)?.groupValues?.get(1)
            ?: return null
        val amount = amountStr.replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0) return null

        val maskMatch = accountMaskRegex.find(primaryText)
        val lastDigits = maskMatch?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2].ifBlank { m.groupValues[3] } }
        } ?: fallbackMaskRegex.find(primaryText)?.groupValues?.get(1)

        val avlBal = avlBalRegex.find(body)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
        val refNum = upiDashMerchantRegex.find(primaryText)?.groupValues?.get(1)
            ?: upiRefRegex.find(body)?.groupValues?.get(1)

        // Require at least one banking provenance signal (account/card mask, txn ref, or available balance) alongside the completed verb
        val hasBankingContext = !lastDigits.isNullOrBlank() || !refNum.isNullOrBlank() || avlBal != null ||
            lower.contains("a/c") || lower.contains("acct") || lower.contains("account") ||
            lower.contains("card") || lower.contains("upi") || lower.contains("fastag") || lower.contains("neft") || lower.contains("imps")
        if (!hasBankingContext) return null

        val inferredAccountType = when {
            lower.contains("loan account") || lower.contains("home loan") || lower.contains("car loan") || lower.contains("personal loan") || isEmiConfirmation -> AccountType.LOAN
            lower.contains("credit card") || lower.contains("cc ") || lower.contains("card ending") -> AccountType.CREDIT_CARD
            lower.contains("prepaid card") || lower.contains("paytm wallet") || lower.contains("phonepe wallet") || lower.contains("amazon pay") || lower.contains("wallet") -> AccountType.WALLET
            else -> AccountType.BANK
        }

        val parsedTs = dateTimeRegex1.find(primaryText)?.let { m ->
            parseBodyDateTime("${m.groupValues[1]} ${m.groupValues[2]}", listOf("dd-MMM-yy HH:mm:ss", "dd-MMM-yyyy HH:mm:ss"))
        } ?: dateTimeRegex2.find(primaryText)?.let { m ->
            parseBodyDateTime("${m.groupValues[1]} ${m.groupValues[2]}", listOf("ddMMMyy HH:mm", "ddMMMyyyy HH:mm"))
        }

        val bankHint = extractBankHint(sender, primaryText)
        val rawMerchant = semicolonCreditedRegex.find(primaryText)?.groupValues?.get(1)?.trim()
            ?: paymentToRegex.find(primaryText)?.groupValues?.get(1)?.trim()
            ?: upiDashMerchantRegex.find(primaryText)?.groupValues?.get(2)?.trim()
            ?: spentAtRegex.find(primaryText)?.groupValues?.get(1)?.trim()
            ?: towardsRegex.find(primaryText)?.groupValues?.get(1)?.trim()?.let { if (isEmiConfirmation) "$it EMI" else it }
            ?: infoTagRegex.find(primaryText)?.groupValues?.get(1)?.trim()?.let { cleanInfoTag(it) }
            ?: genericMerchantRegex.find(primaryText)?.groupValues?.get(1)?.trim()
                ?.takeIf { !it.equals("dispute", true) && !it.all(Char::isDigit) && it.length >= 2 }

        val merchant = rawMerchant ?: when (type) {
            TransactionType.INCOME -> bankHint?.let { "$it Credit" } ?: "Bank Credit"
            else -> bankHint?.let { "$it Debit" } ?: "Bank Transaction"
        }

        val hashSeed = refNum?.let { "ref|$it|$amount" }
            ?: "${sender.trim().lowercase()}|${primaryText.lowercase()}|${(parsedTs ?: timestamp) / 60_000}"
        val hash = sha256(hashSeed)

        return ParsedSmsTransaction(
            type = type,
            amount = amount,
            merchant = merchant,
            accountLastFour = lastDigits,
            inferredAccountType = inferredAccountType,
            bankHint = bankHint,
            availableBalance = avlBal,
            parsedTimestampMillis = parsedTs,
            referenceNumber = refNum,
            smsHash = hash,
            rawBody = body.trim()
        )
    }

    private fun cleanInfoTag(raw: String): String {
        val upper = raw.uppercase()
        return when {
            upper.contains("BIL") && upper.contains("INFT") -> "BillPay / Card Payment"
            upper.contains("NACH") || upper.contains("ACH") -> "NACH Auto-Debit"
            upper.contains("ATM") || upper.contains("NFS") -> "ATM Cash Withdrawal"
            else -> raw.replace("*", " ").trim()
        }
    }

    private fun parseBodyDateTime(dtStr: String, formats: List<String>): Long? {
        for (pattern in formats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.parse(dtStr)?.time?.let { return it }
            }
        }
        return null
    }

    private fun extractBankHint(sender: String, body: String): String? {
        val combined = "$sender $body".uppercase()
        val banks = listOf(
            "HDFC", "SBI", "ICICI", "AXIS", "KOTAK", "IDFC", "RBL", "UNION BANK",
            "YES BANK", "INDUSIND", "CANARA", "FEDERAL", "BOB", "PNB", "PAYTM", "PHONEPE", "AMAZON PAY"
        )
        return banks.firstOrNull { combined.contains(it) }
    }

    fun inferCategoryId(
        parsed: ParsedSmsTransaction,
        categories: List<Category>
    ): Long? {
        val targetType = if (parsed.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        val pool = categories.filter { it.type == targetType }
        if (pool.isEmpty()) return null

        // Match against merchant + clean primary SMS body (excluding dispute/helpline footers) using WORD BOUNDARIES
        // so substrings like "mart" in "Kanchumarthi", "fee" in "Coffee", "rent" in "Current", or "lab" in "Malabar" NEVER false-match!
        val primaryBody = parsed.rawBody
            .substringBefore("|")
            .split(Regex("""(?i)\bto\s+dispute\b|\bcall\s+1800|\bif\s+not\s+done\b|\bsms\s+block\b|\bfor\s+disput"""))
            .first()
        val text = "${parsed.merchant} $primaryBody".lowercase()

        fun matchesWord(keyword: String): Boolean =
            Regex("""(?<![a-z0-9])${Regex.escape(keyword)}(?![a-z0-9])""").containsMatchIn(text)

        val keywordMap: List<Pair<String, List<String>>> = if (targetType == CategoryType.EXPENSE) {
            listOf(
                "Loans" to listOf("emi", "home loan", "car loan", "personal loan", "loan account", "bajaj finserv", "nach"),
                "Medical" to listOf("apollo", "pharmacy", "medplus", "pharmeasy", "1mg", "hospital", "clinic", "doctor", "diagnostic", "diagnostics", "pathology", "medical", "medicals", "polyclinic"),
                "Travelling" to listOf("uber", "ola", "rapido", "irctc", "indian railways", "indigo", "air india", "makemytrip", "redbus", "metro", "petrol", "fuel", "hpcl", "bpcl", "iocl", "fastag", "toll", "parkplus"),
                "Investments" to listOf("zerodha", "groww", "upstox", "mutual fund", "sip", "nps", "ppf", "kuvera", "coin", "stocks", "demat", "indmoney", "indstocks"),
                "Food & Dining" to listOf("swiggy", "zomato", "dominos", "pizza", "kfc", "mcdonald", "mcdonalds", "starbucks", "cafe", "coffee", "restaurant", "biryani", "hotel", "dining", "burger", "bakery", "tiffin", "tiffins", "food court", "tea point", "mithai", "momo"),
                "Groceries" to listOf("dmart", "bigbasket", "blinkit", "zepto", "instamart", "reliance fresh", "supermarket", "supermart", "grocery", "groceries", "kirana", "more retail", "vegetables", "vegetable", "fruits", "fruit", "milk", "dairy", "eggs", "chicken", "mutton", "fish", "meat", "paneer", "chicken centre", "sids farm"),
                "Entertainment" to listOf("pvr", "inox", "bookmyshow", "book my show", "netflix", "spotify", "prime video", "hotstar", "youtube", "cinema", "movie", "movies"),
                "Personal Care" to listOf("salon", "nykaa", "urban company", "spa", "grooming", "skincare"),
                "Education" to listOf("school", "college", "tuition", "udemy", "coursera", "byjus", "unacademy", "books", "exam fee", "school fee", "tuition fee"),
                "Bills & Utilities" to listOf("electricity", "power bill", "water bill", "piped gas", "indane", "bharatgas", "hp gas", "broadband", "bescom", "tsspdcl", "mseb", "tata power", "adani electricity", "utility", "billdesk", "google play", "google cloud", "autopay"),
                "Rent" to listOf("rent", "house rent", "nobroker", "pg rent", "hostel rent"),
                "Taxes" to listOf("income tax", "gst", "challan", "tin-nsdl"),
                "Insurance" to listOf("lic", "insurance", "policybazaar", "hdfc ergo", "star health", "icici lombard", "acko", "premium"),
                "Gift & Donation" to listOf("gift", "donation", "charity", "ketto", "milaap", "temple", "ttd", "flowers"),
                "Wellness" to listOf("gym", "cult.fit", "cultfit", "yoga", "fitness", "wellness"),
                "Mobile Recharge" to listOf("jio", "airtel", "vodafone", "vi recharge", "vi prepaid", "vi postpaid", "bsnl", "recharge", "dth", "tataplay"),
                "Apparel" to listOf("myntra", "ajio", "zara", "h&m", "uniqlo", "westside", "pantaloons", "trends", "nike", "adidas", "puma", "decathlon", "zudio", "mens wear", "garments", "textiles"),
                "Baby Care" to listOf("firstcry", "baby", "pampers", "huggies", "diaper", "mothercare"),
                "Shopping" to listOf("amazon", "flipkart", "meesho", "tatacliq", "croma", "reliance digital", "mall", "store", "mart", "mr diy", "electricals")
            )
        } else {
            listOf(
                "Salary" to listOf("salary", "payroll", "wages", "stipend"),
                "Coupons" to listOf("cashback", "coupon", "reward", "bonus", "voucher"),
                "Returns" to listOf("refund", "reversal", "reversed", "return", "interest", "sbint"),
                "Investments" to listOf("dividend", "redemption", "zerodha", "groww", "mutual fund"),
                "Sold Items" to listOf("olx", "cashify", "sold", "resale")
            )
        }

        for ((catName, keywords) in keywordMap) {
            if (keywords.any { matchesWord(it) }) {
                pool.firstOrNull { it.name.equals(catName, ignoreCase = true) }?.let { return it.id }
            }
        }

        return pool.firstOrNull { it.isDefault }?.id ?: pool.first().id
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
