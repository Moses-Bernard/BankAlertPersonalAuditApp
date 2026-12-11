package com.bapa.data.sms.integration

import com.bapa.data.sms.model.SmsMessage
import org.junit.Assert.*
import org.junit.Test

class SmsEvidenceIdentityTest {
    private val message = SmsMessage("BANK", "Alert", 100L)
    @Test fun stable() { assertEquals(SmsEvidenceIdentity.of(message), SmsEvidenceIdentity.of(message.copy())) }
    @Test fun differentTime() { assertNotEquals(SmsEvidenceIdentity.of(message), SmsEvidenceIdentity.of(message.copy(receivedAt = 101L))) }
    @Test fun differentSender() { assertNotEquals(SmsEvidenceIdentity.of(message), SmsEvidenceIdentity.of(message.copy(sender = "OTHER"))) }
    @Test fun differentBody() { assertNotEquals(SmsEvidenceIdentity.of(message), SmsEvidenceIdentity.of(message.copy(originalBody = "Alert "))) }
    @Test fun nullSenderDistinct() { assertNotEquals(SmsEvidenceIdentity.of(message.copy(sender = null)), SmsEvidenceIdentity.of(message.copy(sender = ""))) }
}
