package com.rupeeorbit.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rupeeorbit.app.MainActivity
import com.rupeeorbit.app.R
import com.rupeeorbit.app.data.BackupManager
import com.rupeeorbit.app.data.GoogleDriveApiClient
import com.rupeeorbit.app.data.RupeeOrbitDatabase
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.model.AccountType
import com.rupeeorbit.app.util.Formatters
import java.util.Calendar

object DailyDriveBackupScheduler {
    private const val REQ_CODE = 70_001
    private const val BACKUP_REMINDER_NOTIF_ID = 70_002

    fun scheduleDaily8Am(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val nextRun = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now + 10_000L) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE,
            Intent(context, DailyDriveBackupReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextRun.timeInMillis, pi)
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_CODE,
            Intent(context, DailyDriveBackupReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) alarmManager.cancel(pi)
    }

    fun showDailyUploadReminder(context: Context, googleEmail: String) {
        NotificationHelper.ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_LAUNCH_DRIVE_BACKUP, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            BACKUP_REMINDER_NOTIF_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val msg = "Tap to upload ${GoogleDriveApiClient.BACKUP_FILE_NAME} directly to $googleEmail → ${GoogleDriveApiClient.BACKUP_FOLDER_NAME}."
        val notif = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_DEBT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Daily Google Drive Backup")
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(BACKUP_REMINDER_NOTIF_ID, notif) }
    }
}

class DailyDriveBackupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        Thread {
            try {
                val db = RupeeOrbitDatabase(appCtx)
                val googleEmail = db.getSetting("google_email", "")
                val enabled = db.getSetting("auto_backup_enabled", "true") == "true"
                if (googleEmail.isBlank() || !enabled) return@Thread

                val repo = RupeeOrbitRepository.getInstance(appCtx)
                val snapshot = repo.exportSnapshot()

                // If a verified Google Drive document URI was linked, overwrite it silently; otherwise send a 1-tap Drive upload reminder.
                val uriStr = db.getSetting("backup_file_uri", "")
                val parsedUri = uriStr.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                val synced = if (parsedUri != null && GoogleDriveApiClient.isGoogleDriveDocumentUri(parsedUri)) {
                    runCatching {
                        BackupManager.exportFullBackupJson(appCtx, parsedUri, snapshot)
                        repo.recordBackupTimestamp(
                            "Auto-backed up ${Formatters.dateTimeShort(System.currentTimeMillis())} • Drive/${GoogleDriveApiClient.BACKUP_FOLDER_NAME}"
                        )
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                if (!synced) {
                    DailyDriveBackupScheduler.showDailyUploadReminder(appCtx, googleEmail)
                }
                // Schedule next day's 8:00 AM reminder
                DailyDriveBackupScheduler.scheduleDaily8Am(appCtx)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val appCtx = context.applicationContext
        val db = RupeeOrbitDatabase(appCtx)
        if (db.getSetting("google_email", "").isNotBlank() && db.getSetting("auto_backup_enabled", "true") == "true") {
            DailyDriveBackupScheduler.scheduleDaily8Am(appCtx)
        }
        db.getAllAccounts()
            .filter { it.type == AccountType.CREDIT_CARD }
            .forEach { CreditCardBillReminderScheduler.scheduleForCard(appCtx, it) }
        db.getAllDebts()
            .filter { !it.isSettled && it.reminderEnabled && it.dueDateMillis != null }
            .forEach { DebtReminderScheduler.schedule(appCtx, it) }
    }
}
