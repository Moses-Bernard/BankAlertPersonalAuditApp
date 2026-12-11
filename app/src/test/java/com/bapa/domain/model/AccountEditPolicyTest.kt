package com.bapa.domain.model
import org.junit.Test
class AccountEditPolicyTest {
    private val a = BankAccount("a","GTBANK","****1234",null,"NGN",true,1,1)
    @Test fun nicknameAllowed() { AccountEditPolicy.validate(a,a.copy(accountName="New"),true,listOf(a)) }
    @Test fun unusedIdentityAllowed() { AccountEditPolicy.validate(a,a.copy(bankCode="ZENITH",accountNumberMasked="****9876"),false,listOf(a)) }
    @Test(expected=IllegalArgumentException::class) fun usedIdentityBlocked() { AccountEditPolicy.validate(a,a.copy(accountNumberMasked="****9876"),true,listOf(a)) }
    @Test(expected=IllegalArgumentException::class) fun duplicateBlocked() { AccountEditPolicy.validate(a,a,false,listOf(a.copy(accountId="b"))) }
}
