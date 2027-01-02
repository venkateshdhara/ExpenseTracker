package com.rupeeorbit.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import com.rupeeorbit.app.billing.SubscriptionManager
import com.rupeeorbit.app.data.BalanceUpdateResult
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.data.SmsBatchImportResult
import com.rupeeorbit.app.model.Transaction
import com.rupeeorbit.app.model.TransactionType
import com.rupeeorbit.app.reminders.NotificationHelper
import com.rupeeorbit.app.util.Formatters
import org.json.JSONArray
import org.json.JSONObject

class SmsTransactionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val sender = messages.first().displayOriginatingAddress.orEmpty()
        val fullBody = messages.joinToString("") { it.messageBody.orEmpty() }
        val timestamp = messages.first().timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()

        val subManager = SubscriptionManager.getInstance(context)
        subManager.recomputeAccessState()
        if (subManager.uiState.value.access.isAppLocked) return

        val repo = RupeeOrbitRepository.getInstance(context)
        val recorded = repo.recordFromSms(sender, fullBody, timestamp)
        if (recorded != null) {
            val verb = if (recorded.type == TransactionType.INCOME) "Credited" else "Debited"
            NotificationHelper.showNotification(
                context = context,
                channelId = NotificationHelper.CHANNEL_SMS,
                notificationId = (40_000 + recorded.id).toInt(),
                title = "RupeeOrbit Auto-Logged: ${Formatters.rupee(recorded.amount)}",
                message = "$verb • ${recorded.title}"
            )
        } else {
            val balUpdate = repo.applyBalanceUpdateFromMessage(sender, fullBody, timestamp)
            if (balUpdate != null) {
                NotificationHelper.showNotification(
                    context = context,
                    channelId = NotificationHelper.CHANNEL_SMS,
                    notificationId = (45_000 + balUpdate.account.id).toInt(),
                    title = "Balance Synced: ${balUpdate.account.name}",
                    message = "Current balance updated to ${Formatters.rupee(balUpdate.newBalance)}"
                )
            }
        }
    }
}

object SmsInboxScanner {
    private const val TAG = "RupeeOrbitRCS"

    fun scanInbox(
        context: Context,
        repo: RupeeOrbitRepository,
        maxMessages: Int = 250,
        refreshAfter: Boolean = true
    ): SmsBatchImportResult? {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val messages = mutableListOf<Triple<String, String, Long>>()

        // 1. Standard SMS Inbox (content://sms/inbox)
        val smsUri = Uri.parse("content://sms/inbox")
        val projection = arrayOf("address", "body", "date")
        runCatching {
            context.contentResolver.query(smsUri, projection, null, null, "date DESC")?.use { cursor ->
                val addrIdx = cursor.getColumnIndex("address")
                val bodyIdx = cursor.getColumnIndex("body")
                val dateIdx = cursor.getColumnIndex("date")
                var count = 0
                while (cursor.moveToNext() && count < maxMessages) {
                    count++
                    val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    if (body.isNotBlank()) messages.add(Triple(sender, body, date))
                }
            }
        }

        // 2. RCS for Business (RBM) & MMS Inbox (content://mms/inbox + GSMA botmessage JSON parts)
        messages.addAll(readRcsMmsMessages(context, maxMessages = 120))

        return repo.recordBatchFromSms(messages, refresh = refreshAfter)
    }

