package com.example.data

import kotlinx.coroutines.flow.Flow

class WakePactRepository(
    private val alarmDao: AlarmDao,
    private val friendDao: FriendDao,
    private val alertLogDao: AlertLogDao,
) {
    val alarms: Flow<List<AlarmEntity>> = alarmDao.observeAllAlarms()
    val friends: Flow<List<FriendEntity>> = friendDao.observeAllFriends()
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

    suspend fun getAllFriends(): List<FriendEntity> = friendDao.getAllFriends()

    suspend fun getFriendById(id: Long): FriendEntity? = friendDao.getFriendById(id)

    suspend fun getPrimaryFriend(): FriendEntity? = friendDao.getPrimaryFriend()

    suspend fun resolveFriendForAlarm(alarm: AlarmEntity?): FriendEntity? {
        val explicitId = alarm?.friendId
        if (explicitId != null) {
            val found = friendDao.getFriendById(explicitId)
            if (found != null) return found
        }
        return friendDao.getPrimaryFriend() ?: friendDao.getAllFriends().firstOrNull { it.smsEnabled }
    }

    suspend fun saveFriend(friend: FriendEntity): Long {
        val existing = friendDao.getAllFriends()
        val shouldBePrimary = friend.isPrimary || existing.isEmpty()
        if (shouldBePrimary) {
            friendDao.clearPrimaryFlags()
        }
        val toSave = friend.copy(isPrimary = shouldBePrimary)
        return if (toSave.id == 0L) {
            friendDao.insertFriend(toSave)
        } else {
            friendDao.updateFriend(toSave)
            toSave.id
        }
    }

    suspend fun setPrimaryFriend(id: Long) {
        friendDao.clearPrimaryFlags()
        friendDao.markPrimary(id)
    }

    suspend fun deleteFriend(id: Long) {
        val deleted = friendDao.getFriendById(id)
        alarmDao.clearFriendReferences(id)
        friendDao.deleteFriendById(id)
        if (deleted?.isPrimary == true) {
            val fallback = friendDao.getAllFriends().firstOrNull()
            if (fallback != null) {
                friendDao.markPrimary(fallback.id)
            }
        }
    }

    suspend fun logEvent(log: AlertLogEntity): Long = alertLogDao.insertLog(log)

    suspend fun updateLogStatus(id: Long, eventType: String, detail: String) {
        alertLogDao.updateLogStatus(id, eventType, detail)
    }

    suspend fun clearLogs() = alertLogDao.clearAllLogs()
}
