package com.bapa.domain.audit
import com.bapa.domain.model.*
import org.junit.Test
import org.junit.Assert.*
class BalanceTimelineTest {
    private fun debit(id: String, time: Long, amount: Long, balance: Long) = AuditObservation(
        BankTransaction(id,"a",amount,TransactionDirection.DEBIT,TransactionType.OTHER,"test",null,null,time,time,null,null,TransactionSource.SMS,null,false,null,null),balance,BalanceKind.AVAILABLE)
    @Test fun opening() { assertEquals(150000L, BalanceTimeline.reconstruct("a",listOf(debit("1",1,5000,145000))).single().inferredOpeningKobo) }
    @Test fun gapAndRecovery() {
        val a=debit("1",1,5000,145000); val b=debit("3",3,3000,137000); val c=debit("2",2,5000,140000)
        assertEquals(-5000L,BalanceTimeline.reconstruct("a",listOf(b,a)).last().differenceKobo)
        assertEquals(0L,BalanceTimeline.reconstruct("a",listOf(b,c,a)).last().differenceKobo)
    }
    @Test fun incompatible() { assertNull(BalanceTimeline.reconstruct("a",listOf(debit("1",1,5,100),debit("2",2,5,95).copy(balanceKind=BalanceKind.UNKNOWN))).last().expectedKobo) }
    @Test fun tied() { assertNull(BalanceTimeline.reconstruct("a",listOf(debit("1",1,5,100),debit("2",1,5,95),debit("3",2,5,90))).last().expectedKobo) }
}
