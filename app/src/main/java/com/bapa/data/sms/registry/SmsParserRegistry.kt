package com.bapa.data.sms.registry
import com.bapa.data.sms.model.*
import com.bapa.data.sms.parser.*
class SmsParserRegistry(private val parsers: List<BankSmsParser> = listOf(GtBankSmsParser(), ZenithSmsParser())) {
    fun parse(message: SmsMessage): SmsParseResult {
        val matches = parsers.filter { it.canParse(message) }
        return when(matches.size) {
            0 -> SmsParseResult.Unsupported(message)
            1 -> matches.single().parse(message)
            else -> SmsParseResult.Invalid(message, "Ambiguous bank format")
        }
    }
}
