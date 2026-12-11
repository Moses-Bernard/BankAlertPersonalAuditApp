package com.bapa.domain.usecase

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class ObserveTransactionsUseCase(
    private val repository: TransactionRepository
) {
    /**
     * A null accountId means observe all transactions.
     * A blank accountId is treated as an invalid filter and emits an empty list.
     */
    operator fun invoke(
        accountId: String? = null
    ): Flow<List<BankTransaction>> {
        if (accountId == null) return repository.observeAllTransactions()
        if (accountId.isBlank()) return flowOf(emptyList())
        return repository.observeTransactionsByAccount(accountId.trim())
    }
}
