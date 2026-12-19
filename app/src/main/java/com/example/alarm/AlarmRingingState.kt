package com.example.alarm

import com.example.data.ChallengeType
import com.example.data.FriendEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class EscalationStage {
    COUNTDOWN,
    SENDING,
    SENT,
    NEEDS_PERMISSION,
    NO_TELEPHONY,
    FAILED,
    NO_FRIEND,
}

data class ActiveRingingState(
    val alarmId: Long,
    val alarmLabel: String,
    val alarmTimeText: String,
    val graceTotalSeconds: Long,
    val remainingSeconds: Long,
    val snoozeCount: Int,
    val maxSnoozes: Int,
    val snoozeMinutes: Int,
    val isTestAlarm: Boolean,
    val challengeType: String = ChallengeType.HOLD,
    val friend: FriendEntity? = null,
    val alertMessage: String = "",
    val escalationStage: EscalationStage = EscalationStage.COUNTDOWN,
    val escalationDetail: String = "",
    val allClearSent: Boolean = false,
    val audioStatus: AlarmAudioStatus = AlarmAudioStatus.LOCKED,
    val toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
)

object AlarmRingingStateHolder {
    private val _state = MutableStateFlow<ActiveRingingState?>(null)
    val state: StateFlow<ActiveRingingState?> = _state.asStateFlow()

    fun update(newState: ActiveRingingState?) {
        _state.value = newState
    }

    fun mutate(transform: (ActiveRingingState) -> ActiveRingingState) {
        val current = _state.value ?: return
        _state.value = transform(current)
    }
}
