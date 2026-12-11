
package com.bapa.domain.repository

import com.bapa.domain.model.Bank
import kotlinx.coroutines.flow.Flow

interface BankRepository {

    suspend fun addBank(bank: Bank)

    suspend fun updateBank(bank: Bank)

    suspend fun deleteBank(bank: Bank)

    suspend fun getBank(bankCode: String): Bank?

    suspend fun getAllBanks(): List<Bank>

    fun observeAllBanks(): Flow<List<Bank>>

    suspend fun getBankCount(): Int
}
