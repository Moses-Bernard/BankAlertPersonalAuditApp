package com.bapa.data.sms.model
import com.bapa.domain.model.*
data class ParsedSmsTransaction(
    val bankCode: String, val accountNumberMasked: String,
    val amountKobo: Long, val direction: TransactionDirection,
    val transactionType: TransactionType, val description: String,
    val occurredAt: Long?, val reportedBalanceKobo: Long?,
    val message: SmsMessage, val warnings: List<String>
)
sealed interface SmsParseResult {
    data class Parsed(val transaction: ParsedSmsTransaction): SmsParseResult
    data class Unsupported(val message: SmsMessage): SmsParseResult
    data class Invalid(val message: SmsMessage, val reason: String): SmsParseResult
}
