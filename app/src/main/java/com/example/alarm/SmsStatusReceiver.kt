package com.example.alarm

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import com.example.WakePactApp
import com.example.data.AlertEventType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SMS_SENT) return
        val logId = intent.getLongExtra(EXTRA_LOG_ID, -1L)
        if (logId <= 0L) return
        val friendName = intent.getStringExtra(EXTRA_FRIEND_NAME).orEmpty().ifBlank { "friend" }
        val result = resultCode

        val pendingResult = goAsync()
        val app = context.applicationContext as WakePactApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (result) {
                    Activity.RESULT_OK -> {
                        app.repository.updateLogStatus(
                            id = logId,
                            eventType = AlertEventType.ALERT_DELIVERED,
                            detail = "SMS accepted by carrier for $friendName.",
                        )
                    }
                    SmsManager.RESULT_ERROR_NO_SERVICE -> {
                        app.repository.updateLogStatus(
                            id = logId,
                            eventType = AlertEventType.ALERT_FAILED,
                            detail = "Carrier reported no cellular service.",
                        )
                    }
                    SmsManager.RESULT_ERROR_RADIO_OFF -> {
                        app.repository.updateLogStatus(
                            id = logId,
                            eventType = AlertEventType.ALERT_FAILED,
                            detail = "Cellular radio is turned off (Airplane mode).",
                        )
                    }
                    SmsManager.RESULT_ERROR_NULL_PDU -> {
                        app.repository.updateLogStatus(
                            id = logId,
                            eventType = AlertEventType.ALERT_FAILED,
                            detail = "Carrier rejected SMS payload.",
                        )
                    }
                    else -> {
                        app.repository.updateLogStatus(
                            id = logId,
                            eventType = AlertEventType.ALERT_FAILED,
                            detail = "SMS send failed (code $result). Use Open SMS App to resend.",
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.example.wakepact.ACTION_SMS_SENT"
        const val EXTRA_LOG_ID = "extra_log_id"
        const val EXTRA_FRIEND_NAME = "extra_friend_name"
        const val EXTRA_FRIEND_PHONE = "extra_friend_phone"
        const val EXTRA_MESSAGE_TEXT = "extra_message_text"
    }
}
