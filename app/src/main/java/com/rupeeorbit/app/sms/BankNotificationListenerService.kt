package com.rupeeorbit.app.sms

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.rupeeorbit.app.billing.SubscriptionManager
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.model.TransactionType
import com.rupeeorbit.app.reminders.NotificationHelper
import com.rupeeorbit.app.util.Formatters

/**
 * Real-time listener for RCS for Business & bank messaging notifications (Google Messages, Samsung Messages, etc.).
 * Android isolates RCS chats from content://sms and SMS_RECEIVED broadcasts, so NotificationListenerService
 * is the official, Play-Store-compliant channel to capture RCS bank balance cards (e.g. HDFC Bank RCS)
 * and RCS transaction alerts automatically.
 */
class BankNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "RupeeOrbitRCS"

        // Strictly limited to messaging apps that deliver RCS / SMS bank messages (privacy-first)
        private val ALLOWED_MESSAGING_PACKAGES = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.miui.mms",
            "com.oneplus.mms",
            "com.oplus.mms",
            "com.vivo.message",
            "com.coloros.mms",
            "com.nothing.mms"
        )

        fun isNotificationAccessEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            if (flat.isBlank()) return false
            val target = ComponentName(context, BankNotificationListenerService::class.java).flattenToString()
            return flat.split(":").any {
                it.equals(target, ignoreCase = true) ||
                    it.startsWith("${context.packageName}/", ignoreCase = true)
            }
        }

        fun openNotificationAccessSettings(context: Context) {
            runCatching {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            activeNotifications?.forEach { sbn -> processNotification(sbn, allowMmsFallback = false) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        processNotification(sbn, allowMmsFallback = true)
    }

    private fun processNotification(sbn: StatusBarNotification, allowMmsFallback: Boolean) {
        val pkg = sbn.packageName.orEmpty()
        if (pkg !in ALLOWED_MESSAGING_PACKAGES) return
        if (sbn.isOngoing) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val extracted = extractSenderAndBody(extras)
        val sender = extracted?.first.orEmpty()
        val body = extracted?.second.orEmpty()

        val subManager = SubscriptionManager.getInstance(applicationContext)
        subManager.recomputeAccessState()
        if (subManager.uiState.value.access.isAppLocked) return

        val timestamp = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val repo = RupeeOrbitRepository.getInstance(applicationContext)

        if (body.length >= 12) {
            // 1. Check if the RCS notification is a completed bank debit/credit transaction alert
            val recorded = repo.recordFromSms(sender, body, timestamp)
            if (recorded != null) {
                Log.d(TAG, "Auto-logged RCS transaction: ${recorded.title} ₹${recorded.amount}")
                notifyLoggedTransaction(recorded.id, recorded.type, recorded.amount, recorded.title)
                return
            }

            // 2. Otherwise check if the RCS notification is an Account Balance card/message (e.g. HDFC Bank RCS)
            val balResult = repo.applyBalanceUpdateFromMessage(sender, body, timestamp)
            if (balResult != null) {
                Log.d(TAG, "Synced RCS balance for ${balResult.account.name}: ₹${balResult.newBalance}")
                notifySyncedBalance(balResult.account.id, balResult.account.name, balResult.newBalance)
                return
            }
        }

        // 3. Fallback for truncated Google Messages RCS rich-card notifications (e.g. preview says only "Account Balance"):
        // read the full GSMA botmessage JSON directly from content://mms/inbox shortly after arrival!
        if (allowMmsFallback && !SmsParser.isPersonalMobileSender(sender)) {
            Thread {
                runCatching {
                    Thread.sleep(600L)
                    val (tx, bal) = SmsInboxScanner.scanRecentRcsMms(applicationContext, repo, limit = 5)
                    if (tx != null) {
                        notifyLoggedTransaction(tx.id, tx.type, tx.amount, tx.title)
                    }
                    if (bal != null) {
                        notifySyncedBalance(bal.account.id, bal.account.name, bal.newBalance)
                    }
                }.onFailure { err ->
                    Log.w(TAG, "RCS MMS fallback check failed: ${err.message}")
                }
            }.start()
        }
    }

    private fun notifyLoggedTransaction(id: Long, type: TransactionType, amount: Double, title: String) {
        val verb = if (type == TransactionType.INCOME) "Credited" else "Debited"
        NotificationHelper.showNotification(
            context = applicationContext,
            channelId = NotificationHelper.CHANNEL_SMS,
            notificationId = (40_000 + id).toInt(),
            title = "RupeeOrbit Auto-Logged: ${Formatters.rupee(amount)}",
            message = "$verb • $title"
        )
    }

    private fun notifySyncedBalance(accountId: Long, accountName: String, newBalance: Double) {
        NotificationHelper.showNotification(
            context = applicationContext,
            channelId = NotificationHelper.CHANNEL_SMS,
            notificationId = (45_000 + accountId).toInt(),
            title = "Balance Synced: $accountName",
            message = "Current balance updated to ${Formatters.rupee(newBalance)}"
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSenderAndBody(extras: Bundle): Pair<String, String>? {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val sender = convTitle.ifBlank { title }

        val parts = LinkedHashSet<String>()
        if (title.isNotBlank()) parts.add(title)
        extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }

        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
            line?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }

        // Google Messages RCS uses MessagingStyle (EXTRA_MESSAGES Parcelable[]) for chat & RBM rich cards!
        val msgParcelables = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.mapNotNull { it as? Bundle }?.toTypedArray()
        }
        msgParcelables?.forEach { bundle ->
            bundle?.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        }

        if (parts.isEmpty()) return null
        return sender to parts.joinToString("\n")
    }
}
