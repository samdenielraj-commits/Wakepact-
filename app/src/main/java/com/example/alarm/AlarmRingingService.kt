package com.example.alarm

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.WakePactApp

/**
 * Thin foreground-service wrapper that keeps the WakePact process prioritized
 * while an alarm is ringing. All alarm state, audio, vibration, countdown, and
 * SMS escalation live in [AlarmRingingController] so the app never crashes if
 * Android restricts background `startForegroundService()` calls.
 */
class AlarmRingingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as WakePactApp
        val controller = app.ringingController

        when (intent?.action) {
            ACTION_ATTACH, ACTION_START -> {
                if (intent.action == ACTION_START && !controller.isRinging()) {
                    controller.startRinging(intent.extras)
                }
                if (!controller.isRinging()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val started = startForegroundSafe(controller.buildNotification())
                if (!started) {
                    stopSelf()
                }
            }
            ACTION_DISMISS -> {
                controller.dismiss()
                stopSelf()
            }
            ACTION_SNOOZE -> {
                controller.snooze()
                stopSelf()
            }
            ACTION_SEND_ALL_CLEAR -> {
                controller.sendAllClear()
            }
            ACTION_CLOSE_AFTER_ALERT -> {
                controller.closeAfterAlert()
                stopSelf()
            }
            else -> {
                if (!controller.isRinging()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafe(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (_: Exception) {
            // Gracefully yield if the OS blocks foreground promotion (API 31+ / 34+ restrictions)
            false
        }
    }

    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_ATTACH = "com.example.wakepact.ACTION_ATTACH_RINGING"
        const val ACTION_START = "com.example.wakepact.ACTION_START_RINGING"
        const val ACTION_DISMISS = "com.example.wakepact.ACTION_DISMISS_RINGING"
        const val ACTION_SNOOZE = "com.example.wakepact.ACTION_SNOOZE_RINGING"
        const val ACTION_SEND_ALL_CLEAR = "com.example.wakepact.ACTION_SEND_ALL_CLEAR"
        const val ACTION_CLOSE_AFTER_ALERT = "com.example.wakepact.ACTION_CLOSE_AFTER_ALERT"
    }
}
