
package com.bapa.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "bank_accounts",
    foreignKeys = [
        ForeignKey(
            entity = BankEntity::class,
            parentColumns = ["bankCode"],
            childColumns = ["bankCode"],
            onDelete = ForeignKey.NO_ACTION,
            onUpdate = ForeignKey.NO_ACTION
        )
    ],
    indices = [
        Index(value = ["bankCode"]),
        Index(value = ["isActive"])
    ]
)
data class BankAccountEntity(

    @PrimaryKey
    val accountId: String = UUID.randomUUID().toString(),

    val bankCode: String,

    // Store only a masked account number, e.g. ****1234.
    val accountNumberMasked: String,

    val accountName: String? = null,

    val currencyCode: String = "NGN",

    val isActive: Boolean = true,

    val createdAt: Long = System.currentTimeMillis(),

    val updatedAt: Long = System.currentTimeMillis()
)
