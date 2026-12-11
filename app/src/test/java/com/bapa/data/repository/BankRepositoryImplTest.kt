
package com.bapa.data.repository

import com.bapa.data.local.dao.BankDao
import com.bapa.data.local.entity.BankEntity
import com.bapa.domain.model.Bank
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class BankRepositoryImplTest {

    private lateinit var fakeDao: FakeBankDao
    private lateinit var repository: BankRepositoryImpl

    @Before
    fun setUp() {
        fakeDao = FakeBankDao()
        repository = BankRepositoryImpl(fakeDao)
    }

    @Test
    fun addBank_savesBankEntity() = runBlocking {
        val bank = sampleBank()

        repository.addBank(bank)

        val saved = fakeDao.banks.single()

        assertEquals(bank.bankCode, saved.bankCode)
        assertEquals(bank.bankName, saved.bankName)
        assertEquals(bank.isEnabled, saved.isEnabled)
        assertEquals(bank.createdAt, saved.createdAt)
        assertEquals(bank.updatedAt, saved.updatedAt)
    }

    @Test
    fun updateBank_updatesExistingBank() = runBlocking {
        fakeDao.banks.add(sampleBankEntity())

        val updatedBank = sampleBank(
            bankName = "Updated Bank Name",
            isEnabled = false
        )

        repository.updateBank(updatedBank)

        val saved = fakeDao.banks.single()

        assertEquals("Updated Bank Name", saved.bankName)
        assertFalse(saved.isEnabled)
    }

    @Test
    fun deleteBank_removesBank() = runBlocking {
        val bank = sampleBank()
        fakeDao.banks.add(sampleBankEntity())

        repository.deleteBank(bank)

        assertTrue(fakeDao.banks.isEmpty())
    }

    @Test
    fun getBank_returnsMappedBank() = runBlocking {
        fakeDao.banks.add(sampleBankEntity())

        val result = repository.getBank("BANK001")

        assertNotNull(result)
        assertEquals("BANK001", result?.bankCode)
        assertEquals("Test Bank", result?.bankName)
        assertTrue(result?.isEnabled == true)
    }

    @Test
    fun getBank_returnsNullWhenBankDoesNotExist() = runBlocking {
        val result = repository.getBank("UNKNOWN")

        assertNull(result)
    }

    @Test
    fun getAllBanks_returnsMappedBanks() = runBlocking {
        fakeDao.banks.add(
            sampleBankEntity(
                bankCode = "BANK001",
                bankName = "Alpha Bank"
            )
        )
        fakeDao.banks.add(
            sampleBankEntity(
                bankCode = "BANK002",
                bankName = "Beta Bank"
            )
        )

        val result = repository.getAllBanks()

        assertEquals(2, result.size)
        assertEquals("BANK001", result[0].bankCode)
        assertEquals("BANK002", result[1].bankCode)
    }

    @Test
    fun observeAllBanks_returnsMappedBanks() = runBlocking {
        fakeDao.banks.add(
            sampleBankEntity(bankCode = "BANK001")
        )
        fakeDao.banks.add(
            sampleBankEntity(bankCode = "BANK002")
        )

        val result = repository.observeAllBanks().first()

        assertEquals(2, result.size)
        assertEquals("BANK001", result[0].bankCode)
    }

    @Test
    fun getBankCount_returnsDaoCount() = runBlocking {
        fakeDao.banks.add(sampleBankEntity(bankCode = "BANK001"))
        fakeDao.banks.add(sampleBankEntity(bankCode = "BANK002"))

        val result = repository.getBankCount()

        assertEquals(2, result)
    }

    @Test
    fun disabledBank_isMappedCorrectly() = runBlocking {
        fakeDao.banks.add(
            sampleBankEntity(isEnabled = false)
        )

        val result = repository.getBank("BANK001")

        assertNotNull(result)
        assertFalse(result?.isEnabled == true)
    }

    private fun sampleBank(
        bankCode: String = "BANK001",
        bankName: String = "Test Bank",
        isEnabled: Boolean = true
    ): Bank {
        return Bank(
            bankCode = bankCode,
            bankName = bankName,
            isEnabled = isEnabled,
            createdAt = 1700000000000L,
            updatedAt = 1700000001000L
        )
    }

    private fun sampleBankEntity(
        bankCode: String = "BANK001",
        bankName: String = "Test Bank",
        isEnabled: Boolean = true
    ): BankEntity {
        return BankEntity(
            bankCode = bankCode,
            bankName = bankName,
            isEnabled = isEnabled,
            createdAt = 1700000000000L,
            updatedAt = 1700000001000L
        )
    }

    private class FakeBankDao : BankDao {

        val banks = mutableListOf<BankEntity>()

        override suspend fun insert(bank: BankEntity) {
            banks.add(bank)
        }

        override suspend fun update(bank: BankEntity) {
            val index = banks.indexOfFirst {
                it.bankCode == bank.bankCode
            }

            if (index >= 0) {
                banks[index] = bank
            }
        }

        override suspend fun delete(bank: BankEntity) {
            banks.removeAll {
                it.bankCode == bank.bankCode
            }
        }

        override fun observeAll(): Flow<List<BankEntity>> {
            return flowOf(
                banks.sortedBy { it.bankName }
            )
        }

        override suspend fun getAll(): List<BankEntity> {
            return banks.sortedBy { it.bankName }
        }

        override suspend fun getByCode(
            bankCode: String
        ): BankEntity? {
            return banks.firstOrNull {
                it.bankCode == bankCode
            }
        }

        override suspend fun count(): Int {
            return banks.size
        }
    }
}
