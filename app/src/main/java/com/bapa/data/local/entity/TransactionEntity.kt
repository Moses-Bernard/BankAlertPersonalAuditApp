
package com.bapa.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = BankAccountEntity::class,
            parentColumns = ["accountId"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.NO_ACTION
        )
    ],
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["occurredAt"]),
        Index(value = ["transactionReference"]),
        Index(value = ["direction"]),
        Index(value = ["transactionType"])
    ]
)
data class TransactionEntity(

    @PrimaryKey
    val transactionId: String = UUID.randomUUID().toString(),

    val accountId: String,

    // Store positive amounts in kobo; direction determines debit or credit.
    val amountKobo: Long,

    // DEBIT or CREDIT
    val direction: String,

    // TRANSFER, WITHDRAWAL, PURCHASE, REFUND,
    // REVERSAL, BANK_CHARGE, DEPOSIT, REPAYMENT, OTHER
    val transactionType: String,

    val description: String,

    val counterparty: String? = null,

    val transactionReference: String? = null,

    // Transaction date/time as Unix epoch milliseconds.
    val occurredAt: Long,

    val recordedAt: Long = System.currentTimeMillis(),

    val openingBalanceKobo: Long? = null,

    val closingBalanceKobo: Long? = null,

    // SMS, MANUAL, or CSV_IMPORT
    val sourceType: String,

    val category: String? = null,

    val isReversed: Boolean = false,

    val reversalOfTransactionId: String? = null,

    val notes: String? = null
)
