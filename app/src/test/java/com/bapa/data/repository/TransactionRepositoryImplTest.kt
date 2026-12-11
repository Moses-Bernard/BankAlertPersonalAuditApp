
package com.bapa.data.repository

import com.bapa.data.local.dao.TransactionDao
import com.bapa.data.local.entity.TransactionEntity
import com.bapa.domain.model.BankTransaction
import com.bapa.domain.model.TransactionDirection
import com.bapa.domain.model.TransactionSource
import com.bapa.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class TransactionRepositoryImplTest {

    private lateinit var fakeDao: FakeTransactionDao
    private lateinit var repository: TransactionRepositoryImpl

    private val accountId = "account-001"

    @Before
    fun setUp() {
        fakeDao = FakeTransactionDao()
        repository = TransactionRepositoryImpl(fakeDao)
    }

    @Test
    fun addTransaction_convertsDomainTransactionToEntity() = runBlocking {
        val transaction = sampleTransaction()

        repository.addTransaction(transaction)

        val saved = fakeDao.transactions.single()

        assertEquals(transaction.transactionId, saved.transactionId)
        assertEquals(transaction.accountId, saved.accountId)
        assertEquals(transaction.amountKobo, saved.amountKobo)
        assertEquals("DEBIT", saved.direction)
        assertEquals("TRANSFER", saved.transactionType)
        assertEquals("SMS", saved.sourceType)
        assertEquals(transaction.description, saved.description)
        assertEquals(transaction.counterparty, saved.counterparty)
        assertEquals(transaction.transactionReference, saved.transactionReference)
        assertEquals(transaction.occurredAt, saved.occurredAt)
        assertEquals(transaction.recordedAt, saved.recordedAt)
        assertEquals(transaction.openingBalanceKobo, saved.openingBalanceKobo)
        assertEquals(transaction.closingBalanceKobo, saved.closingBalanceKobo)
        assertEquals(transaction.category, saved.category)
        assertEquals(transaction.isReversed, saved.isReversed)
        assertEquals(transaction.reversalOfTransactionId, saved.reversalOfTransactionId)
        assertEquals(transaction.notes, saved.notes)
    }

    @Test
    fun addTransactions_convertsAndSavesAllTransactions() = runBlocking {
        val transactions = listOf(
            sampleTransaction(transactionId = "tx-001"),
            sampleTransaction(
                transactionId = "tx-002",
                direction = TransactionDirection.CREDIT
            )
        )

        repository.addTransactions(transactions)

        assertEquals(2, fakeDao.transactions.size)
        assertEquals("tx-001", fakeDao.transactions[0].transactionId)
        assertEquals("tx-002", fakeDao.transactions[1].transactionId)
        assertEquals("CREDIT", fakeDao.transactions[1].direction)
    }

    @Test
    fun addTransactions_withEmptyList_doesNotCallDao() = runBlocking {
        repository.addTransactions(emptyList())

        assertEquals(0, fakeDao.insertAllCallCount)
    }

    @Test
    fun getTransaction_returnsMappedDomainTransaction() = runBlocking {
        val entity = sampleEntity()

        fakeDao.transactions.add(entity)

        val result = repository.getTransaction(entity.transactionId)

        assertNotNull(result)
        assertEquals(entity.transactionId, result?.transactionId)
        assertEquals(TransactionDirection.DEBIT, result?.direction)
        assertEquals(TransactionType.TRANSFER, result?.transactionType)
        assertEquals(TransactionSource.SMS, result?.source)
        assertEquals(entity.amountKobo, result?.amountKobo)
    }

    @Test
    fun getTransaction_returnsNullWhenTransactionDoesNotExist() = runBlocking {
        val result = repository.getTransaction("missing-id")

        assertNull(result)
    }

    @Test
    fun getTransactionsByAccount_returnsOnlyDaoResultsForAccount() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(
                transactionId = "tx-001",
                accountId = accountId
            )
        )
        fakeDao.transactions.add(
            sampleEntity(
                transactionId = "tx-002",
                accountId = "account-002"
            )
        )

        val result = repository.getTransactionsByAccount(accountId)

        assertEquals(1, result.size)
        assertEquals("tx-001", result.single().transactionId)
        assertEquals(accountId, result.single().accountId)
    }

    @Test
    fun observeAllTransactions_mapsEntitiesToDomainModels() = runBlocking {
        fakeDao.transactions.add(sampleEntity(transactionId = "tx-001"))
        fakeDao.transactions.add(
            sampleEntity(
                transactionId = "tx-002",
                direction = "CREDIT"
            )
        )

        val result = repository.observeAllTransactions().first()

        assertEquals(2, result.size)
        assertEquals(TransactionDirection.DEBIT, result[0].direction)
        assertEquals(TransactionDirection.CREDIT, result[1].direction)
    }

    @Test
    fun observeTransactionsByAccount_returnsMappedAccountTransactions() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(
                transactionId = "tx-001",
                accountId = accountId
            )
        )
        fakeDao.transactions.add(
            sampleEntity(
                transactionId = "tx-002",
                accountId = "account-002"
            )
        )

        val result = repository
            .observeTransactionsByAccount(accountId)
            .first()

        assertEquals(1, result.size)
        assertEquals("tx-001", result.single().transactionId)
    }

    @Test
    fun unknownDirection_mapsToUnknown() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(direction = "UNRECOGNISED_DIRECTION")
        )

        val result = repository.getTransaction("tx-001")

        assertEquals(TransactionDirection.UNKNOWN, result?.direction)
    }

    @Test
    fun unknownTransactionType_mapsToUnknown() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(transactionType = "UNRECOGNISED_TYPE")
        )

        val result = repository.getTransaction("tx-001")

        assertEquals(TransactionType.UNKNOWN, result?.transactionType)
    }

    @Test
    fun unknownSourceType_mapsToUnknown() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(sourceType = "UNRECOGNISED_SOURCE")
        )

        val result = repository.getTransaction("tx-001")

        assertEquals(TransactionSource.UNKNOWN, result?.source)
    }

    @Test
    fun findByReference_returnsMatchingTransaction() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(
                transactionReference = "REF-123"
            )
        )

        val result = repository.findByReference(
            accountId = accountId,
            reference = "REF-123"
        )

        assertNotNull(result)
        assertEquals("REF-123", result?.transactionReference)
    }

    @Test
    fun findByReference_returnsNullWhenNoMatchExists() = runBlocking {
        val result = repository.findByReference(
            accountId = accountId,
            reference = "UNKNOWN-REF"
        )

        assertNull(result)
    }

    @Test
    fun findPossibleDuplicate_passesCorrectDirectionToDao() = runBlocking {
        fakeDao.transactions.add(
            sampleEntity(
                amountKobo = 250000,
                direction = "CREDIT",
                occurredAt = 10000L
            )
        )

        val result = repository.findPossibleDuplicate(
            accountId = accountId,
            amountKobo = 250000,
            direction = TransactionDirection.CREDIT,
            startTime = 9000L,
            endTime = 11000L
        )

        assertNotNull(result)
        assertEquals(TransactionDirection.CREDIT, result?.direction)
        assertEquals(TransactionDirection.CREDIT.name, fakeDao.lastDuplicateDirection)
    }

    @Test
    fun getTotalCredits_returnsDaoValue() = runBlocking {
        fakeDao.totalCredits = 750000

        val result = repository.getTotalCredits(accountId)

        assertEquals(750000L, result)
    }

    @Test
    fun getTotalDebits_returnsDaoValue() = runBlocking {
        fakeDao.totalDebits = 350000

        val result = repository.getTotalDebits(accountId)

        assertEquals(350000L, result)
    }

    @Test
    fun getTransactionCount_returnsDaoValue() = runBlocking {
        fakeDao.transactionCount = 5

        val result = repository.getTransactionCount(accountId)

        assertEquals(5, result)
    }

    @Test
    fun updateTransaction_convertsDomainTransactionToEntity() = runBlocking {
        val transaction = sampleTransaction()

        repository.updateTransaction(transaction)

        assertEquals(transaction.transactionId, fakeDao.lastUpdated?.transactionId)
        assertEquals(transaction.amountKobo, fakeDao.lastUpdated?.amountKobo)
        assertEquals(transaction.direction.name, fakeDao.lastUpdated?.direction)
    }

    @Test
    fun deleteTransaction_passesConvertedEntityToDao() = runBlocking {
        val transaction = sampleTransaction()

        repository.deleteTransaction(transaction)

        assertEquals(transaction.transactionId, fakeDao.lastDeleted?.transactionId)
    }

    private fun sampleTransaction(
        transactionId: String = "tx-001",
        direction: TransactionDirection = TransactionDirection.DEBIT
    ): BankTransaction {
        return BankTransaction(
            transactionId = transactionId,
            accountId = accountId,
            amountKobo = 250000,
            direction = direction,
            transactionType = TransactionType.TRANSFER,
            description = "Transfer to another account",
            counterparty = "John Doe",
            transactionReference = "REF-123",
            occurredAt = 1700000000000L,
            recordedAt = 1700000001000L,
            openingBalanceKobo = 1000000,
            closingBalanceKobo = 750000,
            source = TransactionSource.SMS,
            category = "Transfers",
            isReversed = false,
            reversalOfTransactionId = null,
            notes = "Test transaction"
        )
    }

    private fun sampleEntity(
        transactionId: String = "tx-001",
        accountId: String = this.accountId,
        amountKobo: Long = 250000,
        direction: String = "DEBIT",
        transactionType: String = "TRANSFER",
        sourceType: String = "SMS",
        occurredAt: Long = 1700000000000L,
        transactionReference: String? = "REF-123"
    ): TransactionEntity {
        return TransactionEntity(
            transactionId = transactionId,
            accountId = accountId,
            amountKobo = amountKobo,
            direction = direction,
            transactionType = transactionType,
            description = "Test transaction",
            counterparty = "John Doe",
            transactionReference = transactionReference,
            occurredAt = occurredAt,
            recordedAt = 1700000001000L,
            openingBalanceKobo = 1000000,
            closingBalanceKobo = 750000,
            sourceType = sourceType,
            category = "Transfers",
            isReversed = false,
            reversalOfTransactionId = null,
            notes = "Test note"
        )
    }

    private class FakeTransactionDao : TransactionDao {

        val transactions = mutableListOf<TransactionEntity>()

        var insertAllCallCount = 0
        var lastUpdated: TransactionEntity? = null
        var lastDeleted: TransactionEntity? = null
        var lastDuplicateDirection: String? = null

        var totalCredits = 0L
        var totalDebits = 0L
        var transactionCount = 0

        override suspend fun insert(transaction: TransactionEntity) {
            transactions.add(transaction)
        }

        override suspend fun insertAll(transactions: List<TransactionEntity>) {
            insertAllCallCount++
            this.transactions.addAll(transactions)
        }

        override suspend fun update(transaction: TransactionEntity) {
            lastUpdated = transaction

            val index = transactions.indexOfFirst {
                it.transactionId == transaction.transactionId
            }

            if (index >= 0) {
                transactions[index] = transaction
            }
        }

        override suspend fun delete(transaction: TransactionEntity) {
            lastDeleted = transaction
            transactions.removeAll {
                it.transactionId == transaction.transactionId
            }
        }

        override fun observeAll(): Flow<List<TransactionEntity>> {
            return flowOf(transactions.sortedByDescending { it.occurredAt })
        }

        override fun observeByAccount(
            accountId: String
        ): Flow<List<TransactionEntity>> {
            return flowOf(
                transactions
                    .filter { it.accountId == accountId }
                    .sortedByDescending { it.occurredAt }
            )
        }

        override suspend fun getById(
            transactionId: String
        ): TransactionEntity? {
            return transactions.firstOrNull {
                it.transactionId == transactionId
            }
        }

        override suspend fun getByAccount(
            accountId: String
        ): List<TransactionEntity> {
            return transactions
                .filter { it.accountId == accountId }
                .sortedByDescending { it.occurredAt }
        }

        override suspend fun findByReference(
            accountId: String,
            reference: String
        ): TransactionEntity? {
            return transactions.firstOrNull {
                it.accountId == accountId &&
                    it.transactionReference == reference
            }
        }

        override suspend fun findPossibleDuplicate(
            accountId: String,
            amountKobo: Long,
            direction: String,
            startTime: Long,
            endTime: Long
        ): TransactionEntity? {
            lastDuplicateDirection = direction

            return transactions.firstOrNull {
                it.accountId == accountId &&
                    it.amountKobo == amountKobo &&
                    it.direction == direction &&
                    it.occurredAt in startTime..endTime
            }
        }

        override suspend fun countByAccount(accountId: String): Int {
            return transactionCount
        }

        override suspend fun getTotalCredits(accountId: String): Long {
            return totalCredits
        }

        override suspend fun getTotalDebits(accountId: String): Long {
            return totalDebits
        }
    }
}
