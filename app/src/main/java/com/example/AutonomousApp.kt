package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.ai.AutonomousCoreEngine
import com.example.ai.GeminiService
import com.example.data.AppDatabase
import com.example.data.AutonomousRepository
import com.example.data.PreferencesManager
import com.example.device.DeviceActionManager
import com.example.device.ScreenRecorderManager
import com.example.device.TextToSpeechManager
import com.example.service.AutonomousBackgroundService

class AutonomousApp : Application() {

    companion object {
        lateinit var instance: AutonomousApp
            private set

        const val CHANNEL_BACKGROUND_SERVICE = "channel_autonomous_bg_service"
        const val CHANNEL_SCHEDULE_ALERTS = "channel_autonomous_schedule_alerts"
        const val CHANNEL_VOICE_HUD = "channel_autonomous_voice_hud"

        val database by lazy { AppDatabase.getDatabase(instance) }
        val repository by lazy { AutonomousRepository(database.taskDao(), database.logDao(), database.chatDao()) }
        val preferencesManager by lazy { PreferencesManager(instance) }
        val deviceActionManager by lazy { DeviceActionManager(instance) }
        val screenRecorderManager by lazy { ScreenRecorderManager(instance) }
        val ttsManager by lazy { TextToSpeechManager(instance) }
        val geminiService by lazy { GeminiService() }
        val coreEngine by lazy {
            AutonomousCoreEngine(
                context = instance,
                repository = repository,
                preferencesManager = preferencesManager,
                deviceActionManager = deviceActionManager,
                screenRecorderManager = screenRecorderManager,
                ttsManager = ttsManager,
                geminiService = geminiService
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannels()

        if (preferencesManager.isBackgroundServiceEnabled) {
            try {
                val serviceIntent = Intent(this, AutonomousBackgroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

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

            notificationManager.createNotificationChannel(bgChannel)
            notificationManager.createNotificationChannel(scheduleChannel)
            notificationManager.createNotificationChannel(hudChannel)
        }
    }
}
