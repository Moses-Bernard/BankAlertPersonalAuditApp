package com.bapa.data.local.entity
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index
@Entity(tableName = "audit_history", indices = [Index("accountId")])
data class AuditHistoryEntity(@PrimaryKey val findingId: String, val accountId: String, val type: String, val explanation: String, val differenceKobo: Long?, val status: String, val updatedAt: Long, val proof: String? = null)
@Entity(tableName = "audit_history_events", indices = [Index("findingId")])
data class AuditHistoryEvent(@PrimaryKey val eventId: String, val findingId: String, val status: String, val occurredAt: Long)

@Entity(tableName = "notification_outbox")
data class NotificationOutbox(@PrimaryKey val channel: String, val token: String)
