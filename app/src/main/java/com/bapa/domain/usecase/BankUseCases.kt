package com.bapa.domain.usecase

import com.bapa.domain.model.Bank
import com.bapa.domain.repository.BankRepository
import kotlinx.coroutines.flow.Flow

class AddBankUseCase(
    private val repository: BankRepository
) {
    sealed class Result {
        data object Saved : Result()
        data object AlreadyExists : Result()
        data class Invalid(val reason: String) : Result()
    }

    suspend operator fun invoke(bank: Bank): Result {
        val code = bank.bankCode.trim().uppercase()
        val name = bank.bankName.trim()

        if (code.isBlank()) return Result.Invalid("Bank code is required.")
        if (name.isBlank()) return Result.Invalid("Bank name is required.")
        if (code.length > 32) return Result.Invalid("Bank code is too long.")

        if (repository.getBank(code) != null) return Result.AlreadyExists

        repository.addBank(
            bank.copy(
                bankCode = code,
                bankName = name
            )
        )
        return Result.Saved
    }
}

class UpdateBankUseCase(
    private val repository: BankRepository
) {
    sealed class Result {
        data object Updated : Result()
        data object NotFound : Result()
        data class Invalid(val reason: String) : Result()
    }

    suspend operator fun invoke(bank: Bank): Result {
        val code = bank.bankCode.trim().uppercase()
        val name = bank.bankName.trim()

        if (code.isBlank()) return Result.Invalid("Bank code is required.")
        if (name.isBlank()) return Result.Invalid("Bank name is required.")

        val existing = repository.getBank(code) ?: return Result.NotFound

        repository.updateBank(
            bank.copy(
                bankCode = code,
                bankName = name,
                createdAt = existing.createdAt,
                updatedAt = maxOf(System.currentTimeMillis(), existing.createdAt)
            )
        )
        return Result.Updated
    }
}

class GetBankUseCase(
    private val repository: BankRepository
) {
    suspend operator fun invoke(bankCode: String): Bank? {
        val code = bankCode.trim().uppercase()
        if (code.isBlank()) return null
        return repository.getBank(code)
    }
}

class ObserveBanksUseCase(
    private val repository: BankRepository
) {
    operator fun invoke(): Flow<List<Bank>> = repository.observeAllBanks()
}

class GetBankCountUseCase(
    private val repository: BankRepository
) {
    suspend operator fun invoke(): Int = repository.getBankCount()
}
