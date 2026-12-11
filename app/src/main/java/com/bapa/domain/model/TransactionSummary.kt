
package com.bapa.domain.model

data class TransactionSummary(
    val accountId: String,
    val transactionCount: Int,
    val totalCreditsKobo: Long,
    val totalDebitsKobo: Long
) {
    val netMovementKobo: Long
        get() = totalCreditsKobo - totalDebitsKobo
}
