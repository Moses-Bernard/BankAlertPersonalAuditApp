
package com.bapa.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.bapa.data.local.entity.BankAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankAccountDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: BankAccountEntity)

    @Update
    suspend fun update(account: BankAccountEntity)

    @Delete
    suspend fun delete(account: BankAccountEntity)

    @Query("SELECT * FROM bank_accounts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BankAccountEntity>>

    @Query("SELECT * FROM bank_accounts ORDER BY createdAt DESC")
    suspend fun getAll(): List<BankAccountEntity>

    @Query(
        "SELECT * FROM bank_accounts WHERE accountId = :accountId LIMIT 1"
    )
    suspend fun getById(accountId: String): BankAccountEntity?

    @Query(
        "SELECT * FROM bank_accounts WHERE isActive = 1 LIMIT 1"
    )
    suspend fun getActiveAccount(): BankAccountEntity?

    @Query(
        "UPDATE bank_accounts SET isActive = 0, updatedAt = :updatedAt"
    )
    suspend fun deactivateAll(updatedAt: Long)

    @Query(
        """
        UPDATE bank_accounts
        SET isActive = 1, updatedAt = :updatedAt
        WHERE accountId = :accountId
        """
    )
    suspend fun markActive(
        accountId: String,
        updatedAt: Long
    ): Int

    @Transaction
    suspend fun activateAccount(accountId: String) {
        val timestamp = System.currentTimeMillis()

        deactivateAll(timestamp)

        val updatedRows = markActive(accountId, timestamp)

        check(updatedRows == 1) {
            "Bank account not found: $accountId"
        }
    }

    @Query("SELECT COUNT(*) FROM bank_accounts")
    suspend fun count(): Int
}
