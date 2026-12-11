package com.bapa.data.sms.parser
import com.bapa.data.sms.model.*
import com.bapa.domain.model.*
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

internal object SmsParsingSupport {
    fun money(s: String): Long? {
        if (!Regex("""(?:\d+|\d{1,3}(?:,\d{3})+)(?:\.\d{1,2})?""").matches(s)) return null
        return runCatching { BigDecimal(s.replace(",", "")).movePointRight(2).longValueExact() }.getOrNull()
    }
    fun field(lines: List<String>, key: String): String? {
        val matches = lines.filter { it.substringBefore(':').trim().equals(key, true) && ':' in it }
        return matches.singleOrNull()?.substringAfter(':')?.trim()
    }
    fun result(message: SmsMessage, bank: String, account: String?, amount: String?,
               token: String?, description: String?, date: String?, balance: String?,
               pattern: String): SmsParseResult {
        val kobo = amount?.let(::money)
        val direction = when(token?.uppercase(Locale.ROOT)) {
            "DR" -> TransactionDirection.DEBIT
            "CR" -> TransactionDirection.CREDIT
            else -> TransactionDirection.UNKNOWN
        }
        if (account.isNullOrBlank() || !Regex("""[\d*Xx]+""").matches(account) ||
            account.none { it == '*' || it == 'X' || it == 'x' } ||
            kobo == null || kobo <= 0 || direction == TransactionDirection.UNKNOWN ||
            description.isNullOrBlank()) return SmsParseResult.Invalid(message, "Invalid required fields")
        val time = runCatching {
            LocalDateTime.parse(date.orEmpty(), DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
                .withResolverStyle(ResolverStyle.STRICT))
                .atZone(ZoneId.of("Africa/Lagos")).toInstant().toEpochMilli()
        }.getOrNull()
        val bal = balance?.let(::money)
        val warnings = buildList {
            if (time == null) add("Invalid or incomplete transaction timestamp")
            if (bal == null) add("Invalid or missing reported balance")
        }
        val type = when {
            Regex("""\b(commission|bank charge|transfer fee)\b""", RegexOption.IGNORE_CASE).containsMatchIn(description) -> TransactionType.BANK_CHARGE
            Regex("""\b(transfer|NIP|TRF|GTWORLD)\b""", RegexOption.IGNORE_CASE).containsMatchIn(description) -> TransactionType.TRANSFER
            else -> TransactionType.OTHER
        }
        return SmsParseResult.Parsed(ParsedSmsTransaction(bank, account, kobo, direction, type,
            description, time, bal, message, warnings))
    }
}
