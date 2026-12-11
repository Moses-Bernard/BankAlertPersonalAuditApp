package com.bapa.domain.audit

import com.bapa.domain.model.TransactionDirection
import com.bapa.domain.model.TransactionType

class AuditEngine(private val duplicateWindowMillis: Long = 120_000L) {
    init { require(duplicateWindowMillis >= 0) }

    fun audit(accountId: String, observations: List<AuditObservation>): AuditSummary {
        require(accountId.isNotBlank())
        require(observations.all { it.transaction.accountId == accountId }) {
            "Audit must contain only the selected account"
        }
        val findings = mutableListOf<AuditFinding>()
        val valid = mutableListOf<AuditObservation>()
        val seen = mutableSetOf<String>()
        var credits = 0L
        var debits = 0L
        var charges = 0L
        var reconciled = 0

        for (o in observations) {
            val t = o.transaction
            if (t.transactionId.isBlank() || t.amountKobo <= 0 || t.occurredAt <= 0 ||
                t.direction == TransactionDirection.UNKNOWN) {
                findings += AuditFinding(AuditFindingType.INVALID_TRANSACTION,
                    listOf(t.transactionId), "Invalid amount, direction, identity or timestamp")
                continue
            }
            if (!seen.add(t.transactionId)) {
                findings += AuditFinding(AuditFindingType.POSSIBLE_DUPLICATE,
                    listOf(t.transactionId), "Repeated transaction identity; counted once")
                continue
            }
            valid += o
            if (t.direction == TransactionDirection.CREDIT) credits = Math.addExact(credits, t.amountKobo)
            else {
                debits = Math.addExact(debits, t.amountKobo)
                if (t.transactionType == TransactionType.BANK_CHARGE)
                    charges = Math.addExact(charges, t.amountKobo)
            }

            val opening = t.openingBalanceKobo
            val closing = t.closingBalanceKobo
            if (opening != null && closing != null && o.balanceKind == BalanceKind.LEDGER) {
                val expected = BalanceReconciler.expected(opening, t.amountKobo, t.direction)
                if (expected == null) {
                    findings += AuditFinding(AuditFindingType.INSUFFICIENT_EVIDENCE,
                        listOf(t.transactionId), "Arithmetic outside supported range")
                } else if (expected != closing) {
                    findings += AuditFinding(AuditFindingType.ARITHMETIC_MISMATCH,
                        listOf(t.transactionId), "Recorded opening and closing ledger balances do not reconcile",
                        BalanceReconciler.difference(closing, expected))
                }
            }
        }

        val sorted = valid.sortedBy { it.transaction.occurredAt }
        for (i in sorted.indices) {
            val a = sorted[i].transaction
            for (j in i + 1 until sorted.size) {
                val b = sorted[j].transaction
                if (b.occurredAt - a.occurredAt > duplicateWindowMillis) break
                if (a.amountKobo == b.amountKobo && a.direction == b.direction) {
                    findings += AuditFinding(AuditFindingType.POSSIBLE_DUPLICATE,
                        listOf(a.transactionId, b.transactionId),
                        "Same amount and direction within review window; may be legitimate")
                }
            }
        }
        // References can identify possible duplicates even outside the time window.
        sorted.filter { !it.transaction.transactionReference.isNullOrBlank() }
            .groupBy { it.transaction.transactionReference!!.trim() }
            .values.filter { it.size > 1 }.forEach { group ->
                findings += AuditFinding(AuditFindingType.POSSIBLE_DUPLICATE,
                    group.map { it.transaction.transactionId }, "Repeated transaction reference")
            }

        val groups = sorted.groupBy { it.transaction.occurredAt }.values.toList()
        for (group in groups) {
            if (group.size > 1) findings += AuditFinding(AuditFindingType.AMBIGUOUS_ORDER,
                group.map { it.transaction.transactionId },
                "Identical timestamps; sequence not assumed")
        }
        if (findings.none { it.type == AuditFindingType.INVALID_TRANSACTION }) {
            val points = BalanceTimeline.reconstruct(accountId, observations)
            val byTime = sorted.groupBy { it.transaction.occurredAt }
            for (point in points) {
                if (point.reportedKobo == null) continue
                val from = point.previousAt
                if (from == null || point.expectedKobo == null || point.differenceKobo == null) {
                    if (point.occurredAt != sorted.firstOrNull()?.transaction?.occurredAt)
                        findings += AuditFinding(AuditFindingType.INSUFFICIENT_EVIDENCE, listOf(point.transactionId), "Missing or non-comparable balance observations")
                    continue
                }
                val ids = listOfNotNull(byTime[from]?.singleOrNull()?.transaction?.transactionId, point.transactionId)
                if (point.differenceKobo == 0L) reconciled++
                else findings += AuditFinding(AuditFindingType.UNEXPLAINED_MOVEMENT, ids,
                    "Reported balances differ from expected movement; missing alerts, holds or other causes are possible", point.differenceKobo)
            }
        }
        return AuditSummary(accountId, valid.size, credits, debits, charges, reconciled, findings.toList())
    }
}
