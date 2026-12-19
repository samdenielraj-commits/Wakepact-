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
import com.example.data.FriendEntity
import com.example.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Single source of truth for an active ringing alarm session (audio, vibration,
 * grace countdown, friend SMS escalation, snooze, and dismiss).
 *
 * Keeping this in Application scope allows alarms to ring, count down, and
 * notify the user's friend even on Android 12+/14+/15+ devices that deny
 * background `startForegroundService()` calls with ForegroundServiceStartNotAllowedException.
 */
class AlarmRingingController(
    private val app: WakePactApp,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val toneEngine = AlarmToneEngine(app)
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var countdownJob: Job? = null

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
    private var currentGraceSeconds: Long = 180L
    private var currentSnoozeCount: Int = 0
    private var currentMaxSnoozes: Int = 1
    private var currentSnoozeMinutes: Int = 5
    private var currentIsTestAlarm: Boolean = false
    private var currentFriendId: Long = -1L
    private var currentChallengeType: String = ChallengeType.HOLD
    private var currentCustomMessage: String = ""
    private var currentVibrate: Boolean = true
    private var currentToneId: String = AlarmToneCatalog.DEFAULT_TONE_ID
    private var currentCustomToneUri: String = ""
    private var resolvedFriend: FriendEntity? = null
    private var resolvedMessage: String = ""
    private var escalationAlreadyFired: Boolean = false

    @Synchronized
    fun startRinging(extras: Bundle?) {
        currentAlarmId = extras?.getLong(AlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
        currentLabel = extras?.getString(AlarmScheduler.EXTRA_ALARM_LABEL).orEmpty().ifBlank { "Alarm" }
        currentGraceSeconds = (extras?.getLong(AlarmScheduler.EXTRA_GRACE_SECONDS, 180L) ?: 180L).coerceAtLeast(10L)
        currentSnoozeCount = extras?.getInt(AlarmScheduler.EXTRA_SNOOZE_COUNT, 0) ?: 0
        currentMaxSnoozes = extras?.getInt(AlarmScheduler.EXTRA_MAX_SNOOZES, 1) ?: 1
        currentSnoozeMinutes = extras?.getInt(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 5) ?: 5
        currentIsTestAlarm = extras?.getBoolean(AlarmScheduler.EXTRA_IS_TEST_ALARM, false) ?: false
        currentFriendId = extras?.getLong(AlarmScheduler.EXTRA_FRIEND_ID, -1L) ?: -1L
        currentChallengeType = extras?.getString(AlarmScheduler.EXTRA_CHALLENGE_TYPE) ?: ChallengeType.HOLD
        currentCustomMessage = extras?.getString(AlarmScheduler.EXTRA_CUSTOM_MESSAGE).orEmpty()
        currentVibrate = extras?.getBoolean(AlarmScheduler.EXTRA_VIBRATE, true) ?: true
        currentToneId = extras?.getString(AlarmScheduler.EXTRA_TONE_ID)
            ?.takeIf { it.isNotBlank() } ?: AlarmToneCatalog.DEFAULT_TONE_ID
        currentCustomToneUri = extras?.getString(AlarmScheduler.EXTRA_CUSTOM_TONE_URI).orEmpty()
        escalationAlreadyFired = false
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
                graceTotalSeconds = currentGraceSeconds,
                remainingSeconds = currentGraceSeconds,
                snoozeCount = currentSnoozeCount,
                maxSnoozes = currentMaxSnoozes,
                snoozeMinutes = currentSnoozeMinutes,
                isTestAlarm = currentIsTestAlarm,
                challengeType = currentChallengeType,
                escalationStage = EscalationStage.COUNTDOWN,
                audioStatus = audioStatus,
                toneId = currentToneId,
            )
        )

        postOrUpdateNotification(
            remainingSeconds = currentGraceSeconds,
            friendName = null,
            escalated = false,
        )

        // Launch full-screen ringing UI immediately when allowed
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

        // Resolve assigned friend, interpolate SMS text, and update alarm persistence
        scope.launch(Dispatchers.IO) {
            val prefs = app.settingsPreferences.getSnapshot()
            val dbAlarm = if (currentAlarmId > 0L) app.repository.getAlarmById(currentAlarmId) else null
            val friend = when {
                currentFriendId > 0L -> app.repository.getFriendById(currentFriendId)
                else -> app.repository.resolveFriendForAlarm(dbAlarm)
            }
            resolvedFriend = friend

            val template = currentCustomMessage.ifBlank { prefs.defaultMessageTemplate }
            resolvedMessage = TimeUtils.formatMessageTemplate(
                template = template,
                friendName = friend?.name.orEmpty(),
                alarmLabel = currentLabel,
                alarmTime = currentTimeText,
            )

            if (!currentIsTestAlarm && dbAlarm != null) {
                if (dbAlarm.repeatDaysMask == 0) {
                    app.repository.setAlarmEnabled(dbAlarm.id, false)
                } else {
                    app.alarmScheduler.scheduleAlarm(dbAlarm)
                }
            }

            AlarmRingingStateHolder.mutate { current ->
                current.copy(
                    friend = friend,
                    alertMessage = resolvedMessage,
                )
            }
        }

        startGraceCountdown()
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
            // AlarmRingingController continues audio, vibration, countdown, and
            // friend SMS escalation with the posted full-screen alarm notification.
        }
    }

    fun buildNotification(
        remainingSeconds: Long = AlarmRingingStateHolder.state.value?.remainingSeconds ?: currentGraceSeconds,
        friendName: String? = resolvedFriend?.name,
        escalated: Boolean = escalationAlreadyFired,
    ): Notification {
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

        val title = if (escalated) {
            "Missed: $currentLabel"
        } else {
            "Wake up! $currentLabel"
        }
        val subtitle = when {
            escalated && friendName != null -> "Friend alert triggered for $friendName"
            escalated -> "Grace period ended"
            friendName != null -> "Alerting $friendName in ${TimeUtils.formatSecondsCountdown(remainingSeconds)}"
            else -> "Countdown: ${TimeUtils.formatSecondsCountdown(remainingSeconds)}"
        }

        return NotificationCompat.Builder(app, WakePactApp.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(!escalated)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(0, if (escalated) "Close" else "I'm Awake", dismissPi)
            .build()
    }

    private fun postOrUpdateNotification(
        remainingSeconds: Long,
        friendName: String?,
        escalated: Boolean,
    ) {
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm?.notify(
                AlarmRingingService.NOTIFICATION_ID,
                buildNotification(remainingSeconds, friendName, escalated),
            )
        }
    }

    private fun startGraceCountdown() {
        countdownJob?.cancel()
        countdownJob = scope.launch {
            var remaining = currentGraceSeconds
            while (remaining > 0L && isActive) {
                delay(1000L)
                remaining -= 1L
                AlarmRingingStateHolder.mutate { it.copy(remainingSeconds = remaining) }
                if (remaining % 5L == 0L || remaining <= 10L) {
                    postOrUpdateNotification(
                        remainingSeconds = remaining,
                        friendName = resolvedFriend?.name,
                        escalated = false,
                    )
                }
            }
            if (isActive) {
                triggerFriendEscalation()
            }
        }
    }

    private fun triggerFriendEscalation() {
        if (escalationAlreadyFired) return
        escalationAlreadyFired = true
        stopAudioAndVibration()

        val friend = resolvedFriend
        if (friend == null) {
            AlarmRingingStateHolder.mutate {
                it.copy(
                    remainingSeconds = 0L,
                    escalationStage = EscalationStage.NO_FRIEND,
                    escalationDetail = "No trusted friend is assigned. Add one in the Buddies tab.",
                )
            }
            scope.launch(Dispatchers.IO) {
                app.repository.logEvent(
                    AlertLogEntity(
                        alarmId = currentAlarmId.takeIf { it > 0 },
                        alarmLabel = currentLabel,
                        eventType = AlertEventType.ALERT_FAILED,
                        detail = "Alarm was missed, but no trusted friend was configured.",
                    )
                )
            }
            postOrUpdateNotification(0L, null, true)
            return
        }

        AlarmRingingStateHolder.mutate {
            it.copy(
                remainingSeconds = 0L,
                escalationStage = EscalationStage.SENDING,
                escalationDetail = "Alerting ${friend.name}...",
            )
        }

        scope.launch(Dispatchers.IO) {
            val result = app.alertDispatcher.sendAlertMessage(
                alarmId = currentAlarmId.takeIf { it > 0 },
                alarmLabel = currentLabel,
                alarmTime = currentTimeText,
                friend = friend,
                message = resolvedMessage,
            )
            val (stage, detail) = when (result) {
                is AlertDispatchResult.Sent -> EscalationStage.SENT to result.detail
                is AlertDispatchResult.Failed -> EscalationStage.FAILED to result.detail
            }
            AlarmRingingStateHolder.mutate {
                it.copy(
                    escalationStage = stage,
                    escalationDetail = detail,
                )
            }
            postOrUpdateNotification(0L, friend.name, true)
        }
    }

    fun dismiss() {
        if (!isActive) {
            stopAndCleanUp()
            return
        }
        countdownJob?.cancel()
        if (!escalationAlreadyFired) {
            scope.launch(Dispatchers.IO) {
                app.repository.logEvent(
                    AlertLogEntity(
                        alarmId = currentAlarmId.takeIf { it > 0 },
                        alarmLabel = currentLabel,
                        friendName = resolvedFriend?.name,
                        friendPhone = resolvedFriend?.phone,
                        eventType = AlertEventType.WOKE_UP,
                        detail = if (currentSnoozeCount > 0) {
                            "Dismissed after $currentSnoozeCount snooze(s). Friend was not alerted."
                        } else {
                            "Woke up on time. Friend was not alerted."
                        },
                    )
                )
            }
        }
        stopAndCleanUp()
    }

    fun snooze() {
        if (!isActive || escalationAlreadyFired || currentSnoozeCount >= currentMaxSnoozes) return
        countdownJob?.cancel()
        val nextCount = currentSnoozeCount + 1
        app.alarmScheduler.scheduleSnooze(
            alarmId = currentAlarmId,
            alarmLabel = currentLabel,
            graceSeconds = currentGraceSeconds,
            snoozeMinutes = currentSnoozeMinutes,
            maxSnoozes = currentMaxSnoozes,
            nextSnoozeCount = nextCount,
            isTestAlarm = currentIsTestAlarm,
            friendId = currentFriendId,
            challengeType = currentChallengeType,
            customMessage = currentCustomMessage,
            vibrate = currentVibrate,
            toneId = currentToneId,
            customToneUri = currentCustomToneUri,
        )
        scope.launch(Dispatchers.IO) {
            val remainingText = if (currentIsTestAlarm) "10 sec (test)" else "$currentSnoozeMinutes min"
            app.repository.logEvent(
                AlertLogEntity(
                    alarmId = currentAlarmId.takeIf { it > 0 },
                    alarmLabel = currentLabel,
                    friendName = resolvedFriend?.name,
                    eventType = AlertEventType.SNOOZED,
                    detail = "Snoozed $nextCount/$currentMaxSnoozes — ringing again in $remainingText.",
                )
            )
        }
        stopAndCleanUp()
    }

    fun sendAllClear() {
        val friend = resolvedFriend ?: run {
            stopAndCleanUp()
            return
        }
        scope.launch(Dispatchers.IO) {
            val prefs = app.settingsPreferences.getSnapshot()
            val text = TimeUtils.formatMessageTemplate(
                template = prefs.allClearTemplate,
                friendName = friend.name,
                alarmLabel = currentLabel,
                alarmTime = currentTimeText,
            )
            app.alertDispatcher.sendAlertMessage(
                alarmId = currentAlarmId.takeIf { it > 0 },
                alarmLabel = currentLabel,
                alarmTime = currentTimeText,
                friend = friend,
                message = text,
                eventTypeOnSuccess = AlertEventType.ALL_CLEAR_SENT,
            )
            AlarmRingingStateHolder.mutate { it.copy(allClearSent = true) }
        }
    }

    fun closeAfterAlert() {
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
        countdownJob?.cancel()
        countdownJob = null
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
