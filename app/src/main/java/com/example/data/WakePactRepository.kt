package com.example.data

import kotlinx.coroutines.flow.Flow

class WakePactRepository(
    private val alarmDao: AlarmDao,
    private val alertLogDao: AlertLogDao,
) {
    val alarms: Flow<List<AlarmEntity>> = alarmDao.observeAllAlarms()
    val alertLogs: Flow<List<AlertLogEntity>> = alertLogDao.observeAllLogs()

    suspend fun getEnabledAlarms(): List<AlarmEntity> = alarmDao.getEnabledAlarms()

    suspend fun getAlarmById(id: Long): AlarmEntity? = alarmDao.getAlarmById(id)

    suspend fun saveAlarm(alarm: AlarmEntity): Long {
        return if (alarm.id == 0L) {
            alarmDao.insertAlarm(alarm)
        } else {
            alarmDao.updateAlarm(alarm)
            alarm.id
        }
    }

    suspend fun setAlarmEnabled(id: Long, enabled: Boolean) {
        alarmDao.setAlarmEnabled(id, enabled)
    }

    suspend fun deleteAlarm(id: Long) {
        alarmDao.deleteAlarmById(id)
    }

    suspend fun logEvent(log: AlertLogEntity): Long = alertLogDao.insertLog(log)

    suspend fun clearLogs() = alertLogDao.clearAllLogs()
}
