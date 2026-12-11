package com.bapa.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sms_evidence")
data class SmsEvidenceEntity(
    @PrimaryKey val evidenceId: String,
    val sender: String?,
    val originalBody: String,
    val receivedAt: Long,
    val status: String,
    val transactionId: String?,
    val reportedBalanceKobo: Long?,
    val balanceKind: String,
    val reason: String?
)
