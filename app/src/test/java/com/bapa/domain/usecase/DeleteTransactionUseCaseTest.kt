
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

class DeleteTransactionUseCaseTest {

    private lateinit var repository: FakeTransactionRepository
    private lateinit var useCase: DeleteTransactionUseCase

    @Before
    fun setUp() {
        repository = FakeTransactionRepository()
        useCase = DeleteTransactionUseCase(repository)
    }

    @Test
    fun `eligible transaction is deleted`() = runBlocking {
        val transaction = createTransaction()
        repository.addTransaction(transaction)

        val result = useCase(transaction.transactionId)

        assertEquals(DeleteTransactionUseCase.Result.Deleted, result)
        assertEquals(null, repository.getTransaction(transaction.transactionId))
    }

    @Test
    fun `blank transaction ID is rejected`() = runBlocking {
        val result = useCase("   ")

        assertTrue(result is DeleteTransactionUseCase.Result.Rejected)
        assertEquals(0, repository.savedTransactions.size)
    }

    @Test
    fun `empty transaction ID is rejected`() = runBlocking {
        val result = useCase("")

        assertTrue(result is DeleteTransactionUseCase.Result.Rejected)
    }

    @Test
    fun `missing transaction returns NotFound`() = runBlocking {
        val result = useCase("missing-transaction")

        assertEquals(DeleteTransactionUseCase.Result.NotFound, result)
    }

    @Test
    fun `reversed transaction cannot be deleted`() = runBlocking {
        val transaction = createTransaction(isReversed = true)
        repository.addTransaction(transaction)

        val result = useCase(transaction.transactionId)

        assertTrue(result is DeleteTransactionUseCase.Result.Rejected)
        assertEquals(
            transaction,
            repository.getTransaction(transaction.transactionId)
        )
    }

    @Test
    fun `transaction linked to a reversal cannot be deleted`() = runBlocking {
        val original = createTransaction(
            transactionId = "original-001"
        )

        val reversal = createTransaction(
            transactionId = "reversal-001",
            transactionType = TransactionType.REVERSAL,
            reversalOfTransactionId = original.transactionId
        )

        repository.addTransaction(original)
        repository.addTransaction(reversal)

        val result = useCase(original.transactionId)

        assertTrue(result is DeleteTransactionUseCase.Result.Rejected)
        assertEquals(
            original,
            repository.getTransaction(original.transactionId)
        )
    }

    @Test
    fun `unrelated transaction does not prevent deletion`() = runBlocking {
        val transaction = createTransaction(
            transactionId = "transaction-001"
        )

        val unrelated = createTransaction(
            transactionId = "transaction-002"
        )

        repository.addTransaction(transaction)
        repository.addTransaction(unrelated)

        val result = useCase(transaction.transactionId)

        assertEquals(DeleteTransactionUseCase.Result.Deleted, result)
        assertEquals(null, repository.getTransaction(transaction.transactionId))
        assertEquals(unrelated, repository.getTransaction(unrelated.transactionId))
    }

    @Test
    fun `reversal belonging to another account does not prevent deletion`() =
        runBlocking {
            val original = createTransaction(
                transactionId = "original-002",
                accountId = "account-001"
            )

            val unrelatedReversal = createTransaction(
                transactionId = "reversal-002",
                accountId = "account-002",
                transactionType = TransactionType.REVERSAL,
                reversalOfTransactionId = original.transactionId
            )

            repository.addTransaction(original)
            repository.addTransaction(unrelatedReversal)

            val result = useCase(original.transactionId)

            assertEquals(DeleteTransactionUseCase.Result.Deleted, result)
        }

    @Test
    fun `deleting reversal does not delete original transaction`() = runBlocking {
        val original = createTransaction(
            transactionId = "original-003"
        )

        val reversal = createTransaction(
            transactionId = "reversal-003",
            transactionType = TransactionType.REVERSAL,
            reversalOfTransactionId = original.transactionId
        )

        repository.addTransaction(original)
        repository.addTransaction(reversal)

        val result = useCase(reversal.transactionId)

        assertEquals(DeleteTransactionUseCase.Result.Deleted, result)
        assertEquals(original, repository.getTransaction(original.transactionId))
    }

    @Test
    fun `transaction with no reversal reference can be deleted`() = runBlocking {
        val transaction = createTransaction(
            transactionId = "transaction-003",
            reversalOfTransactionId = null
        )

        repository.addTransaction(transaction)

        val result = useCase(transaction.transactionId)

        assertEquals(DeleteTransactionUseCase.Result.Deleted, result)
    }

    private fun createTransaction(
        transactionId: String = "transaction-001",
        accountId: String = "account-001",
        transactionType: TransactionType = TransactionType.PURCHASE,
        isReversed: Boolean = false,
        reversalOfTransactionId: String? = null
    ) = BankTransaction(
        transactionId = transactionId,
        accountId = accountId,
        amountKobo = 500_000L,
        direction = TransactionDirection.DEBIT,
        transactionType = transactionType,
        description = "Test transaction",
        counterparty = "Test Merchant",
        transactionReference = "REF-$transactionId",
        occurredAt = 1_000_000L,
        recordedAt = 2_000_000L,
        openingBalanceKobo = null,
        closingBalanceKobo = null,
        source = TransactionSource.MANUAL,
        category = null,
        isReversed = isReversed,
        reversalOfTransactionId = reversalOfTransactionId,
        notes = null
    )

    private class FakeTransactionRepository : TransactionRepository {

        val savedTransactions = mutableListOf<BankTransaction>()

        private val transactionsFlow =
            MutableStateFlow<List<BankTransaction>>(emptyList())

        override suspend fun addTransaction(transaction: BankTransaction) {
            savedTransactions.add(transaction)
            refresh()
        }

        override suspend fun addTransactions(
            transactions: List<BankTransaction>
        ) {
            savedTransactions.addAll(transactions)
            refresh()
        }

        override suspend fun updateTransaction(transaction: BankTransaction) {
            val index = savedTransactions.indexOfFirst {
                it.transactionId == transaction.transactionId
            }

            if (index >= 0) {
                savedTransactions[index] = transaction
                refresh()
            }
        }

        override suspend fun deleteTransaction(transaction: BankTransaction) {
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
            return MutableStateFlow(
                savedTransactions.filter { it.accountId == accountId }
            )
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

        override suspend fun getTotalCredits(accountId: String): Long {
            return savedTransactions
                .filter {
                    it.accountId == accountId &&
                        it.direction == TransactionDirection.CREDIT
                }
                .sumOf { it.amountKobo }
        }

        override suspend fun getTotalDebits(accountId: String): Long {
            return savedTransactions
                .filter {
                    it.accountId == accountId &&
                        it.direction == TransactionDirection.DEBIT
                }
                .sumOf { it.amountKobo }
        }

        override suspend fun getTransactionCount(accountId: String): Int {
            return savedTransactions.count {
                it.accountId == accountId
            }
        }

        private fun refresh() {
            transactionsFlow.value = savedTransactions.toList()
        }
    }
}
