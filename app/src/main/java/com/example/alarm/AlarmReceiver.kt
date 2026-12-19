package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.WakePactApp

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WakePactApp
        when (intent.action) {
            ACTION_ALARM_TRIGGER -> {
                // Start ringing safely via the app-scoped controller first so audio,
                // vibration, countdown, and the full-screen notification work even if
                // Android denies background startForegroundService().
                app.ringingController.startRinging(intent.extras)
                app.ringingController.tryPromoteToForegroundService(context)
            }
            ACTION_DISMISS_FROM_NOTIFICATION -> {
                app.ringingController.dismiss()
            }
        }
    }

    companion object {
        const val ACTION_ALARM_TRIGGER = "com.example.wakepact.ACTION_ALARM_TRIGGER"
        const val ACTION_DISMISS_FROM_NOTIFICATION = "com.example.wakepact.ACTION_DISMISS_FROM_NOTIFICATION"
    }
}
