package com.bapa.core.backup
import android.content.Context
import org.json.JSONObject
import com.bapa.domain.expenses.ExpenseCategory
import java.time.LocalDate

internal object BackupSettings {
    private val intervals = setOf(0,1,3,7,14,30)
    fun export(context: Context, root: JSONObject): JSONObject {
        val prefs = context.getSharedPreferences("bapa_ui",0)
        val ids = BackupValidation.rows(root,"bank_accounts").map { it.getString(0) }.toSet()
        val budgets = JSONObject()
        prefs.all.forEach { (k,v) -> if (v is Long && v > 0 && validKey(k,ids)) budgets.put(k,v) }
        return JSONObject().put("theme",prefs.getString("theme","System")).put("budgets",budgets)
            .put("interval",context.getSharedPreferences("bapa_backup",0).getInt("interval",7))
    }
    private fun validKey(key: String, ids: Set<String>): Boolean {
        val p = key.split(':')
        return p.size == 4 && p[0] == "budget" && p[1] in ids && runCatching { LocalDate.parse(p[2]).dayOfMonth == 1 && ExpenseCategory.valueOf(p[3]).name == p[3] }.getOrDefault(false)
    }
    fun validate(root: JSONObject) {
        if (!root.has("settings")) return
        val s = root.getJSONObject("settings")
        require(s.getString("theme") in setOf("System","Light","Dark"))
        require(s.get("interval") is Int && s.getInt("interval") in intervals)
        val ids = BackupValidation.rows(root,"bank_accounts").map { it.getString(0) }.toSet()
        val b = s.getJSONObject("budgets")
        b.keys().forEach { k -> require(validKey(k,ids) && (b.get(k) is Int || b.get(k) is Long) && b.getLong(k)>0) { "Invalid budget" } }
    }
    // Resolve legacy settings before the database replacement, retaining only matching account budgets.
    fun resolved(context: Context, root: JSONObject): JSONObject = root.optJSONObject("settings") ?: export(context, root)

    fun apply(context: Context, root: JSONObject) {
        val prefs = context.getSharedPreferences("bapa_ui",0)
        val edit = prefs.edit()
        prefs.all.keys.filter { it.startsWith("budget:") }.forEach { edit.remove(it) }
        val s = root.optJSONObject("settings")
        if (s != null) {
            edit.putString("theme",s.getString("theme"))
            val b = s.getJSONObject("budgets"); b.keys().forEach { edit.putLong(it,b.getLong(it)) }
        }
        check(edit.commit()) { "Financial records restored; settings write failed." }
        if (s != null) check(context.getSharedPreferences("bapa_backup",0).edit().putInt("interval",s.getInt("interval")).commit()) { "Financial records restored; reminder setting write failed." }
    }
}
