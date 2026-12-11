package com.bapa.data.sms.parser
import com.bapa.data.sms.model.*
class ZenithSmsParser: BankSmsParser {
    override fun canParse(message: SmsMessage): Boolean {
        val lines = message.originalBody.lines().map { it.trim() }
        return lines.any { it.startsWith("Acct:", true) } &&
            lines.any { it.startsWith("DT:", true) } &&
            lines.any { it.startsWith("Bal:", true) } &&
            lines.any { it.contains("*966#") }
    }
    override fun parse(message: SmsMessage): SmsParseResult {
        if (!canParse(message)) return SmsParseResult.Unsupported(message)
        val lines = message.originalBody.lines().map { it.trim() }
        fun field(key: String) = SmsParsingSupport.field(lines, key)
        val amounts = lines.mapNotNull { Regex("""(CR|DR)\s+Amt:\s*([\d,.]+)""", RegexOption.IGNORE_CASE).matchEntire(it) }
        val amt = amounts.singleOrNull()
        val dateIndex = lines.indexOfFirst { it.startsWith("DT:", true) }
        val amountIndex = lines.indexOfFirst { Regex("""(?i)^(CR|DR)\s+Amt:""").containsMatchIn(it) }
        val desc = if (amountIndex > dateIndex) lines.subList(dateIndex + 1, amountIndex).filter { it.isNotBlank() }.joinToString(" ") else null
        return SmsParsingSupport.result(message, "ZENITH", field("Acct"), amt?.groupValues?.get(2),
            amt?.groupValues?.get(1), desc, field("DT"), field("Bal"), "dd/MM/uuuu hh:mm:ss a")
    }
}
