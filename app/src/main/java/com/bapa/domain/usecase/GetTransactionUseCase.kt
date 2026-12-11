
package com.bapa.domain.usecase

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.repository.TransactionRepository

class GetTransactionUseCase(
    private val repository: TransactionRepository
) {
    suspend operator fun invoke(
        transactionId: String
    ): BankTransaction? {
        if (transactionId.isBlank()) return null

        return repository.getTransaction(transactionId)
    }
}
