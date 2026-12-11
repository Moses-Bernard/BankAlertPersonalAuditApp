
package com.bapa.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Transaction
import com.bapa.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("""
        SELECT * FROM transactions
        ORDER BY occurredAt DESC
    """)
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("""
        SELECT * FROM transactions
        WHERE accountId = :accountId
        ORDER BY occurredAt DESC
    """)
    fun observeByAccount(accountId: String): Flow<List<TransactionEntity>>

    @Query("""
        SELECT * FROM transactions
        WHERE transactionId = :transactionId
        LIMIT 1
    """)
    suspend fun getById(transactionId: String): TransactionEntity?

    @Query("""
        SELECT * FROM transactions
        WHERE accountId = :accountId
        ORDER BY occurredAt DESC
    """)
    suspend fun getByAccount(accountId: String): List<TransactionEntity>

    @Query("""
        SELECT * FROM transactions
        WHERE accountId = :accountId
        AND transactionReference = :reference
        LIMIT 1
    """)
    suspend fun findByReference(
        accountId: String,
        reference: String
    ): TransactionEntity?

    @Query("""
        SELECT * FROM transactions
        WHERE accountId = :accountId
        AND amountKobo = :amountKobo
        AND direction = :direction
        AND occurredAt BETWEEN :startTime AND :endTime
        LIMIT 1
    """)
    suspend fun findPossibleDuplicate(
        accountId: String,
        amountKobo: Long,
        direction: String,
        startTime: Long,
        endTime: Long
    ): TransactionEntity?

    @Query("""
        SELECT COUNT(*) FROM transactions
        WHERE accountId = :accountId
    """)
    suspend fun countByAccount(accountId: String): Int

    @Query("""
        SELECT COALESCE(SUM(amountKobo), 0)
        FROM transactions
        WHERE accountId = :accountId
        AND direction = 'CREDIT'
    """)
    suspend fun getTotalCredits(accountId: String): Long

    @Query("""
        SELECT COALESCE(SUM(amountKobo), 0)
        FROM transactions
        WHERE accountId = :accountId
        AND direction = 'DEBIT'
    """)
    suspend fun getTotalDebits(accountId: String): Long
}