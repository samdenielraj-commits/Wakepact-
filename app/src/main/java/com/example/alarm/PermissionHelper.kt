package com.example.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class ReadinessStatus(
    val notificationsGranted: Boolean,
    val exactAlarmAllowed: Boolean,
    val smsGranted: Boolean,
    val fullScreenIntentAllowed: Boolean,
    val hasTelephony: Boolean,
) {
    val coreReadyCount: Int
        get() = listOf(
            notificationsGranted,
            exactAlarmAllowed,
            smsGranted,
            fullScreenIntentAllowed,
        ).count { it }

    val totalChecks: Int = 4

    val allReady: Boolean
        get() = coreReadyCount == totalChecks
}

object PermissionHelper {
    fun getReadinessStatus(context: Context): ReadinessStatus {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

        val exactAlarmAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(AlarmManager::class.java)
            am?.canScheduleExactAlarms() == true
        } else {
            true
        }

        val smsGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS,
        ) == PackageManager.PERMISSION_GRANTED

        val fullScreenIntentAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.canUseFullScreenIntent() == true
        } else {
            true
        }

        val hasTelephony = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

        return ReadinessStatus(
            notificationsGranted = notificationsGranted,
            exactAlarmAllowed = exactAlarmAllowed,
            smsGranted = smsGranted,
            fullScreenIntentAllowed = fullScreenIntentAllowed,
            hasTelephony = hasTelephony,
        )
    }
}
