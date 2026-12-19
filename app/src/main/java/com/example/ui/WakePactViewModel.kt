package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WakePactApp
import com.example.alarm.AlarmToneCatalog
import com.example.alarm.AlertDispatchResult
import com.example.alarm.PermissionHelper
import com.example.alarm.ReadinessStatus
import com.example.alarm.ServerHealthResult
import com.example.alarm.StopwatchUiState
import com.example.alarm.TimerUiState
import com.example.data.AlarmEntity
import com.example.data.AlertEventType
import com.example.data.AlertLogEntity
import com.example.data.AppPreferences
import com.example.data.CalcHistoryEntry
import com.example.data.CalendarUiData
import com.example.data.FriendEntity
import com.example.tools.CalendarRulesEngine
import com.example.tools.ExchangeRateState
import com.example.ui.theme.ThemeMode
import com.example.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

data class MainUiState(
    val alarms: List<AlarmEntity> = emptyList(),
    val friends: List<FriendEntity> = emptyList(),
    val alertLogs: List<AlertLogEntity> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val readiness: ReadinessStatus = ReadinessStatus(
        notificationsGranted = false,
        exactAlarmAllowed = true,
        smsGranted = false,
        fullScreenIntentAllowed = true,
        hasTelephony = true,
    ),
    val testAlarmSecondsLeft: Int? = null,
)

class WakePactViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WakePactApp
    private val repository = app.repository
    private val settingsPrefs = app.settingsPreferences
    private val scheduler = app.alarmScheduler
    private val dispatcher = app.alertDispatcher

    private val _readiness = MutableStateFlow(PermissionHelper.getReadinessStatus(application))
    private val _testAlarmSecondsLeft = MutableStateFlow<Int?>(null)
    private var testCountdownJob: Job? = null

    private val _serverHealth = MutableStateFlow<ServerHealthResult?>(null)
    val serverHealth: StateFlow<ServerHealthResult?> = _serverHealth

    val previewingToneId: StateFlow<String?> = app.ringingController.toneEngine.previewingToneId

    val worldClockZones: StateFlow<List<String>> = app.timeToolsController.worldClockZones
    val stopwatchState: StateFlow<StopwatchUiState> = app.timeToolsController.stopwatch
    val timerState: StateFlow<TimerUiState> = app.timeToolsController.timer

    val calcHistory: StateFlow<List<CalcHistoryEntry>> = app.utilityToolsStore.calcHistoryFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val calendarData: StateFlow<CalendarUiData> = app.calendarStore.calendarDataFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = CalendarUiData(),
        )

    private val _exchangeState = MutableStateFlow(ExchangeRateState())
    val exchangeState: StateFlow<ExchangeRateState> = _exchangeState

    init {
        viewModelScope.launch {
            _exchangeState.value = app.exchangeRateRepository.loadCached()
        }
    }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<MainUiState> = combine(
        repository.alarms,
        repository.friends,
        repository.alertLogs,
        settingsPrefs.preferencesFlow,
        _readiness,
        _testAlarmSecondsLeft,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        MainUiState(
            alarms = values[0] as List<AlarmEntity>,
            friends = values[1] as List<FriendEntity>,
            alertLogs = values[2] as List<AlertLogEntity>,
            preferences = values[3] as AppPreferences,
            readiness = values[4] as ReadinessStatus,
            testAlarmSecondsLeft = values[5] as Int?,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(readiness = _readiness.value),
    )

    fun refreshReadiness() {
        _readiness.value = PermissionHelper.getReadinessStatus(getApplication())
    }

    fun saveAlarm(alarm: AlarmEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedId = repository.saveAlarm(alarm)
            val persisted = alarm.copy(id = savedId)
            val nextTrigger = scheduler.scheduleAlarm(persisted)
            val msg = if (persisted.enabled && nextTrigger != null) {
                "Alarm set ${TimeUtils.formatCountdown(nextTrigger)}"
            } else {
                "Alarm saved"
            }
            _messages.emit(msg)
        }
    }

    fun toggleAlarm(alarm: AlarmEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setAlarmEnabled(alarm.id, enabled)
            val updated = alarm.copy(enabled = enabled)
            if (enabled) {
                val triggerAt = scheduler.scheduleAlarm(updated)
                if (triggerAt != null) {
                    _messages.emit("Alarm set ${TimeUtils.formatCountdown(triggerAt)}")
                }
            } else {
                scheduler.cancelAlarm(alarm.id)
                _messages.emit("\"${alarm.label.ifBlank { "Alarm" }}\" turned off")
            }
        }
    }

    fun deleteAlarm(alarm: AlarmEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            scheduler.cancelAlarm(alarm.id)
            repository.deleteAlarm(alarm.id)
            _messages.emit("Alarm deleted")
        }
    }

    fun startTestAlarm(
        delaySeconds: Long = 5L,
        graceSeconds: Long = 20L,
        sourceAlarm: AlarmEntity? = null,
    ) {
        // Unlock audio focus synchronously inside the user tap gesture
        app.ringingController.unlockAudio()
        testCountdownJob?.cancel()
        scheduler.scheduleTestAlarm(
            delaySeconds = delaySeconds,
            graceSeconds = graceSeconds,
            friendId = sourceAlarm?.friendId,
            label = sourceAlarm?.label?.let { "Test: $it" } ?: "Test Wake-Up Alarm",
            challengeType = sourceAlarm?.challengeType ?: uiState.value.preferences.defaultChallengeType,
            customMessage = sourceAlarm?.customMessage.orEmpty(),
            toneId = sourceAlarm?.toneId ?: AlarmToneCatalog.DEFAULT_TONE_ID,
            customToneUri = sourceAlarm?.customToneUri.orEmpty(),
        )
        _testAlarmSecondsLeft.value = delaySeconds.toInt()
        testCountdownJob = viewModelScope.launch {
            var left = delaySeconds.toInt()
            while (left > 0) {
                delay(1000L)
                left -= 1
                _testAlarmSecondsLeft.value = left.takeIf { it > 0 }
            }
        }
    }

    fun playTestTone() {
        app.ringingController.playTestTone()
    }

    fun previewTone(toneId: String, customToneUri: String = "") {
        app.ringingController.toneEngine.previewTone(toneId, customToneUri)
    }

    fun stopTonePreview() {
        app.ringingController.toneEngine.stopPreview()
    }

    fun importCustomTone(
        uri: Uri,
        onImported: (fileUri: String, displayName: String) -> Unit,
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = app.contentResolver
                    var displayName = "Custom Tone"
                    var declaredSize = -1L
                    resolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                                    displayName = it
                                }
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                declaredSize = cursor.getLong(sizeIdx)
                            }
                        }
                    }

                    val maxBytes = 5L * 1024L * 1024L
                    if (declaredSize > maxBytes) {
                        throw IllegalArgumentException("Audio file must be 5 MB or smaller")
                    }

                    val ext = displayName.substringAfterLast('.', "mp3")
                        .lowercase()
                        .filter { it.isLetterOrDigit() }
                        .take(5)
                        .ifBlank { "mp3" }
                    val cleanLabel = displayName.substringBeforeLast('.')
                        .replace('_', ' ')
                        .trim()
                        .take(32)
                        .ifBlank { "Custom Tone" }

                    val targetDir = File(app.filesDir, "custom_tones").apply { mkdirs() }
                    val outFile = File(targetDir, "tone_${System.currentTimeMillis()}.$ext")

                    resolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                total += read
                                if (total > maxBytes) {
                                    outFile.delete()
                                    throw IllegalArgumentException("Audio file must be 5 MB or smaller")
                                }
                                output.write(buffer, 0, read)
                            }
                            if (total == 0L) {
                                outFile.delete()
                                throw IllegalArgumentException("Selected audio file is empty")
                            }
                        }
                    } ?: throw IllegalStateException("Could not read selected audio file")

                    Uri.fromFile(outFile).toString() to cleanLabel
                }
            }

            result.onSuccess { (fileUri, displayName) ->
                onImported(fileUri, displayName)
                _messages.emit("Loaded tone: $displayName")
            }.onFailure { err ->
                _messages.emit(err.message ?: "Could not load audio file")
            }
        }
    }

    fun cancelTestAlarm() {
        testCountdownJob?.cancel()
        scheduler.cancelTestAlarm()
        _testAlarmSecondsLeft.value = null
        viewModelScope.launch { _messages.emit("Test alarm canceled") }
    }

    fun saveFriend(friend: FriendEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveFriend(friend)
            _messages.emit(
                if (friend.id == 0L) "Added ${friend.name} to Buddies" else "Updated ${friend.name}"
            )
        }
    }

    fun setPrimaryFriend(friend: FriendEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setPrimaryFriend(friend.id)
            _messages.emit("${friend.name} is now your primary wake-up buddy")
        }
    }

    fun deleteFriend(friend: FriendEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteFriend(friend.id)
            _messages.emit("Removed ${friend.name}")
        }
    }

    fun sendTestSmsToFriend(friend: FriendEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val cal = Calendar.getInstance()
            val timeStr = TimeUtils.formatFullTime(
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                uiState.value.preferences.use24HourFormat,
            )
            val text = "Hey ${friend.name}! This is a quick test from SR WakePact to verify you can receive my missed-alarm alerts ($timeStr)."
            val result = dispatcher.sendAlertMessage(
                alarmId = null,
                alarmLabel = "Test Ping",
                alarmTime = timeStr,
                friend = friend,
                message = text,
                eventTypeOnSuccess = AlertEventType.TEST_SMS_SENT,
            )
            val feedback = when (result) {
                is AlertDispatchResult.Sent -> result.detail
                is AlertDispatchResult.Failed -> result.detail
            }
            _messages.emit(feedback)
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearLogs()
            _messages.emit("Activity log cleared")
        }
    }

    fun updateDefaultMessage(template: String) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateDefaultMessage(template)
            _messages.emit("Default alert message saved")
        }
    }

    fun updateAllClearMessage(template: String) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateAllClearMessage(template)
            _messages.emit("All-clear message saved")
        }
    }

    fun updateDefaultGraceMinutes(minutes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateDefaultGraceMinutes(minutes)
        }
    }

    fun updateDefaultChallenge(challengeType: String) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateDefaultChallenge(challengeType)
        }
    }

    fun updateUse24HourFormat(use24h: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateUse24HourFormat(use24h)
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateThemeMode(mode)
        }
    }

    fun updateSendAllClearOffer(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateSendAllClearOffer(enabled)
        }
    }

    fun updateSmsApiBaseUrl(url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsPrefs.updateSmsApiBaseUrl(url)
            _serverHealth.value = null
            _messages.emit(
                if (url.isBlank()) "SMS backend URL cleared" else "SMS backend URL saved"
            )
        }
    }

    fun checkServerHealth(url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = dispatcher.checkServerHealth(url)
            _serverHealth.value = result
            _messages.emit(result.message)
        }
    }

    // ---- World Clock ----
    fun addWorldClockZone(zoneId: String) = app.timeToolsController.addWorldClockZone(zoneId)
    fun removeWorldClockZone(zoneId: String) = app.timeToolsController.removeWorldClockZone(zoneId)
    fun resetWorldClockDefaults() = app.timeToolsController.resetWorldClockDefaults()

    // ---- Stopwatch ----
    fun startOrResumeStopwatch() = app.timeToolsController.startOrResumeStopwatch()
    fun pauseStopwatch() = app.timeToolsController.pauseStopwatch()
    fun recordLap() = app.timeToolsController.recordLap()
    fun resetStopwatch() = app.timeToolsController.resetStopwatch()

    // ---- Timer ----
    fun setTimerDuration(durationMs: Long) = app.timeToolsController.setTimerDuration(durationMs)
    fun setTimerTone(toneId: String) = app.timeToolsController.setTimerTone(toneId)
    fun startOrResumeTimer() = app.timeToolsController.startOrResumeTimer()
    fun pauseTimer() = app.timeToolsController.pauseTimer()
    fun resetTimer() = app.timeToolsController.resetTimer()
    fun addOneMinuteToTimer() = app.timeToolsController.addOneMinuteToTimer()
    fun dismissTimerAlert() = app.timeToolsController.dismissTimerAlert()

    // ---- Utility Tools (Calculator & Exchange Rate) ----
    fun saveCalculation(expression: String, result: String) {
        viewModelScope.launch(Dispatchers.IO) {
            app.utilityToolsStore.appendCalcHistory(expression, result)
        }
    }

    fun clearCalcHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            app.utilityToolsStore.clearCalcHistory()
            _messages.emit("Calculator history cleared")
        }
    }

    fun refreshExchangeRates() {
        if (_exchangeState.value.isLoading) return
        _exchangeState.value = _exchangeState.value.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            val updated = app.exchangeRateRepository.refreshRates()
            _exchangeState.value = updated
        }
    }

    // ---- Calendar Tool ----
    fun addCalendarNote(dateKey: String, note: String) {
        viewModelScope.launch(Dispatchers.IO) {
            app.calendarStore.addNote(dateKey, note)
            _messages.emit("Note saved for $dateKey")
        }
    }

    fun deleteCalendarNote(dateKey: String, index: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            app.calendarStore.deleteNote(dateKey, index)
            _messages.emit("Note deleted")
        }
    }

    fun importCalendarJson(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val raw = runCatching {
                app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Could not read JSON file")
            }.getOrElse { err ->
                _messages.emit(err.message ?: "Could not open JSON file")
                return@launch
            }

            if (raw.length > 1_000_000) {
                _messages.emit("JSON file is too large (max 1 MB)")
                return@launch
            }

            val result = app.calendarStore.importJson(raw)
            result.onSuccess { msg -> _messages.emit(msg) }
                .onFailure { err -> _messages.emit(err.message ?: "Invalid JSON format") }
        }
    }

    fun exportCalendarJson(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val snapshot = app.calendarStore.getSnapshot()
                val payload = CalendarRulesEngine.toExportJson(
                    rules = snapshot.rules,
                    notesByDate = snapshot.notesByDate,
                )
                app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(payload)
                } ?: throw IllegalStateException("Could not write JSON file")
            }
            result.onSuccess { _messages.emit("Exported specialDaysRules.json") }
                .onFailure { err -> _messages.emit(err.message ?: "Export failed") }
        }
    }
}
