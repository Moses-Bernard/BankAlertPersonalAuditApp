
package com.bapa.data.repository

import com.bapa.data.local.dao.BankAccountDao
import com.bapa.data.local.entity.BankAccountEntity
import com.bapa.domain.model.BankAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BankAccountRepositoryImplTest {

    private lateinit var fakeDao: FakeBankAccountDao
    private lateinit var repository: BankAccountRepositoryImpl

    @Before
    fun setUp() {
        fakeDao = FakeBankAccountDao()
        repository = BankAccountRepositoryImpl(fakeDao)
    }

    @Test
    fun addAccount_savesAccountAsInactiveWhenNotRequestedActive() =
        runBlocking {
            repository.addAccount(sampleAccount(isActive = false))

            val saved = fakeDao.accounts.single()

            assertEquals("account-001", saved.accountId)
            assertFalse(saved.isActive)
        }

    @Test
    fun addAccount_activatesAccountWhenRequestedActive() =
        runBlocking {
            repository.addAccount(sampleAccount(isActive = true))

            val saved = fakeDao.accounts.single()

            assertTrue(saved.isActive)
        }

    @Test
    fun addAccount_deactivatesPreviousActiveAccount() =
        runBlocking {
            fakeDao.accounts.add(
                sampleEntity(
                    accountId = "account-old",
                    isActive = true
                )
            )

            repository.addAccount(
                sampleAccount(
                    accountId = "account-new",
                    isActive = true
                )
            )

            assertFalse(
                fakeDao.accounts.first {
                    it.accountId == "account-old"
                }.isActive
            )

            assertTrue(
                fakeDao.accounts.first {
                    it.accountId == "account-new"
                }.isActive
            )

            assertEquals(
                1,
                fakeDao.accounts.count { it.isActive }
            )
        }

    @Test
    fun updateAccount_updatesAccountDetails() = runBlocking {
        fakeDao.accounts.add(sampleEntity())

        val updated = sampleAccount(
            accountName = "Updated Account Name",
            accountNumberMasked = "****5678"
        )

        repository.updateAccount(updated)

        val saved = fakeDao.accounts.single()

        assertEquals("Updated Account Name", saved.accountName)
        assertEquals("****5678", saved.accountNumberMasked)
    }

    @Test
    fun updateAccount_activatesAccountWhenRequested() = runBlocking {
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-001",
                isActive = false
            )
        )
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-002",
                isActive = true
            )
        )

        repository.updateAccount(
            sampleAccount(
                accountId = "account-001",
                isActive = true
            )
        )

        assertTrue(
            fakeDao.accounts.first {
                it.accountId == "account-001"
            }.isActive
        )

        assertFalse(
            fakeDao.accounts.first {
                it.accountId == "account-002"
            }.isActive
        )

        assertEquals(1, fakeDao.accounts.count { it.isActive })
    }

    @Test
    fun updateAccount_canDeactivateAnAccount() = runBlocking {
        fakeDao.accounts.add(sampleEntity(isActive = true))

        repository.updateAccount(
            sampleAccount(isActive = false)
        )

        assertFalse(fakeDao.accounts.single().isActive)
    }

    @Test
    fun deleteAccount_removesAccount() = runBlocking {
        val account = sampleAccount()
        fakeDao.accounts.add(sampleEntity())

        repository.deleteAccount(account)

        assertTrue(fakeDao.accounts.isEmpty())
    }

    @Test
    fun getAccount_returnsMappedAccount() = runBlocking {
        fakeDao.accounts.add(sampleEntity())

        val result = repository.getAccount("account-001")

        assertNotNull(result)
        assertEquals("account-001", result?.accountId)
        assertEquals("BANK001", result?.bankCode)
        assertEquals("****1234", result?.accountNumberMasked)
        assertEquals("NGN", result?.currencyCode)
    }

    @Test
    fun getAccount_returnsNullWhenNotFound() = runBlocking {
        val result = repository.getAccount("missing-account")

        assertNull(result)
    }

    @Test
    fun getAllAccounts_returnsMappedAccounts() = runBlocking {
        fakeDao.accounts.add(sampleEntity(accountId = "account-001"))
        fakeDao.accounts.add(sampleEntity(accountId = "account-002"))

        val result = repository.getAllAccounts()

        assertEquals(2, result.size)
        assertEquals("account-001", result[0].accountId)
        assertEquals("account-002", result[1].accountId)
    }

    @Test
    fun observeAllAccounts_returnsMappedAccounts() = runBlocking {
        fakeDao.accounts.add(sampleEntity(accountId = "account-001"))
        fakeDao.accounts.add(sampleEntity(accountId = "account-002"))

        val result = repository.observeAllAccounts().first()

        assertEquals(2, result.size)
        assertEquals("account-001", result[0].accountId)
    }

    @Test
    fun getActiveAccount_returnsActiveAccount() = runBlocking {
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-001",
                isActive = false
            )
        )
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-002",
                isActive = true
            )
        )

        val result = repository.getActiveAccount()

        assertNotNull(result)
        assertEquals("account-002", result?.accountId)
        assertTrue(result?.isActive == true)
    }

    @Test
    fun getActiveAccount_returnsNullWhenNoneIsActive() = runBlocking {
        fakeDao.accounts.add(
            sampleEntity(isActive = false)
        )

        val result = repository.getActiveAccount()

        assertNull(result)
    }

    @Test
    fun activateAccount_switchesActiveAccount() = runBlocking {
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-001",
                isActive = true
            )
        )
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-002",
                isActive = false
            )
        )

        repository.activateAccount("account-002")

        assertFalse(
            fakeDao.accounts.first {
                it.accountId == "account-001"
            }.isActive
        )

        assertTrue(
            fakeDao.accounts.first {
                it.accountId == "account-002"
            }.isActive
        )

        assertEquals(1, fakeDao.accounts.count { it.isActive })
    }

    @Test
    fun activateAccount_rejectsBlankAccountId() = runBlocking {
        try {
            repository.activateAccount(" ")
            throw AssertionError("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            assertTrue(fakeDao.accounts.isEmpty())
        }
    }

    @Test
    fun activateAccount_throwsWhenAccountDoesNotExist() = runBlocking {
        fakeDao.accounts.add(
            sampleEntity(
                accountId = "account-001",
                isActive = true
            )
        )

        try {
            repository.activateAccount("missing-account")
            throw AssertionError("Expected IllegalStateException")
        } catch (_: IllegalStateException) {
            assertTrue(
                fakeDao.accounts.single().isActive
            )
        }
    }

    @Test
    fun getAccountCount_returnsDaoCount() = runBlocking {
        fakeDao.accounts.add(sampleEntity(accountId = "account-001"))
        fakeDao.accounts.add(sampleEntity(accountId = "account-002"))

        assertEquals(2, repository.getAccountCount())
    }

    private fun sampleAccount(
        accountId: String = "account-001",
        bankCode: String = "BANK001",
        accountNumberMasked: String = "****1234",
        accountName: String? = "Personal Account",
        currencyCode: String = "NGN",
        isActive: Boolean = false
    ): BankAccount {
        return BankAccount(
            accountId = accountId,
            bankCode = bankCode,
            accountNumberMasked = accountNumberMasked,
            accountName = accountName,
            currencyCode = currencyCode,
            isActive = isActive,
            createdAt = 1700000000000L,
            updatedAt = 1700000001000L
        )
    }

    private fun sampleEntity(
        accountId: String = "account-001",
        bankCode: String = "BANK001",
        accountNumberMasked: String = "****1234",
        accountName: String? = "Personal Account",
        currencyCode: String = "NGN",
        isActive: Boolean = false
    ): BankAccountEntity {
        return BankAccountEntity(
            accountId = accountId,
            bankCode = bankCode,
            accountNumberMasked = accountNumberMasked,
            accountName = accountName,
            currencyCode = currencyCode,
            isActive = isActive,
            createdAt = 1700000000000L,
            updatedAt = 1700000001000L
        )
    }

    private class FakeBankAccountDao : BankAccountDao {

        val accounts = mutableListOf<BankAccountEntity>()

        override suspend fun insert(account: BankAccountEntity) {
            accounts.add(account)
        }

        override suspend fun update(account: BankAccountEntity) {
            val index = accounts.indexOfFirst {
                it.accountId == account.accountId
            }

            if (index >= 0) {
                accounts[index] = account
            }
        }

        override suspend fun delete(account: BankAccountEntity) {
            accounts.removeAll {
                it.accountId == account.accountId
            }
        }

        override fun observeAll(): Flow<List<BankAccountEntity>> {
            return flowOf(
                accounts.sortedByDescending { it.createdAt }
            )
        }

        override suspend fun getAll(): List<BankAccountEntity> {
            return accounts.sortedByDescending { it.createdAt }
        }

        override suspend fun getById(
            accountId: String
        ): BankAccountEntity? {
            return accounts.firstOrNull {
                it.accountId == accountId
            }
        }

        override suspend fun getActiveAccount(): BankAccountEntity? {
            return accounts.firstOrNull { it.isActive }
        }

        override suspend fun deactivateAll(updatedAt: Long) {
            accounts.indices.forEach { index ->
                accounts[index] = accounts[index].copy(
                    isActive = false,
                    updatedAt = updatedAt
                )
            }
        }

        override suspend fun markActive(
            accountId: String,
            updatedAt: Long
        ): Int {
            val index = accounts.indexOfFirst {
                it.accountId == accountId
            }

            if (index < 0) {
                return 0
            }

            accounts[index] = accounts[index].copy(
                isActive = true,
                updatedAt = updatedAt
            )

            return 1
        }

        // Simulates the atomic behaviour of the Room @Transaction method.
        override suspend fun activateAccount(accountId: String) {
            val targetIndex = accounts.indexOfFirst {
                it.accountId == accountId
            }

            check(targetIndex >= 0) {
                "Bank account not found: $accountId"
            }

            val timestamp = System.currentTimeMillis()

            deactivateAll(timestamp)
            markActive(accountId, timestamp)
        }

        override suspend fun count(): Int {
            return accounts.size
        }
    }
}
