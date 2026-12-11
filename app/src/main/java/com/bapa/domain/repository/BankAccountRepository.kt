
package com.bapa.domain.repository

import com.bapa.domain.model.BankAccount
import kotlinx.coroutines.flow.Flow

interface BankAccountRepository {

    suspend fun addAccount(account: BankAccount)

    suspend fun updateAccount(account: BankAccount)

    suspend fun deleteAccount(account: BankAccount)

    suspend fun getAccount(accountId: String): BankAccount?

    suspend fun getAllAccounts(): List<BankAccount>

    fun observeAllAccounts(): Flow<List<BankAccount>>

    suspend fun getActiveAccount(): BankAccount?

    suspend fun activateAccount(accountId: String)

    suspend fun getAccountCount(): Int
}
