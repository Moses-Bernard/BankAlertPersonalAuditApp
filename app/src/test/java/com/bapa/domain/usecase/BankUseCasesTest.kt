package com.bapa.domain.usecase

import com.bapa.domain.model.Bank
import com.bapa.domain.repository.BankRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BankUseCasesTest {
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

    private fun bank(
        code: String = "001",
        name: String = "Test Bank",
        enabled: Boolean = true,
        created: Long = 100L,
        updated: Long = 100L
    ) = Bank(code, name, enabled, created, updated)

    @Test fun addBankNormalisesAndSaves() = runBlocking {
        val repo = FakeBankRepository()
        val result = AddBankUseCase(repo)(bank(" abc ", "  Example Bank  "))
        assertEquals(AddBankUseCase.Result.Saved, result)
        assertEquals("ABC", repo.banks["ABC"]?.bankCode)
        assertEquals("Example Bank", repo.banks["ABC"]?.bankName)
    }

    @Test fun addBankRejectsBlankCode() = runBlocking {
        val result = AddBankUseCase(FakeBankRepository())(bank(" ", "Bank"))
        assertTrue(result is AddBankUseCase.Result.Invalid)
    }

    @Test fun addBankRejectsBlankName() = runBlocking {
        val result = AddBankUseCase(FakeBankRepository())(bank("001", " "))
        assertTrue(result is AddBankUseCase.Result.Invalid)
    }

    @Test fun addBankRejectsDuplicateCode() = runBlocking {
        val repo = FakeBankRepository().apply { banks["001"] = bank() }
        assertEquals(
            AddBankUseCase.Result.AlreadyExists,
            AddBankUseCase(repo)(bank())
        )
    }

    @Test fun updateBankReturnsNotFound() = runBlocking {
        assertEquals(
            UpdateBankUseCase.Result.NotFound,
            UpdateBankUseCase(FakeBankRepository())(bank())
        )
    }

    @Test fun updateBankPreservesCreationTime() = runBlocking {
        val repo = FakeBankRepository().apply { banks["001"] = bank(created = 100L) }
        val result = UpdateBankUseCase(repo)(bank(name = "Updated"))
        assertEquals(UpdateBankUseCase.Result.Updated, result)
        assertEquals(100L, repo.banks["001"]?.createdAt)
        assertEquals("Updated", repo.banks["001"]?.bankName)
    }

    @Test fun getBankRejectsBlankCode() = runBlocking {
        assertNull(GetBankUseCase(FakeBankRepository())(" "))
    }

    @Test fun getBankFindsCaseInsensitiveCode() = runBlocking {
        val repo = FakeBankRepository().apply { banks["ABC"] = bank("ABC") }
        assertEquals("ABC", GetBankUseCase(repo)(" abc ")?.bankCode)
    }

    @Test fun countReturnsRepositoryCount() = runBlocking {
        val repo = FakeBankRepository().apply { banks["001"] = bank() }
        assertEquals(1, GetBankCountUseCase(repo)())
    }
}
