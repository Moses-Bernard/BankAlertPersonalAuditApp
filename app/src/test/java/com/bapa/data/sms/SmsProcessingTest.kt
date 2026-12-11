package com.bapa.data.sms
import com.bapa.data.sms.model.*
import com.bapa.data.sms.registry.*
import com.bapa.data.sms.mapper.*
import com.bapa.domain.model.*
import org.junit.Test
import org.junit.Assert.*
class SmsProcessingTest {
    private val registry = SmsParserRegistry()
    @Test fun sample1() {
        val message = SmsMessage(null, "Acct: ******1234\nAmt: NGN25.00 DR\nDesc: Commission on NIP Transfer\nAvail Bal: NGN102,639.48\nDate: 2026-06-19 6:05:11 PM", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("GTBANK", parsed.bankCode)
        assertEquals(2500L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(false, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }
    @Test fun sample2() {
        val message = SmsMessage(null, "Acct: ******1234\nAmt: NGN8,217.00 DR\nDesc: NIP TRANSFER TO PSB - INTERSWITCH/MULTICHOICE NI\nAvail Bal: NGN102,664.48\nDate: 2026-06-19 6:05:11 PM", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("GTBANK", parsed.bankCode)
        assertEquals(821700L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(false, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }
    @Test fun sample3() {
        val message = SmsMessage(null, "Acct: ******1234\nAmt: NGN10.00 DR\nDesc: Commission on NIP Transfer\nAvail Bal: NGN111,582.23\nDate: 2026-06-19 11:56:43 AM", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("GTBANK", parsed.bankCode)
        assertEquals(1000L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(false, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }
    @Test fun sample4() {
        val message = SmsMessage(null, "Acct: ******1234\nAmt: NGN20,000.00 DR\nDesc: VIA GTWORLD FROM PERSON A TO PERSON B\nAvail Bal: NGN114,092.23\nDate: 2026-06-19 11:54:56 A", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("GTBANK", parsed.bankCode)
        assertEquals(2000000L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(true, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }
    @Test fun sample5() {
        val message = SmsMessage(null, "Acct:123****456\nDT:17/06/2026 06:42:36 PM\nNIP/ROLEZ/PERSON A/Thrift\nCR Amt:30,000.00\nBal:2,130,172.11\nDial *966# for quick airtime/Data purchase", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("ZENITH", parsed.bankCode)
        assertEquals(3000000L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(false, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
    }
    @Test fun sample6() {
        val message = SmsMessage(null, "Acct:123****456\nDT:29/05/2026 01:52:15 PM\nETI Savings\nCR Amt:5,000.00\nBal:1,215,048.11\nDial *966# for quick airtime/Data purchase", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("ZENITH", parsed.bankCode)
        assertEquals(500000L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(false, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
    }
    @Test fun sample7() {
        val message = SmsMessage(null, "Acct:123****456\nDT:09/06/2026 10:06:31 PM\nISW Thrift/AT117 TRF ABC123\nCR Amt:30,000.00\nBal:2,070,172.11\nDial *966# for quick airtime/Data purchase", 1L)
        val parsed = (registry.parse(message) as SmsParseResult.Parsed).transaction
        assertEquals("ZENITH", parsed.bankCode)
        assertEquals(3000000L, parsed.amountKobo)
        assertEquals(message, parsed.message)
        assertEquals(false, parsed.warnings.isNotEmpty())
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
    }
    @Test fun unsupported() {
        assertTrue(registry.parse(SmsMessage(null, "Unrelated message", 1L)) is SmsParseResult.Unsupported)
    }
    @Test fun malformedAmount() {
        val body = "Acct: ******1234\nAmt: NGN1,2.00 DR\nDesc: Transfer\nAvail Bal: NGN100.00\nDate: 2026-06-19 6:05:11 PM"
        assertTrue(registry.parse(SmsMessage(null, body, 1L)) is SmsParseResult.Invalid)
    }
    @Test fun mapperChecksAccountAndPreservesEvidence() {
        val body = "Acct: ******1234\nAmt: NGN25.00 DR\nDesc: Commission on NIP Transfer\nAvail Bal: NGN100.00\nDate: 2026-06-19 6:05:11 PM"
        val parsed = (registry.parse(SmsMessage(null, body, 1L)) as SmsParseResult.Parsed).transaction
        val account = BankAccount("a", "GTBANK", "******1234", createdAt = 1L, updatedAt = 1L)
        val mapped = SmsTransactionMapper().map(parsed, account) as SmsMappingResult.Mapped
        assertEquals(TransactionType.BANK_CHARGE, mapped.transaction.transactionType)
        assertEquals(TransactionSource.SMS, mapped.transaction.source)
        assertEquals(parsed.message, mapped.evidence)
        assertNull(mapped.transaction.closingBalanceKobo)
        assertTrue(SmsTransactionMapper().map(parsed, account.copy(bankCode = "ZENITH")) is SmsMappingResult.NeedsReview)
    }
}
