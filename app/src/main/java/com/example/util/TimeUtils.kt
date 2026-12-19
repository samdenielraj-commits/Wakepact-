package com.example.util

import com.example.data.AlarmEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeUtils {
    // Bit 0 = Monday ... Bit 6 = Sunday
    private val DAY_LABELS = listOf("M", "T", "W", "T", "F", "S", "S")
    private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    const val WEEKDAYS_MASK = 0b0011111 // Mon..Fri
    const val WEEKENDS_MASK = 0b1100000 // Sat..Sun
    const val EVERY_DAY_MASK = 0b1111111

    fun dayLabels(): List<String> = DAY_LABELS

    fun isDaySelected(mask: Int, dayIndex: Int): Boolean = (mask and (1 shl dayIndex)) != 0

    fun toggleDay(mask: Int, dayIndex: Int): Int = mask xor (1 shl dayIndex)

    fun formatRepeatDays(mask: Int): String {
        if (mask == 0) return "One-time"
        if (mask == EVERY_DAY_MASK) return "Every day"
        if (mask == WEEKDAYS_MASK) return "Weekdays"
        if (mask == WEEKENDS_MASK) return "Weekends"
        return DAY_NAMES.filterIndexed { index, _ -> isDaySelected(mask, index) }.joinToString(", ")
    }

    fun formatTime(hour: Int, minute: Int, use24Hour: Boolean = false): String {
        return if (use24Hour) {
            String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
        } else {
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            String.format(Locale.getDefault(), "%d:%02d", h12, minute)
        }
    }

    fun formatAmPm(hour: Int, use24Hour: Boolean = false): String {
        if (use24Hour) return ""
        return if (hour < 12) "AM" else "PM"
    }

    fun formatFullTime(hour: Int, minute: Int, use24Hour: Boolean = false): String {
        val t = formatTime(hour, minute, use24Hour)
        val suffix = formatAmPm(hour, use24Hour)
        return if (suffix.isEmpty()) t else "$t $suffix"
    }

    /**
     * Converts Calendar.DAY_OF_WEEK (SUN=1..SAT=7) into our bit index (MON=0..SUN=6).
     */
    private fun calendarDayToBitIndex(calendarDay: Int): Int {
        return when (calendarDay) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
    }

    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        repeatDaysMask: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long {
        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDaysMask == 0) {
            if (candidate.timeInMillis <= nowMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (dayOffset in 0..7) {
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val bitIndex = calendarDayToBitIndex(check.get(Calendar.DAY_OF_WEEK))
            if (isDaySelected(repeatDaysMask, bitIndex) && check.timeInMillis > nowMillis) {
                return check.timeInMillis
            }
        }
        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    fun findNextEnabledAlarm(
        alarms: List<AlarmEntity>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Pair<AlarmEntity, Long>? {
        return alarms
            .filter { it.enabled }
            .map { alarm ->
                alarm to computeNextTriggerMillis(
                    hour = alarm.hour,
                    minute = alarm.minute,
                    repeatDaysMask = alarm.repeatDaysMask,
                    nowMillis = nowMillis,
                )
            }
            .minByOrNull { it.second }
    }

    fun formatCountdown(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMs = (targetMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diffMs + 59_999L) / 60_000L
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60
        return when {
            diffMs < 60_000L -> "in less than 1 min"
            days > 0 -> "in ${days}d ${hours}h"
            hours > 0 && mins > 0 -> "in ${hours}h ${mins}m"
            hours > 0 -> "in ${hours}h"
            else -> "in ${mins}m"
        }
    }

    fun formatSecondsCountdown(remainingSeconds: Long): String {
        val clamped = remainingSeconds.coerceAtLeast(0L)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }

    fun formatLogTimestamp(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    fun formatMessageTemplate(
        template: String,
        friendName: String,
        alarmLabel: String,
        alarmTime: String,
    ): String {
        val safeName = friendName.ifBlank { "buddy" }
        val safeLabel = alarmLabel.ifBlank { "Alarm" }
        return template
            .replace("{name}", safeName)
            .replace("{label}", safeLabel)
            .replace("{time}", alarmTime)
    }

    fun getInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.getDefault())
        }
    }
}
