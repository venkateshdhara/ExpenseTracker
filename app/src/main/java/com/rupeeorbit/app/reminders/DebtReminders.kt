package com.rupeeorbit.app.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rupeeorbit.app.MainActivity
import com.rupeeorbit.app.R
import com.rupeeorbit.app.model.Debt
import com.rupeeorbit.app.model.DebtType
import com.rupeeorbit.app.util.Formatters

object NotificationHelper {
    const val CHANNEL_DEBT = "rupee_orbit_debt_reminders"
    const val CHANNEL_SMS = "rupee_orbit_sms_auto"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val debtChannel = NotificationChannel(
            CHANNEL_DEBT,
            "Debt & EMI Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminders for money lent to or borrowed from friends"
        }
        val smsChannel = NotificationChannel(
            CHANNEL_SMS,
            "Auto SMS Transactions",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when bank or UPI SMS transactions are auto-recorded"
        }
        manager.createNotificationChannel(debtChannel)
        manager.createNotificationChannel(smsChannel)
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        message: String
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Ignored if notification permission was revoked
        }
    }
}

object DebtReminderScheduler {
    fun schedule(context: Context, debt: Debt) {
        val dueMillis = debt.dueDateMillis ?: return
        if (!debt.reminderEnabled || debt.isSettled) {
            cancel(context, debt.id)
            return
        }
        val triggerAt = dueMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        val intent = Intent(context, DebtReminderReceiver::class.java).apply {
            putExtra("debt_id", debt.id)
            putExtra("person_name", debt.personName)
            putExtra("debt_type", debt.type.name)
            putExtra("amount", debt.amount)
            putExtra("note", debt.note)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            (20_000 + debt.id).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    fun cancel(context: Context, debtId: Long) {
        val intent = Intent(context, DebtReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            (20_000 + debtId).toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(pi)
        }
    }
}

class DebtReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val debtId = intent.getLongExtra("debt_id", 0L)
        val person = intent.getStringExtra("person_name") ?: "Friend"
        val typeName = intent.getStringExtra("debt_type") ?: DebtType.LENT.name
        val amount = intent.getDoubleExtra("amount", 0.0)
        val note = intent.getStringExtra("note").orEmpty()
        val type = runCatching { DebtType.valueOf(typeName) }.getOrDefault(DebtType.LENT)

        val title = if (type == DebtType.LENT) {
            "Collect ${Formatters.rupee(amount)} from $person"
        } else {
            "Pay back ${Formatters.rupee(amount)} to $person"
        }
        val body = if (note.isNotBlank()) "RupeeOrbit Reminder • $note" else "RupeeOrbit Debt Reminder"
        NotificationHelper.showNotification(
            context = context,
            channelId = NotificationHelper.CHANNEL_DEBT,
            notificationId = (30_000 + debtId).toInt(),
            title = title,
            message = body
        )
    }
}

object CreditCardBillReminderScheduler {
    // Schedules daily reminders starting 3 days before Payment Due Date (daysBefore = 3, 2, 1, 0)
    fun scheduleForCard(context: Context, card: com.rupeeorbit.app.model.Account) {
        cancelForCard(context, card.id)
        if (card.type != com.rupeeorbit.app.model.AccountType.CREDIT_CARD) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val dueDay = card.dueDay.coerceIn(1, 28)

        // Find the upcoming due date (this month or next month) at 9:00 AM
        val dueCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, dueDay)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis < now) {
                add(java.util.Calendar.MONTH, 1)
            }
        }

        // Schedule reminders for 3 days before, 2 days before, 1 day before, and on the Due Date itself
        for (daysBefore in listOf(3, 2, 1, 0)) {
            val triggerCal = java.util.Calendar.getInstance().apply {
                timeInMillis = dueCal.timeInMillis
                add(java.util.Calendar.DAY_OF_MONTH, -daysBefore)
            }
            if (triggerCal.timeInMillis <= now) continue
            val reqCode = (50_000 + card.id * 10 + daysBefore).toInt()
            val intent = Intent(context, CreditCardBillReminderReceiver::class.java).apply {
                putExtra("card_id", card.id)
                putExtra("days_before", daysBefore)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerCal.timeInMillis, pi)
        }
    }

    fun cancelForCard(context: Context, cardId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (daysBefore in listOf(3, 2, 1, 0)) {
            val reqCode = (50_000 + cardId * 10 + daysBefore).toInt()
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, CreditCardBillReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) alarmManager.cancel(pi)
        }
    }
}

class CreditCardBillReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cardId = intent.getLongExtra("card_id", 0L)
        val daysBefore = intent.getIntExtra("days_before", 0)
        if (cardId == 0L) return

        val db = com.rupeeorbit.app.data.RupeeOrbitDatabase(context)
        val card = db.getAllAccounts().firstOrNull {
            it.id == cardId && it.type == com.rupeeorbit.app.model.AccountType.CREDIT_CARD
        } ?: return

        // Smart Paid Check: if outstanding due is <= 0 OR bill payment transfer was already logged after last statement date, skip!
        if (card.balance <= 0.0) return

        val lastStmtStart = java.util.Calendar.getInstance().apply {
            val today = get(java.util.Calendar.DAY_OF_MONTH)
            val stmtDay = card.billingDay.coerceIn(1, 28)
            if (today < stmtDay) add(java.util.Calendar.MONTH, -1)
            set(java.util.Calendar.DAY_OF_MONTH, stmtDay)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
        }.timeInMillis

        val alreadyPaidThisCycle = db.getAllTransactions().any { tx ->
            tx.timestamp >= lastStmtStart &&
                ((tx.type == com.rupeeorbit.app.model.TransactionType.TRANSFER && tx.toAccountId == card.id) ||
                    (tx.type == com.rupeeorbit.app.model.TransactionType.INCOME && tx.accountId == card.id && tx.amount >= card.balance))
        }
        if (alreadyPaidThisCycle) return

        val urgency = when (daysBefore) {
            0 -> "Due TODAY"
            1 -> "Due TOMORROW"
            else -> "Due in $daysBefore days"
        }
        NotificationHelper.showNotification(
            context = context,
            channelId = NotificationHelper.CHANNEL_DEBT,
            notificationId = (60_000 + card.id).toInt(),
            title = "${card.name} Bill $urgency",
            message = "Outstanding ${Formatters.rupee(card.balance)} • Payment Due Day: ${card.dueDay}. Tap to pay & record transfer."
        )
    }
}
