package com.bapa.domain.model
object AccountEditPolicy {
    fun validate(original: BankAccount, proposed: BankAccount, hasRecords: Boolean, others: List<BankAccount>) {
        require(original.accountId == proposed.accountId && original.createdAt == proposed.createdAt)
        require(proposed.bankCode in setOf("GTBANK", "ZENITH") && proposed.currencyCode == "NGN")
        require(proposed.accountNumberMasked.matches(Regex("[0-9*]+")) && proposed.accountNumberMasked.contains('*') && proposed.accountNumberMasked.any { it.isDigit() }) { "Enter an exact masked account." }
        require(proposed.accountName.orEmpty().length <= 100)
        require(!hasRecords || (original.bankCode == proposed.bankCode && original.accountNumberMasked == proposed.accountNumberMasked && original.currencyCode == proposed.currencyCode)) { "Account identity is locked after financial records exist." }
        require(others.none { it.accountId != original.accountId && it.bankCode == proposed.bankCode && it.accountNumberMasked == proposed.accountNumberMasked && it.currencyCode == proposed.currencyCode }) { "Account already registered." }
    }
}
