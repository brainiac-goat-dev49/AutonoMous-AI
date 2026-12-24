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
    }

    override fun onCreate() {
        super.onCreate()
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
        observeMicCoordinator()
    }

    private fun observeMicCoordinator() {
        serviceScope.launch {
            com.example.device.MicSessionCoordinator.observeBackgroundAllowed().collectLatest { allowed ->
                if (!allowed) {
                    Log.d(tag, "Mic busy (HUD/Dictation/AppVoice/TTS/Call). Pausing background wake listener.")
                    speechHelper?.pause()
                } else if (AutonomousApp.preferencesManager.isWakeListenerEnabled) {
                    val hasAudio = androidx.core.content.ContextCompat.checkSelfPermission(
                        this@AutonomousBackgroundService,
                        android.Manifest.permission.RECORD_AUDIO
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (hasAudio) {
                        Log.d(tag, "Mic clear. Resuming background wake listener.")
                        startWakeListener()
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
                acquire(10 * 60 * 1000L)
            }
            // Periodically refresh the partial wake lock so wake word stays alive while screen is locked
            serviceScope.launch(Dispatchers.Default) {
                while (true) {
                    kotlinx.coroutines.delay(9 * 60 * 1000L)
                    if (AutonomousApp.preferencesManager.isWakeListenerEnabled) {
                        try {
                            wakeLock?.acquire(10 * 60 * 1000L)
                        } catch (_: Exception) {}
                    }
                }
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
                // Respect the preference set by the caller (e.g. MainViewModel); only flip when invoked from notification
                val fromNotification = intent.getBooleanExtra("FROM_NOTIFICATION", false)
                val targetEnabled = if (fromNotification) {
                    !AutonomousApp.preferencesManager.isWakeListenerEnabled
                } else {
                    AutonomousApp.preferencesManager.isWakeListenerEnabled
                }
                AutonomousApp.preferencesManager.isWakeListenerEnabled = targetEnabled
                if (targetEnabled) {
                    startWakeListener()
                } else {
                    stopWakeListener()
                }
            }
            ACTION_OPEN_OVERLAY -> {
                launchScreenOverlay()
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

    private fun handleWakeDetected(word: String, trailingCommand: String = "") {
        Log.d(tag, "Hotword detected: '$word' (trailing='$trailingCommand')")
        // Immediately reserve the mic for the HUD and release the background recognizer first
        com.example.device.MicSessionCoordinator.setHudOverlayOpen(true)
        speechHelper?.pause()
        AutonomousApp.deviceActionManager.vibrate(80)
        wakeScreenAndAlert()
        serviceScope.launch {
            kotlinx.coroutines.delay(350L)
            launchScreenOverlay(
                openedByWakeWord = trailingCommand.isBlank(),
                initialCommand = trailingCommand.takeIf { it.isNotBlank() }
            )
        }
    }

    private fun setupSpeechHelper() {
        speechHelper = SpeechRecognitionHelper(
            context = this,
            onHotwordDetected = { word ->
                handleWakeDetected(word)
            },
            onCommandReceived = { command ->
                // Background service runs strictly in wakeWordOnly mode and never executes arbitrary speech.
                Log.d(tag, "Ignoring non-wake background speech callback: ${command.take(30)}")
            }
        ).apply {
            wakeWordOnly = true
            onWakeCommand = { word, trailingCommand ->
                handleWakeDetected(word, trailingCommand)
            }
        }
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

        if (!com.example.device.MicSessionCoordinator.canBackgroundWakeListen()) {
            Log.d(tag, "Skipping wake listener start because mic is reserved by HUD/Dictation/TTS/Call.")
            updateNotification("Active in background | Mic paused (in use)")
            return
        }

        val wakeWord = AutonomousApp.preferencesManager.wakeWord.lowercase().trim()
        val customList = mutableListOf<String>()
        if (wakeWord.length >= 3) customList.add(wakeWord)
        listOf("hey autonomous", "autonomous", "jarvis", "computer").forEach {
            if (!customList.contains(it)) {
                customList.add(it)
            }
        }
        speechHelper?.wakeWordOnly = true
        speechHelper?.wakeWords = customList
        speechHelper?.startListening(continuous = true)
        updateNotification("Active in background | Listening for '${AutonomousApp.preferencesManager.wakeWord}'")
    }

    private fun stopWakeListener() {
        speechHelper?.stopListening()
        updateNotification("Active in background | Voice listener paused")
    }

    private fun launchScreenOverlay(
        openedByWakeWord: Boolean = false,
        initialCommand: String? = null
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Log.w(tag, "Overlay permission not granted, opening main activity instead")
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("TRIGGER_VOICE_PROMPT", openedByWakeWord)
            }
            startActivity(openIntent)
            return
        }

        val overlayIntent = Intent(this, AutonomousOverlayService::class.java).apply {
            action = AutonomousOverlayService.ACTION_SHOW_OVERLAY
            putExtra(AutonomousOverlayService.EXTRA_OPENED_BY_WAKE_WORD, openedByWakeWord)
            if (!initialCommand.isNullOrBlank()) {
                putExtra(AutonomousOverlayService.EXTRA_INITIAL_COMMAND, initialCommand)
            }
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
            putExtra("FROM_NOTIFICATION", true)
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
