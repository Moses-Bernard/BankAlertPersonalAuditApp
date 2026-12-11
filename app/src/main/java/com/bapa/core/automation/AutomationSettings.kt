package com.bapa.core.automation
import android.content.Context

class AutomationSettings(context: Context) {
    val prefs = context.getSharedPreferences("bapa_automation", Context.MODE_PRIVATE)
    fun enabled(key: String) = prefs.getBoolean(key, true)
    fun set(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    val consent get() = prefs.getBoolean("consent", false)
    fun activate(start: Long) { check(prefs.edit().putLong("historyStart", start).putLong("checkpoint", start).putBoolean("consent", true).commit()) }
    fun pause() { prefs.edit().putBoolean("consent", false).apply() }
    companion object {
        val options = linkedMapOf("live" to "Live SMS monitoring", "import" to "Automatic transaction import", "sync" to "Background synchronisation", "audit" to "Automatic financial audit", "discrepancy" to "Discrepancy notifications", "discovery" to "New account detection", "transaction" to "Transaction notifications")
    }
}
