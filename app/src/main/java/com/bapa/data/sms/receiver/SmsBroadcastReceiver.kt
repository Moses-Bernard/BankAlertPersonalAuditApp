package com.bapa.data.sms.receiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.bapa.core.automation.AutomationSettings
import com.bapa.data.sms.worker.SmsSyncScheduler

class SmsBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val settings = AutomationSettings(context)
        if (settings.consent && settings.enabled("live")) SmsSyncScheduler.enqueue(context, "live")
    }
}
