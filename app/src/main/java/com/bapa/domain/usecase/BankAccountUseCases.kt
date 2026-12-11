package com.bapa.domain.usecase

import com.bapa.domain.model.BankAccount
import com.bapa.domain.repository.BankAccountRepository
import com.bapa.domain.repository.BankRepository
import kotlinx.coroutines.flow.Flow

private fun validateBankAccount(account: BankAccount): String? {
    if (account.accountId.isBlank()) return "Bank account ID is required."
    if (account.bankCode.isBlank()) return "A bank must be selected."
    if (account.accountNumberMasked.isBlank()) return "A masked account number is required."

    val currency = account.currencyCode.trim().uppercase()
    if (!currency.matches(Regex("^[A-Z]{3}$"))) {
        return "Currency code must contain exactly three letters."
    }
    return null
}

class AddBankAccountUseCase(
    private val accountRepository: BankAccountRepository,
    private val bankRepository: BankRepository
) {
    sealed class Result {
        data object Saved : Result()
        data object BankNotFound : Result()
        data class Invalid(val reason: String) : Result()
    }

    suspend operator fun invoke(account: BankAccount): Result {
        val validationError = validateBankAccount(account)
        if (validationError != null) return Result.Invalid(validationError)

        val bankCode = account.bankCode.trim().uppercase()
        val bank = bankRepository.getBank(bankCode) ?: return Result.BankNotFound
        if (!bank.isEnabled) {
            return Result.Invalid("The selected bank is currently disabled.")
        }

        accountRepository.addAccount(
            account.copy(
                bankCode = bankCode,
                accountNumberMasked = account.accountNumberMasked.trim(),
                accountName = account.accountName?.trim()?.takeIf { it.isNotEmpty() },
                currencyCode = account.currencyCode.trim().uppercase()
            )
        )
        return Result.Saved
    }
}

class UpdateBankAccountUseCase(
    private val accountRepository: BankAccountRepository,
    private val bankRepository: BankRepository
) {
    sealed class Result {
        data object Updated : Result()
        data object NotFound : Result()
        data object BankNotFound : Result()
        data class Invalid(val reason: String) : Result()
    }

    suspend operator fun invoke(account: BankAccount): Result {
        val validationError = validateBankAccount(account)
        if (validationError != null) return Result.Invalid(validationError)

        val existing = accountRepository.getAccount(account.accountId)
            ?: return Result.NotFound

        val bankCode = account.bankCode.trim().uppercase()
        val bank = bankRepository.getBank(bankCode) ?: return Result.BankNotFound
        if (!bank.isEnabled) {
            return Result.Invalid("The selected bank is currently disabled.")
        }

        accountRepository.updateAccount(
            account.copy(
                bankCode = bankCode,
                accountNumberMasked = account.accountNumberMasked.trim(),
                accountName = account.accountName?.trim()?.takeIf { it.isNotEmpty() },
                currencyCode = account.currencyCode.trim().uppercase(),
                createdAt = existing.createdAt,
                updatedAt = maxOf(System.currentTimeMillis(), existing.createdAt)
            )
        )
        return Result.Updated
    }
}

class GetBankAccountUseCase(
    private val repository: BankAccountRepository
) {
    suspend operator fun invoke(accountId: String): BankAccount? {
        if (accountId.isBlank()) return null
        return repository.getAccount(accountId.trim())
    }
}

class ObserveBankAccountsUseCase(
    private val repository: BankAccountRepository
) {
    operator fun invoke(): Flow<List<BankAccount>> = repository.observeAllAccounts()
}

class GetActiveBankAccountUseCase(
    private val repository: BankAccountRepository
) {
    suspend operator fun invoke(): BankAccount? = repository.getActiveAccount()
}

class ActivateBankAccountUseCase(
    private val accountRepository: BankAccountRepository,
    private val bankRepository: BankRepository
) {
    sealed class Result {
        data object Activated : Result()
        data object AccountNotFound : Result()
        data object BankNotFound : Result()
        data class Rejected(val reason: String) : Result()
    }

    suspend operator fun invoke(accountId: String): Result {
        if (accountId.isBlank()) {
            return Result.Rejected("Bank account ID is required.")
        }

        val account = accountRepository.getAccount(accountId.trim())
            ?: return Result.AccountNotFound
        val bank = bankRepository.getBank(account.bankCode)
            ?: return Result.BankNotFound

        if (!bank.isEnabled) {
            return Result.Rejected("The account's bank is currently disabled.")
        }

        accountRepository.activateAccount(account.accountId)
        return Result.Activated
    }
}

class GetBankAccountCountUseCase(
    private val repository: BankAccountRepository
) {
    suspend operator fun invoke(): Int = repository.getAccountCount()
}
