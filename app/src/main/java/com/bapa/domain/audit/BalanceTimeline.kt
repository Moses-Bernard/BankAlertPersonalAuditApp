package com.bapa.domain.audit

import com.bapa.domain.model.TransactionDirection

data class BalanceCheckpoint(val transactionId: String, val occurredAt: Long,
    val reportedKobo: Long?, val kind: BalanceKind, val inferredOpeningKobo: Long?,
    val expectedKobo: Long?, val differenceKobo: Long?, val previousAt: Long?)

/** Derived evidence only; never creates transactions or changes reported balances. */
object BalanceTimeline {
    fun reconstruct(accountId: String, observations: List<AuditObservation>): List<BalanceCheckpoint> {
        require(accountId.isNotBlank() && observations.all { it.transaction.accountId == accountId })
        val result = mutableListOf<BalanceCheckpoint>()
        var anchor: AuditObservation? = null
        var running: Long? = null
        var first = true
        val unique = observations.groupBy { it.transaction.transactionId }
        for (group in observations.sortedBy { it.transaction.occurredAt }.groupBy { it.transaction.occurredAt }.values) {
            val o = group.singleOrNull()
            if (o == null) { anchor = null; running = null; first = false; continue }
            val t = o.transaction
            val valid = t.transactionId.isNotBlank() && unique[t.transactionId]?.size == 1 && t.occurredAt > 0 && t.amountKobo > 0 && t.direction != TransactionDirection.UNKNOWN
            val reported = o.reportedBalanceKobo
            val inferred = if (first && valid && reported != null) runCatching {
                if (t.direction == TransactionDirection.CREDIT) Math.subtractExact(reported, t.amountKobo)
                else Math.addExact(reported, t.amountKobo)
            }.getOrNull() else null
            val p = anchor
            val compatible = p != null && (reported == null || BalanceReconciler.comparable(p, o))
            val expected = if (valid && compatible) running?.let { BalanceReconciler.expected(it, t.amountKobo, t.direction) } else null
            result += BalanceCheckpoint(t.transactionId, t.occurredAt, reported, o.balanceKind, inferred,
                expected, if (expected != null && reported != null) BalanceReconciler.difference(reported, expected) else null,
                if (expected != null) p?.transaction?.occurredAt else null)
            if (!valid || (reported != null && o.balanceKind == BalanceKind.UNKNOWN)) { anchor = null; running = null }
            else if (reported != null) { anchor = o; running = reported }
            else { running = expected; if (running == null) anchor = null }
            first = false
        }
        return result
    }
}
