
package com.bapa.domain.usecase

import com.bapa.domain.model.TransactionSummary
import com.bapa.domain.repository.TransactionRepository

class GetTransactionSummaryUseCase(
    private val repository: TransactionRepository
) {

    suspend operator fun invoke(
        accountId: String
    ): TransactionSummary {

        require(accountId.isNotBlank()) {
            "Bank account ID is required."
        }

        val transactionCount =
            repository.getTransactionCount(accountId)

        val totalCredits =
            repository.getTotalCredits(accountId)

        val totalDebits =
            repository.getTotalDebits(accountId)

        return TransactionSummary(
            accountId = accountId,
            transactionCount = transactionCount,
            totalCreditsKobo = totalCredits,
            totalDebitsKobo = totalDebits
        )
    }
}
