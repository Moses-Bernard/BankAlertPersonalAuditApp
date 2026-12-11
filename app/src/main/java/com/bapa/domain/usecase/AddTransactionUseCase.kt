
package com.bapa.domain.usecase

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.repository.TransactionRepository

class AddTransactionUseCase(
    private val transactionRepository: TransactionRepository
) {

    companion object {
        private const val DUPLICATE_WINDOW_MILLIS = 120_000L
    }

    sealed class Result {
        data object Saved : Result()

        data class DuplicateReference(
            val existingTransaction: BankTransaction
        ) : Result()

        data class PossibleDuplicate(
            val existingTransaction: BankTransaction
        ) : Result()

        data class Invalid(
            val reason: String
        ) : Result()
    }

    suspend operator fun invoke(
        transaction: BankTransaction
    ): Result {

        val validationError = validate(transaction)

        if (validationError != null) {
            return Result.Invalid(validationError)
        }

        val normalisedTransaction = transaction.copy(
            description = transaction.description.trim(),
            transactionReference = transaction.transactionReference
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        )

        // First check for an exact reference match.
        val reference = normalisedTransaction.transactionReference

        if (reference != null) {
            val existing = transactionRepository.findByReference(
                accountId = normalisedTransaction.accountId,
                reference = reference
            )

            if (existing != null) {
                return Result.DuplicateReference(existing)
            }
        }

        // Then check for a transaction with the same amount,
        // direction and a timestamp within two minutes.
        val occurredAt = normalisedTransaction.occurredAt

        val startTime = (
            occurredAt - DUPLICATE_WINDOW_MILLIS
        ).coerceAtLeast(0L)

        val endTime = (
            occurredAt + DUPLICATE_WINDOW_MILLIS
        ).coerceAtLeast(occurredAt)

        val possibleDuplicate =
            transactionRepository.findPossibleDuplicate(
                accountId = normalisedTransaction.accountId,
                amountKobo = normalisedTransaction.amountKobo,
                direction = normalisedTransaction.direction,
                startTime = startTime,
                endTime = endTime
            )

        if (possibleDuplicate != null) {
            return Result.PossibleDuplicate(possibleDuplicate)
        }

        transactionRepository.addTransaction(normalisedTransaction)

        return Result.Saved
    }

    private fun validate(
        transaction: BankTransaction
    ): String? {

        if (transaction.accountId.isBlank()) {
            return "A bank account must be selected."
        }

        if (transaction.amountKobo <= 0L) {
            return "Transaction amount must be greater than zero."
        }

        if (transaction.description.isBlank()) {
            return "Transaction description cannot be empty."
        }

        if (transaction.occurredAt <= 0L) {
            return "Transaction date and time are invalid."
        }

        if (transaction.recordedAt <= 0L) {
            return "Transaction recording date is invalid."
        }

        return null
    }
}

