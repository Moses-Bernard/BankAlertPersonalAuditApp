
package com.bapa.domain.model

data class Bank(
    val bankCode: String,
    val bankName: String,
    val isEnabled: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)
