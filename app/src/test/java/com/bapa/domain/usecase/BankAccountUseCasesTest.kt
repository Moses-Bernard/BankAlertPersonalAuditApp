package com.bapa.domain.usecase

import com.bapa.domain.model.Bank
import com.bapa.domain.model.BankAccount
import com.bapa.domain.repository.BankAccountRepository
import com.bapa.domain.repository.BankRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BankAccountUseCasesTest {
    private class FakeBankRepository : BankRepository {
        val banks = linkedMapOf<String, Bank>()
        override suspend fun addBank(bank: Bank) { banks[bank.bankCode] = bank }
        override suspend fun updateBank(bank: Bank) { banks[bank.bankCode] = bank }
        override suspend fun deleteBank(bank: Bank) { banks.remove(bank.bankCode) }
        override suspend fun getBank(bankCode: String): Bank? = banks[bankCode]
        override suspend fun getAllBanks(): List<Bank> = banks.values.toList()
        override fun observeAllBanks(): Flow<List<Bank>> = flowOf(banks.values.toList())
        override suspend fun getBankCount(): Int = banks.size
    }

    private class FakeAccountRepository : BankAccountRepository {
        val accounts = linkedMapOf<String, BankAccount>()
        override suspend fun addAccount(account: BankAccount) {
            accounts[account.accountId] = account
            if (account.isActive) activateAccount(account.accountId)
        }
        override suspend fun updateAccount(account: BankAccount) {
            accounts[account.accountId] = account
            if (account.isActive) activateAccount(account.accountId)
        }
        override suspend fun deleteAccount(account: BankAccount) { accounts.remove(account.accountId) }
        override suspend fun getAccount(accountId: String): BankAccount? = accounts[accountId]
        override suspend fun getAllAccounts(): List<BankAccount> = accounts.values.toList()
        override fun observeAllAccounts(): Flow<List<BankAccount>> = flowOf(accounts.values.toList())
        override suspend fun getActiveAccount(): BankAccount? = accounts.values.firstOrNull { it.isActive }
        override suspend fun activateAccount(accountId: String) {
            check(accounts.containsKey(accountId))
            accounts.keys.toList().forEach { id ->
                accounts[id] = accounts.getValue(id).copy(isActive = id == accountId)
            }
        }
        override suspend fun getAccountCount(): Int = accounts.size
    }

    private fun bank(enabled: Boolean = true) =
        Bank("001", "Test Bank", enabled, 100L, 100L)

    private fun account(
        id: String = "account-1",
        bankCode: String = "001",
        masked: String = "****1234",
        currency: String = "NGN",
        active: Boolean = false,
        created: Long = 100L
    ) = BankAccount(id, bankCode, masked, null, currency, active, created, created)

    private fun setup(): Pair<FakeAccountRepository, FakeBankRepository> {
        val accounts = FakeAccountRepository()
        val banks = FakeBankRepository().apply { banks["001"] = bank() }
        return accounts to banks
    }

    @Test fun addAccountSavesNormalisedAccount() = runBlocking {
        val (accounts, banks) = setup()
        val input = account(masked = "  ****1234  ", currency = "ngn")
        assertEquals(
            AddBankAccountUseCase.Result.Saved,
            AddBankAccountUseCase(accounts, banks)(input)
        )
        assertEquals("NGN", accounts.accounts["account-1"]?.currencyCode)
        assertEquals("****1234", accounts.accounts["account-1"]?.accountNumberMasked)
    }

    @Test fun addAccountRejectsMissingBank() = runBlocking {
        val (accounts, banks) = setup()
        banks.banks.clear()
        assertEquals(
            AddBankAccountUseCase.Result.BankNotFound,
            AddBankAccountUseCase(accounts, banks)(account())
        )
    }

    @Test fun addAccountRejectsDisabledBank() = runBlocking {
        val (accounts, banks) = setup()
        banks.banks["001"] = bank(enabled = false)
        assertTrue(AddBankAccountUseCase(accounts, banks)(account()) is AddBankAccountUseCase.Result.Invalid)
    }

    @Test fun addAccountRejectsBlankAccountNumber() = runBlocking {
        val (accounts, banks) = setup()
        assertTrue(AddBankAccountUseCase(accounts, banks)(account(masked = " ")) is AddBankAccountUseCase.Result.Invalid)
    }

    @Test fun addAccountRejectsInvalidCurrency() = runBlocking {
        val (accounts, banks) = setup()
        assertTrue(AddBankAccountUseCase(accounts, banks)(account(currency = "NAIRA")) is AddBankAccountUseCase.Result.Invalid)
    }

    @Test fun updateAccountReturnsNotFound() = runBlocking {
        val (accounts, banks) = setup()
        assertEquals(
            UpdateBankAccountUseCase.Result.NotFound,
            UpdateBankAccountUseCase(accounts, banks)(account())
        )
    }

    @Test fun updateAccountPreservesCreatedAt() = runBlocking {
        val (accounts, banks) = setup()
        accounts.accounts["account-1"] = account(created = 123L)
        val result = UpdateBankAccountUseCase(accounts, banks)(account(created = 999L))
        assertEquals(UpdateBankAccountUseCase.Result.Updated, result)
        assertEquals(123L, accounts.accounts["account-1"]?.createdAt)
    }

    @Test fun getAccountRejectsBlankId() = runBlocking {
        val (accounts, _) = setup()
        assertNull(GetBankAccountUseCase(accounts)(" "))
    }

    @Test fun activateAccountMakesItTheOnlyActiveAccount() = runBlocking {
        val (accounts, banks) = setup()
        accounts.accounts["account-1"] = account(id = "account-1")
        accounts.accounts["account-2"] = account(id = "account-2", active = true)
        assertEquals(
            ActivateBankAccountUseCase.Result.Activated,
            ActivateBankAccountUseCase(accounts, banks)("account-1")
        )
        assertTrue(accounts.accounts["account-1"]!!.isActive)
        assertFalse(accounts.accounts["account-2"]!!.isActive)
    }

    @Test fun activateAccountRejectsMissingAccount() = runBlocking {
        val (accounts, banks) = setup()
        assertEquals(
            ActivateBankAccountUseCase.Result.AccountNotFound,
            ActivateBankAccountUseCase(accounts, banks)("missing")
        )
    }

    @Test fun activateAccountRejectsDisabledBank() = runBlocking {
        val (accounts, banks) = setup()
        accounts.accounts["account-1"] = account()
        banks.banks["001"] = bank(enabled = false)
        assertTrue(
            ActivateBankAccountUseCase(accounts, banks)("account-1")
                is ActivateBankAccountUseCase.Result.Rejected
        )
    }

    @Test fun getActiveAccountReturnsRepositoryValue() = runBlocking {
        val (accounts, _) = setup()
        accounts.accounts["account-1"] = account(active = true)
        assertEquals("account-1", GetActiveBankAccountUseCase(accounts)()?.accountId)
    }

    @Test fun accountCountReturnsRepositoryCount() = runBlocking {
        val (accounts, _) = setup()
        accounts.accounts["account-1"] = account()
        assertEquals(1, GetBankAccountCountUseCase(accounts)())
    }
}