    /**
     * Reads the latest few RCS/MMS inbox rows directly from content://mms/inbox.
     * Used as a real-time fallback when Google Messages posts a truncated RCS rich-card notification.
     */
    fun scanRecentRcsMms(
        context: Context,
        repo: RupeeOrbitRepository,
        limit: Int = 5
    ): Pair<Transaction?, BalanceUpdateResult?> {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return null to null
        }
        val recent = readRcsMmsMessages(context, maxMessages = limit)
        var latestTx: Transaction? = null
        var latestBal: BalanceUpdateResult? = null
        for ((sender, body, ts) in recent.sortedBy { it.third }) {
            val tx = repo.recordFromSms(sender, body, ts)
            if (tx != null) {
                latestTx = tx
            } else {
                val bal = repo.applyBalanceUpdateFromMessage(sender, body, ts)
                if (bal != null) latestBal = bal
            }
        }
        return latestTx to latestBal
    }

    private fun readRcsMmsMessages(
        context: Context,
        maxMessages: Int
    ): List<Triple<String, String, Long>> {
        val out = mutableListOf<Triple<String, String, Long>>()
        val resolver = context.contentResolver
        val mmsUri = Uri.parse("content://mms/inbox")
        runCatching {
            resolver.query(mmsUri, arrayOf("_id", "date"), null, null, "date DESC")?.use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val dateIdx = cursor.getColumnIndex("date")
                var scanned = 0
                while (cursor.moveToNext() && scanned < maxMessages) {
                    scanned++
                    val mmsId = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                    val rawDate = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val timestampMs = when {
                        rawDate <= 0L -> System.currentTimeMillis()
                        rawDate < 10_000_000_000L -> rawDate * 1000L // MMS dates are in seconds
                        else -> rawDate
                    }
                    val sender = queryMmsSender(context, mmsId)
                    // Skip personal 10-digit mobile senders immediately (keeps @rbm.goog, bank headers & shortcodes)
                    if (SmsParser.isPersonalMobileSender(sender)) continue

                    val body = extractMmsOrRcsBody(context, mmsId)
                    if (body.length >= 12) {
                        out.add(Triple(sender, body, timestampMs))
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "RCS/MMS inbox scan skipped: ${err.message}")
        }
        return out
    }

    private fun queryMmsSender(context: Context, mmsId: Long): String {
        val addrUri = Uri.parse("content://mms/$mmsId/addr")
        return runCatching {
            context.contentResolver.query(addrUri, arrayOf("address", "type"), "type=137", null, null)?.use { c ->
                val idx = c.getColumnIndex("address")
                if (c.moveToFirst() && idx >= 0) c.getString(idx).orEmpty().trim() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun extractMmsOrRcsBody(context: Context, mmsId: Long): String {
        val partUri = Uri.parse("content://mms/part")
        val texts = LinkedHashSet<String>()
        runCatching {
            context.contentResolver.query(
                partUri,
                arrayOf("_id", "ct", "text"),
                "mid=?",
                arrayOf(mmsId.toString()),
                null
            )?.use { c ->
                val idIdx = c.getColumnIndex("_id")
                val ctIdx = c.getColumnIndex("ct")
                val textIdx = c.getColumnIndex("text")
                while (c.moveToNext()) {
                    val partId = if (idIdx >= 0) c.getLong(idIdx) else continue
                    val ct = if (ctIdx >= 0) c.getString(ctIdx).orEmpty().lowercase() else ""
                    val inlineText = if (textIdx >= 0) c.getString(textIdx).orEmpty().trim() else ""

                    when {
                        ct == "text/plain" -> {
                            val resolved = inlineText.ifBlank { readPartStreamUtf8(context, partId) }
                            if (resolved.isNotBlank()) texts.add(resolved)
                        }
                        ct.contains("botmessage") || ct.contains("rcs") || ct.endsWith("+json") || ct == "application/json" -> {
                            val rawJson = inlineText.ifBlank { readPartStreamUtf8(context, partId) }
                            if (rawJson.isNotBlank()) {
                                extractGsmaRcsText(rawJson).takeIf { it.isNotBlank() }?.let { texts.add(it) }
                            }
                        }
                    }
                }
            }
        }
        return texts.joinToString("\n").trim()
    }

    private fun readPartStreamUtf8(context: Context, partId: Long): String {
        val uri = Uri.parse("content://mms/part/$partId")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText().trim()
            }.orEmpty()
        }.getOrDefault("")
    }

    /**
     * Extracts human-readable text from GSMA RCS Business Messaging (RBM) JSON payloads
     * (application/vnd.gsma.botmessage.v1.0+json): generalPurposeCard, generalPurposeCardCarousel,
     * and plain message text.
     */
    private fun extractGsmaRcsText(rawJson: String): String {
        val collected = LinkedHashSet<String>()
        runCatching {
            val root = JSONObject(rawJson)
            val msg = root.optJSONObject("message") ?: root
            msg.optString("text").trim().takeIf { it.isNotBlank() }?.let { collected.add(it) }

            fun collectCard(cardObj: JSONObject?) {
                if (cardObj == null) return
                val content = cardObj.optJSONObject("content") ?: cardObj
                content.optString("title").trim().takeIf { it.isNotBlank() }?.let { collected.add(it) }
                content.optString("description").trim().takeIf { it.isNotBlank() }?.let { collected.add(it) }
            }

            collectCard(msg.optJSONObject("generalPurposeCard"))
            msg.optJSONObject("generalPurposeCardCarousel")?.let { carousel ->
                val arr: JSONArray? = carousel.optJSONArray("content") ?: carousel.optJSONArray("contents")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        collectCard(arr.optJSONObject(i))
                    }
                }
            }
        }
        return collected.joinToString("\n")
    }
}
