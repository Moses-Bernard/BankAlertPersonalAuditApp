
package com.bapa.domain.usecase

import com.bapa.domain.model.BankTransaction
import com.bapa.domain.model.TransactionDirection
import com.bapa.domain.model.TransactionSource
import com.bapa.domain.model.TransactionType
import com.bapa.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddTransactionUseCaseTest {

    private val repository = FakeTransactionRepository()
    private val useCase = AddTransactionUseCase(repository)

    @Test
    fun `valid transaction is saved`() = runBlocking {
        val transaction = createTransaction()

        val result = useCase(transaction)

        assertEquals(AddTransactionUseCase.Result.Saved, result)
        assertEquals(1, repository.savedTransactions.size)
    }

    @Test
    fun `zero amount is rejected`() = runBlocking {
        val transaction = createTransaction(
            amountKobo = 0L
        )

        val result = useCase(transaction)

        assertTrue(result is AddTransactionUseCase.Result.Invalid)
        assertTrue(repository.savedTransactions.isEmpty())
    }

    @Test
    fun `negative amount is rejected`() = runBlocking {
        val transaction = createTransaction(
            amountKobo = -5000L
        )

        val result = useCase(transaction)

        assertTrue(result is AddTransactionUseCase.Result.Invalid)
        assertTrue(repository.savedTransactions.isEmpty())
    }

    @Test
    fun `existing reference is detected`() = runBlocking {
        val existing = createTransaction(
            transactionId = "existing-001",
            transactionReference = "REF123"
        )

        repository.addTransaction(existing)

        val newTransaction = createTransaction(
            transactionId = "new-001",
            transactionReference = "REF123"
        )

        val result = useCase(newTransaction)

        assertTrue(
            result is AddTransactionUseCase.Result.DuplicateReference
        )

        assertEquals(1, repository.savedTransactions.size)
    }

    @Test
    fun `possible duplicate is flagged without saving`() = runBlocking {
        val existing = createTransaction(
            transactionId = "existing-002",
            transactionReference = null,
            occurredAt = 1_000_000L
        )

        repository.addTransaction(existing)

        val newTransaction = createTransaction(
            transactionId = "new-002",
            transactionReference = null,
            occurredAt = 1_060_000L
        )

        val result = useCase(newTransaction)

        assertTrue(
            result is AddTransactionUseCase.Result.PossibleDuplicate
        )

        assertEquals(1, repository.savedTransactions.size)
    }

    private fun createTransaction(
        transactionId: String = "transaction-001",
        amountKobo: Long = 500_000L,
        transactionReference: String? = "REF-001",
        occurredAt: Long = 1_000_000L
    ) = BankTransaction(
        transactionId = transactionId,
        accountId = "account-001",
        amountKobo = amountKobo,
        direction = TransactionDirection.DEBIT,
        transactionType = TransactionType.PURCHASE,
        description = "Test purchase",
        counterparty = "Test Merchant",
        transactionReference = transactionReference,
        occurredAt = occurredAt,
        recordedAt = 1_000_000L,
        openingBalanceKobo = null,
        closingBalanceKobo = null,
        source = TransactionSource.MANUAL,
        category = null,
        isReversed = false,
        reversalOfTransactionId = null,
        notes = null
    )

    private class FakeTransactionRepository : TransactionRepository {

        val savedTransactions = mutableListOf<BankTransaction>()

        private val transactionsFlow =
            MutableStateFlow<List<BankTransaction>>(emptyList())

        override suspend fun addTransaction(
            transaction: BankTransaction
        ) {
            savedTransactions.add(transaction)
            refresh()
        }

        override suspend fun addTransactions(
            transactions: List<BankTransaction>
        ) {
            savedTransactions.addAll(transactions)
            refresh()
        }

        override suspend fun updateTransaction(
            transaction: BankTransaction
        ) {
            val index = savedTransactions.indexOfFirst {
                it.transactionId == transaction.transactionId
            }

            if (index >= 0) {
                savedTransactions[index] = transaction
                refresh()
            }
        }

        override suspend fun deleteTransaction(
            transaction: BankTransaction
        ) {
            savedTransactions.removeAll {
                it.transactionId == transaction.transactionId
            }
            refresh()
        }

        override suspend fun getTransaction(
            transactionId: String
        ): BankTransaction? {
            return savedTransactions.find {
                it.transactionId == transactionId
            }
        }

        override suspend fun getTransactionsByAccount(
            accountId: String
        ): List<BankTransaction> {
            return savedTransactions.filter {
                it.accountId == accountId
            }
        }

        override fun observeAllTransactions(): Flow<List<BankTransaction>> {
            return transactionsFlow
        }

        override fun observeTransactionsByAccount(
            accountId: String
        ): Flow<List<BankTransaction>> {
            return transactionsFlow
        }

        override suspend fun findByReference(
            accountId: String,
            reference: String
        ): BankTransaction? {
            return savedTransactions.find {
                it.accountId == accountId &&
                    it.transactionReference == reference
            }
        }

        override suspend fun findPossibleDuplicate(
            accountId: String,
            amountKobo: Long,
            direction: TransactionDirection,
            startTime: Long,
            endTime: Long
        ): BankTransaction? {
            return savedTransactions.find {
                it.accountId == accountId &&
                    it.amountKobo == amountKobo &&
                    it.direction == direction &&
                    it.occurredAt in startTime..endTime
            }
        }

        override suspend fun getTotalCredits(
            accountId: String
        ): Long {
            return savedTransactions
                .filter {
                    it.accountId == accountId &&
                        it.direction == TransactionDirection.CREDIT
                }
                .sumOf { it.amountKobo }
        }

        override suspend fun getTotalDebits(
            accountId: String
        ): Long {
            return savedTransactions
                .filter {
                    it.accountId == accountId &&
                        it.direction == TransactionDirection.DEBIT
                }
                .sumOf { it.amountKobo }
        }

        override suspend fun getTransactionCount(
            accountId: String
        ): Int {
            return savedTransactions.count {
                it.accountId == accountId
            }
        }

        private fun refresh() {
            transactionsFlow.value = savedTransactions.toList()
        }
    }
}
