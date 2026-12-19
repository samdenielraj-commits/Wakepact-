package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.AlarmEntity
import com.example.data.ChallengeType
import com.example.util.TimeUtils

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    fun scheduleAlarm(alarm: AlarmEntity): Long? {
        if (!alarm.enabled) {
            cancelAlarm(alarm.id)
            return null
        }
        val triggerAt = TimeUtils.computeNextTriggerMillis(
            hour = alarm.hour,
            minute = alarm.minute,
            repeatDaysMask = alarm.repeatDaysMask,
        )
        scheduleTriggerIntent(
            requestCode = requestCodeForAlarm(alarm.id),
            triggerAtMillis = triggerAt,
            alarmId = alarm.id,
            alarmLabel = alarm.label,
            graceSeconds = alarm.graceMinutes * 60L,
            snoozeCount = 0,
            isTestAlarm = false,
            friendId = alarm.friendId ?: -1L,
            challengeType = alarm.challengeType,
            customMessage = alarm.customMessage,
            snoozeMinutes = alarm.snoozeMinutes,
            maxSnoozes = alarm.maxSnoozes,
            vibrate = alarm.vibrate,
            toneId = alarm.toneId,
            customToneUri = alarm.customToneUri,
        )
        return triggerAt
    }

    fun scheduleTestAlarm(
        delaySeconds: Long = 5L,
        graceSeconds: Long = 20L,
        friendId: Long? = null,
        label: String = "Test Wake-Up",
        challengeType: String = ChallengeType.HOLD,
        customMessage: String = "",
        toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
        customToneUri: String = "",
    ): Long {
        val triggerAt = System.currentTimeMillis() + (delaySeconds * 1000L)
        scheduleTriggerIntent(
            requestCode = TEST_ALARM_REQUEST_CODE,
            triggerAtMillis = triggerAt,
            alarmId = TEST_ALARM_ID,
            alarmLabel = label,
            graceSeconds = graceSeconds,
            snoozeCount = 0,
            isTestAlarm = true,
            friendId = friendId ?: -1L,
            challengeType = challengeType,
            customMessage = customMessage,
            snoozeMinutes = 1,
            maxSnoozes = 1,
            vibrate = true,
            toneId = toneId,
            customToneUri = customToneUri,
        )
        return triggerAt
    }

    fun scheduleSnooze(
        alarmId: Long,
        alarmLabel: String,
        graceSeconds: Long,
        snoozeMinutes: Int,
        maxSnoozes: Int,
        nextSnoozeCount: Int,
        isTestAlarm: Boolean,
        friendId: Long,
        challengeType: String,
        customMessage: String,
        vibrate: Boolean,
        toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
        customToneUri: String = "",
    ) {
        val delayMs = if (isTestAlarm) 10_000L else snoozeMinutes.coerceAtLeast(1) * 60_000L
        val triggerAt = System.currentTimeMillis() + delayMs
        scheduleTriggerIntent(
            requestCode = if (isTestAlarm) TEST_ALARM_REQUEST_CODE else requestCodeForSnooze(alarmId),
            triggerAtMillis = triggerAt,
            alarmId = alarmId,
            alarmLabel = alarmLabel,
            graceSeconds = graceSeconds,
            snoozeCount = nextSnoozeCount,
            isTestAlarm = isTestAlarm,
            friendId = friendId,
            challengeType = challengeType,
            customMessage = customMessage,
            snoozeMinutes = snoozeMinutes,
            maxSnoozes = maxSnoozes,
            vibrate = vibrate,
            toneId = toneId,
            customToneUri = customToneUri,
        )
    }

    fun cancelAlarm(alarmId: Long) {
        val am = alarmManager ?: return
        listOf(requestCodeForAlarm(alarmId), requestCodeForSnooze(alarmId)).forEach { code ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_ALARM_TRIGGER
            }
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun cancelTestAlarm() {
        val am = alarmManager ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_TRIGGER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun scheduleTriggerIntent(
        requestCode: Int,
        triggerAtMillis: Long,
        alarmId: Long,
        alarmLabel: String,
        graceSeconds: Long,
        snoozeCount: Int,
        isTestAlarm: Boolean,
        friendId: Long,
        challengeType: String,
        customMessage: String,
        snoozeMinutes: Int,
        maxSnoozes: Int,
        vibrate: Boolean,
        toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
        customToneUri: String = "",
    ) {
        val am = alarmManager ?: return
        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_TRIGGER
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, alarmLabel)
            putExtra(EXTRA_GRACE_SECONDS, graceSeconds)
            putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
            putExtra(EXTRA_IS_TEST_ALARM, isTestAlarm)
            putExtra(EXTRA_FRIEND_ID, friendId)
            putExtra(EXTRA_CHALLENGE_TYPE, challengeType)
            putExtra(EXTRA_CUSTOM_MESSAGE, customMessage)
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(EXTRA_MAX_SNOOZES, maxSnoozes)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_TONE_ID, toneId)
            putExtra(EXTRA_CUSTOM_TONE_URI, customToneUri)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        try {
            // setAlarmClock reliably wakes Doze and works for alarm clocks on API 21+
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            am.setAlarmClock(info, pendingIntent)
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        }
    }

    suspend fun rescheduleAllEnabled(alarms: List<AlarmEntity>) {
        alarms.filter { it.enabled }.forEach { scheduleAlarm(it) }
    }

    companion object {
        const val TEST_ALARM_ID = -999L
        private const val TEST_ALARM_REQUEST_CODE = 999_999

        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_ALARM_LABEL = "extra_alarm_label"
        const val EXTRA_GRACE_SECONDS = "extra_grace_seconds"
        const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
        const val EXTRA_IS_TEST_ALARM = "extra_is_test_alarm"
        const val EXTRA_FRIEND_ID = "extra_friend_id"
        const val EXTRA_CHALLENGE_TYPE = "extra_challenge_type"
        const val EXTRA_CUSTOM_MESSAGE = "extra_custom_message"
        const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
        const val EXTRA_MAX_SNOOZES = "extra_max_snoozes"
        const val EXTRA_VIBRATE = "extra_vibrate"
        const val EXTRA_TONE_ID = "extra_tone_id"
        const val EXTRA_CUSTOM_TONE_URI = "extra_custom_tone_uri"

        private fun requestCodeForAlarm(alarmId: Long): Int = (10_000 + (alarmId % 100_000)).toInt()
        private fun requestCodeForSnooze(alarmId: Long): Int = (200_000 + (alarmId % 100_000)).toInt()
    }
}
