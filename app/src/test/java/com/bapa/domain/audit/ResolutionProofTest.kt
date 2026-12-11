package com.bapa.domain.audit
import com.bapa.domain.model.*
import org.junit.Test
import org.junit.Assert.*
class ResolutionProofTest {
    private fun debit(id: String, time: Long, amount: Long, balance: Long?) = AuditObservation(BankTransaction(id,"acct",amount,TransactionDirection.DEBIT,TransactionType.OTHER,"test",null,null,time,time,null,null,TransactionSource.SMS,null,false,null,null),balance,BalanceKind.AVAILABLE)
    private val a = debit("a",1,5000,145000)
    private val b = debit("b",2,2000,null)
    private val c = debit("c",4,3000,135000)
    private val d = debit("d",3,5000,null)
    private val original = listOf(a,b,c)
    private val proof = ResolutionProof.capture(AuditEngine().audit("acct",original).findings.single { it.type == AuditFindingType.UNEXPLAINED_MOVEMENT }, original)
    private val linked = setOf("a","b","c","d")
    @Test fun recovered() { assertTrue(ResolutionProof.confirmed(proof,original+d,linked)) }
    @Test fun absentProof() { assertFalse(ResolutionProof.confirmed(null,original+d,linked)) }
    @Test fun deletedOriginal() { assertFalse(ResolutionProof.confirmed(proof,listOf(a,c,d),linked)) }
    @Test fun unlinkedNew() { assertFalse(ResolutionProof.confirmed(proof,original+d,linked-"d")) }
    @Test fun changedOriginal() { assertFalse(ResolutionProof.confirmed(proof,listOf(a,b.copy(transaction=b.transaction.copy(amountKobo=7000)),c),linked)) }
    @Test fun stillGap() { assertFalse(ResolutionProof.confirmed(proof,original+d.copy(transaction=d.transaction.copy(amountKobo=4000)),linked)) }
}
