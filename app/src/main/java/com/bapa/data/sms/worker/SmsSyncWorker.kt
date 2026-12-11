package com.bapa.data.sms.worker

import android.Manifest
import com.bapa.core.notification.NotificationDrain
import com.bapa.data.local.entity.NotificationOutbox
import java.util.UUID
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.work.*
import androidx.room.withTransaction
import com.bapa.core.automation.AutomationSettings
import com.bapa.core.database.DatabaseProvider
import com.bapa.data.repository.*
import com.bapa.data.sms.integration.*
import com.bapa.data.sms.model.*
import com.bapa.data.sms.registry.SmsParserRegistry
import com.bapa.data.sms.mapper.*
import com.bapa.domain.automation.AutomationPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
private val scanMutex = com.bapa.core.backup.BackupStore.maintenance

class SmsSyncWorker(context: Context, params: WorkerParameters): CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = scanMutex.withLock { withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val settings = AutomationSettings(ctx)
        val prefs = settings.prefs
        val trigger = inputData.getString("trigger") ?: "sync"
        fun allowed() = settings.consent && (if (trigger == "live") settings.enabled("live") else settings.enabled("sync") || trigger == "manual") && ctx.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        if (!allowed()) return@withContext Result.success()
        try {
            NotificationDrain.drain(ctx)
            val db = DatabaseProvider.getDatabase(ctx)
            val accounts = BankAccountRepositoryImpl(db.bankAccountDao())
            val tx = TransactionRepositoryImpl(db.transactionDao())
            val importer = SmsImportService(db, tx)
            val registry = SmsParserRegistry()
            val start = if (trigger == "manual") prefs.getLong("historyStart", 0) else AutomationPolicy.scanStart(prefs.getLong("checkpoint", 0), prefs.getLong("historyStart", 0))
            val end = System.currentTimeMillis()
            var count = 0
            var imported = 0
            var discovered = 0
            var newGaps = 0
            // Stream the provider cursor: no 500-message cap and no unrelated SMS persistence.
            ctx.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf("address", "body", "date"), "date >= ? AND date <= ?", arrayOf(start.toString(), end.toString()), "date ASC, _id ASC")?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (!allowed() || isStopped) return@withContext Result.success()
                    val message = SmsMessage(cursor.getString(0), cursor.getString(1) ?: continue, cursor.getLong(2))
                    count++
                    val result = registry.parse(message)
                    if (result is SmsParseResult.Unsupported) continue
                    if (result is SmsParseResult.Invalid) { importer.stage(message); continue }
                    val parsed = (result as SmsParseResult.Parsed).transaction
                    db.withTransaction {
                        val matches = accounts.getAllAccounts().filter { it.bankCode == parsed.bankCode && it.accountNumberMasked == parsed.accountNumberMasked && it.currencyCode == "NGN" }
                        if (matches.isEmpty() && !settings.enabled("discovery")) return@withTransaction
                        val existing = db.smsEvidenceDao().get(SmsEvidenceIdentity.of(message))
                        val evidence = importer.stage(message)
                        if (matches.isEmpty() && existing == null) {
                            discovered++
                            db.auditHistoryDao().enqueue(NotificationOutbox("accounts", UUID.randomUUID().toString()))
                        }
                        if (evidence.status == "IMPORTED") return@withTransaction
                        val target = matches.singleOrNull()
                        val valid = target != null && SmsTransactionMapper().map(parsed, target) is SmsMappingResult.Mapped
                        if (AutomationPolicy.mayImport(settings.enabled("import"), matches.size, valid) && target != null) {
                            if (importer.confirm(evidence.evidenceId, target).status == "IMPORTED") {
                                imported++
                                if (settings.enabled("transaction")) db.auditHistoryDao().enqueue(NotificationOutbox("transactions", UUID.randomUUID().toString()))
                            }
                        }
                    }
                }
            } ?: error("Inbox unavailable")
            if (settings.enabled("audit")) {
                val analysis = StoredAnalysisService(db, tx)
                accounts.getAllAccounts().forEach { a -> db.withTransaction { newGaps += AuditHistoryService(db).record(analysis.audit(a.accountId)) } }
            }
            check(prefs.edit().putLong("checkpoint", end).putLong("lastSuccess", end).putInt("lastScanned", count).putInt("lastImported", imported).putString("status", "Completed").commit())
            NotificationDrain.drain(ctx)
            Result.success()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            prefs.edit().putString("status", "Sync failed: ${e.javaClass.simpleName}").apply()
            if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    } }
}

object SmsSyncScheduler {
    fun schedule(context: Context) {
        val settings = AutomationSettings(context)
        val wm = WorkManager.getInstance(context)
        if (settings.consent && settings.enabled("sync")) {
            wm.enqueueUniquePeriodicWork("bapa-periodic", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SmsSyncWorker>(AutomationPolicy.INTERVAL_HOURS, TimeUnit.HOURS).build())
        } else wm.cancelUniqueWork("bapa-periodic")
    }
    fun enqueue(context: Context, trigger: String = "sync") {
        if (!AutomationSettings(context).consent) return
        val request = OneTimeWorkRequestBuilder<SmsSyncWorker>()
            .setInputData(workDataOf("trigger" to trigger))
            .setInitialDelay(if (trigger == "live") 10L else 0L, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("bapa-inbox", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
    fun pause(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork("bapa-periodic"); wm.cancelUniqueWork("bapa-inbox")
    }
}
