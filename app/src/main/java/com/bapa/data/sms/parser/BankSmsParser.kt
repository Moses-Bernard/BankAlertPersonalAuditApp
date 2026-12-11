package com.bapa.data.sms.parser
import com.bapa.data.sms.model.*
interface BankSmsParser {
    fun canParse(message: SmsMessage): Boolean
    fun parse(message: SmsMessage): SmsParseResult
}
