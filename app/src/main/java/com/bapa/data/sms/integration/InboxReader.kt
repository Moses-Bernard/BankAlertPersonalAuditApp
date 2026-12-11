package com.bapa.data.sms.integration

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import com.bapa.data.sms.model.SmsMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InboxReader(private val context: Context) {
    suspend fun readSince(since: Long, limit: Int = 500): List<SmsMessage> = withContext(Dispatchers.IO) {
        require(since >= 0 && limit in 1..5000)
        check(context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            "SMS permission not granted"
        }
        val messages = mutableListOf<SmsMessage>()
        val projection = arrayOf("address", "body", "date")
        context.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, projection,
            "date >= ?", arrayOf(since.toString()), "date DESC")?.use { cursor ->
            while (messages.size < limit && cursor.moveToNext()) {
                val body = cursor.getString(1) ?: continue
                messages.add(SmsMessage(cursor.getString(0), body, cursor.getLong(2)))
            }
        } ?: error("SMS inbox unavailable")
        messages
    }
}
