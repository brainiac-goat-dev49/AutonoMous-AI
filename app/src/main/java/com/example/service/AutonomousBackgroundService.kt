package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.AutonomousApp
import com.example.MainActivity
import com.example.R
import com.example.data.AutonomousLog
import com.example.device.SpeechRecognitionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AutonomousBackgroundService : Service() {

    private val tag = "AutonomousBgService"
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var speechHelper: SpeechRecognitionHelper? = null
    private var wakeLock: PowerManager.WakeLock? = null

    companion object {
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.example.action.START_SERVICE"
        const val ACTION_STOP = "com.example.action.STOP_SERVICE"
        const val ACTION_TOGGLE_WAKE = "com.example.action.TOGGLE_WAKE"
        const val ACTION_OPEN_OVERLAY = "com.example.action.OPEN_OVERLAY"
        const val ACTION_PAUSE_MIC = "com.example.action.PAUSE_MIC"
        const val ACTION_RESUME_MIC = "com.example.action.RESUME_MIC"

        private var instanceRef: AutonomousBackgroundService? = null
        fun getInstance(): AutonomousBackgroundService? = instanceRef

        fun startService(context: Context) {
            try {
                val intent = Intent(context, AutonomousBackgroundService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e("AutonomousBgService", "Failed to start service: ${e.message}")
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, AutonomousBackgroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun pauseMicForOverlay(context: Context) {
            val intent = Intent(context, AutonomousBackgroundService::class.java).apply {
                action = ACTION_PAUSE_MIC
            }
            context.startService(intent)
        }

        fun resumeMicFromOverlay(context: Context) {
            val intent = Intent(context, AutonomousBackgroundService::class.java).apply {
                action = ACTION_RESUME_MIC
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instanceRef = this
        acquireWakeLock()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val hasAudio = androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.RECORD_AUDIO
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                val fgsType = if (hasAudio) {
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Autonomous AI Core Initializing..."),
                    fgsType
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification("Autonomous AI Core Initializing..."),
                    0
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification("Autonomous AI Core Initializing..."))
            }
        } catch (e: Exception) {
            Log.e(tag, "startForeground error: ${e.message}")
        }
        setupSpeechHelper()
        observeScheduler()
        observeTtsState()
    }

    private fun observeTtsState() {
        serviceScope.launch {
            AutonomousApp.ttsManager.isSpeaking.collectLatest { speaking ->
                if (speaking) {
                    Log.d(tag, "AI is speaking aloud. Pausing background mic to prevent feedback/echo.")
                    speechHelper?.pauseForOtherApp()
                } else {
                    if (AutonomousApp.preferencesManager.isWakeListenerEnabled) {
                        val hasAudio = androidx.core.content.ContextCompat.checkSelfPermission(
                            this@AutonomousBackgroundService,
                            android.Manifest.permission.RECORD_AUDIO
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (hasAudio) {
                            Log.d(tag, "AI finished speaking. Resuming background wake listener.")
                            startWakeListener()
                        }
                    }
                }
            }
        }
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AutonoMousAI:WakeWordListenerLock"
            )?.apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 1000L) // Initial acquire with refresh
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to acquire wake lock: ${e.message}")
        }
    }

    private fun wakeScreenAndAlert() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val screenWakeLock = powerManager?.newWakeLock(
                @Suppress("DEPRECATION")
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "AutonoMousAI:ScreenTurnOnLock"
            )
            screenWakeLock?.acquire(5000L) // Turn on screen for 5 seconds to show HUD
        } catch (e: Exception) {
            Log.e(tag, "Failed to wake screen: ${e.message}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWakeListener()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_WAKE -> {
                val current = AutonomousApp.preferencesManager.isWakeListenerEnabled
                AutonomousApp.preferencesManager.isWakeListenerEnabled = !current
                if (!current) {
                    startWakeListener()
                } else {
                    stopWakeListener()
                }
            }
            ACTION_OPEN_OVERLAY -> {
                launchScreenOverlay()
            }
            ACTION_PAUSE_MIC -> {
                Log.d(tag, "Overlay opened: pausing background wake word mic listener.")
                speechHelper?.pauseForOtherApp()
            }
            ACTION_RESUME_MIC -> {
                Log.d(tag, "Overlay closed: checking and resuming background wake word mic listener.")
                if (AutonomousApp.preferencesManager.isWakeListenerEnabled) {
                    speechHelper?.checkAndResumeIfMicClear()
                }
            }
            else -> {
                if (AutonomousApp.preferencesManager.isWakeListenerEnabled) {
                    startWakeListener()
                }
            }
        }

        val wakeWordName = AutonomousApp.preferencesManager.wakeWord
        val wakeState = if (AutonomousApp.preferencesManager.isWakeListenerEnabled) "Listening for '$wakeWordName'" else "Standby"
        updateNotification("Active in background | $wakeState")

        return START_STICKY
    }

    private fun setupSpeechHelper() {
        speechHelper = SpeechRecognitionHelper(
            context = this,
            onHotwordDetected = { word ->
                Log.d(tag, "Hotword detected: $word")
                AutonomousApp.deviceActionManager.vibrate(80)
                wakeScreenAndAlert()
                launchScreenOverlay()
            },
            onCommandReceived = { command ->
                Log.d(tag, "Voice command received in background: $command")
                wakeScreenAndAlert()
                serviceScope.launch(Dispatchers.IO) {
                    AutonomousApp.coreEngine.executeDirective(
                        prompt = command,
                        source = AutonomousLog.SOURCE_VOICE,
                        speakOutput = true
                    )
                }
            }
        )
    }

    private fun startWakeListener() {
        val hasAudio = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!hasAudio) {
            Log.w(tag, "Record audio permission not granted yet. Wake listener in standby.")
            updateNotification("Active in background | Standby (Mic permission required)")
            return
        }

        val wakeWord = AutonomousApp.preferencesManager.wakeWord.lowercase().trim()
        val customList = mutableListOf(wakeWord)
        listOf("hey autonomous", "autonomous", "jarvis", "computer", "ai").forEach {
            if (!customList.contains(it)) {
                customList.add(it)
            }
        }
        speechHelper?.wakeWords = customList
        speechHelper?.startListening(continuous = true)
        updateNotification("Active in background | Listening for '${AutonomousApp.preferencesManager.wakeWord}'")
    }

    private fun stopWakeListener() {
        speechHelper?.stopListening()
        updateNotification("Active in background | Voice listener paused")
    }

    private fun launchScreenOverlay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Log.w(tag, "Overlay permission not granted, opening main activity instead")
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("TRIGGER_VOICE_PROMPT", true)
            }
            startActivity(openIntent)
            return
        }

        val overlayIntent = Intent(this, AutonomousOverlayService::class.java).apply {
            action = AutonomousOverlayService.ACTION_SHOW_OVERLAY
        }
        startService(overlayIntent)
    }

    private fun observeScheduler() {
        serviceScope.launch {
            AutonomousApp.coreEngine.currentStatusMessage.collectLatest { msg ->
                if (msg.isNotBlank()) {
                    updateNotification(msg)
                }
            }
        }
    }

    private fun buildNotification(status: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val overlayIntent = Intent(this, AutonomousBackgroundService::class.java).apply {
            action = ACTION_OPEN_OVERLAY
        }
        val pendingOverlay = PendingIntent.getService(
            this,
            1,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleWakeIntent = Intent(this, AutonomousBackgroundService::class.java).apply {
            action = ACTION_TOGGLE_WAKE
        }
        val pendingWake = PendingIntent.getService(
            this,
            2,
            toggleWakeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AutonomousApp.CHANNEL_BACKGROUND_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_autonomous)
            .setContentTitle("AutonoMous AI")
            .setContentText(status)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(R.drawable.ic_stat_autonomous, "Launch HUD", pendingOverlay)
            .addAction(R.drawable.ic_stat_autonomous, "Toggle Voice", pendingWake)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(status: String) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            manager.notify(NOTIFICATION_ID, buildNotification(status))
        } catch (e: Exception) {
            Log.w(tag, "Failed to update notification: ${e.message}")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to release wake lock: ${e.message}")
        }
        speechHelper?.destroy()
    }
}
