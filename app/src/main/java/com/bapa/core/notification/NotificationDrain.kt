package com.bapa.core.notification
import android.content.Context
import androidx.work.*
import com.bapa.core.automation.AutomationSettings
import com.bapa.core.database.DatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
private val drainMutex = Mutex()
class NotificationDrain(context: Context, params: WorkerParameters): CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        drain(applicationContext)
        Result.success()
    } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.retry() }
    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("bapa-notification-drain", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<NotificationDrain>().build())
        }
        suspend fun drain(context: Context) = drainMutex.withLock { withContext(Dispatchers.IO) {
            val settings = AutomationSettings(context)
            if (!settings.consent) return@withContext
            val dao = DatabaseProvider.getDatabase(context).auditHistoryDao()
            for (row in dao.pending()) {
                val config = when (row.channel) {
                    "transactions" -> Triple("transaction", "Bank alerts imported", 101)
                    "accounts" -> Triple("discovery", "Account review required", 102)
                    "audit" -> Triple("discrepancy", "Balance discrepancy detected", 103)
                    else -> continue
                }
                if (!settings.enabled(config.first)) { dao.delivered(row.channel, row.token); continue }
                if (BapaNotifications.post(context, row.channel, config.second, "Open BAPA to review records.", config.third)) dao.delivered(row.channel, row.token)
            }
        } }
    }
}
