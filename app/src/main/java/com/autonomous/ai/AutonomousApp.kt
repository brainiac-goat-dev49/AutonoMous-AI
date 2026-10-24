package com.autonomous.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.autonomous.ai.data.AppDatabase
import com.autonomous.ai.data.AutonomousRepository
import com.autonomous.ai.data.PreferencesManager

class AutonomousApp : Application() {

    init {
        instance = this
    }

    val database by lazy { AppDatabase.getDatabase(this) }
    val repository by lazy { AutonomousRepository(database.taskDao(), database.logDao(), database.chatDao()) }
    val preferencesManager by lazy { PreferencesManager(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            val bgChannel = NotificationChannel(
                CHANNEL_BACKGROUND_SERVICE,
                "Autonomous AI Background Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing notification keeping Autonomous AI active in background"
                setShowBadge(false)
            }
            val scheduleChannel = NotificationChannel(
                CHANNEL_SCHEDULE_ALERTS,
                "Autonomous Scheduled Task Briefings",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts and voice briefings from scheduled autonomous routines"
                enableVibration(true)
                setShowBadge(true)
            }
            val hudChannel = NotificationChannel(
                CHANNEL_VOICE_HUD,
                "Autonomous AI Screen HUD Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Screen HUD alerts and wakecall notifications"
            }
            notificationManager?.createNotificationChannel(bgChannel)
            notificationManager?.createNotificationChannel(scheduleChannel)
            notificationManager?.createNotificationChannel(hudChannel)
        }
    }

    companion object {
        lateinit var instance: AutonomousApp
            private set

        const val CHANNEL_BACKGROUND_SERVICE = "autonomous_bg_service"
        const val CHANNEL_SCHEDULE_ALERTS = "autonomous_schedule_alerts"
        const val CHANNEL_VOICE_HUD = "autonomous_voice_hud"
    }
}
