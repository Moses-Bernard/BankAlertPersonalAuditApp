package com.bapa.domain.automation

object AutomationPolicy {
    const val INTERVAL_HOURS = 6L
    const val OVERLAP_MS = 48L * 60 * 60 * 1000
    fun scanStart(checkpoint: Long, historyStart: Long): Long =
        maxOf(historyStart, (checkpoint - OVERLAP_MS).coerceAtLeast(0))
    fun mayImport(enabled: Boolean, matches: Int, valid: Boolean): Boolean =
        enabled && matches == 1 && valid
}
