package com.bapa.domain.audit

/** Conservative proof: original observations unchanged, new linked evidence, and every checkpoint reconciled. */
object ResolutionProof {
    fun fingerprint(o: AuditObservation): String {
        val t = o.transaction
        val fields = listOf(t.transactionId, t.accountId, t.amountKobo, t.direction, t.occurredAt, o.reportedBalanceKobo, o.balanceKind, t.isReversed, t.reversalOfTransactionId)
        return java.security.MessageDigest.getInstance("SHA-256").digest(fields.joinToString("|").toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
    fun capture(f: AuditFinding, observations: List<AuditObservation>): String? {
        if (f.type != AuditFindingType.UNEXPLAINED_MOVEMENT || f.transactionIds.size != 2) return null
        val a = observations.singleOrNull { it.transaction.transactionId == f.transactionIds[0] } ?: return null
        val b = observations.singleOrNull { it.transaction.transactionId == f.transactionIds[1] } ?: return null
        if (a.transaction.occurredAt >= b.transaction.occurredAt) return null
        val interval = observations.filter { it.transaction.occurredAt in a.transaction.occurredAt..b.transaction.occurredAt }
        return listOf(a.transaction.transactionId, b.transaction.transactionId, interval.map(::fingerprint).sorted().joinToString(",")).joinToString(";")
    }
    fun confirmed(proof: String?, observations: List<AuditObservation>, linkedIds: Set<String>): Boolean {
        val parts = proof?.split(';') ?: return false
        if (parts.size != 3) return false
        val a = observations.singleOrNull { it.transaction.transactionId == parts[0] } ?: return false
        val b = observations.singleOrNull { it.transaction.transactionId == parts[1] } ?: return false
        val interval = observations.filter { it.transaction.occurredAt in a.transaction.occurredAt..b.transaction.occurredAt }
        if (a.transaction.transactionId !in linkedIds || b.transaction.transactionId !in linkedIds) return false
        val old = parts[2].split(',').toSet()
        if (!interval.map(::fingerprint).containsAll(old)) return false
        val added = interval.filter { fingerprint(it) !in old }
        if (added.isEmpty() || added.any { it.transaction.transactionId !in linkedIds || it.transaction.source != com.bapa.domain.model.TransactionSource.SMS }) return false
        if (interval.any { it.transaction.isReversed } || interval.map { it.transaction.occurredAt }.distinct().size != interval.size) return false
        val points = BalanceTimeline.reconstruct(a.transaction.accountId, interval)
        val checks = points.drop(1).filter { it.reportedKobo != null }
        return checks.isNotEmpty() && checks.last().transactionId == b.transaction.transactionId && checks.all { it.differenceKobo == 0L }
    }
}
