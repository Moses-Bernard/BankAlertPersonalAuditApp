package com.bapa.data.sms.integration

import androidx.room.withTransaction
import com.bapa.core.database.BapaDatabase
import com.bapa.data.local.entity.SmsEvidenceEntity
import com.bapa.data.sms.model.*
import com.bapa.data.sms.registry.SmsParserRegistry
import com.bapa.data.sms.mapper.*
import com.bapa.domain.model.*
import com.bapa.domain.repository.TransactionRepository

class SmsImportService(
    private val database: BapaDatabase,
    private val transactions: TransactionRepository,
    private val registry: SmsParserRegistry = SmsParserRegistry()
) {
    suspend fun stage(message: SmsMessage): SmsEvidenceEntity = database.withTransaction {
        val dao = database.smsEvidenceDao()
        val id = SmsEvidenceIdentity.of(message)
        dao.get(id)?.let { return@withTransaction it }
        val result = registry.parse(message)
        val parsed = (result as? SmsParseResult.Parsed)?.transaction
        val reason = when (result) {
            is SmsParseResult.Invalid -> result.reason
            is SmsParseResult.Unsupported -> "Unsupported format"
            is SmsParseResult.Parsed -> result.transaction.warnings.joinToString("; ").ifBlank { null }
        }
        val evidence = SmsEvidenceEntity(id, message.sender, message.originalBody, message.receivedAt,
            if (parsed != null && parsed.warnings.isEmpty()) "READY" else "REVIEW",
            null, parsed?.reportedBalanceKobo,
            if (parsed?.bankCode == "GTBANK") "AVAILABLE" else "UNKNOWN", reason)
        dao.insert(evidence)
        requireNotNull(dao.get(id))
    }

    suspend fun confirm(evidenceId: String, account: BankAccount,
                        allowPossibleDuplicate: Boolean = false): SmsEvidenceEntity = database.withTransaction {
        val dao = database.smsEvidenceDao()
        val evidence = requireNotNull(dao.get(evidenceId)) { "Evidence not found" }
        if (evidence.status == "IMPORTED") return@withTransaction evidence
        val parsed = (registry.parse(SmsMessage(evidence.sender, evidence.originalBody, evidence.receivedAt))
            as? SmsParseResult.Parsed)?.transaction ?: error("Alert cannot be mapped")
        val mapped = SmsTransactionMapper().map(parsed, account)
        if (mapped !is SmsMappingResult.Mapped) error("Alert or account requires review")
        val t = mapped.transaction
        val duplicate = transactions.findPossibleDuplicate(t.accountId, t.amountKobo, t.direction,
            (t.occurredAt - 120000L).coerceAtLeast(0L), t.occurredAt + 120000L)
        if (duplicate != null && !allowPossibleDuplicate) {
            val review = evidence.copy(status = "REVIEW", reason = "Possible duplicate transaction")
            dao.update(review)
            return@withTransaction review
        }
        transactions.addTransaction(t)
        val imported = evidence.copy(status = "IMPORTED", transactionId = t.transactionId, reason = null)
        dao.update(imported)
        imported
    }
}
