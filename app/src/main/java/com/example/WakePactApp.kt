package com.example

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.alarm.AlarmRingingController
import com.example.alarm.AlarmScheduler
import com.example.alarm.FriendAlertDispatcher
import com.example.alarm.TimeToolsController
import com.example.data.CalendarStore
import com.example.data.SettingsPreferences
import com.example.data.TimeToolsStore
import com.example.data.UtilityToolsStore
import com.example.data.WakePactDatabase
import com.example.data.WakePactRepository
import com.example.tools.ExchangeRateRepository

class WakePactApp : Application() {

    lateinit var database: WakePactDatabase
        private set

    lateinit var repository: WakePactRepository
        private set

    lateinit var settingsPreferences: SettingsPreferences
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    lateinit var alertDispatcher: FriendAlertDispatcher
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

    override fun onCreate() {
        super.onCreate()
        database = WakePactDatabase.getInstance(this)
        repository = WakePactRepository(
            alarmDao = database.alarmDao(),
            friendDao = database.friendDao(),
            alertLogDao = database.alertLogDao(),
        )
        settingsPreferences = SettingsPreferences(this)
        alarmScheduler = AlarmScheduler(this)
        alertDispatcher = FriendAlertDispatcher(this, repository, settingsPreferences)
        ringingController = AlarmRingingController(this)
        timeToolsStore = TimeToolsStore(this)
        timeToolsController = TimeToolsController(this, timeToolsStore)
        utilityToolsStore = UtilityToolsStore(this)
        exchangeRateRepository = ExchangeRateRepository(utilityToolsStore)
        calendarStore = CalendarStore(this)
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

            val alertChannel = NotificationChannel(
                CHANNEL_ALERT,
                getString(R.string.notification_channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = getString(R.string.notification_channel_alert_desc)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }

            manager.createNotificationChannel(alarmChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    companion object {
        const val CHANNEL_ALARM = "wakepact_alarms"
        const val CHANNEL_ALERT = "wakepact_friend_alerts"
    }
}
