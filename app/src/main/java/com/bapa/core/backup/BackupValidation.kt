package com.bapa.core.backup
import org.json.JSONObject
import org.json.JSONArray
import com.bapa.domain.model.*
import com.bapa.domain.audit.*

internal object BackupValidation {
    fun rows(root: JSONObject, name: String): List<JSONArray> = root.getJSONArray(name).let { a -> (0 until a.length()).map { a.getJSONArray(it) } }
    fun check(root: JSONObject) {
        fun ids(name: String): Set<String> {
            val values = rows(root,name).map { it.getString(0) }
            require(values.all { it.isNotBlank() } && values.toSet().size == values.size) { "Invalid or duplicate record identity: $name" }
            return values.toSet()
        }
        fun flag(r: JSONArray, i: Int) = require(r.getLong(i) in 0L..1L) { "Invalid boolean value" }
        val banks = ids("banks"); val accounts = ids("bank_accounts"); val transactions = ids("transactions"); val findings = ids("audit_history")
        ids("sms_evidence"); ids("audit_history_events")
        rows(root,"banks").forEach { flag(it,2) }
        rows(root,"bank_accounts").forEach { require(it.getString(1) in banks); flag(it,5) }
        val txAccounts = rows(root,"transactions").associate { it.getString(0) to it.getString(1) }
        rows(root,"transactions").forEach {
            require(it.getString(1) in accounts && it.getLong(2) > 0) { "Invalid transaction account or amount" }
            TransactionDirection.valueOf(it.getString(3)); TransactionType.valueOf(it.getString(4)); TransactionSource.valueOf(it.getString(12)); flag(it,14)
            if (!it.isNull(15)) require(it.getString(15) != it.getString(0) && txAccounts[it.getString(15)] == it.getString(1)) { "Invalid reversal reference" }
        }
        val reversals = rows(root,"transactions").filter { !it.isNull(15) }.associate { it.getString(0) to it.getString(15) }
        val checked = mutableSetOf<String>()
        for (start in reversals.keys) {
            val path = mutableSetOf<String>()
            var node: String? = start
            while (node != null && node !in checked) {
                require(path.add(node)) { "Cyclic reversal reference" }
                node = reversals[node]
            }
            checked.addAll(path)
        }
        rows(root,"sms_evidence").forEach {
            require(it.getString(4) in setOf("READY","REVIEW","IMPORTED")); BalanceKind.valueOf(it.getString(7))
            if (!it.isNull(5)) require(it.getString(5) in transactions)
            if (it.getString(4) == "IMPORTED") require(!it.isNull(5))
        }
        val statuses = setOf("OPEN","ACKNOWLEDGED","RESOLVED","NOT_CURRENT")
        rows(root,"audit_history").forEach { require(it.getString(1) in accounts); AuditFindingType.valueOf(it.getString(2)); require(it.getString(5) in statuses) }
        rows(root,"audit_history_events").forEach { require(it.getString(1) in findings); require(it.getString(2) in statuses) }
    }
}
