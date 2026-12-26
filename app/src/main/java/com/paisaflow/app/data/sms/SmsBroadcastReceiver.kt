package com.paisaflow.app.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.paisaflow.app.PaisaFlowApp
import com.paisaflow.app.data.model.TransactionSource

/**
 * Listens for incoming bank/UPI SMS alerts when auto-capture is enabled.
 */
class SmsBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val app = context.applicationContext as? PaisaFlowApp ?: return
        if (!app.repository.isAutoCaptureEnabled()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val grouped = messages.groupBy { it.originatingAddress.orEmpty() }

        for ((sender, parts) in grouped) {
            val fullBody = parts.joinToString("") { it.messageBody.orEmpty() }
            val timestamp = parts.maxOfOrNull { it.timestampMillis } ?: System.currentTimeMillis()
            app.repository.ingestIncomingSms(
                sender = sender,
                body = fullBody,
                timestampMillis = timestamp,
                source = TransactionSource.SMS
            )
        }
    }
}
