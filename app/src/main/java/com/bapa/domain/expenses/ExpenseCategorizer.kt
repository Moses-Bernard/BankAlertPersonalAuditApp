package com.bapa.domain.expenses

import com.bapa.domain.model.*
import java.util.Locale

class ExpenseCategorizer {
    fun classify(t: BankTransaction): ExpenseCategory {
        t.category?.trim()?.uppercase(Locale.ROOT)?.let { value ->
            ExpenseCategory.values().firstOrNull { it.name == value }?.let { return it }
        }
        val d = t.description.lowercase(Locale.ROOT)
        fun has(pattern: String) = Regex("\\b(?:$pattern)\\b").containsMatchIn(d)
        return when {
            t.transactionType == TransactionType.BANK_CHARGE || has("commission|bank charge|transfer fee|sms charge|stamp duty") -> ExpenseCategory.BANK_CHARGES
            t.transactionType == TransactionType.WITHDRAWAL || has("atm withdrawal|cash withdrawal") -> ExpenseCategory.CASH_WITHDRAWALS
            t.transactionType == TransactionType.REPAYMENT || has("loan repayment") -> ExpenseCategory.LOAN_REPAYMENTS
            has("savings|investment|thrift|fixed deposit") -> ExpenseCategory.SAVINGS_INVESTMENTS
            has("airtime|data bundle|mobile data") -> ExpenseCategory.AIRTIME_DATA
            has("electricity|water bill|power bill") -> ExpenseCategory.UTILITIES
            has("school fees|tuition|textbook") -> ExpenseCategory.EDUCATION
            has("hospital|pharmacy|clinic") -> ExpenseCategory.HEALTHCARE
            has("house rent|apartment rent") -> ExpenseCategory.HOUSING
            has("groceries|supermarket|restaurant|food") -> ExpenseCategory.FOOD
            has("transport fare|bus fare|fuel|uber|bolt ride") -> ExpenseCategory.TRANSPORT
            has("netflix|dstv|gotv|cinema|spotify") -> ExpenseCategory.ENTERTAINMENT
            has("donation|charity|gift") -> ExpenseCategory.GIFTS_DONATIONS
            has("clothing|fashion|electronics") -> ExpenseCategory.SHOPPING
            t.transactionType == TransactionType.TRANSFER -> ExpenseCategory.TRANSFERS
            else -> ExpenseCategory.UNCATEGORISED
        }
    }
}
