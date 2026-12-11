package com.bapa.data.sms.integration
import androidx.room.withTransaction
import com.bapa.core.database.BapaDatabase
import com.bapa.data.local.entity.*
import com.bapa.domain.audit.*
import java.util.UUID
class AuditHistoryService(private val db: BapaDatabase) {
    suspend fun record(summary: AuditSummary): Int = db.withTransaction {
        val dao = db.auditHistoryDao()
        val observations = StoredAnalysisService(db, com.bapa.data.repository.TransactionRepositoryImpl(db.transactionDao())).observations(summary.accountId)
        val linked = db.smsEvidenceDao().getAll().filter { it.status == "IMPORTED" }.mapNotNull { it.transactionId }.toSet()
        val old = dao.list(summary.accountId).associateBy { it.findingId }
        val current = summary.findings.associateBy { FindingLifecycle.key(summary.accountId, it) }
        var opened = 0
        for ((id, f) in current) {
            val prior = old[id]
            val status = requireNotNull(FindingLifecycle.next(prior?.status?.takeUnless { it == "NOT_CURRENT" }, true))
            if (prior != null && prior.status == status && prior.proof == null) {
                ResolutionProof.capture(f, observations)?.let { dao.save(prior.copy(proof = it)) }
            }
            if (prior?.status != status) {
                val now = System.currentTimeMillis()
                dao.save(AuditHistoryEntity(id, summary.accountId, f.type.name, f.explanation, f.differenceKobo, status, now, ResolutionProof.capture(f, observations)))
                dao.event(AuditHistoryEvent(UUID.randomUUID().toString(), id, status, now))
                if (status == "OPEN" && f.type in setOf(AuditFindingType.UNEXPLAINED_MOVEMENT, AuditFindingType.ARITHMETIC_MISMATCH) ) {
                    opened++
                    dao.enqueue(NotificationOutbox("audit", UUID.randomUUID().toString()))
                }
            }
        }
        // Absence alone is not proof of resolution: evidence may have been deleted or become ambiguous.
        for ((id, prior) in old) if (id !in current) {
            val now = System.currentTimeMillis()
            val status = if (ResolutionProof.confirmed(prior.proof, observations, linked)) "RESOLVED" else "NOT_CURRENT"
            if (prior.status != status) {
                dao.save(prior.copy(status = status, updatedAt = now))
                dao.event(AuditHistoryEvent(UUID.randomUUID().toString(), id, status, now))
            }
        }
        opened
    }
    suspend fun acknowledge(accountId: String, id: String) = db.withTransaction {
        val dao = db.auditHistoryDao()
        val row = dao.list(accountId).firstOrNull { it.findingId == id } ?: return@withTransaction
        if (row.status != "OPEN") return@withTransaction
        val now = System.currentTimeMillis()
        dao.save(row.copy(status = "ACKNOWLEDGED", updatedAt = now))
        dao.event(AuditHistoryEvent(UUID.randomUUID().toString(), id, "ACKNOWLEDGED", now))
    }
}
