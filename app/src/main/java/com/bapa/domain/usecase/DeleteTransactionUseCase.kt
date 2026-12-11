
package com.bapa.domain.usecase

import com.bapa.domain.repository.TransactionRepository

class DeleteTransactionUseCase(
    private val repository: TransactionRepository
) {

    sealed class Result {
        data object Deleted : Result()
        data object NotFound : Result()

        data class Rejected(
            val reason: String
        ) : Result()
    }

    suspend operator fun invoke(
        transactionId: String
    ): Result {

        if (transactionId.isBlank()) {
            return Result.Rejected(
                "Transaction ID is required."
            )
        }

        val transaction = repository.getTransaction(
            transactionId
        ) ?: return Result.NotFound

        // A reversed transaction must remain available
        // for audit history.
        if (transaction.isReversed) {
            return Result.Rejected(
                "This transaction is marked as reversed and cannot be deleted."
            )
        }

        // Preserve transactions that have already been
        // referenced by another reversal.
        val transactions = repository.getTransactionsByAccount(
            transaction.accountId
        )

        val hasReversal = transactions.any {
            it.reversalOfTransactionId == transactionId
        }

        if (hasReversal) {
            return Result.Rejected(
                "This transaction has a linked reversal and cannot be deleted."
            )
        }

        repository.deleteTransaction(transaction)

        return Result.Deleted
    }
}
