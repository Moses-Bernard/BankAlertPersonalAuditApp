package com.bapa.data.local.dao
import androidx.room.*
import com.bapa.data.local.entity.*
@Dao interface AuditHistoryDao {
    @Query("SELECT * FROM audit_history WHERE accountId = :accountId ORDER BY updatedAt DESC") suspend fun list(accountId: String): List<AuditHistoryEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(row: AuditHistoryEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun enqueue(row: NotificationOutbox)
    @Query("SELECT * FROM notification_outbox") suspend fun pending(): List<NotificationOutbox>
    @Query("DELETE FROM notification_outbox WHERE channel = :channel AND token = :token") suspend fun delivered(channel: String, token: String)
    @Insert suspend fun event(row: AuditHistoryEvent)
}
