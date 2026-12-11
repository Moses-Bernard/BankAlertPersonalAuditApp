
package com.bapa.domain.usecase

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.repository.TransactionRepository

class UpdateTransactionUseCase(
    private val repository: TransactionRepository
) {

    sealed class Result {
        data object Updated : Result()
        data object NotFound : Result()

        data class Invalid(
            val reason: String
        ) : Result()
    }

    suspend operator fun invoke(
        transaction: BankTransaction
    ): Result {

        if (transaction.transactionId.isBlank()) {
            return Result.Invalid("Transaction ID is required.")
        }

        if (transaction.accountId.isBlank()) {
            return Result.Invalid("Bank account ID is required.")
        }

        if (transaction.amountKobo <= 0L) {
            return Result.Invalid("Transaction amount must be greater than zero.")
        }

        if (transaction.description.isBlank()) {
            return Result.Invalid("Transaction description cannot be empty.")
        }

        if (transaction.occurredAt <= 0L) {
            return Result.Invalid("Transaction date and time are invalid.")
        }

        val existing = repository.getTransaction(
            transaction.transactionId
        ) ?: return Result.NotFound

        // Prevent moving a transaction to another bank account.
        if (existing.accountId != transaction.accountId) {
            return Result.Invalid(
                "A transaction cannot be moved to another bank account."
            )
        }

        // Preserve the original recording timestamp.
        val updatedTransaction = transaction.copy(
            recordedAt = existing.recordedAt
        )

        repository.updateTransaction(updatedTransaction)

        return Result.Updated
    }
}
