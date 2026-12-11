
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
import org.junit.Before
import org.junit.Test

class UpdateTransactionUseCaseTest {

    private lateinit var repository: FakeTransactionRepository
    private lateinit var useCase: UpdateTransactionUseCase

    @Before
    fun setUp() {
        repository = FakeTransactionRepository()
        useCase = UpdateTransactionUseCase(repository)
    }

    @Test
    fun `existing transaction is updated`() = runBlocking {
        val original = createTransaction()
        repository.addTransaction(original)

        val updated = original.copy(
            description = "Updated purchase",
            amountKobo = 750_000L
        )

        val result = useCase(updated)

        assertEquals(UpdateTransactionUseCase.Result.Updated, result)
        assertEquals(
            "Updated purchase",
            repository.getTransaction(original.transactionId)?.description
        )
        assertEquals(
            750_000L,
            repository.getTransaction(original.transactionId)?.amountKobo
        )
    }

    @Test
    fun `transaction with zero amount is rejected`() = runBlocking {
        val original = createTransaction()
        repository.addTransaction(original)

        val result = useCase(original.copy(amountKobo = 0L))

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)
        assertEquals(
            original,
            repository.getTransaction(original.transactionId)
        )
    }

    @Test
    fun `transaction with negative amount is rejected`() = runBlocking {
        val original = createTransaction()
        repository.addTransaction(original)

        val result = useCase(original.copy(amountKobo = -500L))

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)
    }

    @Test
    fun `transaction with blank description is rejected`() = runBlocking {
        val original = createTransaction()
        repository.addTransaction(original)

        val result = useCase(original.copy(description = "   "))

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)
    }

    @Test
    fun `transaction with blank ID is rejected`() = runBlocking {
        val result = useCase(createTransaction(transactionId = ""))

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)
    }

    @Test
    fun `transaction with blank account ID is rejected`() = runBlocking {
        val result = useCase(createTransaction(accountId = ""))

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)
    }

    @Test
    fun `transaction with invalid date is rejected`() = runBlocking {
        val original = createTransaction()
        repository.addTransaction(original)

        val result = useCase(original.copy(occurredAt = 0L))

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)
    }

    @Test
    fun `missing transaction returns NotFound`() = runBlocking {
        val result = useCase(createTransaction())

        assertEquals(UpdateTransactionUseCase.Result.NotFound, result)
    }

    @Test
    fun `transaction cannot be moved to another account`() = runBlocking {
        val original = createTransaction()
        repository.addTransaction(original)

        val result = useCase(
            original.copy(accountId = "another-account")
        )

        assertTrue(result is UpdateTransactionUseCase.Result.Invalid)

        assertEquals(
            original,
            repository.getTransaction(original.transactionId)
        )
    }

    @Test
    fun `original recordedAt timestamp is preserved`() = runBlocking {
        val original = createTransaction(recordedAt = 1_000_000L)
        repository.addTransaction(original)

        val updated = original.copy(
            description = "Corrected transaction",
            recordedAt = 9_999_999L
        )

        val result = useCase(updated)

        assertEquals(UpdateTransactionUseCase.Result.Updated, result)

        assertEquals(
            1_000_000L,
            repository.getTransaction(original.transactionId)?.recordedAt
        )
    }

    private fun createTransaction(
        transactionId: String = "transaction-001",
        accountId: String = "account-001",
        amountKobo: Long = 500_000L,
        description: String = "Test purchase",
        occurredAt: Long = 1_000_000L,
        recordedAt: Long = 2_000_000L
    ) = BankTransaction(
        transactionId = transactionId,
        accountId = accountId,
        amountKobo = amountKobo,
        direction = TransactionDirection.DEBIT,
        transactionType = TransactionType.PURCHASE,
        description = description,
        counterparty = "Test Merchant",
        transactionReference = "REF-001",
        occurredAt = occurredAt,
        recordedAt = recordedAt,
        openingBalanceKobo = null,
        closingBalanceKobo = null,
        source = TransactionSource.MANUAL,
        category = null,
        isReversed = false,
        reversalOfTransactionId = null,
        notes = null
    )

    private class FakeTransactionRepository : TransactionRepository {

        private val transactions = mutableListOf<BankTransaction>()

        private val transactionsFlow =
            MutableStateFlow<List<BankTransaction>>(emptyList())

        override suspend fun addTransaction(transaction: BankTransaction) {
            transactions.add(transaction)
            refresh()
        }

        override suspend fun addTransactions(
            transactions: List<BankTransaction>
        ) {
            this.transactions.addAll(transactions)
            refresh()
        }

        override suspend fun updateTransaction(transaction: BankTransaction) {
            val index = transactions.indexOfFirst {
                it.transactionId == transaction.transactionId
            }

            if (index >= 0) {
                transactions[index] = transaction
                refresh()
            }
        }

        override suspend fun deleteTransaction(transaction: BankTransaction) {
            transactions.removeAll {
                it.transactionId == transaction.transactionId
            }
            refresh()
        }

        override suspend fun getTransaction(
            transactionId: String
        ): BankTransaction? {
            return transactions.find {
                it.transactionId == transactionId
            }
        }

        override suspend fun getTransactionsByAccount(
            accountId: String
        ): List<BankTransaction> {
            return transactions.filter {
                it.accountId == accountId
            }
        }

        override fun observeAllTransactions(): Flow<List<BankTransaction>> {
            return transactionsFlow
        }

        override fun observeTransactionsByAccount(
            accountId: String
        ): Flow<List<BankTransaction>> {
            return MutableStateFlow(
                transactions.filter { it.accountId == accountId }
            )
        }

        override suspend fun findByReference(
            accountId: String,
            reference: String
        ): BankTransaction? {
            return transactions.find {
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
            return transactions.find {
                it.accountId == accountId &&
                    it.amountKobo == amountKobo &&
                    it.direction == direction &&
                    it.occurredAt in startTime..endTime
            }
        }

        override suspend fun getTotalCredits(accountId: String): Long {
            return transactions
                .filter {
                    it.accountId == accountId &&
                        it.direction == TransactionDirection.CREDIT
                }
                .sumOf { it.amountKobo }
        }

        override suspend fun getTotalDebits(accountId: String): Long {
            return transactions
                .filter {
                    it.accountId == accountId &&
                        it.direction == TransactionDirection.DEBIT
                }
                .sumOf { it.amountKobo }
        }

        override suspend fun getTransactionCount(accountId: String): Int {
            return transactions.count {
                it.accountId == accountId
            }
        }

        private fun refresh() {
            transactionsFlow.value = transactions.toList()
        }
    }
}
