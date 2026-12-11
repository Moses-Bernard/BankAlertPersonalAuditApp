package com.bapa.domain.audit
import com.bapa.domain.model.*
import org.junit.Test
import org.junit.Assert.*
class ContinuousBalanceTest {
 private fun debit(id:String,time:Long,amount:Long,balance:Long?) = AuditObservation(BankTransaction(id,"a",amount,TransactionDirection.DEBIT,TransactionType.OTHER,"test",null,null,time,time,null,null,TransactionSource.SMS,null,false,null,null),balance,BalanceKind.AVAILABLE)
 private val a=debit("a",1,5000,145000)
 private val b=debit("b",2,2000,null)
 private val c=debit("c",4,3000,135000)
 @Test fun intermediateExpected(){ assertEquals(143000L,BalanceTimeline.reconstruct("a",listOf(a,b,c))[1].expectedKobo) }
 @Test fun gap(){ assertEquals(-5000L,BalanceTimeline.reconstruct("a",listOf(c,b,a)).last().differenceKobo) }
 @Test fun auditGap(){ assertEquals(-5000L,AuditEngine().audit("a",listOf(a,b,c)).findings.single{it.type==AuditFindingType.UNEXPLAINED_MOVEMENT}.differenceKobo) }
 @Test fun recovered(){ assertEquals(0L,BalanceTimeline.reconstruct("a",listOf(a,b,c,debit("d",3,5000,null))).last().differenceKobo) }
 @Test fun reanchor(){ assertEquals(0L,BalanceTimeline.reconstruct("a",listOf(a,b,c,debit("e",5,1000,134000))).last().differenceKobo) }
 @Test fun incompatible(){ assertNull(BalanceTimeline.reconstruct("a",listOf(a,b,c.copy(balanceKind=BalanceKind.LEDGER))).last().differenceKobo) }
}
