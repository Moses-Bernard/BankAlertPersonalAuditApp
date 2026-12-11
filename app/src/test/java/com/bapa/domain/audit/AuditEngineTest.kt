package com.bapa.domain.audit

import com.bapa.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class AuditEngineTest {
    private val engine = AuditEngine()
    private fun obs(id: String, time: Long, amount: Long, balance: Long?,
                    direction: TransactionDirection = TransactionDirection.DEBIT,
                    type: TransactionType = TransactionType.TRANSFER,
                    kind: BalanceKind = BalanceKind.AVAILABLE,
                    opening: Long? = null, reference: String? = null): AuditObservation {
        val t = BankTransaction(id, "a", amount, direction, type, "Test", null,
            reference, time, time, opening, balance, TransactionSource.SMS,
            null, false, null, null)
        return AuditObservation(t, balance, kind)
    }
    private fun audit(vararg items: AuditObservation) = engine.audit("a", items.toList())

    @Test fun emptyAccount() {
        assertEquals(0, audit().transactionCount)
    }
    @Test fun debitAndCommissionReconcile() {
        val result = audit(obs("transfer", 1000, 821700, 10266448),
            obs("fee", 2000, 2500, 10263948, type = TransactionType.BANK_CHARGE))
        assertEquals(1, result.reconciledPairs)
        assertEquals(824200L, result.totalDebitsKobo)
        assertEquals(2500L, result.bankChargesKobo)
    }
    @Test fun creditReconciles() {
        val r = audit(obs("a", 1000, 100, 1000),
            obs("b", 2000, 500, 1500, TransactionDirection.CREDIT))
        assertEquals(1, r.reconciledPairs)
        assertEquals(500L, r.totalCreditsKobo)
    }
    @Test fun unexplainedMovementIsNotBankError() {
        val r = audit(obs("a", 1000, 100, 1000), obs("b", 2000, 200, 700))
        val f = r.findings.single { it.type == AuditFindingType.UNEXPLAINED_MOVEMENT }
        assertEquals(-100L, f.differenceKobo)
        assertFalse(r.findings.any { it.type == AuditFindingType.ARITHMETIC_MISMATCH })
    }
    @Test fun sameTimestampIsAmbiguous() {
        val r = audit(obs("a", 1000, 821700, 10266448), obs("b", 1000, 2500, 10263948))
        assertEquals(0, r.reconciledPairs)
        assertTrue(r.findings.any { it.type == AuditFindingType.AMBIGUOUS_ORDER })
        assertEquals(2, r.transactionCount)
    }
    @Test fun inputOrderDoesNotMatter() {
        val r = audit(obs("b", 2000, 200, 800), obs("a", 1000, 100, 1000))
        assertEquals(1, r.reconciledPairs)
    }
    @Test fun differentBalanceKindsNotCompared() {
        val r = audit(obs("a", 1000, 100, 1000), obs("b", 2000, 200, 800, kind = BalanceKind.LEDGER))
        assertTrue(r.findings.any { it.type == AuditFindingType.INSUFFICIENT_EVIDENCE })
    }
    @Test fun missingBalance() {
        val r = audit(obs("a", 1000, 100, null), obs("b", 2000, 200, 800))
        assertEquals(0, r.reconciledPairs)
        assertTrue(r.findings.any { it.type == AuditFindingType.INSUFFICIENT_EVIDENCE })
    }
    @Test fun possibleDuplicateRetainsBoth() {
        val r = audit(obs("a", 1000, 100, 1000), obs("b", 2000, 100, 900))
        assertTrue(r.findings.any { it.type == AuditFindingType.POSSIBLE_DUPLICATE })
        assertEquals(200L, r.totalDebitsKobo)
    }
    @Test fun repeatedIdentityCountedOnce() {
        val a = obs("a", 1000, 100, 1000)
        assertEquals(100L, audit(a, a).totalDebitsKobo)
    }
    @Test fun referenceOutsideWindow() {
        val r = audit(obs("a", 1000, 100, 1000, reference = "REF"),
            obs("b", 999999, 200, 800, reference = "REF"))
        assertTrue(r.findings.any { it.type == AuditFindingType.POSSIBLE_DUPLICATE })
    }
    @Test fun explicitLedgerMismatch() {
        val r = audit(obs("a", 1000, 100, 800, kind = BalanceKind.LEDGER, opening = 1000))
        assertTrue(r.findings.any { it.type == AuditFindingType.ARITHMETIC_MISMATCH })
    }
    @Test fun invalidAmount() {
        val r = audit(obs("a", 1000, 0, 1000))
        assertEquals(0, r.transactionCount)
        assertTrue(r.findings.any { it.type == AuditFindingType.INVALID_TRANSACTION })
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsMixedAccounts() {
        val a = obs("a", 1000, 100, 1000)
        audit(a.copy(transaction = a.transaction.copy(accountId = "other")))
    }
}
