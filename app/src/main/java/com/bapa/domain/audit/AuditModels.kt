package com.bapa.domain.audit

import com.bapa.domain.model.BankTransaction

enum class BalanceKind { LEDGER, AVAILABLE, UNKNOWN }
enum class AuditFindingType {
    ARITHMETIC_MISMATCH, UNEXPLAINED_MOVEMENT, POSSIBLE_DUPLICATE,
    AMBIGUOUS_ORDER, INSUFFICIENT_EVIDENCE, INVALID_TRANSACTION
}
data class AuditObservation(
    val transaction: BankTransaction,
    val reportedBalanceKobo: Long? = transaction.closingBalanceKobo,
    val balanceKind: BalanceKind = BalanceKind.UNKNOWN
)
data class AuditFinding(
    val type: AuditFindingType,
    val transactionIds: List<String>,
    val explanation: String,
    val differenceKobo: Long? = null
)
data class AuditSummary(
    val accountId: String,
    val transactionCount: Int,
    val totalCreditsKobo: Long,
    val totalDebitsKobo: Long,
    val bankChargesKobo: Long,
    val reconciledPairs: Int,
    val findings: List<AuditFinding>
)
