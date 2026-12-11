
package com.bapa.domain.repository

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.model.TransactionDirection
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {

    suspend fun addTransaction(transaction: BankTransaction)

    suspend fun addTransactions(transactions: List<BankTransaction>)

    suspend fun updateTransaction(transaction: BankTransaction)

    suspend fun deleteTransaction(transaction: BankTransaction)

    suspend fun getTransaction(transactionId: String): BankTransaction?

    suspend fun getTransactionsByAccount(accountId: String): List<BankTransaction>

    fun observeAllTransactions(): Flow<List<BankTransaction>>

    fun observeTransactionsByAccount(accountId: String): Flow<List<BankTransaction>>

    suspend fun findByReference(
        accountId: String,
        reference: String
    ): BankTransaction?

    suspend fun findPossibleDuplicate(
        accountId: String,
        amountKobo: Long,
        direction: TransactionDirection,
        startTime: Long,
        endTime: Long
    ): BankTransaction?

    suspend fun getTotalCredits(accountId: String): Long

    suspend fun getTotalDebits(accountId: String): Long

    suspend fun getTransactionCount(accountId: String): Int
}
