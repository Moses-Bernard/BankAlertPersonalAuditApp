
package com.bapa.domain.model

enum class TransactionDirection {
    DEBIT,
    CREDIT,
    UNKNOWN
}

enum class TransactionType {
    TRANSFER,
    WITHDRAWAL,
    PURCHASE,
    REFUND,
    REVERSAL,
    BANK_CHARGE,
    DEPOSIT,
    REPAYMENT,
    OTHER,
    UNKNOWN
}

enum class TransactionSource {
    SMS,
    MANUAL,
    CSV_IMPORT,
    UNKNOWN
}

data class BankTransaction(
    val transactionId: String,
    val accountId: String,
    val amountKobo: Long,
    val direction: TransactionDirection,
    val transactionType: TransactionType,
    val description: String,
    val counterparty: String?,
    val transactionReference: String?,
    val occurredAt: Long,
    val recordedAt: Long,
    val openingBalanceKobo: Long?,
    val closingBalanceKobo: Long?,
    val source: TransactionSource,
    val category: String?,
    val isReversed: Boolean,
    val reversalOfTransactionId: String?,
    val notes: String?
)
