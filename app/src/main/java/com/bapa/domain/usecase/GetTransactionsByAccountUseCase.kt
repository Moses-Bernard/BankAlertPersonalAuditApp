
package com.bapa.domain.usecase

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.repository.TransactionRepository

class GetTransactionsByAccountUseCase(
    private val repository: TransactionRepository
) {
    suspend operator fun invoke(
        accountId: String
    ): List<BankTransaction> {

        if (accountId.isBlank()) {
            return emptyList()
        }

        return repository.getTransactionsByAccount(accountId)
    }
}
