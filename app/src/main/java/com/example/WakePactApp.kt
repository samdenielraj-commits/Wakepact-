package com.example

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.alarm.AlarmRingingController
import com.example.alarm.AlarmScheduler
import com.example.alarm.TimeToolsController
import com.example.data.CalendarStore
import com.example.data.MapStore
import com.example.data.SettingsPreferences
import com.example.data.TimeToolsStore
import com.example.data.UtilityToolsStore
import com.example.data.WakePactDatabase
import com.example.data.WakePactRepository
import com.example.tools.ExchangeRateRepository
import com.example.tools.MapTileCache

class WakePactApp : Application() {

    lateinit var database: WakePactDatabase
        private set

    lateinit var repository: WakePactRepository
        private set

    lateinit var settingsPreferences: SettingsPreferences
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    lateinit var ringingController: AlarmRingingController
        private set

    lateinit var timeToolsStore: TimeToolsStore
        private set

    lateinit var timeToolsController: TimeToolsController
        private set

    lateinit var utilityToolsStore: UtilityToolsStore
        private set

    lateinit var exchangeRateRepository: ExchangeRateRepository
        private set

    lateinit var calendarStore: CalendarStore
        private set

    lateinit var mapStore: MapStore
        private set

    lateinit var mapTileCache: MapTileCache
        private set

    override fun onCreate() {
        super.onCreate()
        database = WakePactDatabase.getInstance(this)
        repository = WakePactRepository(
            alarmDao = database.alarmDao(),
            alertLogDao = database.alertLogDao(),
        )
        settingsPreferences = SettingsPreferences(this)
        alarmScheduler = AlarmScheduler(this)
        ringingController = AlarmRingingController(this)
        timeToolsStore = TimeToolsStore(this)
        timeToolsController = TimeToolsController(this, timeToolsStore)
        utilityToolsStore = UtilityToolsStore(this)
        exchangeRateRepository = ExchangeRateRepository(utilityToolsStore)
        calendarStore = CalendarStore(this)
        mapStore = MapStore(this)
        mapTileCache = MapTileCache(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM,
                getString(R.string.notification_channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = getString(R.string.notification_channel_alarm_desc)
                setSound(null, null) // Audio is played directly by AlarmRingingService
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }

            manager.createNotificationChannel(alarmChannel)
        }
    }

    companion object {
        const val CHANNEL_ALARM = "wakepact_alarms"
    }
}
