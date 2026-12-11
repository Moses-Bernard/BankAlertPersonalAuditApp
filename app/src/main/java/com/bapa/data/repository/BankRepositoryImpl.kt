
package com.bapa.data.repository

import com.bapa.data.local.dao.BankDao
import com.bapa.data.local.entity.BankEntity
import com.bapa.domain.model.Bank
import com.bapa.domain.repository.BankRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BankRepositoryImpl(
    private val bankDao: BankDao
) : BankRepository {

    override suspend fun addBank(bank: Bank) {
        bankDao.insert(bank.toEntity())
    }

    override suspend fun updateBank(bank: Bank) {
        bankDao.update(bank.toEntity())
    }

    override suspend fun deleteBank(bank: Bank) {
        bankDao.delete(bank.toEntity())
    }

    override suspend fun getBank(bankCode: String): Bank? {
        return bankDao.getByCode(bankCode)?.toDomain()
    }

    override suspend fun getAllBanks(): List<Bank> {
        return bankDao.getAll().map { it.toDomain() }
    }

    override fun observeAllBanks(): Flow<List<Bank>> {
        return bankDao.observeAll().map { banks ->
            banks.map { it.toDomain() }
        }
    }

    override suspend fun getBankCount(): Int {
        return bankDao.count()
    }

    private fun Bank.toEntity(): BankEntity {
        return BankEntity(
            bankCode = bankCode,
            bankName = bankName,
            isEnabled = isEnabled,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun BankEntity.toDomain(): Bank {
        return Bank(
            bankCode = bankCode,
            bankName = bankName,
            isEnabled = isEnabled,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}
