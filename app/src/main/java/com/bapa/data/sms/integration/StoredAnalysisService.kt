package com.bapa.data.sms.integration

import androidx.room.withTransaction
import com.bapa.core.database.BapaDatabase
import com.bapa.domain.repository.TransactionRepository
import com.bapa.domain.audit.*
import com.bapa.domain.expenses.*

class StoredAnalysisService(private val database: BapaDatabase,
                            private val transactions: TransactionRepository) {
    suspend fun observations(accountId: String): List<AuditObservation> {
        val evidence = database.smsEvidenceDao().getAll()
            .filter { it.status == "IMPORTED" && it.transactionId != null }
            .associateBy { it.transactionId }
        val observations = transactions.getTransactionsByAccount(accountId).map { t ->
            val e = evidence[t.transactionId]
            AuditObservation(t, e?.reportedBalanceKobo ?: t.closingBalanceKobo,
                if (e?.balanceKind == "AVAILABLE") BalanceKind.AVAILABLE else BalanceKind.UNKNOWN)
        }
        return observations
    }
    suspend fun audit(accountId: String): AuditSummary = database.withTransaction {
        AuditEngine().audit(accountId, observations(accountId))
    }
    suspend fun timeline(accountId: String): List<BalanceCheckpoint> = database.withTransaction {
        BalanceTimeline.reconstruct(accountId, observations(accountId))
    }
    suspend fun expenses(accountId: String, period: SpendingPeriod,
                         budgets: List<BudgetLimit> = emptyList()): ExpenseSummary =
        ExpensesAdvisor().analyze(accountId, transactions.getTransactionsByAccount(accountId), period, budgets)
}
