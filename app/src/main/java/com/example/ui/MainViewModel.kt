package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AutonomousApp
import com.example.ai.AutonomousAIResult
import com.example.data.AutonomousLog
import com.example.data.DetectedButtonAction
import com.example.data.PreferencesManager
import com.example.data.ScheduledTask
import com.example.device.ContactItem
import com.example.device.DeviceBtsDiagnostic
import com.example.device.DeviceTelemetry
import com.example.device.SpeechRecognitionHelper
import com.example.service.AutonomousAccessibilityService
import com.example.service.AutonomousBackgroundService
import com.example.service.AutonomousOverlayService
import com.example.service.OverlayDisplayMode
import com.example.service.OverlayHudStateCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AutonomousApp.repository
    private val coreEngine = AutonomousApp.coreEngine
    private val preferencesManager = AutonomousApp.preferencesManager
    private val deviceActionManager = AutonomousApp.deviceActionManager
    private val screenRecorderManager = AutonomousApp.screenRecorderManager
    private val ttsManager = AutonomousApp.ttsManager

    val allTasks: StateFlow<List<ScheduledTask>> = repository.allTasks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allLogs: StateFlow<List<AutonomousLog>> = repository.allLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _telemetry = MutableStateFlow(deviceActionManager.createDefaultTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _btsDiagnostic = MutableStateFlow(deviceActionManager.createDefaultDiagnostic())
    val btsDiagnostic: StateFlow<DeviceBtsDiagnostic> = _btsDiagnostic.asStateFlow()

    val isExecuting = coreEngine.isExecuting
    val isAutonomousLoopRunning = coreEngine.isAutonomousLoopRunning
    val currentStepNumber = coreEngine.currentStepNumber
    val maxStepCount = coreEngine.maxStepCount
    val liveThinkingStream = coreEngine.liveThinkingStream
    val currentStatusMessage = coreEngine.currentStatusMessage
    val lastResult = coreEngine.lastResult
    val chatMessages = coreEngine.chatMessages
    val isSpeaking = ttsManager.isSpeaking

    val isRecording = screenRecorderManager.isRecording
    val recordingDuration = screenRecorderManager.recordingDurationSeconds
    val lastSavedMediaInfo = screenRecorderManager.lastSavedMediaInfo

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private val _audioDecibels = MutableStateFlow(0f)
    val audioDecibels: StateFlow<Float> = _audioDecibels.asStateFlow()

    private val _voicePartialText = MutableStateFlow("")
    val voicePartialText: StateFlow<String> = _voicePartialText.asStateFlow()

    private val _isBackgroundServiceRunning = MutableStateFlow(preferencesManager.isBackgroundServiceEnabled)
    val isBackgroundServiceRunning: StateFlow<Boolean> = _isBackgroundServiceRunning.asStateFlow()

    private val _isWakeListenerActive = MutableStateFlow(preferencesManager.isWakeListenerEnabled)
    val isWakeListenerActive: StateFlow<Boolean> = _isWakeListenerActive.asStateFlow()

    private val _searchedContacts = MutableStateFlow<List<ContactItem>>(emptyList())
    val searchedContacts: StateFlow<List<ContactItem>> = _searchedContacts.asStateFlow()

    private val _isAccessibilityActive = MutableStateFlow(deviceActionManager.isAccessibilityEnabled())
    val isAccessibilityActive: StateFlow<Boolean> = _isAccessibilityActive.asStateFlow()

    private val _accessibilityState = MutableStateFlow(deviceActionManager.getAccessibilityState())
    val accessibilityState: StateFlow<com.example.device.DeviceActionManager.AccessibilityState> = _accessibilityState.asStateFlow()

    val activePackage: StateFlow<String> = AutonomousAccessibilityService.currentActivePackage
    val activeScreenSummary: StateFlow<String> = AutonomousAccessibilityService.lastScreenSummary
    val overlayDisplayMode: StateFlow<OverlayDisplayMode> = OverlayHudStateCoordinator.displayMode

    private var interactiveSpeechHelper: SpeechRecognitionHelper? = null

    init {
        startTelemetryPolling()
        initInteractiveSpeech()
        viewModelScope.launch {
            AutonomousAccessibilityService.isConnected.collect {
                _isAccessibilityActive.value = deviceActionManager.isAccessibilityEnabled()
                _accessibilityState.value = deviceActionManager.getAccessibilityState()
            }
        }
    }

    private fun startTelemetryPolling() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                _telemetry.value = deviceActionManager.getTelemetry()
                _btsDiagnostic.value = deviceActionManager.getBtsDiagnostic()
                _isAccessibilityActive.value = deviceActionManager.isAccessibilityEnabled()
                _accessibilityState.value = deviceActionManager.getAccessibilityState()
                delay(2500)
            }
        }
    }

    private fun initInteractiveSpeech() {
        interactiveSpeechHelper = SpeechRecognitionHelper(
            context = getApplication(),
            onHotwordDetected = {
                _isVoiceListening.value = true
            },
            onCommandReceived = { cmd ->
                _voicePartialText.value = cmd
                _isVoiceListening.value = false
                com.example.device.MicSessionCoordinator.setAppVoiceActive(false)
                executeDirective(cmd, AutonomousLog.SOURCE_VOICE)
            },
            onPartialText = { partial ->
                _voicePartialText.value = partial
            },
            onSessionFinished = {
                _isVoiceListening.value = false
                com.example.device.MicSessionCoordinator.setAppVoiceActive(false)
            }
        )
    }

    fun refreshBts() {
        viewModelScope.launch(Dispatchers.IO) {
            _btsDiagnostic.value = deviceActionManager.getBtsDiagnostic()
            _isAccessibilityActive.value = deviceActionManager.isAccessibilityEnabled()
            _accessibilityState.value = deviceActionManager.getAccessibilityState()
        }
    }

    fun searchContacts(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _searchedContacts.value = deviceActionManager.contactsHelper.searchContacts(query, limit = 20)
        }
    }

    fun dialPhoneNumber(number: String) {
        deviceActionManager.contactsHelper.openDialer(number)
    }

    fun openAccessibilitySettings() {
        deviceActionManager.openAccessibilitySettings()
    }

    fun openAppInfoSettings() {
        deviceActionManager.openAppInfoSettings()
    }

    fun openSystemSettings(type: String) {
        deviceActionManager.openSystemSettings(type)
    }

    fun typeIntoScreen(text: String, targetField: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            deviceActionManager.typeIntoScreenInput(targetField, text)
            refreshBts()
        }
    }

    fun clickScreenButton(targetLabel: String) {
        viewModelScope.launch(Dispatchers.IO) {
            deviceActionManager.clickScreenButton(targetLabel)
            refreshBts()
        }
    }

    fun clearScreenInput(targetField: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            deviceActionManager.clearScreenInput(targetField)
            refreshBts()
        }
    }

    fun openRecentApps() {
        deviceActionManager.openRecentApps()
    }

    fun goHome() {
        deviceActionManager.goHome()
    }

    fun goBack() {
        deviceActionManager.goBack()
    }

    fun openNotifications() {
        deviceActionManager.openNotifications()
    }

    fun openQuickSettings() {
        deviceActionManager.openQuickSettings()
    }

    fun clearClipboard() {
        deviceActionManager.clearClipboard()
    }

    fun startVoiceInput() {
        com.example.device.MicSessionCoordinator.setAppVoiceActive(true)
        _isVoiceListening.value = true
        interactiveSpeechHelper?.startListening(continuous = false)
    }

    fun stopVoiceInput() {
        _isVoiceListening.value = false
        interactiveSpeechHelper?.stopListening()
        com.example.device.MicSessionCoordinator.setAppVoiceActive(false)
    }

    fun executeDirective(
        prompt: String,
        source: String = AutonomousLog.SOURCE_DIRECT,
        bitmap: Bitmap? = null
    ) {
        if (prompt.isBlank() && bitmap == null) return
        viewModelScope.launch(Dispatchers.IO) {
            coreEngine.executeDirective(
                prompt = prompt,
                source = source,
                speakOutput = true,
                bitmap = bitmap
            )
        }
    }

    fun addScheduledTask(
        title: String,
        prompt: String,
        scheduledTimeMillis: Long,
        repeatInterval: String,
        actionType: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val task = ScheduledTask(
                title = title,
                prompt = prompt,
                scheduledTimeMillis = scheduledTimeMillis,
                repeatInterval = repeatInterval,
                actionType = actionType,
                isEnabled = true
            )
            val id = repository.insertTask(task)
            coreEngine.scheduleExactAlarm(task.copy(id = id))
        }
    }

    fun toggleTaskEnabled(task: ScheduledTask) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = task.copy(isEnabled = !task.isEnabled)
            repository.updateTask(updated)
            if (updated.isEnabled) {
                if (updated.scheduledTimeMillis <= System.currentTimeMillis()) {
                    coreEngine.rescheduleAllEnabledTasks()
                } else {
                    coreEngine.scheduleExactAlarm(updated)
                }
            } else {
                coreEngine.cancelScheduledAlarm(task.id)
            }
        }
    }

    fun runTaskNow(task: ScheduledTask) {
        viewModelScope.launch(Dispatchers.IO) {
            coreEngine.runScheduledTask(task.id)
        }
    }

    fun deleteTask(task: ScheduledTask) {
        viewModelScope.launch(Dispatchers.IO) {
            coreEngine.cancelScheduledAlarm(task.id)
            repository.deleteTask(task)
        }
    }

    fun clearAllLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAllLogs()
        }
    }

    fun toggleBackgroundService(context: Context) {
        val current = _isBackgroundServiceRunning.value
        val next = !current
        _isBackgroundServiceRunning.value = next
        preferencesManager.isBackgroundServiceEnabled = next
        if (next) {
            AutonomousBackgroundService.startService(context)
        } else {
            AutonomousBackgroundService.stopService(context)
        }
    }

    fun toggleWakeListener(context: Context) {
        val current = _isWakeListenerActive.value
        val next = !current
        _isWakeListenerActive.value = next
        preferencesManager.isWakeListenerEnabled = next
        val intent = Intent(context, AutonomousBackgroundService::class.java).apply {
            action = AutonomousBackgroundService.ACTION_TOGGLE_WAKE
        }
        context.startService(intent)
    }

    fun triggerScreenOverlay(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            return
        }

        val intent = Intent(context, AutonomousOverlayService::class.java).apply {
            action = AutonomousOverlayService.ACTION_SHOW_OVERLAY
        }
        context.startService(intent)
    }

    fun startOverlayHud(context: Context) = triggerScreenOverlay(context)

    fun showFloatingBubble(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            return
        }
        AutonomousOverlayService.showBubble(context)
    }

    fun toggleFloatingBubble(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            showFloatingBubble(context)
            return
        }
        if (OverlayHudStateCoordinator.displayMode.value == OverlayDisplayMode.HIDDEN) {
            AutonomousOverlayService.showBubble(context)
        } else {
            AutonomousOverlayService.hideCompletely(context)
        }
    }

    fun toggleScreenRecording() {
        screenRecorderManager.toggleRecording()
    }

    fun captureScreenshot() {
        viewModelScope.launch(Dispatchers.IO) {
            screenRecorderManager.captureAndSaveScreenshot()
        }
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    fun speakText(text: String) {
        ttsManager.speak(text)
    }

    fun clearChatHistory() {
        coreEngine.clearChatHistory()
    }

    fun deleteChatMessage(id: String) {
        coreEngine.deleteChatMessage(id)
    }

    fun confirmScreenButtonAction(button: DetectedButtonAction) {
        viewModelScope.launch(Dispatchers.IO) {
            coreEngine.confirmAndClickDetectedButton(button)
        }
    }

    override fun onCleared() {
        super.onCleared()
        interactiveSpeechHelper?.destroy()
    }
}
