package com.bapa.data.sms.mapper
import com.bapa.data.sms.model.*
import com.bapa.domain.model.*
import java.util.UUID
sealed interface SmsMappingResult {
    data class Mapped(val transaction: BankTransaction, val evidence: SmsMessage): SmsMappingResult
    data class NeedsReview(val reasons: List<String>): SmsMappingResult
}
class SmsTransactionMapper {
    fun map(parsed: ParsedSmsTransaction, account: BankAccount, recordedAt: Long = System.currentTimeMillis()): SmsMappingResult {
        val problems = buildList {
            addAll(parsed.warnings)
            if (parsed.occurredAt == null || parsed.amountKobo <= 0 || parsed.direction == TransactionDirection.UNKNOWN) add("Invalid transaction")
            if (account.accountId.isBlank() || !account.bankCode.equals(parsed.bankCode, true) ||
                account.currencyCode != "NGN" || account.accountNumberMasked != parsed.accountNumberMasked) add("Account requires confirmation")
        }
        if (problems.isNotEmpty()) return SmsMappingResult.NeedsReview(problems)
        return SmsMappingResult.Mapped(BankTransaction(
            UUID.randomUUID().toString(), account.accountId, parsed.amountKobo, parsed.direction,
            parsed.transactionType, parsed.description, null, null, requireNotNull(parsed.occurredAt),
            recordedAt, null, null, TransactionSource.SMS, null, false, null, null
        ), parsed.message)
    }
}
