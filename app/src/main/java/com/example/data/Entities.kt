package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object ChallengeType {
    const val HOLD = "HOLD"
    const val MATH = "MATH"
    const val SIMPLE = "SIMPLE"
}

object AlertEventType {
    const val WOKE_UP = "WOKE_UP"
    const val SNOOZED = "SNOOZED"
    const val ALERT_SENT = "ALERT_SENT"
    const val ALERT_DELIVERED = "ALERT_DELIVERED"
    const val ALERT_FAILED = "ALERT_FAILED"
    const val ALERT_NEEDS_PERMISSION = "ALERT_NEEDS_PERMISSION"
    const val ALERT_NO_TELEPHONY = "ALERT_NO_TELEPHONY"
    const val ALL_CLEAR_SENT = "ALL_CLEAR_SENT"
    const val TEST_SMS_SENT = "TEST_SMS_SENT"
    const val AUTO_SMS_DISABLED = "AUTO_SMS_DISABLED"
}

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val hour: Int,
    val minute: Int,
    /** Bitmask: bit 0 = Mon, bit 1 = Tue, ..., bit 6 = Sun. 0 = one-time. */
    val repeatDaysMask: Int = 0,
    val enabled: Boolean = true,
    /** Minutes after alarm rings before trusted friend is messaged. */
    val graceMinutes: Int = 3,
    val snoozeMinutes: Int = 5,
    val maxSnoozes: Int = 1,
    val challengeType: String = ChallengeType.HOLD,
    val friendId: Long? = null,
    val customMessage: String = "",
    val vibrate: Boolean = true,
    val toneId: String = "chime",
    val customToneUri: String = "",
    val customToneName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "friends")
data class FriendEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String,
    val relationship: String = "Friend",
    val avatarColorIndex: Int = 0,
    val isPrimary: Boolean = false,
    val smsEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "alert_logs")
data class AlertLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val alarmId: Long? = null,
    val alarmLabel: String,
    val friendName: String? = null,
    val friendPhone: String? = null,
    val messageText: String = "",
    val eventType: String,
    val detail: String = "",
    val provider: String = "",
    val messageId: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)
