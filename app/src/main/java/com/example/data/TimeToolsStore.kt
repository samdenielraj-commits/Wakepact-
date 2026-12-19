package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.alarm.AlarmToneCatalog
import kotlinx.coroutines.flow.first

private val Context.timeToolsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sr_wakepact_time_tools",
)

data class PersistedStopwatchState(
    val isRunning: Boolean = false,
    val startedAtEpochMs: Long = 0L,
    val accumulatedMs: Long = 0L,
    val laps: List<Long> = emptyList(),
)

data class PersistedTimerState(
    val durationMs: Long = DEFAULT_TIMER_DURATION_MS,
    val remainingMs: Long = DEFAULT_TIMER_DURATION_MS,
    val endAtEpochMs: Long = 0L,
    val isRunning: Boolean = false,
    val isFinishedRinging: Boolean = false,
    val toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
) {
    companion object {
        const val DEFAULT_TIMER_DURATION_MS = 5 * 60 * 1000L
    }
}

data class PersistedTimeToolsSnapshot(
    val worldClockZoneIds: List<String> = DEFAULT_WORLD_CLOCK_ZONES,
    val stopwatch: PersistedStopwatchState = PersistedStopwatchState(),
    val timer: PersistedTimerState = PersistedTimerState(),
) {
    companion object {
        val DEFAULT_WORLD_CLOCK_ZONES = listOf(
            "America/New_York",
            "Europe/London",
            "Asia/Kolkata",
            "Asia/Tokyo",
        )
    }
}

class TimeToolsStore(private val context: Context) {

    private object Keys {
        val WORLD_CLOCK_ZONES = stringPreferencesKey("world_clock_zones")

        val SW_RUNNING = booleanPreferencesKey("sw_running")
        val SW_STARTED_AT = longPreferencesKey("sw_started_at_epoch_ms")
        val SW_ACCUMULATED = longPreferencesKey("sw_accumulated_ms")
        val SW_LAPS = stringPreferencesKey("sw_laps_csv")

        val TIMER_DURATION = longPreferencesKey("timer_duration_ms")
        val TIMER_REMAINING = longPreferencesKey("timer_remaining_ms")
        val TIMER_END_AT = longPreferencesKey("timer_end_at_epoch_ms")
        val TIMER_RUNNING = booleanPreferencesKey("timer_running")
        val TIMER_RINGING = booleanPreferencesKey("timer_finished_ringing")
        val TIMER_TONE_ID = stringPreferencesKey("timer_tone_id")
    }

    suspend fun loadSnapshot(): PersistedTimeToolsSnapshot {
        val prefs = context.timeToolsDataStore.data.first()
        val rawZones = prefs[Keys.WORLD_CLOCK_ZONES]
        val zones = if (rawZones == null) {
            PersistedTimeToolsSnapshot.DEFAULT_WORLD_CLOCK_ZONES
        } else {
            rawZones.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }

        val laps = prefs[Keys.SW_LAPS]
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }

        val duration = (prefs[Keys.TIMER_DURATION] ?: PersistedTimerState.DEFAULT_TIMER_DURATION_MS)
            .coerceAtLeast(1_000L)
        val remaining = (prefs[Keys.TIMER_REMAINING] ?: duration).coerceIn(0L, duration)

        return PersistedTimeToolsSnapshot(
            worldClockZoneIds = zones,
            stopwatch = PersistedStopwatchState(
                isRunning = prefs[Keys.SW_RUNNING] ?: false,
                startedAtEpochMs = prefs[Keys.SW_STARTED_AT] ?: 0L,
                accumulatedMs = (prefs[Keys.SW_ACCUMULATED] ?: 0L).coerceAtLeast(0L),
                laps = laps,
            ),
            timer = PersistedTimerState(
                durationMs = duration,
                remainingMs = remaining,
                endAtEpochMs = prefs[Keys.TIMER_END_AT] ?: 0L,
                isRunning = prefs[Keys.TIMER_RUNNING] ?: false,
                isFinishedRinging = prefs[Keys.TIMER_RINGING] ?: false,
                toneId = prefs[Keys.TIMER_TONE_ID] ?: AlarmToneCatalog.DEFAULT_TONE_ID,
            ),
        )
    }

    suspend fun saveWorldClockZones(zoneIds: List<String>) {
        context.timeToolsDataStore.edit { prefs ->
            prefs[Keys.WORLD_CLOCK_ZONES] = zoneIds.joinToString(",")
        }
    }

    suspend fun saveStopwatch(state: PersistedStopwatchState) {
        context.timeToolsDataStore.edit { prefs ->
            prefs[Keys.SW_RUNNING] = state.isRunning
            prefs[Keys.SW_STARTED_AT] = state.startedAtEpochMs
            prefs[Keys.SW_ACCUMULATED] = state.accumulatedMs
            prefs[Keys.SW_LAPS] = state.laps.joinToString(",")
        }
    }

    suspend fun saveTimer(state: PersistedTimerState) {
        context.timeToolsDataStore.edit { prefs ->
            prefs[Keys.TIMER_DURATION] = state.durationMs
            prefs[Keys.TIMER_REMAINING] = state.remainingMs
            prefs[Keys.TIMER_END_AT] = state.endAtEpochMs
            prefs[Keys.TIMER_RUNNING] = state.isRunning
            prefs[Keys.TIMER_RINGING] = state.isFinishedRinging
            prefs[Keys.TIMER_TONE_ID] = state.toneId
        }
    }
}
