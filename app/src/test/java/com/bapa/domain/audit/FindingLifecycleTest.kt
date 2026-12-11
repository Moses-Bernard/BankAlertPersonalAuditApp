package com.bapa.domain.audit
import org.junit.Test
import org.junit.Assert.*
class FindingLifecycleTest {
 @Test fun newFinding() { assertEquals("OPEN", FindingLifecycle.next(null, true)) }
 @Test fun acknowledgedStays() { assertEquals("ACKNOWLEDGED", FindingLifecycle.next("ACKNOWLEDGED", true)) }
 @Test fun reopened() { assertEquals("OPEN", FindingLifecycle.next("RESOLVED", true)) }
 @Test fun noFinding() { assertNull(FindingLifecycle.next(null, false)) }
 @Test fun stableKey() { val f = AuditFinding(AuditFindingType.UNEXPLAINED_MOVEMENT, listOf("a", "b"), "gap", 10); assertEquals(FindingLifecycle.key("x", f), FindingLifecycle.key("x", f.copy(transactionIds = listOf("b", "a")))) }
 @Test fun accountIsolation() { val f = AuditFinding(AuditFindingType.UNEXPLAINED_MOVEMENT, listOf("a"), "gap", 10); assertNotEquals(FindingLifecycle.key("x", f), FindingLifecycle.key("y", f)) }
}
