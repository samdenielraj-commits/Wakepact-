package com.example.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.WakePactApp
import com.example.data.PersistedStopwatchState
import com.example.data.PersistedTimeToolsSnapshot
import com.example.data.PersistedTimerState
import com.example.data.TimeToolsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class StopwatchUiState(
    val isRunning: Boolean = false,
    val elapsedMs: Long = 0L,
    val startedAtEpochMs: Long = 0L,
    val accumulatedMs: Long = 0L,
    val laps: List<Long> = emptyList(), // cumulative elapsed ms, oldest -> newest
)

data class TimerUiState(
    val durationMs: Long = PersistedTimerState.DEFAULT_TIMER_DURATION_MS,
    val remainingMs: Long = PersistedTimerState.DEFAULT_TIMER_DURATION_MS,
    val endAtEpochMs: Long = 0L,
    val isRunning: Boolean = false,
    val isFinishedRinging: Boolean = false,
    val toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
) {
    val progress: Float
        get() = if (durationMs <= 0L) 0f else (remainingMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Application-scoped controller for World Clock zones, timestamp-based Stopwatch,
 * and Countdown Timer alert playback. Persists all state to DataStore so tab
 * switches and app restarts keep elapsed/remaining times accurate.
 */
class TimeToolsController(
    private val app: WakePactApp,
    private val store: TimeToolsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val toneEngine = AlarmToneEngine(app)
    private var vibrator: Vibrator? = null

    private val _worldClockZones = MutableStateFlow(PersistedTimeToolsSnapshot.DEFAULT_WORLD_CLOCK_ZONES)
    val worldClockZones: StateFlow<List<String>> = _worldClockZones.asStateFlow()

    private val _stopwatch = MutableStateFlow(StopwatchUiState())
    val stopwatch: StateFlow<StopwatchUiState> = _stopwatch.asStateFlow()

    private val _timer = MutableStateFlow(TimerUiState())
    val timer: StateFlow<TimerUiState> = _timer.asStateFlow()

    private var stopwatchTicker: Job? = null
    private var timerTicker: Job? = null

    init {
        scope.launch {
            val snapshot = store.loadSnapshot()
            _worldClockZones.value = snapshot.worldClockZoneIds

            // Restore stopwatch from timestamps
            val sw = snapshot.stopwatch
            val now = System.currentTimeMillis()
            val swElapsed = if (sw.isRunning && sw.startedAtEpochMs > 0L) {
                sw.accumulatedMs + (now - sw.startedAtEpochMs).coerceAtLeast(0L)
            } else {
                sw.accumulatedMs
            }
            _stopwatch.value = StopwatchUiState(
                isRunning = sw.isRunning && sw.startedAtEpochMs > 0L,
                elapsedMs = swElapsed,
                startedAtEpochMs = sw.startedAtEpochMs,
                accumulatedMs = sw.accumulatedMs,
                laps = sw.laps,
            )
            if (_stopwatch.value.isRunning) {
                startStopwatchTicker()
            }

            // Restore timer from end timestamp
            val tm = snapshot.timer
            when {
                tm.isFinishedRinging -> {
                    _timer.value = TimerUiState(
                        durationMs = tm.durationMs,
                        remainingMs = 0L,
                        endAtEpochMs = 0L,
                        isRunning = false,
                        isFinishedRinging = true,
                        toneId = tm.toneId,
                    )
                    triggerTimerAlertFeedback(tm.toneId)
                }
                tm.isRunning && tm.endAtEpochMs > 0L -> {
                    val left = (tm.endAtEpochMs - now).coerceAtLeast(0L)
                    if (left <= 0L) {
                        onTimerReachedZero(tm.durationMs, tm.toneId)
                    } else {
                        _timer.value = TimerUiState(
                            durationMs = tm.durationMs,
                            remainingMs = left,
                            endAtEpochMs = tm.endAtEpochMs,
                            isRunning = true,
                            isFinishedRinging = false,
                            toneId = tm.toneId,
                        )
                        startTimerTicker()
                    }
                }
                else -> {
                    _timer.value = TimerUiState(
                        durationMs = tm.durationMs,
                        remainingMs = tm.remainingMs,
                        endAtEpochMs = 0L,
                        isRunning = false,
                        isFinishedRinging = false,
                        toneId = tm.toneId,
                    )
                }
            }
        }
    }

    // ---- World Clock ----

    fun addWorldClockZone(zoneId: String) {
        val current = _worldClockZones.value
        if (current.contains(zoneId)) return
        val updated = current + zoneId
        _worldClockZones.value = updated
        scope.launch(Dispatchers.IO) { store.saveWorldClockZones(updated) }
    }

    fun removeWorldClockZone(zoneId: String) {
        val updated = _worldClockZones.value.filterNot { it == zoneId }
        _worldClockZones.value = updated
        scope.launch(Dispatchers.IO) { store.saveWorldClockZones(updated) }
    }

    fun resetWorldClockDefaults() {
        val defaults = PersistedTimeToolsSnapshot.DEFAULT_WORLD_CLOCK_ZONES
        _worldClockZones.value = defaults
        scope.launch(Dispatchers.IO) { store.saveWorldClockZones(defaults) }
    }

    // ---- Stopwatch (timestamp-based) ----

    fun startOrResumeStopwatch() {
        val cur = _stopwatch.value
        if (cur.isRunning) return
        val now = System.currentTimeMillis()
        val next = cur.copy(
            isRunning = true,
            startedAtEpochMs = now,
            elapsedMs = cur.accumulatedMs,
        )
        _stopwatch.value = next
        persistStopwatch(next)
        startStopwatchTicker()
    }

    fun pauseStopwatch() {
        val cur = _stopwatch.value
        if (!cur.isRunning) return
        val now = System.currentTimeMillis()
        val total = cur.accumulatedMs + (now - cur.startedAtEpochMs).coerceAtLeast(0L)
        stopwatchTicker?.cancel()
        stopwatchTicker = null
        val next = cur.copy(
            isRunning = false,
            startedAtEpochMs = 0L,
            accumulatedMs = total,
            elapsedMs = total,
        )
        _stopwatch.value = next
        persistStopwatch(next)
    }

    fun recordLap() {
        val cur = _stopwatch.value
        val now = System.currentTimeMillis()
        val currentElapsed = if (cur.isRunning && cur.startedAtEpochMs > 0L) {
            cur.accumulatedMs + (now - cur.startedAtEpochMs).coerceAtLeast(0L)
        } else {
            cur.elapsedMs
        }
        if (currentElapsed <= 0L) return
        val next = cur.copy(
            elapsedMs = currentElapsed,
            laps = cur.laps + currentElapsed,
        )
        _stopwatch.value = next
        persistStopwatch(next)
    }

    fun resetStopwatch() {
        stopwatchTicker?.cancel()
        stopwatchTicker = null
        val next = StopwatchUiState()
        _stopwatch.value = next
        persistStopwatch(next)
    }

    private fun startStopwatchTicker() {
        stopwatchTicker?.cancel()
        stopwatchTicker = scope.launch {
            while (isActive) {
                val cur = _stopwatch.value
                if (!cur.isRunning) break
                val elapsed = cur.accumulatedMs + (System.currentTimeMillis() - cur.startedAtEpochMs).coerceAtLeast(0L)
                _stopwatch.value = cur.copy(elapsedMs = elapsed)
                delay(33L)
            }
        }
    }

    private fun persistStopwatch(state: StopwatchUiState) {
        scope.launch(Dispatchers.IO) {
            store.saveStopwatch(
                PersistedStopwatchState(
                    isRunning = state.isRunning,
                    startedAtEpochMs = state.startedAtEpochMs,
                    accumulatedMs = state.accumulatedMs,
                    laps = state.laps,
                )
            )
        }
    }

    // ---- Timer (end-timestamp based + alert playback) ----

    fun setTimerDuration(durationMs: Long) {
        val safe = durationMs.coerceIn(1_000L, 24L * 60L * 60L * 1000L - 1_000L)
        stopTimerAlertInternal()
        timerTicker?.cancel()
        timerTicker = null
        val next = _timer.value.copy(
            durationMs = safe,
            remainingMs = safe,
            endAtEpochMs = 0L,
            isRunning = false,
            isFinishedRinging = false,
        )
        _timer.value = next
        persistTimer(next)
    }

    fun setTimerTone(toneId: String) {
        val next = _timer.value.copy(toneId = toneId)
        _timer.value = next
        persistTimer(next)
    }

    fun startOrResumeTimer() {
        val cur = _timer.value
        if (cur.isRunning) return
        val baseRemaining = if (cur.remainingMs <= 0L || cur.isFinishedRinging) cur.durationMs else cur.remainingMs
        if (baseRemaining <= 0L) return
        stopTimerAlertInternal()
        toneEngine.unlockAndCheckStatus()
        val endAt = System.currentTimeMillis() + baseRemaining
        val next = cur.copy(
            remainingMs = baseRemaining,
            endAtEpochMs = endAt,
            isRunning = true,
            isFinishedRinging = false,
        )
        _timer.value = next
        persistTimer(next)
        startTimerTicker()
    }

    fun pauseTimer() {
        val cur = _timer.value
        if (!cur.isRunning) return
        val left = (cur.endAtEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
        timerTicker?.cancel()
        timerTicker = null
        val next = cur.copy(
            remainingMs = left,
            endAtEpochMs = 0L,
            isRunning = false,
            isFinishedRinging = false,
        )
        _timer.value = next
        persistTimer(next)
    }

    fun resetTimer() {
        timerTicker?.cancel()
        timerTicker = null
        stopTimerAlertInternal()
        val cur = _timer.value
        val next = cur.copy(
            remainingMs = cur.durationMs,
            endAtEpochMs = 0L,
            isRunning = false,
            isFinishedRinging = false,
        )
        _timer.value = next
        persistTimer(next)
    }

    fun addOneMinuteToTimer() {
        val cur = _timer.value
        val extra = 60_000L
        if (cur.isFinishedRinging) {
            stopTimerAlertInternal()
            val endAt = System.currentTimeMillis() + extra
            val next = cur.copy(
                durationMs = maxOf(cur.durationMs, extra),
                remainingMs = extra,
                endAtEpochMs = endAt,
                isRunning = true,
                isFinishedRinging = false,
            )
            _timer.value = next
            persistTimer(next)
            startTimerTicker()
        } else if (cur.isRunning) {
            val left = (cur.endAtEpochMs - System.currentTimeMillis()).coerceAtLeast(0L) + extra
            val next = cur.copy(
                durationMs = maxOf(cur.durationMs, left),
                remainingMs = left,
                endAtEpochMs = System.currentTimeMillis() + left,
            )
            _timer.value = next
            persistTimer(next)
        } else {
            val updated = (cur.remainingMs + extra).coerceAtMost(24L * 60L * 60L * 1000L - 1_000L)
            val next = cur.copy(
                durationMs = maxOf(cur.durationMs, updated),
                remainingMs = updated,
            )
            _timer.value = next
            persistTimer(next)
        }
    }

    fun dismissTimerAlert() {
        resetTimer()
    }

    private fun startTimerTicker() {
        timerTicker?.cancel()
        timerTicker = scope.launch {
            while (isActive) {
                val cur = _timer.value
                if (!cur.isRunning) break
                val left = (cur.endAtEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if (left <= 0L) {
                    onTimerReachedZero(cur.durationMs, cur.toneId)
                    break
                } else {
                    _timer.value = cur.copy(remainingMs = left)
                }
                delay(100L)
            }
        }
    }

    private fun onTimerReachedZero(durationMs: Long, toneId: String) {
        timerTicker?.cancel()
        timerTicker = null
        val next = TimerUiState(
            durationMs = durationMs,
            remainingMs = 0L,
            endAtEpochMs = 0L,
            isRunning = false,
            isFinishedRinging = true,
            toneId = toneId,
        )
        _timer.value = next
        persistTimer(next)
        triggerTimerAlertFeedback(toneId)
    }

    private fun triggerTimerAlertFeedback(toneId: String) {
        toneEngine.startLoopingAlarm(toneId = toneId, customToneUri = "")
        startVibration()
        postTimerFinishedNotification()
    }

    private fun stopTimerAlertInternal() {
        toneEngine.stopAll()
        stopVibration()
        cancelTimerFinishedNotification()
    }

    private fun startVibration() {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                app.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Vibrator::class.java)
            } ?: return
            vibrator = vib
            val pattern = longArrayOf(0L, 450L, 350L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        }
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun postTimerFinishedNotification() {
        runCatching {
            val openIntent = Intent(app, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_TAB, TAB_TIMER)
            }
            val pi = PendingIntent.getActivity(
                app,
                TIMER_NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(app, WakePactApp.CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Timer Finished")
                .setContentText("Tap to stop and dismiss your SR WakePact timer.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            val nm = ContextCompat.getSystemService(app, NotificationManager::class.java)
            nm?.notify(TIMER_NOTIFICATION_ID, notification)
        }
    }

    private fun cancelTimerFinishedNotification() {
        runCatching {
            val nm = ContextCompat.getSystemService(app, NotificationManager::class.java)
            nm?.cancel(TIMER_NOTIFICATION_ID)
        }
    }

    private fun persistTimer(state: TimerUiState) {
        scope.launch(Dispatchers.IO) {
            store.saveTimer(
                PersistedTimerState(
                    durationMs = state.durationMs,
                    remainingMs = state.remainingMs,
                    endAtEpochMs = state.endAtEpochMs,
                    isRunning = state.isRunning,
                    isFinishedRinging = state.isFinishedRinging,
                    toneId = state.toneId,
                )
            )
        }
    }

    companion object {
        const val TIMER_NOTIFICATION_ID = 4201
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val TAB_TIMER = "timer"
    }
}
