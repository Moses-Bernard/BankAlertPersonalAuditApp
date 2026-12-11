
package com.bapa.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bapa.data.local.entity.BankEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(bank: BankEntity)

    @Update
    suspend fun update(bank: BankEntity)

    @Delete
    suspend fun delete(bank: BankEntity)

    @Query("SELECT * FROM banks ORDER BY bankName ASC")
    fun observeAll(): Flow<List<BankEntity>>

    @Query("SELECT * FROM banks ORDER BY bankName ASC")
    suspend fun getAll(): List<BankEntity>

    @Query("SELECT * FROM banks WHERE bankCode = :bankCode LIMIT 1")
    suspend fun getByCode(bankCode: String): BankEntity?

    @Query("SELECT COUNT(*) FROM banks")
    suspend fun count(): Int
}
