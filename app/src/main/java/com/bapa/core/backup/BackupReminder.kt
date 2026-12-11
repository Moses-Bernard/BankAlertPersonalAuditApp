package com.bapa.core.backup
import android.content.Context
import androidx.work.*
import com.bapa.core.notification.BapaNotifications
import java.util.concurrent.TimeUnit

class BackupReminder(context: Context, params: WorkerParameters): Worker(context,params) {
    override fun doWork(): Result {
        val p = applicationContext.getSharedPreferences("bapa_backup",0)
        val days = p.getInt("interval",7)
        val now = System.currentTimeMillis()
        val since = maxOf(p.getLong("last",0),p.getLong("reminderStart",now),p.getLong("lastReminder",0))
        if (days > 0 && now-since >= days*86400000L && BapaNotifications.post(applicationContext,"backup_reminders","Backup reminder","Open BAPA to create an encrypted backup.",104)) p.edit().putLong("lastReminder",now).apply()
        return Result.success()
    }
    companion object {
        fun schedule(context: Context) {
            val p = context.getSharedPreferences("bapa_backup",0)
            if (!p.contains("reminderStart")) p.edit().putLong("reminderStart",System.currentTimeMillis()).apply()
            val wm = WorkManager.getInstance(context)
            if (p.getInt("interval",7)==0) wm.cancelUniqueWork("bapa-backup-reminder")
            else wm.enqueueUniquePeriodicWork("bapa-backup-reminder",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<BackupReminder>(1,TimeUnit.DAYS).build())
        }
    }
}
