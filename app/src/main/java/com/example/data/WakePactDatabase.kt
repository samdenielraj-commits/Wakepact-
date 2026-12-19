package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AlarmEntity::class, FriendEntity::class, AlertLogEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class WakePactDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun friendDao(): FriendDao
    abstract fun alertLogDao(): AlertLogDao

    companion object {
        @Volatile
        private var instance: WakePactDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alert_logs ADD COLUMN provider TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE alert_logs ADD COLUMN messageId TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN toneId TEXT NOT NULL DEFAULT 'chime'")
                db.execSQL("ALTER TABLE alarms ADD COLUMN customToneUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE alarms ADD COLUMN customToneName TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): WakePactDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WakePactDatabase::class.java,
                    "wakepact.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
