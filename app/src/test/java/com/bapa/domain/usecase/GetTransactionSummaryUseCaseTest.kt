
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
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class GetTransactionSummaryUseCaseTest {

    private lateinit var repository: FakeTransactionRepository
    private lateinit var useCase: GetTransactionSummaryUseCase

    @Before
    fun setUp() {
        repository = FakeTransactionRepository()
        useCase = GetTransactionSummaryUseCase(repository)
    }

    @Test
    fun `summary returns correct transaction count`() = runBlocking {
        repository.addTransaction(createTransaction("tx-001"))
        repository.addTransaction(createTransaction("tx-002"))
        repository.addTransaction(createTransaction("tx-003"))

        val result = useCase("account-001")

        assertEquals(3, result.transactionCount)
    }

    @Test
    fun `summary returns correct total credits`() = runBlocking {
        repository.addTransaction(
            createTransaction(
                transactionId = "tx-001",
                direction = TransactionDirection.CREDIT,
                amountKobo = 500_000L
            )
        )

        repository.addTransaction(
            createTransaction(
                transactionId = "tx-002",
                direction = TransactionDirection.CREDIT,
                amountKobo = 250_000L
            )
        )

        repository.addTransaction(
            createTransaction(
                transactionId = "tx-003",
                direction = TransactionDirection.DEBIT,
                amountKobo = 100_000L
            )
        )

        val result = useCase("account-001")

        assertEquals(750_000L, result.totalCreditsKobo)
    }

    @Test
    fun `summary returns correct total debits`() = runBlocking {
        repository.addTransaction(
            createTransaction(
                transactionId = "tx-001",
                direction = TransactionDirection.DEBIT,
                amountKobo = 300_000L
            )
        )

        repository.addTransaction(
            createTransaction(
                transactionId = "tx-002",
                direction = TransactionDirection.DEBIT,
                amountKobo = 200_000L
            )
        )

        repository.addTransaction(
            createTransaction(
                transactionId = "tx-003",
                direction = TransactionDirection.CREDIT,
                amountKobo = 100_000L
            )
        )

        val result = useCase("account-001")

        assertEquals(500_000L, result.totalDebitsKobo)
    }

    @Test
    fun `summary calculates net movement correctly`() = runBlocking {
        repository.addTransaction(
            createTransaction(
                transactionId = "tx-001",
                direction = TransactionDirection.CREDIT,
                amountKobo = 1_000_000L
            )
        )

        repository.addTransaction(
            createTransaction(
                transactionId = "tx-002",
                direction = TransactionDirection.DEBIT,
                amountKobo = 350_000L
            )
        )

        val result = useCase("account-001")

        assertEquals(650_000L, result.netMovementKobo)
    }

    @Test
    fun `summary returns correct account ID`() = runBlocking {
        val result = useCase("account-001")

        assertEquals("account-001", result.accountId)
    }

    @Test
    fun `empty account returns zero totals`() = runBlocking {
        val result = useCase("account-001")

        assertEquals(0, result.transactionCount)
        assertEquals(0L, result.totalCreditsKobo)
        assertEquals(0L, result.totalDebitsKobo)
        assertEquals(0L, result.netMovementKobo)
    }

    @Test
    fun `blank account ID is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                useCase("   ")
            }
        }
    }

    private fun createTransaction(
        transactionId: String,
        direction: TransactionDirection = TransactionDirection.DEBIT,
        amountKobo: Long = 100_000L,
        accountId: String = "account-001"
    ) = BankTransaction(
        transactionId = transactionId,
        accountId = accountId,
        amountKobo = amountKobo,
        direction = direction,
        transactionType = TransactionType.PURCHASE,
        description = "Test transaction",
        counterparty = "Test Merchant",
        transactionReference = "REF-$transactionId",
        occurredAt = 1_000_000L,
        recordedAt = 2_000_000L,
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
