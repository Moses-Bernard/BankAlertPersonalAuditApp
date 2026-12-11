package com.bapa.data.sms.parser
import com.bapa.data.sms.model.*
class GtBankSmsParser: BankSmsParser {
    override fun canParse(message: SmsMessage): Boolean =
        listOf("Acct:", "Amt:", "Desc:", "Avail Bal:", "Date:").all {
            key -> message.originalBody.lineSequence().any { it.trim().startsWith(key, true) }
        }
    override fun parse(message: SmsMessage): SmsParseResult {
        if (!canParse(message)) return SmsParseResult.Unsupported(message)
        val lines = message.originalBody.lines()
        fun field(key: String) = SmsParsingSupport.field(lines, key)
        val amt = Regex("""NGN\s*([\d,.]+)\s+(DR|CR)""", RegexOption.IGNORE_CASE).matchEntire(field("Amt").orEmpty())
        val bal = Regex("""NGN\s*([\d,.]+)""", RegexOption.IGNORE_CASE).matchEntire(field("Avail Bal").orEmpty())
        return SmsParsingSupport.result(message, "GTBANK", field("Acct"), amt?.groupValues?.get(1),
            amt?.groupValues?.get(2), field("Desc"), field("Date"), bal?.groupValues?.get(1), "uuuu-MM-dd h:mm:ss a")
    }
}
