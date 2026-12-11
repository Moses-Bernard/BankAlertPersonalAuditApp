package com.bapa.core.backup
import androidx.room.withTransaction
import com.bapa.core.database.BapaDatabase
import org.json.JSONObject
import org.json.JSONArray
import android.content.Context
import com.bapa.core.automation.AutomationSettings
import com.bapa.data.sms.worker.SmsSyncScheduler
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BackupStore {
    val maintenance = Mutex()
    private data class Col(val name: String, val integer: Boolean, val nullable: Boolean)
    private data class Table(val name: String, val cols: List<Col>)
    private val tables = listOf(
        Table("banks", listOf(Col("bankCode", false, false), Col("bankName", false, false), Col("isEnabled", true, false), Col("createdAt", true, false), Col("updatedAt", true, false))),
        Table("bank_accounts", listOf(Col("accountId", false, false), Col("bankCode", false, false), Col("accountNumberMasked", false, false), Col("accountName", false, true), Col("currencyCode", false, false), Col("isActive", true, false), Col("createdAt", true, false), Col("updatedAt", true, false))),
        Table("transactions", listOf(Col("transactionId", false, false), Col("accountId", false, false), Col("amountKobo", true, false), Col("direction", false, false), Col("transactionType", false, false), Col("description", false, false), Col("counterparty", false, true), Col("transactionReference", false, true), Col("occurredAt", true, false), Col("recordedAt", true, false), Col("openingBalanceKobo", true, true), Col("closingBalanceKobo", true, true), Col("sourceType", false, false), Col("category", false, true), Col("isReversed", true, false), Col("reversalOfTransactionId", false, true), Col("notes", false, true))),
        Table("sms_evidence", listOf(Col("evidenceId", false, false), Col("sender", false, true), Col("originalBody", false, false), Col("receivedAt", true, false), Col("status", false, false), Col("transactionId", false, true), Col("reportedBalanceKobo", true, true), Col("balanceKind", false, false), Col("reason", false, true))),
        Table("audit_history", listOf(Col("findingId", false, false), Col("accountId", false, false), Col("type", false, false), Col("explanation", false, false), Col("differenceKobo", true, true), Col("status", false, false), Col("updatedAt", true, false), Col("proof", false, true))),
        Table("audit_history_events", listOf(Col("eventId", false, false), Col("findingId", false, false), Col("status", false, false), Col("occurredAt", true, false)))
    )
    suspend fun snapshot(db: BapaDatabase, context: Context? = null): ByteArray = db.withTransaction {
        val root = JSONObject().put("schema",6).put("createdAt",System.currentTimeMillis())
        val sql = db.openHelper.writableDatabase
        for (table in tables) {
            val rows = JSONArray()
            sql.query("SELECT ${table.cols.joinToString(",") { it.name }} FROM ${table.name}").use { c ->
                while(c.moveToNext()) {
                    val row = JSONArray()
                    table.cols.forEachIndexed { i, col -> row.put(if(c.isNull(i)) JSONObject.NULL else if(col.integer) c.getLong(i) else c.getString(i)) }
                    rows.put(row)
                }
            }
            root.put(table.name,rows)
        }
        if (context != null) root.put("settings", BackupSettings.export(context, root))
        root.toString().toByteArray(Charsets.UTF_8)
    }
    fun validate(bytes: ByteArray): JSONObject {
        val root = JSONObject(String(bytes,Charsets.UTF_8))
        require(root.getInt("schema") == 6) { "Unsupported database schema." }
        for(t in tables) {
            val rows = root.getJSONArray(t.name)
            for(i in 0 until rows.length()) {
                val row = rows.getJSONArray(i)
                require(row.length() == t.cols.size)
                t.cols.forEachIndexed { j,c ->
                    val v = row.get(j)
                    require(if(v == JSONObject.NULL) c.nullable else if(c.integer) v is Int || v is Long else v is String)
                }
            }
        }
        BackupValidation.check(root)
        BackupSettings.validate(root)
        return root
    }
    fun preview(root: JSONObject): String = tables.joinToString("\n") { "${it.name}: ${root.getJSONArray(it.name).length()}" }
    // Reserved outbox channel: notification drain ignores unknown channels.
    private const val SETTINGS_PENDING = "__restore_settings_v1"
    private suspend fun finishSettings(context: Context, db: BapaDatabase) {
        val pending = db.withTransaction {
            db.openHelper.writableDatabase.query("SELECT token FROM notification_outbox WHERE channel='__restore_settings_v1'").use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } ?: return
        BackupSettings.apply(context, JSONObject().put("settings", JSONObject(pending)))
        db.withTransaction {
            db.openHelper.writableDatabase.execSQL("DELETE FROM notification_outbox WHERE channel=? AND token=?", arrayOf(SETTINGS_PENDING,pending))
        }
    }
    suspend fun recover(context: Context, db: BapaDatabase) = maintenance.withLock {
        withContext(Dispatchers.IO) { finishSettings(context,db) }
    }
    suspend fun restore(context: Context, db: BapaDatabase, root: JSONObject) = maintenance.withLock {
        withContext(Dispatchers.IO) {
            finishSettings(context,db)
            validate(root.toString().toByteArray(Charsets.UTF_8))
            // Pause before any replacement. A failed restore deliberately leaves consent off.
            check(AutomationSettings(context).prefs.edit().putBoolean("consent",false).remove("checkpoint").remove("historyStart").commit())
            SmsSyncScheduler.pause(context)
            val settings = BackupSettings.resolved(context,root)
            db.withTransaction {
                val sql = db.openHelper.writableDatabase
                sql.execSQL("DELETE FROM notification_outbox")
                for(t in tables.asReversed()) sql.execSQL("DELETE FROM ${t.name}")
                for(t in tables) {
                    val rows = root.getJSONArray(t.name)
                    val insert = "INSERT INTO ${t.name} (${t.cols.joinToString(",") { it.name }}) VALUES (${t.cols.joinToString(",") { "?" }})"
                    for(i in 0 until rows.length()) {
                        val row = rows.getJSONArray(i)
                        sql.execSQL(insert, Array<Any?>(t.cols.size) { j -> row.get(j).let { if(it == JSONObject.NULL) null else it } })
                    }
                }
                for(query in listOf(
                    "PRAGMA foreign_key_check",
                    "SELECT 1 FROM sms_evidence e WHERE e.transactionId IS NOT NULL AND NOT EXISTS (SELECT 1 FROM transactions t WHERE t.transactionId=e.transactionId)",
                    "SELECT 1 FROM audit_history h WHERE NOT EXISTS (SELECT 1 FROM bank_accounts a WHERE a.accountId=h.accountId)",
                    "SELECT 1 FROM audit_history_events e WHERE NOT EXISTS (SELECT 1 FROM audit_history h WHERE h.findingId=e.findingId)"
                )) sql.query(query).use { check(!it.moveToFirst()) { "Backup contains invalid references." } }
                sql.execSQL("INSERT INTO notification_outbox(channel,token) VALUES (?,?)", arrayOf(SETTINGS_PENDING,settings.toString()))
            }
            finishSettings(context,db)
        }
    }
}
