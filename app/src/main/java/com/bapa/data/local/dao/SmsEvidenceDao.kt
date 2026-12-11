package com.bapa.data.local.dao

import androidx.room.*
import com.bapa.data.local.entity.SmsEvidenceEntity

@Dao
interface SmsEvidenceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(evidence: SmsEvidenceEntity): Long
    @Update suspend fun update(evidence: SmsEvidenceEntity)
    @Query("SELECT * FROM sms_evidence WHERE evidenceId = :id")
    suspend fun get(id: String): SmsEvidenceEntity?
    @Query("SELECT * FROM sms_evidence ORDER BY receivedAt DESC")
    suspend fun getAll(): List<SmsEvidenceEntity>
}
