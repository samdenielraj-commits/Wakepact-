package com.example.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.WakePactApp
import com.example.data.AlertEventType
import com.example.data.AlertLogEntity
import com.example.data.ChallengeType
import com.example.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Single source of truth for an active ringing alarm session (audio, vibration,
 * snooze, and dismiss).
 */
class AlarmRingingController(
    private val app: WakePactApp,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val toneEngine = AlarmToneEngine(app)
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null

    init {
        scope.launch {
            toneEngine.status.collect { latest ->
                AlarmRingingStateHolder.mutate { it.copy(audioStatus = latest) }
            }
        }
    }

    private var isActive: Boolean = false
    private var currentAlarmId: Long = -1L
    private var currentLabel: String = "Alarm"
    private var currentTimeText: String = ""
    private var currentSnoozeCount: Int = 0
    private var currentMaxSnoozes: Int = 1
    private var currentSnoozeMinutes: Int = 5
    private var currentIsTestAlarm: Boolean = false
    private var currentChallengeType: String = ChallengeType.HOLD
    private var currentVibrate: Boolean = true
    private var currentToneId: String = AlarmToneCatalog.DEFAULT_TONE_ID
    private var currentCustomToneUri: String = ""

    @Synchronized
    fun startRinging(extras: Bundle?) {
        currentAlarmId = extras?.getLong(AlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
        currentLabel = extras?.getString(AlarmScheduler.EXTRA_ALARM_LABEL).orEmpty().ifBlank { "Alarm" }
        currentSnoozeCount = extras?.getInt(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0) ?: 0
        currentMaxSnoozes = extras?.getInt(AlarmScheduler.EXTRA_MAX_SNOOZES, 1) ?: 1
        currentSnoozeMinutes = extras?.getInt(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 5) ?: 5
        currentIsTestAlarm = extras?.getBoolean(AlarmScheduler.EXTRA_IS_TEST_ALARM, false) ?: false
        currentChallengeType = extras?.getString(AlarmScheduler.EXTRA_CHALLENGE_TYPE) ?: ChallengeType.HOLD
        currentVibrate = extras?.getBoolean(AlarmScheduler.EXTRA_VIBRATE, true) ?: true
        currentToneId = extras?.getString(AlarmScheduler.EXTRA_TONE_ID)
            ?.takeIf { it.isNotBlank() } ?: AlarmToneCatalog.DEFAULT_TONE_ID
        currentCustomToneUri = extras?.getString(AlarmScheduler.EXTRA_CUSTOM_TONE_URI).orEmpty()
        isActive = true

        val cal = Calendar.getInstance()
        currentTimeText = TimeUtils.formatFullTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))

        acquireWakeLock()

        val audioStatus = toneEngine.startLoopingAlarm(currentToneId, currentCustomToneUri)
        if (currentVibrate) startVibration()

        AlarmRingingStateHolder.update(
            ActiveRingingState(
                alarmId = currentAlarmId,
                alarmLabel = currentLabel,
                alarmTimeText = currentTimeText,
                snoozeCount = currentSnoozeCount,
                maxSnoozes = currentMaxSnoozes,
                snoozeMinutes = currentSnoozeMinutes,
                isTestAlarm = currentIsTestAlarm,
                challengeType = currentChallengeType,
                audioStatus = audioStatus,
                toneId = currentToneId,
            )
        )

        postNotification()

        runCatching {
            val activityIntent = Intent(app, AlarmRingingActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            app.startActivity(activityIntent)
        }

        // Disable one-time alarms or reschedule repeating alarms cleanly
        scope.launch(Dispatchers.IO) {
            val dbAlarm = if (currentAlarmId > 0L) app.repository.getAlarmById(currentAlarmId) else null
            if (!currentIsTestAlarm && dbAlarm != null) {
                if (dbAlarm.repeatDaysMask == 0) {
                    app.repository.setAlarmEnabled(dbAlarm.id, false)
                } else {
                    app.alarmScheduler.scheduleAlarm(dbAlarm)
                }
            }
        }
    }

    fun isRinging(): Boolean = isActive

    fun unlockAudio() {
        val status = toneEngine.unlockAndCheckStatus()
        AlarmRingingStateHolder.mutate { it.copy(audioStatus = status) }
    }

    fun enableAudioFromUserTap() {
        val status = toneEngine.enableAudioFromUserTap()
        AlarmRingingStateHolder.mutate { it.copy(audioStatus = status) }
    }

    fun playTestTone() {
        val status = toneEngine.playTestTone()
        AlarmRingingStateHolder.mutate { it.copy(audioStatus = status) }
    }

    fun tryPromoteToForegroundService(context: Context) {
        if (!isActive) return
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_ATTACH
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            // Android 12+/14+/15+ may disallow background FGS start.
            // AlarmRingingController continues audio and vibration with the posted notification.
        }
    }

    fun buildNotification(): Notification {
        val fullScreenIntent = Intent(app, AlarmRingingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val fullScreenPi = PendingIntent.getActivity(
            app,
            0,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissPi = PendingIntent.getBroadcast(
            app,
            1,
            Intent(app, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_DISMISS_FROM_NOTIFICATION
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(app, WakePactApp.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Wake up! $currentLabel")
            .setContentText("Tap to dismiss or snooze")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(0, "I'm Awake", dismissPi)
            .build()
    }

    private fun postNotification() {
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm?.notify(AlarmRingingService.NOTIFICATION_ID, buildNotification())
        }
    }

    fun dismiss() {
        if (!isActive) {
            stopAndCleanUp()
            return
        }
        val alarmId = currentAlarmId
        val label = currentLabel
        val snoozes = currentSnoozeCount
        scope.launch(Dispatchers.IO) {
            app.repository.logEvent(
                AlertLogEntity(
                    alarmId = alarmId.takeIf { it > 0 },
                    alarmLabel = label,
                    eventType = AlertEventType.WOKE_UP,
                    detail = if (snoozes > 0) {
                        "Dismissed after $snoozes snooze(s)."
                    } else {
                        "Alarm dismissed."
                    },
                )
            )
        }
        stopAndCleanUp()
    }

    fun snooze() {
        if (!isActive || currentSnoozeCount >= currentMaxSnoozes) return
        val nextCount = currentSnoozeCount + 1
        app.alarmScheduler.scheduleSnooze(
            alarmId = currentAlarmId,
            alarmLabel = currentLabel,
            snoozeMinutes = currentSnoozeMinutes,
            maxSnoozes = currentMaxSnoozes,
            nextSnoozeCount = nextCount,
            isTestAlarm = currentIsTestAlarm,
            challengeType = currentChallengeType,
            vibrate = currentVibrate,
            toneId = currentToneId,
            customToneUri = currentCustomToneUri,
        )
        val alarmId = currentAlarmId
        val label = currentLabel
        val maxSnoozes = currentMaxSnoozes
        val isTest = currentIsTestAlarm
        val snoozeMins = currentSnoozeMinutes
        scope.launch(Dispatchers.IO) {
            val remainingText = if (isTest) "10 sec (test)" else "$snoozeMins min"
            app.repository.logEvent(
                AlertLogEntity(
                    alarmId = alarmId.takeIf { it > 0 },
                    alarmLabel = label,
                    eventType = AlertEventType.SNOOZED,
                    detail = "Snoozed $nextCount/$maxSnoozes — ringing again in $remainingText.",
                )
            )
        }
        stopAndCleanUp()
    }

    @Suppress("DEPRECATION")
    private fun startVibration() {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                app.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0, 600, 400, 600, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                vib?.vibrate(pattern, 0)
            }
        }
    }

    private fun stopAudioAndVibration() {
        toneEngine.stopAll()
        AlarmRingingStateHolder.mutate { it.copy(audioStatus = toneEngine.status.value) }
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun acquireWakeLock() {
        runCatching {
            releaseWakeLock()
            val pm = app.getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "WakePact::AlarmWakeLock",
            )?.apply {
                acquire(15 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopAndCleanUp() {
        isActive = false
        stopAudioAndVibration()
        releaseWakeLock()
        AlarmRingingStateHolder.update(null)
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm?.cancel(AlarmRingingService.NOTIFICATION_ID)
        }
        runCatching {
            app.stopService(Intent(app, AlarmRingingService::class.java))
        }
    }
}
