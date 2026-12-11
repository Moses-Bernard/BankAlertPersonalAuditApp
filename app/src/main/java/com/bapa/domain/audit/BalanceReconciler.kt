package com.bapa.domain.audit

import com.bapa.domain.model.TransactionDirection

internal object BalanceReconciler {
    fun expected(opening: Long, amount: Long, direction: TransactionDirection): Long? {
        if (amount <= 0) return null
        return runCatching {
            when (direction) {
                TransactionDirection.CREDIT -> Math.addExact(opening, amount)
                TransactionDirection.DEBIT -> Math.subtractExact(opening, amount)
                else -> error("Unknown direction")
            }
        }.getOrNull()
    }

    fun difference(actual: Long, expected: Long): Long? =
        runCatching { Math.subtractExact(actual, expected) }.getOrNull()

    fun comparable(a: AuditObservation, b: AuditObservation): Boolean =
        a.balanceKind != BalanceKind.UNKNOWN && a.balanceKind == b.balanceKind &&
            a.reportedBalanceKobo != null && b.reportedBalanceKobo != null
}
