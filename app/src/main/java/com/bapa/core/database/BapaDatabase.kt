
package com.bapa.core.database

import com.bapa.data.local.entity.SmsEvidenceEntity
import com.bapa.data.local.dao.SmsEvidenceDao
import com.bapa.data.local.entity.AuditHistoryEntity
import com.bapa.data.local.entity.AuditHistoryEvent
import com.bapa.data.local.dao.AuditHistoryDao
import com.bapa.data.local.entity.NotificationOutbox
import androidx.room.Database
import androidx.room.RoomDatabase
import com.bapa.data.local.dao.BankAccountDao
import com.bapa.data.local.dao.BankDao
import com.bapa.data.local.dao.TransactionDao
import com.bapa.data.local.entity.BankAccountEntity
import com.bapa.data.local.entity.BankEntity
import com.bapa.data.local.entity.TransactionEntity

@Database(
    entities = [
        BankEntity::class,
        BankAccountEntity::class,
        TransactionEntity::class, SmsEvidenceEntity::class, AuditHistoryEntity::class, AuditHistoryEvent::class, NotificationOutbox::class
    ],
    version = 6,
    exportSchema = true
)
abstract class BapaDatabase : RoomDatabase() {

    abstract fun bankDao(): BankDao

    abstract fun bankAccountDao(): BankAccountDao

    abstract fun transactionDao(): TransactionDao
    abstract fun auditHistoryDao(): AuditHistoryDao
    abstract fun smsEvidenceDao(): SmsEvidenceDao
}
