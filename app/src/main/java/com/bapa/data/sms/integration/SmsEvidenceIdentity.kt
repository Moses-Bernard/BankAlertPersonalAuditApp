package com.bapa.data.sms.integration

import com.bapa.data.sms.model.SmsMessage
import java.security.MessageDigest

object SmsEvidenceIdentity {
    fun of(message: SmsMessage): String {
        val sender = message.sender
        val input = "${sender?.length ?: -1}:${sender.orEmpty()}:${message.receivedAt}:${message.originalBody}"
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
