package com.rupeeorbit.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.sms.ParsedBalanceUpdate
import com.rupeeorbit.app.sms.ParsedSmsTransaction
import com.rupeeorbit.app.sms.SmsParser
import com.rupeeorbit.app.voice.VoiceParsedTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max

enum class UpiAppSource(val label: String) {
    PHONEPE("PhonePe"),
    GPAY("Google Pay"),
    BHIM("BHIM UPI"),
    PAYTM("Paytm"),
    GENERIC_UPI("UPI Screenshot")
}

data class OcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Int get() = (top + bottom) / 2
    val centerX: Int get() = (left + right) / 2
}

data class ScreenshotOcrResult(
    val appSource: UpiAppSource,
    val prefill: VoiceParsedTransaction,
    val referenceNumber: String?,
    val rawText: String,
    val balanceUpdate: ParsedBalanceUpdate? = null
)

object UpiScreenshotOcr {
    private const val TAG = "RupeeOrbitOCR"

    suspend fun scanAndParse(
        context: Context,
        imageUri: Uri,
        accounts: List<Account>,
        categories: List<Category>,
        lookupLearnedCategory: (String, TransactionType) -> Long? = { _, _ -> null }
    ): ScreenshotOcrResult = withContext(Dispatchers.IO) {
        val bitmap = decodeBitmapSafely(context, imageUri)
            ?: throw IllegalStateException("Could not open the shared image.")
        val imgW = bitmap.width
        val imgH = bitmap.height
        val visionText = recognizeText(bitmap)
        val lines = extractSortedLines(visionText)
        val fullText = lines.joinToString("\n") { it.text }
        Log.d(TAG, "OCR extracted ${lines.size} lines (${imgW}x${imgH}):\n$fullText")
        val parsed = parseOcrLines(
            lines = lines,
            imageWidth = imgW,
            imageHeight = imgH,
            accounts = accounts,
            categories = categories,
            lookupLearnedCategory = lookupLearnedCategory
        )
        Log.d(
            TAG,
            "PARSED [${parsed.appSource.label}] type=${parsed.prefill.type} amount=${parsed.prefill.amount} " +
                "merchant='${parsed.prefill.title}' ts=${parsed.prefill.timestamp} ref=${parsed.referenceNumber} " +
                "accId=${parsed.prefill.accountId} catId=${parsed.prefill.categoryId} comment='${parsed.prefill.comment}'"
        )
        parsed
    }

