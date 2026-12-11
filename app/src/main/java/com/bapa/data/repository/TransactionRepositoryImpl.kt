
package com.bapa.data.repository

import com.bapa.data.local.dao.TransactionDao
import com.bapa.data.local.entity.TransactionEntity
import com.bapa.domain.model.BankTransaction
import com.bapa.domain.model.TransactionDirection
import com.bapa.domain.model.TransactionSource
import com.bapa.domain.model.TransactionType
import com.bapa.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransactionRepositoryImpl(
    private val transactionDao: TransactionDao
) : TransactionRepository {

    override suspend fun addTransaction(
        transaction: BankTransaction
    ) {
        transactionDao.insert(transaction.toEntity())
    }

    override suspend fun addTransactions(
        transactions: List<BankTransaction>
    ) {
        if (transactions.isNotEmpty()) {
            transactionDao.insertAll(
                transactions.map { it.toEntity() }
            )
        }
    }

    override suspend fun updateTransaction(
        transaction: BankTransaction
    ) {
        transactionDao.update(transaction.toEntity())
    }

    override suspend fun deleteTransaction(
        transaction: BankTransaction
    ) {
        transactionDao.delete(transaction.toEntity())
    }

    override suspend fun getTransaction(
        transactionId: String
    ): BankTransaction? {
        return transactionDao.getById(transactionId)?.toDomain()
    }

    override suspend fun getTransactionsByAccount(
        accountId: String
    ): List<BankTransaction> {
        return transactionDao.getByAccount(accountId)
            .map { it.toDomain() }
    }

    override fun observeAllTransactions(): Flow<List<BankTransaction>> {
        return transactionDao.observeAll()
            .map { transactions ->
                transactions.map { it.toDomain() }
            }
    }

    override fun observeTransactionsByAccount(
        accountId: String
    ): Flow<List<BankTransaction>> {
        return transactionDao.observeByAccount(accountId)
            .map { transactions ->
                transactions.map { it.toDomain() }
            }
    }

    override suspend fun findByReference(
        accountId: String,
        reference: String
    ): BankTransaction? {
        return transactionDao.findByReference(
            accountId,
            reference
        )?.toDomain()
    }

    override suspend fun findPossibleDuplicate(
        accountId: String,
        amountKobo: Long,
        direction: TransactionDirection,
        startTime: Long,
        endTime: Long
    ): BankTransaction? {
        return transactionDao.findPossibleDuplicate(
            accountId,
            amountKobo,
            direction.name,
            startTime,
            endTime
        )?.toDomain()
    }

    override suspend fun getTotalCredits(
        accountId: String
    ): Long {
        return transactionDao.getTotalCredits(accountId)
    }

    override suspend fun getTotalDebits(
        accountId: String
    ): Long {
        return transactionDao.getTotalDebits(accountId)
    }

    override suspend fun getTransactionCount(
        accountId: String
    ): Int {
        return transactionDao.countByAccount(accountId)
    }

    private fun BankTransaction.toEntity(): TransactionEntity {
        return TransactionEntity(
            transactionId = transactionId,
            accountId = accountId,
            amountKobo = amountKobo,
            direction = direction.name,
            transactionType = transactionType.name,
            description = description,
            counterparty = counterparty,
            transactionReference = transactionReference,
            occurredAt = occurredAt,
            recordedAt = recordedAt,
            openingBalanceKobo = openingBalanceKobo,
            closingBalanceKobo = closingBalanceKobo,
            sourceType = source.name,
            category = category,
            isReversed = isReversed,
            reversalOfTransactionId = reversalOfTransactionId,
            notes = notes
        )
    }

    private fun TransactionEntity.toDomain(): BankTransaction {
        return BankTransaction(
            transactionId = transactionId,
            accountId = accountId,
            amountKobo = amountKobo,
            direction = safeDirection(direction),
            transactionType = safeTransactionType(transactionType),
            description = description,
            counterparty = counterparty,
            transactionReference = transactionReference,
            occurredAt = occurredAt,
            recordedAt = recordedAt,
            openingBalanceKobo = openingBalanceKobo,
            closingBalanceKobo = closingBalanceKobo,
            source = safeTransactionSource(sourceType),
            category = category,
            isReversed = isReversed,
            reversalOfTransactionId = reversalOfTransactionId,
            notes = notes
        )
    }

    private fun safeDirection(value: String): TransactionDirection {
        return runCatching {
            TransactionDirection.valueOf(value)
        }.getOrDefault(TransactionDirection.UNKNOWN)
    }

    private fun safeTransactionType(value: String): TransactionType {
        return runCatching {
            TransactionType.valueOf(value)
        }.getOrDefault(TransactionType.UNKNOWN)
    }

    private fun safeTransactionSource(value: String): TransactionSource {
        return runCatching {
            TransactionSource.valueOf(value)
        }.getOrDefault(TransactionSource.UNKNOWN)
    }
}
