package com.rupeeorbit.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.rupeeorbit.app.data.BackupManager
import com.rupeeorbit.app.data.GoogleDriveApiClient
import com.rupeeorbit.app.data.RupeeOrbitDatabase
import com.rupeeorbit.app.data.RupeeOrbitRepository
import com.rupeeorbit.app.model.AccountType
import com.rupeeorbit.app.util.Formatters
import java.util.Calendar

object DailyDriveBackupScheduler {
    private const val REQ_CODE = 70_001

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

                // 1. Primary: Direct Google Drive REST API v3 -> My Drive / RupeeOrbit_backup / RupeeOrbit_Backup.json
                val uploadedViaApi = runCatching {
                    val auth = GoogleDriveApiClient.authorizeBlocking(appCtx, googleEmail)
                    val token = auth.accessToken
                    if (!auth.hasResolution() && !token.isNullOrBlank()) {
                        val json = BackupManager.buildBackupJsonString(snapshot)
                        GoogleDriveApiClient.uploadBackupToFolder(token, json)
                        repo.recordBackupTimestamp(
                            "Auto-backed up ${Formatters.dateTimeShort(System.currentTimeMillis())} • Drive/RupeeOrbit_backup"
                        )
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)

                // 2. Fallback: Persisted SAF URI if Drive API consent isn't configured yet
                if (!uploadedViaApi) {
                    val uriStr = db.getSetting("backup_file_uri", "")
                    if (uriStr.isNotBlank()) {
                        runCatching {
                            BackupManager.exportFullBackupJson(appCtx, Uri.parse(uriStr), snapshot)
                            repo.recordBackupTimestamp(
                                "Auto-backed up ${Formatters.dateTimeShort(System.currentTimeMillis())} • RupeeOrbit_Backup.json"
                            )
                        }
                    }
                }
                // Schedule next day's 8:00 AM backup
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
