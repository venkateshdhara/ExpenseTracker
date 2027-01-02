package com.rupeeorbit.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.rupeeorbit.app.billing.SubscriptionManager
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.model.TransactionType
import com.rupeeorbit.app.reminders.NotificationHelper
import com.rupeeorbit.app.util.Formatters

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
        }
    }
}

object SmsInboxScanner {
    fun scanInbox(
        context: Context,
        repo: RupeeOrbitRepository,
        maxMessages: Int = 250,
        refreshAfter: Boolean = true
    ): Int {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return -1
        }
        val messages = mutableListOf<Triple<String, String, Long>>()
        val uri = Uri.parse("content://sms/inbox")
        val projection = arrayOf("address", "body", "date")
        context.contentResolver.query(uri, projection, null, null, "date DESC")?.use { cursor ->
            val addrIdx = cursor.getColumnIndex("address")
            val bodyIdx = cursor.getColumnIndex("body")
            val dateIdx = cursor.getColumnIndex("date")
            var count = 0
            while (cursor.moveToNext() && count < maxMessages) {
                count++
                val sender = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                messages.add(Triple(sender, body, date))
            }
        }
        return repo.recordBatchFromSms(messages, refresh = refreshAfter)
    }
}
