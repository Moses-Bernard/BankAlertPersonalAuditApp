
package com.bapa.data.repository

import com.bapa.data.local.dao.BankAccountDao
import com.bapa.data.local.entity.BankAccountEntity
import com.bapa.domain.model.BankAccount
import com.bapa.domain.repository.BankAccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BankAccountRepositoryImpl(
    private val bankAccountDao: BankAccountDao
) : BankAccountRepository {

    override suspend fun addAccount(account: BankAccount) {
        // Insert as inactive first to avoid creating two active accounts.
        bankAccountDao.insert(
            account.toEntity().copy(isActive = false)
        )

        if (account.isActive) {
            bankAccountDao.activateAccount(account.accountId)
        }
    }

    override suspend fun updateAccount(account: BankAccount) {
        // Update as inactive first, then activate if requested.
        bankAccountDao.update(
            account.toEntity().copy(isActive = false)
        )

        if (account.isActive) {
            bankAccountDao.activateAccount(account.accountId)
        }
    }

    override suspend fun deleteAccount(account: BankAccount) {
        bankAccountDao.delete(account.toEntity())
    }

    override suspend fun getAccount(
        accountId: String
    ): BankAccount? {
        return bankAccountDao.getById(accountId)?.toDomain()
    }

    override suspend fun getAllAccounts(): List<BankAccount> {
        return bankAccountDao.getAll().map {
            it.toDomain()
        }
    }

    override fun observeAllAccounts(): Flow<List<BankAccount>> {
        return bankAccountDao.observeAll().map { accounts ->
            accounts.map { it.toDomain() }
        }
    }

    override suspend fun getActiveAccount(): BankAccount? {
        return bankAccountDao.getActiveAccount()?.toDomain()
    }

    override suspend fun activateAccount(accountId: String) {
        require(accountId.isNotBlank()) {
            "Account ID cannot be blank"
        }

        bankAccountDao.activateAccount(accountId)
    }

    override suspend fun getAccountCount(): Int {
        return bankAccountDao.count()
    }

    private fun BankAccount.toEntity(): BankAccountEntity {
        return BankAccountEntity(
            accountId = accountId,
            bankCode = bankCode,
            accountNumberMasked = accountNumberMasked,
            accountName = accountName,
            currencyCode = currencyCode,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun BankAccountEntity.toDomain(): BankAccount {
        return BankAccount(
            accountId = accountId,
            bankCode = bankCode,
            accountNumberMasked = accountNumberMasked,
            accountName = accountName,
            currencyCode = currencyCode,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}
