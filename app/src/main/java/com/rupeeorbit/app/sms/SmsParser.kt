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

data class ParsedBalanceUpdate(
    val balance: Double,
    val accountLastFour: String?,
    val inferredAccountType: AccountType,
    val bankHint: String?,
    val timestampMillis: Long,
    val updateHash: String,
    val rawBody: String
)

object SmsParser {
    // Universal Indian currency prefix: matches Rs, Rs., Rs:, INR, INR., INR:, ₹ (with lookbehind so words like "years 2026" never false-match)
    private const val CURRENCY_TOKEN = """(?:(?<![a-zA-Z])(?:rs|inr)\.?:?|₹)"""

    private val amountRegex = Regex(
        """(?i)$CURRENCY_TOKEN\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val altAmountRegex = Regex(
        """(?i)(?:debited|credited|spent|paid|received)\s+(?:by|for|with|of)?\s*(?:$CURRENCY_TOKEN)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val debitKeywords = listOf(
        "debited", "spent", "paid", "withdrawn", "purchase", "purchased",
        "deducted", "charged", "txn of", "transferred to"
    )
    private val creditKeywords = listOf(
        "credited", "received", "deposited", "refunded", "reversed", "salary credited"
    )
    private val wordBoundaryDrRegex = Regex("""(?i)\bdr\.?\s*(?:$CURRENCY_TOKEN|[0-9])""")
    private val wordBoundaryCrRegex = Regex("""(?i)\bcr\.?\s*(?:$CURRENCY_TOKEN|[0-9])""")
    // Indian payment-rail structured direction markers (HDFC "/", ICICI "-", Axis space, Kotak "/", SBI)
    // e.g. "NEFT CR:HDFC...", "RTGS CR:SBIN...", "IMPS CR 9876...", "UPI/DR/1234...", "UPI/CR/1234...", "NACH/DR/...", "ACH/DR/..."
    private val railDebitRegex = Regex("""(?i)\b(?:NEFT|RTGS|IMPS|UPI|NACH|ACH|ECS)[\s/\-:]+(?:DR|DEBIT)\b""")
    private val railCreditRegex = Regex("""(?i)\b(?:NEFT|RTGS|IMPS|UPI|NACH|ACH|ECS)[\s/\-:]+(?:CR|CREDIT)\b""")
    private val moneySentRegex = Regex(
        """(?i)(?:$CURRENCY_TOKEN\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+(?:is\s+|has\s+been\s+)?sent\s+to|\bsent\s+$CURRENCY_TOKEN\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+to)"""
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
        """(?i)\b(?:is|has\s+been|was|have)?\s*(?:debited|credited|withdrawn|deducted|charged|refunded|reversed|deposited|cleared|settled)\b|\bspent\s+(?:at|on)\b|\bpaid\s+(?:to|at|for|via|$CURRENCY_TOKEN)\b|\breceived\s+(?:emi|$CURRENCY_TOKEN|payment\s+of|from)\b|\btransferred\s+(?:$CURRENCY_TOKEN|to|from)\b|\btxn\s+of\b"""
    )

    // Informational statement/bill-summary structural detector (catches ANY bank's statement/bill-due notice regardless of wording)
    private val statementSummaryRegex = Regex(
        """(?i)\b(?:e-?statement|statement|bill)\b.{0,80}\b(?:sent\s+to|generated|ready|due\s+(?:by|on|date)|minimum\s+(?:of|due|amt)|total\s+(?:of|amount)\s*(?:$CURRENCY_TOKEN|due))"""
    )

    // Matches ALL Indian bank/card account masks:
    // "Account XX012", "Acct XX012", "Acc XX012", "Savings A/c XX8216", "a/c X2618", "Credit Card XX2008",
    // "credit card (4471)", "Prepaid Card 2524", "loan account no XXXX87"
    private val accountMaskRegex = Regex(
        """(?i)(?:savings\s+(?:account|a/c)|loan\s+account(?:\s+no\.?)?|account|acct|acc|a/c|credit\s+card|debit\s+card|prepaid\s+card|card)\s*(?:no\.?)?\s*[:\-]?\s*(?:ending(?:\s+(?:with|in))?\s+)?(?:\(([0-9]{3,4})\)|[xX\*]+([0-9]{2,4})|([0-9]{4}))\b"""
    )
    private val fallbackMaskRegex = Regex(
        """(?i)\b[xX\*]{1,4}([0-9]{3,4})\b"""
    )
    private val avlBalRegex = Regex(
        """(?i)(?:avl\.?\s*bal|avail\.?\s*bal|available\s+balance|new\s+bal(?:ance)?|closing\s+bal(?:ance)?|updated\s+bal(?:ance)?|bal(?:ance)?)\s*(?:is|:)?\s*$CURRENCY_TOKEN\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    // Balance-only enquiry / RCS Balance Card patterns (e.g. HDFC RCS: "Your account balance for account ending with 1535 is ₹34,038.51")
    private val balanceIgnoreKeywords = listOf(
        "otp", "one time password", "verification code", "do not share",
        "minimum due", "min due", "total amount due", "payment due",
        "minimum balance", "min balance", "monthly average balance", "maintain a balance", "maintain balance",
        "insufficient balance", "insufficient funds", "low balance alert",
        "credit limit", "available limit", "avail limit", "cash limit",
        "pre-approved", "pre approved", "loan upto", "loan up to"
    )
    private val balanceLabelToAmountRegex = Regex(
        """(?i)(?:account\s+balance|available\s+bal(?:ance)?|avail\.?\s*bal(?:ance)?|avl\.?\s*bal(?:ance)?|current\s+bal(?:ance)?|clear\s+bal(?:ance)?|closing\s+bal(?:ance)?|ledger\s+bal(?:ance)?|net\s+bal(?:ance)?|total\s+bal(?:ance)?|updated\s+bal(?:ance)?|\bbal(?:ance)?\s+(?:for|in|of))[\s\S]{0,110}?(?:is|of|:|=)\s*$CURRENCY_TOKEN\s*(-?[0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val directBalanceRegex = Regex(
        """(?i)(?:account\s+balance|available\s+bal(?:ance)?|avail\.?\s*bal(?:ance)?|avl\.?\s*bal(?:ance)?|current\s+bal(?:ance)?|clear\s+bal(?:ance)?|closing\s+bal(?:ance)?|ledger\s+bal(?:ance)?|net\s+bal(?:ance)?|total\s+bal(?:ance)?|updated\s+bal(?:ance)?)\s*(?:as\s+on\s+[^\n₹]{1,28}?)?\s*(?:is|of|:|=)?\s*$CURRENCY_TOKEN\s*(-?[0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val ocrFallbackBalanceRegex = Regex(
        """(?i)(?:account\s+balance|available\s+bal(?:ance)?|current\s+bal(?:ance)?|clear\s+bal(?:ance)?|closing\s+bal(?:ance)?|\bbal(?:ance)?\s+(?:for|in|of))[\s\S]{0,110}?(?:is|of|:|=)\s*(?:$CURRENCY_TOKEN|[?RF£€¥])?\s*(-?[0-9][0-9,]*\.[0-9]{2}|-?[0-9]{1,2}(?:,[0-9]{2,3})+)"""
    )

    // --- INDIAN PAYMENT RAIL STRUCTURED NARRATION EXTRACTORS (NEFT, RTGS, UPI, IMPS, NACH, CHEQUE) ---
    // RBI Standard UTR (16-22 chars: 4-char bank code + optional channel char + 2-digit yr + 3-digit day + 7-13 digit seq)
    // e.g. HDFC2268012345678, SBIN2268001234567, ICICH26080123456789012, UTIBR52026031500123456
    private val rbiUtrRegex = Regex(
        """(?i)\b(?:UTR(?:\s*(?:No\.?|Number|Ref))?\s*[:#\-]?\s*)?([A-Z]{4}[A-Z0-9]{0,2}[0-9]{11,16})\b"""
    )
    // NEFT / RTGS across HDFC (/), ICICI (-), Axis (space), Kotak (/), SBI:
    // e.g. "NEFT CR:HDFC2268012345678/ABC CORP/INV-001", "NEFT-ICIC2608012345678-M/S A & B TRADERS-REF", "RTGS CR:SBIN2268001234567 XYZ LTD"
    private val neftRtgsRailRegex = Regex(
        """(?i)\b(?:NEFT|RTGS)(?:[\s/\-:]+(?:CR|DR))?[\s/\-:]+([A-Z]{4}[A-Z0-9]{10,18})(?:[\s/\-:]+((?:M/S\s+)?[A-Za-z][A-Za-z0-9&.,'() ]{1,40}?))?(?=[/\-]|\s+(?:credited|debited|in\s+a/c|to\s+a/c|from\s+a/c|in\s+acct|to\s+acct|from\s+acct|INV|REF|UTR|AVL|NEW\s+BAL|BAL|ON|CALL|TO\s+DISPUTE)\b|\||$)"""
    )
    // NPCI UPI structured narrations:
    // "UPI/P2M/123456789012/john@oksbi/ORDER-891", "UPI/P2P/123456789012/RAHUL", "UPI/DR/123456789012/MERCHANT", "UPI-310878183606-Google"
    private val upiRailRegex = Regex(
        """(?i)\bUPI[/\-](?:(?:P2M|P2P|P2A|CR|DR)[/\-])?([0-9]{9,18})[/\-]([A-Za-z0-9@&._\-'() ]{2,44}?)(?=[/\-]|\.|,|\||\s+(?:credited|debited|paid|received|in\s+a/c|to\s+a/c|from\s+a/c|in\s+acct|to\s+acct|from\s+acct|on|via|ref|to\s+dispute|call|avl|new\s+bal)\b|$)"""
    )
    // IMPS structured narrations:
    // "IMPS/987654321012/RAHUL KUMAR/9876", "IMPS/P2A/987654321012/RAHUL", "IMPS CR 987654321012 RAHUL KUMAR"
    private val impsRailRegex = Regex(
        """(?i)\bIMPS(?:[\s/\-:]+(?:P2A|P2P|CR|DR))?[\s/\-:]+([0-9]{9,18})(?:[\s/\-:]+((?:M/S\s+)?[A-Za-z][A-Za-z0-9&.,'() ]{1,38}?))?(?=[/\-]|\.|,|\||\s+(?:credited|debited|paid|received|in\s+a/c|to\s+a/c|from\s+a/c|in\s+acct|to\s+acct|from\s+acct|ref|on|avl|new\s+bal|call|to\s+dispute)\b|$)"""
    )
    // NACH / ACH / ECS mandate & batch narrations:
    // "NACH/BATCH-20260315-001/HDFC0000001", "ACH/DR/BAJAJ FINSERV/99887766", "NACH-TP-HDFC-..."
    private val nachRailRegex = Regex(
        """(?i)\b(?:NACH|ACH|ECS)(?:[/\-:]+(?:CR|DR|TP|INW|OUT))?[/\-:]+([A-Za-z0-9\-_ ]{3,32}?)(?:[/\-:]+([A-Za-z0-9&.,'()\- ]{2,36}?))?(?=[/\-]|\.|,|\||\s+(?:from|in|to|on|avl|new\s+bal|call)\b|$)"""
    )
    // CTS-2010 Cheque Clearing narrations:
    // "CLG/123456/HDFC0001234/20260315", "Chq No. 123456", "Cheque #123456"
    private val chequeClearingRegex = Regex(
        """(?i)(?:\bCLG[/\-]([0-9]{4,8})(?:[/\-]([A-Z]{4}[0-9]{4,7}))?|\b(?:cheque|chq)\.?\s*(?:no\.?|#)?\s*[:\-]?\s*([0-9]{4,8})\b)"""
    )
    // Bank-specific narration tags: HDFC "/INF/", ICICI "/TXT/" or "Info:", general "InfoBIL*INFT*FLD9"
    private val infoTagRegex = Regex(
        """(?i)(?:\bInfo[:\s]*|/(?:INF|TXT)/)([A-Za-z0-9*_\-/& ]{3,36}?)(?=\.|,|\s+avl|\s+new\s+bal|\s+call|$)"""
    )

    // Real Indian Bank conversational SMS merchant extraction patterns (priority order!)
    // 1. "ICICI Bank Acct XX012 debited for Rs 100.00 on 05-Dec-26; DOMALA SAIKIRAN credited."
    private val semicolonCreditedRegex = Regex(
        """(?i);\s*([A-Za-z0-9&._\-'() ]{2,44}?)\s+credited\b"""
    )
    // 2. "for payment to VANKUDOTHU SHAN from UPI App" / "paid to M/S A & B TRADERS" (never capture currency or "your A/c")
    private val paymentToRegex = Regex(
        """(?i)(?:for\s+payment\s+to|paid\s+to|transferred\s+to|via\s+upi\s+to|sent\s+to)\s+(?!(?:(?:rs|inr)\.?|₹|[0-9]|(?:your\s+)?(?:a/c|acct|account)\b))([A-Za-z][A-Za-z0-9&._\-'()/ ]{1,43}?)(?=\s+(?:from|via|on|ref|upi\s+ref|utr|call|to\s+dispute)\b|\.|,|\||$)"""
    )
    // 3. "received from RAHUL KUMAR" / "transfer from SACHIN D" / "credited by ABC CORP" (never capture "credited by Rs.2,500")
    private val receivedFromRegex = Regex(
        """(?i)(?:received\s+from|transfer(?:red)?\s+from|from\s+vpa|credited\s+by)\s+(?!(?:(?:rs|inr)\.?|₹|[0-9]|(?:your\s+)?(?:a/c|acct|account)\b))([A-Za-z][A-Za-z0-9@&._\-'() ]{1,43}?)(?=\s+(?:to|in|into|on|ref|upi\s+ref|utr|avl|new\s+bal|call|to\s+dispute)\b|\.|,|\||$)"""
    )
    // 4. "spent at MEDPLUS HEALTH SERVICE on RBL Bank..."
    private val spentAtRegex = Regex(
        """(?i)(?:spent|used|debited)\s+at\s+([A-Za-z0-9&._\-'()/ ]{2,44}?)(?=\s+(?:on|via|using|from|avl|call)\b|\.|,|\||$)"""
    )
    // 5. "towards HOME LOAN loan account..."
    private val towardsRegex = Regex(
        """(?i)towards\s+([A-Za-z0-9&._\-'() ]{2,38}?)(?=\s+(?:loan\s+account|a/c|acct|on|ref|utr)\b|\.|,|\||$)"""
    )
    // 6. Generic fallback
    private val genericMerchantRegex = Regex(
        """(?i)(?:at|vpa|merchant)\s+([A-Za-z][A-Za-z0-9@._\-&'() ]{1,38}?)(?=\s+(?:from|via|on|ref|utr|avl|new\s+bal|call|to\s+dispute)\b|\.|,|\||$)"""
    )

    private val explicitRefRegex = Regex(
        """(?i)(?:upi\s*ref\.?\s*(?:no\.?|id)?|imps\s*ref\.?\s*(?:no\.?)?|utr\s*(?:no\.?)?|rrn|ref\.?\s*(?:no\.?|id))\s*[:#\-]?\s*([A-Za-z0-9]{9,22})\b"""
    )
    private val dateTimeRegex1 = Regex(
        """(?i)on\s+([0-9]{1,2}-[A-Za-z]{3}-[0-9]{2,4})\s+at\s+([0-9]{2}:[0-9]{2}:[0-9]{2})"""
    )
    private val dateTimeRegex2 = Regex(
        """(?i)on\s+([0-9]{1,2}[A-Za-z]{3}[0-9]{2,4})\s+([0-9]{2}:[0-9]{2})"""
    )

    /**
     * Rejects personal/contact phone numbers (e.g. "+919876543210", "9876543210", "09876543210")
     * while allowing official TRAI DLT alphanumeric bank headers ("VM-ICICIB", "AD-HDFCBK-S", "SBIPSG")
     * and 4-8 digit institutional shortcodes ("567676", "561616").
     * Blank sender is allowed for internal re-parsing of already-saved SMS notes.
     */
    fun isPersonalMobileSender(sender: String): Boolean {
        val trimmed = sender.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.any { it.isLetter() }) return false
        val digitsCount = trimmed.count { it.isDigit() }
        return digitsCount >= 9
    }

    fun parse(sender: String, body: String, timestamp: Long = System.currentTimeMillis()): ParsedSmsTransaction? {
        if (isPersonalMobileSender(sender)) return null
        // Strip security/dispute/mandate footer FIRST so numbers like "SMS BLOCK 012 to 9215676766" never corrupt parsing!
        val primaryText = body
            .substringBefore("|")
            .split(Regex("""(?i)\bto\s+dispute\b|\bcall\s+1800|\bif\s+not\s+done\b|\bsms\s+block\b|\bfor\s+disput"""))
            .first()
            .trim()
        val lower = primaryText.lowercase()
        if (ignoreKeywords.any { lower.contains(it) }) return null
        if (statementSummaryRegex.containsMatchIn(primaryText)) return null

        val hasDrToken = wordBoundaryDrRegex.containsMatchIn(primaryText) || railDebitRegex.containsMatchIn(primaryText)
        val hasCrToken = wordBoundaryCrRegex.containsMatchIn(primaryText) || railCreditRegex.containsMatchIn(primaryText)
        val hasMoneySent = moneySentRegex.containsMatchIn(primaryText)
        val hasDebit = debitKeywords.any { lower.contains(it) } || hasDrToken || hasMoneySent
        val hasCredit = creditKeywords.any { lower.contains(it) } || hasCrToken
        if (!hasDebit && !hasCredit) return null

        // Mandatory Completed-Transaction Verb Gate:
        // Even if an account/card mask is present, the SMS MUST describe a completed financial movement
        // (debited/credited/spent/withdrawn/paid/received/cleared/Dr/Cr/rail-CR/DR/money-sent) — never a statement, balance, limit, or reminder!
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

        // Strip balance clauses before extracting the transaction amount so a balance figure can never be mistaken for the txn amount
        val textWithoutBalance = avlBalRegex.replace(primaryText, " ")
        val amountStr = amountRegex.find(textWithoutBalance)?.groupValues?.get(1)
            ?: altAmountRegex.find(textWithoutBalance)?.groupValues?.get(1)
            ?: amountRegex.find(primaryText)?.groupValues?.get(1)
            ?: return null
        val amount = amountStr.replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0) return null

        val maskMatch = accountMaskRegex.find(primaryText)
        val lastDigits = maskMatch?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2].ifBlank { m.groupValues[3] } }
        } ?: fallbackMaskRegex.find(primaryText)?.groupValues?.get(1)

        val avlBal = avlBalRegex.find(body)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

        // Rail-aware primary match key extraction (priority: explicit Ref/UTR -> NEFT/RTGS 16-22 char UTR -> UPI 12-digit -> IMPS -> NACH -> Cheque)
        val neftRtgsMatch = neftRtgsRailRegex.find(primaryText)
        val upiRailMatch = upiRailRegex.find(primaryText)
        val impsRailMatch = impsRailRegex.find(primaryText)
        val nachRailMatch = nachRailRegex.find(primaryText)
        val chequeMatch = chequeClearingRegex.find(primaryText)

        val nachParts = nachRailMatch?.let { m ->
            val seg1 = m.groupValues[1].trim()
            val seg2 = m.groupValues[2].trim()
            val seg1IsRef = seg1.any(Char::isDigit)
            val nRef = if (seg1IsRef) seg1 else seg2.takeIf { it.any(Char::isDigit) }
            val nParty = if (!seg1IsRef && seg1.length >= 2) {
                seg1
            } else if (seg2.length >= 2 && !seg2.matches(Regex("""^[A-Z]{4}0[0-9]{6}$""")) && !seg2.all(Char::isDigit)) {
                seg2
            } else {
                null
            }
            nRef to nParty
        }

        val refNum = explicitRefRegex.find(body)?.groupValues?.get(1)
            ?: neftRtgsMatch?.groupValues?.get(1)
            ?: upiRailMatch?.groupValues?.get(1)
            ?: impsRailMatch?.groupValues?.get(1)
            ?: rbiUtrRegex.find(primaryText)?.groupValues?.get(1)
            ?: nachParts?.first
            ?: chequeMatch?.let { m ->
                val chqNo = m.groupValues[1].ifBlank { m.groupValues[3] }
                if (chqNo.isNotBlank()) "CHQ$chqNo" else null
            }

        // Require at least one banking provenance signal (account/card mask, payment rail/UTR ref, or available balance) alongside the completed verb
        val hasBankingContext = !lastDigits.isNullOrBlank() || !refNum.isNullOrBlank() || avlBal != null ||
            lower.contains("a/c") || lower.contains("acct") || lower.contains("account") ||
            lower.contains("card") || lower.contains("upi") || lower.contains("fastag") ||
            lower.contains("neft") || lower.contains("rtgs") || lower.contains("imps") ||
            lower.contains("nach") || lower.contains("ach/") || lower.contains("cheque") ||
            lower.contains("chq") || lower.contains("clg/")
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
            ?: receivedFromRegex.find(primaryText)?.groupValues?.get(1)?.trim()
            ?: upiRailMatch?.groupValues?.get(2)?.trim()?.takeIf { it.length >= 2 && !it.all(Char::isDigit) }
            ?: neftRtgsMatch?.groupValues?.get(2)?.trim()?.takeIf { it.length >= 2 && !it.all(Char::isDigit) }
            ?: impsRailMatch?.groupValues?.get(2)?.trim()?.takeIf { it.length >= 2 && !it.all(Char::isDigit) }
            ?: spentAtRegex.find(primaryText)?.groupValues?.get(1)?.trim()
            ?: towardsRegex.find(primaryText)?.groupValues?.get(1)?.trim()?.let { if (isEmiConfirmation) "$it EMI" else it }
            ?: infoTagRegex.find(primaryText)?.groupValues?.get(1)?.trim()?.let { cleanInfoTag(it) }
            ?: nachParts?.let { it.second ?: "NACH Mandate" }
            ?: chequeMatch?.let { m ->
                val chqNo = m.groupValues[1].ifBlank { m.groupValues[3] }
                if (chqNo.isNotBlank()) "Cheque #$chqNo" else "Cheque Clearing"
            }
            ?: genericMerchantRegex.find(primaryText)?.groupValues?.get(1)?.trim()
                ?.takeIf { !it.equals("dispute", true) && !it.all(Char::isDigit) && it.length >= 2 }

        val descriptiveSubject = if (type == TransactionType.INCOME) {
            when {
                lower.contains("interest") -> "Interest Credit"
                lower.contains("salary") -> "Salary Credit"
                lower.contains("dividend") -> "Dividend Credit"
                lower.contains("cashback") -> "Cashback Credit"
                lower.contains("refund") -> "Refund Credit"
                else -> null
            }
        } else {
            null
        }

        val merchant = rawMerchant ?: descriptiveSubject ?: when (type) {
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

    /**
     * Parses standalone bank balance notifications from RCS for Business (e.g. Google Messages HDFC Bank
     * balance cards), standard SMS balance enquiries, or shared balance screenshots.
     * Returns null for transaction alerts (handled by [parse]) and non-balance promotional/OTP texts.
     */
    fun parseBalanceUpdate(
        sender: String,
        body: String,
        timestamp: Long = System.currentTimeMillis(),
        allowOcrCurrencyFallback: Boolean = false
    ): ParsedBalanceUpdate? {
        if (isPersonalMobileSender(sender)) return null
        val cleanedBody = body.trim()
        if (cleanedBody.length < 12) return null

        // Do not hijack completed debit/credit transaction alerts
        if (parse(sender, cleanedBody, timestamp) != null) return null

        val lower = cleanedBody.lowercase(Locale.US)
        if (balanceIgnoreKeywords.any { lower.contains(it) }) return null
        if (!lower.contains("balance") && !lower.contains("bal ") && !lower.contains("bal:") && !lower.contains("bal.")) {
            return null
        }

        val amountStr = balanceLabelToAmountRegex.find(cleanedBody)?.groupValues?.get(1)
            ?: directBalanceRegex.find(cleanedBody)?.groupValues?.get(1)
            ?: (if (allowOcrCurrencyFallback) ocrFallbackBalanceRegex.find(cleanedBody)?.groupValues?.get(1) else null)
            ?: return null

        val balance = amountStr.replace(",", "").toDoubleOrNull() ?: return null
        if (balance < -100_000_000.0 || balance > 1_000_000_000.0) return null

        val maskMatch = accountMaskRegex.find(cleanedBody)
        val lastDigits = maskMatch?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2].ifBlank { m.groupValues[3] } }
        } ?: fallbackMaskRegex.find(cleanedBody)?.groupValues?.get(1)

        val bankHint = extractBankHint(sender, cleanedBody)
        if (lastDigits.isNullOrBlank() && bankHint.isNullOrBlank()) return null

        val inferredAccountType = when {
            lower.contains("loan account") || lower.contains("home loan") || lower.contains("car loan") || lower.contains("personal loan") -> AccountType.LOAN
            lower.contains("credit card") || lower.contains("cc ") || lower.contains("card ending") -> AccountType.CREDIT_CARD
            lower.contains("prepaid card") || lower.contains("wallet") -> AccountType.WALLET
            else -> AccountType.BANK
        }

        val hashSeed = "bal|${bankHint.orEmpty()}|${lastDigits.orEmpty()}|${"%.2f".format(Locale.US, balance)}|${timestamp / 60_000}"
        return ParsedBalanceUpdate(
            balance = balance,
            accountLastFour = lastDigits,
            inferredAccountType = inferredAccountType,
            bankHint = bankHint,
            timestampMillis = timestamp,
            updateHash = sha256(hashSeed),
            rawBody = cleanedBody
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
