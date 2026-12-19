package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC, id ASC")
    fun observeAllAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE enabled = 1 ORDER BY hour ASC, minute ASC")
    suspend fun getEnabledAlarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getAlarmById(id: Long): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity): Long

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Query("UPDATE alarms SET enabled = :enabled WHERE id = :id")
    suspend fun setAlarmEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE alarms SET friendId = NULL WHERE friendId = :friendId")
    suspend fun clearFriendReferences(friendId: Long)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarmById(id: Long)
}

@Dao
interface FriendDao {
    @Query("SELECT * FROM friends ORDER BY isPrimary DESC, name ASC")
    fun observeAllFriends(): Flow<List<FriendEntity>>

    @Query("SELECT * FROM friends ORDER BY isPrimary DESC, name ASC")
    suspend fun getAllFriends(): List<FriendEntity>

    @Query("SELECT * FROM friends WHERE id = :id LIMIT 1")
    suspend fun getFriendById(id: Long): FriendEntity?

    @Query("SELECT * FROM friends WHERE isPrimary = 1 LIMIT 1")
    suspend fun getPrimaryFriend(): FriendEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFriend(friend: FriendEntity): Long

    @Update
    suspend fun updateFriend(friend: FriendEntity)

    @Query("UPDATE friends SET isPrimary = 0")
    suspend fun clearPrimaryFlags()

    @Query("UPDATE friends SET isPrimary = 1 WHERE id = :id")
    suspend fun markPrimary(id: Long)

    @Query("DELETE FROM friends WHERE id = :id")
    suspend fun deleteFriendById(id: Long)
}

@Dao
interface AlertLogDao {
    @Query("SELECT * FROM alert_logs ORDER BY timestamp DESC")
    fun observeAllLogs(): Flow<List<AlertLogEntity>>

    @Query("SELECT * FROM alert_logs WHERE id = :id LIMIT 1")
    suspend fun getLogById(id: Long): AlertLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: AlertLogEntity): Long

    @Query("UPDATE alert_logs SET eventType = :eventType, detail = :detail WHERE id = :id")
    suspend fun updateLogStatus(id: Long, eventType: String, detail: String)

    @Query("DELETE FROM alert_logs")
    suspend fun clearAllLogs()
}