    private fun decodeBitmapSafely(context: Context, uri: Uri): Bitmap? {
        val rawBitmap = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            runCatching { BitmapFactory.decodeFile(uri.path) }
                .onFailure { Log.e(TAG, "decodeFile failed for $uri", it) }
                .getOrNull()
        } else {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = false
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
            }.onFailure { Log.w(TAG, "ImageDecoder failed for $uri: ${it.message}") }.getOrNull()
                ?: runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.onFailure { Log.e(TAG, "openInputStream failed for $uri", it) }.getOrNull()
        } ?: return null

        val maxSide = max(rawBitmap.width, rawBitmap.height)
        if (maxSide <= 2200) return rawBitmap
        val scale = 2200f / maxSide.toFloat()
        val newW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
        val newH = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(rawBitmap, newW, newH, true)
    }

    private suspend fun recognizeText(bitmap: Bitmap): Text = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(inputImage)
            .addOnSuccessListener { result ->
                recognizer.close()
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { err ->
                recognizer.close()
                if (cont.isActive) cont.resumeWithException(err)
            }
    }

    private fun extractSortedLines(text: Text): List<OcrLine> {
        val out = mutableListOf<OcrLine>()
        for (block in text.textBlocks) {
            for (line in block.lines) {
                val cleaned = line.text.trim()
                if (cleaned.isEmpty()) continue
                val box = line.boundingBox
                out.add(
                    OcrLine(
                        text = cleaned,
                        left = box?.left ?: 0,
                        top = box?.top ?: 0,
                        right = box?.right ?: 0,
                        bottom = box?.bottom ?: 0
                    )
                )
            }
        }
        return out.sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left })
    }

    fun parseOcrLines(
        lines: List<OcrLine>,
        imageWidth: Int,
        imageHeight: Int,
        accounts: List<Account>,
        categories: List<Category>,
        lookupLearnedCategory: (String, TransactionType) -> Long? = { _, _ -> null }
    ): ScreenshotOcrResult {
        val fullText = lines.joinToString("\n") { it.text }
        val lowerFull = fullText.lowercase(Locale.US)

        // 1. Identify UPI App Source
        val source = when {
            lowerFull.contains("phonepe") ||
                (lowerFull.contains("transfer details") && lowerFull.contains("utr")) -> UpiAppSource.PHONEPE
            lowerFull.contains("google pay") ||
                lowerFull.contains("google transaction id") ||
                lowerFull.contains("upi reference number") -> UpiAppSource.GPAY
            lowerFull.contains("bhim") ||
                lowerFull.contains("bharat's own payments") ||
                (lowerFull.contains("banking name") && lowerFull.contains("debited account")) -> UpiAppSource.BHIM
            lowerFull.contains("paytm") &&
                (lowerFull.contains("paid successfully") || lowerFull.contains("upi ref") || lowerFull.contains("order id")) -> UpiAppSource.PAYTM
            else -> UpiAppSource.GENERIC_UPI
        }

        // 2. Detect Expense vs Income symmetrically across PhonePe, GPay, BHIM, Paytm.
        // Never use BHIM's "Process details" ("Payment initiated by ..." / "Payment received by ...")
        // because both sentences appear on BOTH outgoing AND incoming receipts!
        // Rely strictly on account direction (Debited vs Credited), UPI ID direction (To vs From),
        // and the top status header (Paid vs Received).
        val hasExplicitDebit = lowerFull.contains("paid to") ||
            lowerFull.contains("debited from") ||
            lowerFull.contains("debited account") ||
            lowerFull.contains("to upi id") ||
            Regex("""(?m)^\s*(?:[^a-z0-9\n]{0,2}|[a-z0-9]\s+)?paid\s*$""", RegexOption.IGNORE_CASE).containsMatchIn(fullText)
        val hasExplicitIncome = lowerFull.contains("received from") ||
            lowerFull.contains("credited to") ||
            lowerFull.contains("credited account") ||
            lowerFull.contains("from upi id") ||
            lowerFull.contains("money received") ||
            lowerFull.contains("payment received from") ||
            Regex("""(?m)^\s*(?:[^a-z0-9\n]{0,2}|[a-z0-9]\s+)?received\s*$""", RegexOption.IGNORE_CASE).containsMatchIn(fullText)
        val isIncome = hasExplicitIncome && !hasExplicitDebit
        val txType = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE

        // 2b. Check if this screenshot is an RCS / SMS Bank Balance Card (e.g. HDFC Bank RCS Account Balance)
        if (!hasExplicitDebit && !hasExplicitIncome && source == UpiAppSource.GENERIC_UPI) {
            val detectedBalance = SmsParser.parseBalanceUpdate(
                sender = "",
                body = fullText,
                timestamp = System.currentTimeMillis(),
                allowOcrCurrencyFallback = true
            )
            if (detectedBalance != null) {
                return ScreenshotOcrResult(
                    appSource = source,
                    prefill = VoiceParsedTransaction(
                        type = TransactionType.INCOME,
                        amount = detectedBalance.balance,
                        title = "${detectedBalance.bankHint ?: "Bank"} Balance Update",
                        note = "RCS Balance Screenshot",
                        categoryId = null,
                        accountId = null,
                        sourceLabel = "Bank Balance Card"
                    ),
                    referenceNumber = null,
                    rawText = fullText,
                    balanceUpdate = detectedBalance
                )
            }
        }

        // 3. Extract Amount (app-specific + layout-aware + cross-verified against ₹ OCR quirks)
        val amount = extractAmount(lines, fullText, source, imageWidth, imageHeight)

        // 4. Extract Merchant / Payee Name
        val merchant = extractMerchant(lines, fullText, source, isIncome, imageWidth)
            ?.takeIf { it.length >= 2 }
            ?: if (isIncome) "${source.label} Credit" else "${source.label} Payment"

        // 5. Extract Date & Time
        val timestamp = extractTimestamp(lines, fullText, source, imageWidth)

        // 6. Extract 10-16 digit UTR / UPI Reference Number (for SMS deduplication!)
        val refNum = extractReferenceNumber(lines, fullText, source, imageWidth)

        // 7. Extract Remarks / Comment (BHIM Remarks or user note)
        val comment = extractRemarks(lines, source, imageWidth)

        // 8. Extract & Match Bank / Card Account
        val accountId = matchAccount(lines, fullText, source, accounts)

        // 9. Match Category: Learned Merchant Memory first -> Word-Boundary Keyword Inference -> Default
        val learnedCatId = lookupLearnedCategory(merchant, txType)
        val categoryId = learnedCatId ?: run {
            val synthetic = ParsedSmsTransaction(
                type = txType,
                amount = amount ?: 0.0,
                merchant = merchant,
                accountLastFour = null,
                inferredAccountType = AccountType.BANK,
                bankHint = null,
                availableBalance = null,
                parsedTimestampMillis = timestamp,
                referenceNumber = refNum,
                smsHash = "",
                rawBody = "$merchant $comment"
            )
            SmsParser.inferCategoryId(synthetic, categories)
        }

        val note = buildString {
            append("${source.label} OCR")
            if (!refNum.isNullOrBlank()) append(" • Ref:$refNum")
        }

        val prefill = VoiceParsedTransaction(
            type = txType,
            amount = amount,
            title = merchant,
            note = note,
            categoryId = categoryId,
            accountId = accountId,
            toAccountId = null,
            timestamp = timestamp,
            comment = comment,
            sourceLabel = buildString {
                append("Scanned from ${source.label}")
                if (!refNum.isNullOrBlank()) append(" • Ref $refNum")
            }
        )

        return ScreenshotOcrResult(
            appSource = source,
            prefill = prefill,
            referenceNumber = refNum,
            rawText = fullText
        )
    }

    // --- AMOUNT EXTRACTION ---

    private val strictRupeeAmountRegex = Regex("""(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val gpayPaymentOfRegex = Regex("""(?i)payment\s+of\s+[^0-9\n]{0,4}([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s+(?:completed|successful|paid|received)""")
    private val standaloneAmountRegex = Regex("""^[^0-9A-Za-z]{0,3}(?:Rs\.?|INR|R|F|7|2)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)$""")
    private val cleanNumberOnlyRegex = Regex("""^([0-9]{1,2}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]{1,6}(?:\.[0-9]{1,2})?)$""")

    private fun parseValidAmount(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(",", "").trim()
        val v = cleaned.toDoubleOrNull() ?: return null
        if (v <= 0.0 || v > 10_000_000.0) return null
        // Exclude bare 4-digit years like 2025/2026 if no decimals and no comma
        if (!raw.contains(",") && !raw.contains(".") && v in 2020.0..2035.0) return null
        return v
    }

    private fun parseAmountFromToken(lineText: String): Double? {
        val t = lineText.trim()
        if (t.contains("@") || t.contains(":") || t.contains("XXXX", ignoreCase = true) || t.contains("••")) return null
        strictRupeeAmountRegex.find(t)?.let { m ->
            parseValidAmount(m.groupValues[1])?.let { return it }
        }
        cleanNumberOnlyRegex.find(t)?.let { m ->
            parseValidAmount(m.groupValues[1])?.let { return it }
        }
        // Handle ML Kit occasionally misreading Indian Rupee symbol ₹ as 'R', 'F', '?', or '7'/'2' right before a comma-formatted or decimal number
        val prefixMisread = Regex("""^[₹?RF£€¥]\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)$""")
        prefixMisread.find(t)?.let { m ->
            parseValidAmount(m.groupValues[1])?.let { return it }
        }
        return null
    }

    private fun extractAmount(
        lines: List<OcrLine>,
        fullText: String,
        source: UpiAppSource,
        imgW: Int,
        imgH: Int
    ): Double? {
        // A. PhonePe: Right-aligned amounts on Paid-to row and Debited-from row (often repeated twice!)
        if (source == UpiAppSource.PHONEPE) {
            val rightCandidates = lines
                .filter { it.left > (imgW * 0.55f) && it.top < (imgH * 0.72f) }
                .mapNotNull { parseAmountFromToken(it.text) }
            if (rightCandidates.isNotEmpty()) {
                // If an amount appears twice (Paid to + Debited from), pick it with 100% certainty!
                val repeated = rightCandidates.groupingBy { it }.eachCount().maxByOrNull { it.value }
                if (repeated != null && repeated.value >= 2) return repeated.key
                return rightCandidates.first()
            }
        }

        // B. GPay & BHIM: Hero giant-font amount in top 45% FIRST!
        // In GPay/BHIM small body text, ML Kit often misreads "₹800" as "7800" (₹ -> 7),
        // whereas the huge hero amount line reads cleanly ("800", "10.00", "1,599").
        if (source == UpiAppSource.BHIM || source == UpiAppSource.GPAY) {
            val topHalfLines = lines.filter { it.top < (imgH * 0.45f) }
            val heroCandidate = topHalfLines
                .sortedByDescending { it.height }
                .firstNotNullOfOrNull { line ->
                    val t = line.text.trim()
                    strictRupeeAmountRegex.find(t)?.let { parseValidAmount(it.groupValues[1]) }
                        ?: parseAmountFromToken(t)
                        ?: Regex("""^[^0-9]{1,3}([0-9][0-9,]*(?:\.[0-9]{1,2})?)$""").find(t)?.let { parseValidAmount(it.groupValues[1]) }
                }
            if (heroCandidate != null) return heroCandidate
        }

        // C. GPay confirmation sentence fallback ("Payment of ₹800 completed")
        // Guard against ML Kit turning "₹" into leading "7" or "2" when no ₹ symbol was detected
        gpayPaymentOfRegex.find(fullText)?.let { m ->
            val rawNum = m.groupValues[1]
            val wholeMatch = m.value
            val hasExplicitRupee = wholeMatch.contains("₹") || wholeMatch.contains("Rs", ignoreCase = true) || wholeMatch.contains("INR", ignoreCase = true)
            val corrected = if (!hasExplicitRupee && !rawNum.contains(",") && rawNum.length == 4 && rawNum.startsWith("7")) {
                // GPay formats real 4-digit amounts with commas ("7,800"); bare "7800" is almost always "₹800"
                rawNum.drop(1)
            } else rawNum
            parseValidAmount(corrected)?.let { return it }
        }

        // D. Any strict ₹ / Rs / INR amount anywhere in the top 80% of the screenshot
        val strictHits = lines
            .filter { it.top < (imgH * 0.80f) }
            .mapNotNull { line ->
                strictRupeeAmountRegex.find(line.text)?.let { parseValidAmount(it.groupValues[1]) }
            }
        if (strictHits.isNotEmpty()) {
            val mostCommon = strictHits.groupingBy { it }.eachCount().maxByOrNull { it.value }
            return mostCommon?.key ?: strictHits.first()
        }

        // E. Fallback: largest-height standalone numeric line in upper 60% of image
        return lines
            .filter { it.top < (imgH * 0.60f) }
            .sortedByDescending { it.height }
            .firstNotNullOfOrNull { line ->
                standaloneAmountRegex.find(line.text.trim())?.let { parseValidAmount(it.groupValues[1]) }
            }
    }

    // --- MERCHANT EXTRACTION ---

    private fun extractMerchant(
        lines: List<OcrLine>,
        fullText: String,
        source: UpiAppSource,
        isIncome: Boolean,
        imgW: Int
    ): String? {
        when (source) {
            UpiAppSource.PHONEPE -> {
                val anchor = lines.firstOrNull {
                    val l = it.text.lowercase(Locale.US)
                    l == "paid to" || l == "received from" || l.startsWith("paid to") || l.startsWith("received from")
                }
                if (anchor != null) {
                    val candidates = lines.filter {
                        it.top > anchor.bottom - 6 &&
                            it.top < anchor.bottom + (anchor.height * 6).coerceAtLeast(180) &&
                            it.left < (imgW * 0.65f)
                    }
                    for (c in candidates) {
                        val t = c.text.trim()
                        if (isNoiseMerchantLine(t)) continue
                        // Skip circular avatar initials like "MD" on the far left
                        if (t.length <= 2 && t.all { it.isUpperCase() } && c.left < imgW * 0.22f) continue
                        if (parseAmountFromToken(t) != null) continue
                        return cleanMerchantName(t)
                    }
                }
            }

            UpiAppSource.GPAY -> {
                // 1. Explicit "To: INDstocks" or "To INDstocks" (or "From: ..." for income)
                val prefixRegex = if (isIncome) Regex("""(?i)^from[:\s]+(.+)$""") else Regex("""(?i)^to[:\s]+(.+)$""")
                for (line in lines) {
                    val m = prefixRegex.find(line.text.trim())
                    if (m != null) {
                        val candidate = cleanMerchantName(m.groupValues[1])
                        if (candidate.length >= 2 && !isNoiseMerchantLine(candidate) && !candidate.contains("(")) {
                            return candidate
                        }
                    }
                }
                // 2. Fallback: "deposit of money to INDstocks's bank account"
                Regex("""(?i)deposit\s+of\s+money\s+to\s+(.+?)(?:'s)?\s+bank\s+account""").find(fullText)?.let { m ->
                    val candidate = cleanMerchantName(m.groupValues[1])
                    if (candidate.length >= 2) return candidate
                }
            }

            UpiAppSource.BHIM -> {
                val anchor = lines.firstOrNull { it.text.equals("Banking Name", ignoreCase = true) || it.text.contains("Banking Name", ignoreCase = true) }
                if (anchor != null) {
                    val below = linesBelowInColumn(lines, anchor, maxDeltaY = (anchor.height * 4).coerceAtLeast(90), imgW = imgW)
                    val nameLine = below.firstOrNull { !isNoiseMerchantLine(it.text) }
                    if (nameLine != null) return cleanMerchantName(nameLine.text)
                }
            }

            else -> {
                val genericRegex = Regex("""(?i)^(?:paid\s+to|sent\s+to|received\s+from|to|payee|merchant)[:\s]+(.+)$""")
                for (line in lines) {
                    genericRegex.find(line.text.trim())?.let { m ->
                        val c = cleanMerchantName(m.groupValues[1])
                        if (c.length >= 2 && !isNoiseMerchantLine(c)) return c
                    }
                }
            }
        }
        return null
    }

    private fun isNoiseMerchantLine(text: String): Boolean {
        val t = text.trim()
        val l = t.lowercase(Locale.US)
        if (t.length < 2) return true
        if (t.contains("@")) return true
        if (t.all { it.isDigit() || it == '.' || it == ',' || it == '₹' || it == ' ' }) return true
        val blocked = listOf(
            "transaction successful", "completed", "paid", "received", "transfer details",
            "upi reference", "transaction id", "date & time", "remarks", "no remark",
            "debited from", "debited account", "powered by", "google pay", "phonepe",
            "bhim", "split this", "tag to", "share", "upi help", "more details"
        )
        return blocked.any { l.contains(it) }
    }

    private fun cleanMerchantName(raw: String): String {
        return raw
            .replace(Regex("""₹\s*[0-9,]+(?:\.[0-9]{1,2})?"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('-', ':', '|', ',')
            .trim()
    }

    // --- DATE & TIME EXTRACTION ---

    // Handles: "05:17 pm on 11 Dec 2026", "09:07 AM, 16 Jul 2026", "09:07 AM • 16th Jul 26", "09:07, 16 Jul 2026"
    private val timeFirstDmyRegex = Regex("""(?i)(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*(?:on|,|•|\||-)?\s+(\d{1,2}(?:st|nd|rd|th)?\s+[A-Za-z]{3,9}\s+\d{2,4})""")
    // Handles: "09:07 AM, Jul 16, 2026", "09:07 AM on Jul 16 2026"
    private val timeFirstMdyRegex = Regex("""(?i)(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*(?:on|,|•|\||-)?\s+([A-Za-z]{3,9}\s+\d{1,2}(?:st|nd|rd|th)?,?\s+\d{2,4})""")
    // Handles: "09:07 AM, 16/07/2026" or "09:07 AM, 16-07-26"
    private val timeFirstSlashRegex = Regex("""(?i)(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*(?:on|,|•|\||-)?\s+(\d{1,2}[-/]\d{1,2}[-/]\d{2,4})""")
    // Handles: "7 Dec 2026, 12:37 pm", "29th Dec 26, 07:33 pm", "16 Jul 2026 09:07 AM"
    private val dmyTimeDateRegex = Regex("""(?i)(\d{1,2}(?:st|nd|rd|th)?\s+[A-Za-z]{3,9}\s+\d{2,4})\s*(?:at|,|•|\||-)?\s+(\d{1,2}:\d{2}(?:\s*[ap]m)?)""")
    // Handles: "Dec 7, 2026, 12:37 pm"
    private val mdyTimeDateRegex = Regex("""(?i)([A-Za-z]{3,9}\s+\d{1,2}(?:st|nd|rd|th)?,?\s+\d{2,4})\s*(?:at|,|•|\||-)?\s+(\d{1,2}:\d{2}(?:\s*[ap]m)?)""")
    // Handles: "11/12/2026 05:17 pm", "11-12-2026, 17:17"
    private val slashDateRegex = Regex("""(?i)(\d{1,2}[-/]\d{1,2}[-/]\d{2,4})\s*(?:at|,|•|\||-)?\s+(\d{1,2}:\d{2}(?:\s*[ap]m)?)""")

    private fun extractTimestamp(lines: List<OcrLine>, fullText: String, source: UpiAppSource, imgW: Int): Long? {
        // Special BHIM column join: "Date & Time" header may wrap "29th Dec 26," and "07:33 pm" across 2 lines in the right column
        if (source == UpiAppSource.BHIM) {
            val dtAnchor = lines.firstOrNull { it.text.contains("Date", ignoreCase = true) && it.text.contains("Time", ignoreCase = true) }
            if (dtAnchor != null) {
                val below = linesBelowInColumn(lines, dtAnchor, maxDeltaY = (dtAnchor.height * 5).coerceAtLeast(120), imgW = imgW)
                val joined = below.take(2).joinToString(" ") { it.text }
                parseAnyDateString(joined)?.let { return it }
            }
        }

        // Check normalized full text (both line-by-line and space-joined for wrapped dates)
        parseAnyDateString(fullText)?.let { return it }
        val collapsed = lines.joinToString(" ") { it.text }
        return parseAnyDateString(collapsed)
    }

    private fun normalizeTimePart(rawTime: String): String {
        return rawTime.trim()
            .uppercase(Locale.US)
            .replace(Regex("""(\d{1,2}:\d{2})\s*([AP]M)"""), "$1 $2")
            .replace(Regex("""\s+"""), " ")
    }

    private fun parseAnyDateString(raw: String): Long? {
        val cleaned = raw.replace("\n", " ").replace(Regex("""\s+"""), " ")

        // 1. Time-first DMY (PhonePe "05:17 pm on 11 Dec 2026", Paytm "09:07 AM, 16 Jul 2026")
        timeFirstDmyRegex.find(cleaned)?.let { m ->
            val timePart = normalizeTimePart(m.groupValues[1])
            val datePart = normalizeOrdinalAndYear(m.groupValues[2])
            tryParseDate(
                "$datePart $timePart",
                listOf("d MMM yyyy h:mm a", "d MMMM yyyy h:mm a", "d MMM yyyy HH:mm", "d MMMM yyyy HH:mm")
            )?.let { return it }
        }

        // 2. Time-first MDY ("09:07 AM, Jul 16, 2026")
        timeFirstMdyRegex.find(cleaned)?.let { m ->
            val timePart = normalizeTimePart(m.groupValues[1])
            val datePart = normalizeOrdinalAndYear(m.groupValues[2].replace(",", ""))
            tryParseDate(
                "$datePart $timePart",
                listOf("MMM d yyyy h:mm a", "MMMM d yyyy h:mm a", "MMM d yyyy HH:mm", "MMMM d yyyy HH:mm")
            )?.let { return it }
        }

        // 3. Time-first numeric ("09:07 AM, 16/07/2026")
        timeFirstSlashRegex.find(cleaned)?.let { m ->
            val timePart = normalizeTimePart(m.groupValues[1])
            val datePart = m.groupValues[2].replace("/", "-")
            tryParseDate(
                "$datePart $timePart",
                listOf("dd-MM-yyyy h:mm a", "dd-MM-yy h:mm a", "dd-MM-yyyy HH:mm", "dd-MM-yy HH:mm")
            )?.let { return it }
        }

        // 4. Date-first DMY (GPay / BHIM: "7 Dec 2026, 12:37 pm" or "29th Dec 26, 07:33 pm")
        dmyTimeDateRegex.find(cleaned)?.let { m ->
            val datePart = normalizeOrdinalAndYear(m.groupValues[1])
            val timePart = normalizeTimePart(m.groupValues[2])
            tryParseDate(
                "$datePart $timePart",
                listOf("d MMM yyyy h:mm a", "d MMMM yyyy h:mm a", "d MMM yyyy HH:mm", "d MMMM yyyy HH:mm")
            )?.let { return it }
        }

        // 5. Date-first MDY ("Dec 7, 2026, 12:37 pm")
        mdyTimeDateRegex.find(cleaned)?.let { m ->
            val datePart = normalizeOrdinalAndYear(m.groupValues[1].replace(",", ""))
            val timePart = normalizeTimePart(m.groupValues[2])
            tryParseDate(
                "$datePart $timePart",
                listOf("MMM d yyyy h:mm a", "MMMM d yyyy h:mm a", "MMM d yyyy HH:mm", "MMMM d yyyy HH:mm")
            )?.let { return it }
        }

        // 6. Numeric date-first ("11/12/2026 05:17 pm" or "11-12-2026 17:17")
        slashDateRegex.find(cleaned)?.let { m ->
            val datePart = m.groupValues[1].replace("/", "-")
            val timePart = normalizeTimePart(m.groupValues[2])
            tryParseDate(
                "$datePart $timePart",
                listOf("dd-MM-yyyy h:mm a", "dd-MM-yy h:mm a", "dd-MM-yyyy HH:mm", "dd-MM-yy HH:mm")
            )?.let { return it }
        }

        return null
    }

    private fun normalizeOrdinalAndYear(dateText: String): String {
        val noOrdinal = dateText.replace(Regex("""(?i)\b(\d{1,2})(?:st|nd|rd|th)\b"""), "$1").trim()
        // Expand 2-digit year at end (e.g. "29 Dec 26" -> "29 Dec 2026")
        return noOrdinal.replace(Regex("""\b(\d{2})$""")) { mr ->
            val yy = mr.groupValues[1].toIntOrNull() ?: 26
            if (yy in 20..40) "20${mr.groupValues[1]}" else mr.value
        }
    }

    private fun tryParseDate(input: String, patterns: List<String>): Long? {
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.isLenient = true
                sdf.parse(input)?.time?.let { return it }
            }
        }
        return null
    }

    // --- REFERENCE / UTR NUMBER EXTRACTION ---

    private val utrExplicitRegex = Regex("""(?i)\b(?:UTR|UPI\s*Ref(?:erence)?(?:\s*No\.?|\s*Number)?|Ref(?:erence)?\s*(?:No\.?|Number|ID))\s*[:#-]?\s*([0-9]{10,16})\b""")
    private val pure12DigitRegex = Regex("""\b([0-9]{12})\b""")

    private fun extractReferenceNumber(lines: List<OcrLine>, fullText: String, source: UpiAppSource, imgW: Int): String? {
        // 1. Direct explicit label on same line ("UTR: 799112559355")
        utrExplicitRegex.find(fullText)?.let { return it.groupValues[1] }

        // 2. Column-aware lookup below "UPI reference number" (GPay) or "Transaction ID" (BHIM)
        val refHeaders = listOf("upi reference number", "transaction id", "utr", "upi ref")
        for (headerKey in refHeaders) {
            val anchor = lines.firstOrNull {
                val l = it.text.lowercase(Locale.US)
                l.contains(headerKey) && !l.contains("phonepe transaction") && !l.contains("google transaction")
            }
            if (anchor != null) {
                val below = linesBelowInColumn(lines, anchor, maxDeltaY = (anchor.height * 4).coerceAtLeast(100), imgW = imgW)
                for (b in below) {
                    val digits = b.text.filter { it.isDigit() }
                    if (digits.length in 10..16) return digits
                }
            }
        }

        // 3. Fallback: standalone 12-digit UPI RRN anywhere (excluding masked card/account lines)
        for (line in lines) {
            if (line.text.contains("X", ignoreCase = true) || line.text.contains("@") || line.text.startsWith("T2")) continue
            pure12DigitRegex.find(line.text)?.let { return it.groupValues[1] }
        }
        return null
    }

    // --- REMARKS / COMMENT EXTRACTION ---

    private fun extractRemarks(lines: List<OcrLine>, source: UpiAppSource, imgW: Int): String {
        if (source == UpiAppSource.BHIM || source == UpiAppSource.GENERIC_UPI) {
            val anchor = lines.firstOrNull { it.text.equals("Remarks", ignoreCase = true) || it.text.equals("Note", ignoreCase = true) }
            if (anchor != null) {
                val below = linesBelowInColumn(lines, anchor, maxDeltaY = (anchor.height * 4).coerceAtLeast(90), imgW = imgW)
                val valText = below.firstOrNull()?.text?.trim().orEmpty()
                val l = valText.lowercase(Locale.US)
                if (valText.isNotBlank() &&
                    l != "no remark" &&
                    l != "no remarks" &&
                    l != "none" &&
                    l != "n/a" &&
                    l != "upi" &&
                    l != "-" &&
                    !valText.contains("@") &&
                    !l.contains("debited") &&
                    !l.contains("process details")
                ) {
                    return valText
                }
            }
        }
        return ""
    }

    // --- ACCOUNT MATCHING ---

    private val knownBanks = listOf(
        "ICICI", "HDFC", "SBI", "AXIS", "IDFC", "RBL", "KOTAK", "UNION",
        "FEDERAL", "JUPITER", "YES BANK", "INDUSIND", "CANARA", "BOB", "PNB", "PAYTM", "AIRTEL"
    )
    private val maskedAccountRegex = Regex("""(?i)(?:[0-9]{0,6}[X*•]{2,}[-\s]*([0-9]{2,4}))\b""")
    private val bankWithLast4Regex = Regex("""(?i)(?:ICICI|HDFC|SBI|AXIS|IDFC|RBL|KOTAK|UNION|FEDERAL|JUPITER|YES|INDUSIND|CANARA|BOB|PNB)(?:\s+(?:Bank|Of|India|First|Mahindra|State))*[\s\-•*X]+([0-9]{2,4})\b""")

    private fun matchAccount(
        lines: List<OcrLine>,
        fullText: String,
        source: UpiAppSource,
        accounts: List<Account>
    ): Long? {
        if (accounts.isEmpty()) return null

        // Focus on account-related section lines first so we don't pick the merchant's bank (like @hdfcbank in PhonePe or ******3875@ptyes in Paytm!)
        val accountRegionText = buildString {
            when (source) {
                UpiAppSource.PHONEPE -> {
                    val debAnchor = lines.firstOrNull { it.text.contains("Debited from", ignoreCase = true) || it.text.contains("Credited to", ignoreCase = true) }
                    if (debAnchor != null) {
                        lines.filter { it.top >= debAnchor.top - 10 && it.top <= debAnchor.bottom + 180 }
                            .forEach { appendLine(it.text) }
                    }
                }
                UpiAppSource.BHIM -> {
                    val debAnchor = lines.firstOrNull { it.text.contains("Debited account", ignoreCase = true) || it.text.contains("Credited account", ignoreCase = true) }
                    if (debAnchor != null) {
                        lines.filter { it.top >= debAnchor.top - 10 && it.top <= debAnchor.bottom + 180 }
                            .forEach { appendLine(it.text) }
                    }
                }
                UpiAppSource.GPAY -> {
                    // GPay has "ICICI Bank 9012" and "From: NAME (ICICI Bank)"
                    lines.filter { !it.text.contains("@") && !it.text.startsWith("To:", ignoreCase = true) }
                        .forEach { appendLine(it.text) }
                }
                UpiAppSource.PAYTM -> {
                    // Paytm shows "From: NAME", "UPI ID: ***@ptyes", then "Union Bank Of India -" and "6432" (sometimes wrapped across 2 lines)
                    val fromAnchor = lines.firstOrNull { it.text.startsWith("From:", ignoreCase = true) }
                    val candidateLines = if (fromAnchor != null) {
                        lines.filter {
                            it.top >= fromAnchor.top - 10 &&
                                it.top <= fromAnchor.bottom + 260 &&
                                !it.text.contains("@") &&
                                !it.text.contains("powered by", ignoreCase = true) &&
                                !it.text.contains("upi ref", ignoreCase = true)
                        }
                    } else {
                        lines.filter { !it.text.contains("@") && !it.text.contains("powered by", ignoreCase = true) }
                    }
                    // Join with space so "Union Bank Of India -" + "6432" matches cleanly as "Union Bank Of India - 6432"
                    append(candidateLines.joinToString(" ") { it.text })
                }
                else -> append(lines.filter { !it.text.contains("@") && !it.text.contains("powered by", ignoreCase = true) }.joinToString(" ") { it.text })
            }
        }.ifBlank { fullText }

        val upperRegion = accountRegionText.uppercase(Locale.US)
        val bankHint = knownBanks.firstOrNull { upperRegion.contains(it) }

        val maskedMatch = maskedAccountRegex.find(accountRegionText)
        val lastDigits = maskedMatch?.groupValues?.get(1)
            ?: bankWithLast4Regex.find(accountRegionText)?.groupValues?.get(1)

        // Detect RuPay / Credit Card prefix mask like "652868XXXXXXXX08" (starts with 6-digit BIN + XXXXXXXX + 2 digits)
        val looksLikeCardMask = Regex("""\b[456][0-9]{5}[X*]{6,10}[0-9]{2,4}\b""").containsMatchIn(accountRegionText)

        var bestAccount: Account? = null
        var bestScore = 0

        for (acc in accounts) {
            var score = 0
            val accUpper = acc.name.uppercase(Locale.US)
            val accDigits = acc.lastFourDigits.trim()

            if (!lastDigits.isNullOrBlank() && accDigits.isNotBlank()) {
                when {
                    accDigits == lastDigits -> score += 30
                    lastDigits.length >= 2 && accDigits.endsWith(lastDigits) -> score += 20
                    accDigits.length >= 2 && lastDigits.endsWith(accDigits) -> score += 16
                }
            }
            if (bankHint != null && accUpper.contains(bankHint)) {
                score += 14
            }
            if (looksLikeCardMask && acc.type == AccountType.CREDIT_CARD) {
                score += 10
            } else if (!looksLikeCardMask && bankHint != null && acc.type == AccountType.BANK) {
                score += 4
            }

            if (score > bestScore) {
                bestScore = score
                bestAccount = acc
            }
        }

        return if (bestScore > 0) bestAccount?.id else accounts.firstOrNull { it.type == AccountType.BANK }?.id ?: accounts.first().id
    }

    // --- SPATIAL LAYOUT HELPERS ---

    private fun linesBelowInColumn(
        lines: List<OcrLine>,
        anchor: OcrLine,
        maxDeltaY: Int,
        imgW: Int
    ): List<OcrLine> {
        val leftTolerance = (imgW * 0.16f).toInt().coerceIn(28, 120)
        return lines.filter { candidate ->
            candidate !== anchor &&
                candidate.top >= anchor.bottom - 4 &&
                candidate.top <= anchor.bottom + maxDeltaY &&
                abs(candidate.left - anchor.left) <= leftTolerance
        }.sortedBy { it.top }
    }
}
