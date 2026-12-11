package com.bapa.domain.automation
import org.junit.Assert.*
import org.junit.Test
class AutomationPolicyTest {
    @Test fun interval() { assertEquals(6L, AutomationPolicy.INTERVAL_HOURS) }
    @Test fun overlap() { assertEquals(100L, AutomationPolicy.scanStart(AutomationPolicy.OVERLAP_MS + 100, 0)) }
    @Test fun historyFloor() { assertEquals(200L, AutomationPolicy.scanStart(100, 200)) }
    @Test fun validMatch() { assertTrue(AutomationPolicy.mayImport(true, 1, true)) }
    @Test fun disabled() { assertFalse(AutomationPolicy.mayImport(false, 1, true)) }
    @Test fun unknown() { assertFalse(AutomationPolicy.mayImport(true, 0, true)) }
    @Test fun ambiguous() { assertFalse(AutomationPolicy.mayImport(true, 2, true)) }
    @Test fun invalid() { assertFalse(AutomationPolicy.mayImport(true, 1, false)) }
}
