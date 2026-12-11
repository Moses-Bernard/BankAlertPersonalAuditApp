
package com.bapa.domain.model

data class BankAccount(
    val accountId: String,
    val bankCode: String,
    val accountNumberMasked: String,
    val accountName: String? = null,
    val currencyCode: String = "NGN",
    val isActive: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
