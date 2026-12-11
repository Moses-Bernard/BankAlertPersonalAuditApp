package com.bapa.domain.audit

object FindingLifecycle {
    fun next(previous: String?, present: Boolean): String? = when {
        present && (previous == null || previous == "RESOLVED") -> "OPEN"
        present -> previous
        previous != null -> "NOT_CURRENT"
        else -> null
    }
    fun key(account: String, finding: AuditFinding): String {
        val fields = listOf(account, finding.type.name, finding.differenceKobo?.toString().orEmpty()) + finding.transactionIds.sorted()
        return java.security.MessageDigest.getInstance("SHA-256").digest(fields.joinToString("") { "${it.length}:$it" }.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
