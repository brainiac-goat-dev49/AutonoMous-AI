package com.example.ai

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import com.example.data.AutonomousLog
import com.example.data.AutonomousRepository
import com.example.data.DetectedButtonAction
import com.example.data.HudChatMessage
import com.example.data.PreferencesManager
import com.example.data.ScheduledTask
import com.example.device.DeviceActionManager
import com.example.device.ScreenRecorderManager
import com.example.device.TextToSpeechManager
import com.example.receiver.ScheduleAlarmReceiver
import com.example.service.AutonomousAccessibilityService
import com.example.service.AutonomousOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class AutonomousCoreEngine(
    private val context: Context,
    private val repository: AutonomousRepository,
    private val preferencesManager: PreferencesManager,
    private val deviceActionManager: DeviceActionManager,
    private val screenRecorderManager: ScreenRecorderManager,
    private val ttsManager: TextToSpeechManager,
    private val geminiService: GeminiService
) {
    private val tag = "AutonomousCoreEngine"
    private val engineScope = CoroutineScope(Dispatchers.IO)

    private val _isExecuting = MutableStateFlow(false)
    val isExecuting: StateFlow<Boolean> = _isExecuting.asStateFlow()

    private val _isAutonomousLoopRunning = MutableStateFlow(false)
    val isAutonomousLoopRunning: StateFlow<Boolean> = _isAutonomousLoopRunning.asStateFlow()

    private val _currentStepNumber = MutableStateFlow(0)
    val currentStepNumber: StateFlow<Int> = _currentStepNumber.asStateFlow()

    private val _maxStepCount = MutableStateFlow(5)
    val maxStepCount: StateFlow<Int> = _maxStepCount.asStateFlow()

    private val _liveThinkingStream = MutableStateFlow("")
    val liveThinkingStream: StateFlow<String> = _liveThinkingStream.asStateFlow()

    private val _currentStatusMessage = MutableStateFlow("Autonomous AI Core Ready")
    val currentStatusMessage: StateFlow<String> = _currentStatusMessage.asStateFlow()

    private val _lastResult = MutableStateFlow<AutonomousAIResult?>(null)
    val lastResult: StateFlow<AutonomousAIResult?> = _lastResult.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<HudChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<HudChatMessage>> = _chatMessages.asStateFlow()

    init {
        engineScope.launch {
            repository.allChatMessages.collect { messages ->
                if (messages.isEmpty()) {
                    val initialGreeting = HudChatMessage(
                        isUser = false,
                        text = "Hello! I am your autonomous AI companion. Give me any instruction—I can interact with your apps, type and tap on screen, record, search contacts, or manage device settings with full agency.",
                        actionsExecuted = listOf("Autonomous Core Ready", "Screen Perception Active")
                    )
                    repository.insertChatMessage(initialGreeting)
                } else {
                    _chatMessages.value = messages
                }
            }
        }
    }

    fun clearChatHistory() {
        engineScope.launch {
            repository.clearAllChatMessages()
            val resetGreeting = HudChatMessage(
                isUser = false,
                text = "Chat history cleared. I'm ready for your next instruction."
            )
            repository.insertChatMessage(resetGreeting)
        }
    }

    fun deleteChatMessage(id: String) {
        engineScope.launch {
            repository.deleteChatMessageById(id)
            _chatMessages.value = _chatMessages.value.filter { it.id != id }
        }
    }

    fun addChatMessage(msg: HudChatMessage) {
        engineScope.launch {
            repository.insertChatMessage(msg)
        }
    }

    suspend fun confirmAndClickDetectedButton(button: DetectedButtonAction) {
        val service = AutonomousAccessibilityService.getInstance()
        var clicked = false
        if (service != null) {
            if (button.label.isNotBlank()) {
                clicked = service.clickElement(button.label)
            }
            if (!clicked && button.centerX > 0 && button.centerY > 0) {
                clicked = service.clickCoordinates(button.centerX, button.centerY)
            }
            if (!clicked && button.viewId.isNotBlank()) {
                clicked = service.clickElement(button.viewId)
            }
        }
        deviceActionManager.vibrate(50)

        val confirmMsg = HudChatMessage(
            isUser = true,
            text = "Selected button: ${button.label}",
            timestamp = System.currentTimeMillis()
        )
        repository.insertChatMessage(confirmMsg)

        if (preferencesManager.isTtsEnabled) {
            ttsManager.speak("Confirmed ${button.label}. Continuing autonomous execution.")
        }

        delay(400)

        executeDirective(
            prompt = "I have selected '${button.label}' on the screen. Please analyze the updated screen state and continue remaining steps to complete my goal.",
            source = AutonomousLog.SOURCE_DIRECT,
            speakOutput = true
        )
    }

    suspend fun executeDirective(
        prompt: String,
        source: String,
        speakOutput: Boolean = true,
        bitmap: Bitmap? = null
    ): AutonomousAIResult {
        val userMsg = HudChatMessage(
            isUser = true,
            text = prompt,
            timestamp = System.currentTimeMillis()
        )
        repository.insertChatMessage(userMsg)

        _isExecuting.value = true
        _isAutonomousLoopRunning.value = true
        _currentStatusMessage.value = "Understanding your request & planning actions..."

        // Ensure HUD window drops focus so underlying apps retain keyboard and input focus
        AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)

        val executedActionsLog = mutableListOf<String>()
        val accumulatedThoughts = mutableListOf<String>()
        var finalAiResult: AutonomousAIResult? = null
        var currentBitmap = bitmap
        var lastDetectedButtons = emptyList<DetectedButtonAction>()

        // Free full will loop: runs as many iterations as needed until goal is completed
        val maxSafetyIterations = 20
        var iteration = 0

        while (iteration < maxSafetyIterations) {
            iteration++
            _currentStepNumber.value = iteration
            _currentStatusMessage.value = if (iteration == 1) {
                "Analyzing device context & formulating plan..."
            } else {
                "Executing next step ($iteration)..."
            }

            // Silent screenshot capture for visual perception
            if (currentBitmap == null && deviceActionManager.isAccessibilityEnabled()) {
                currentBitmap = AutonomousAccessibilityService.getInstance()?.captureScreenBitmap()
            }

            val telemetry = deviceActionManager.getTelemetry()
            val a11ySummary = if (deviceActionManager.isAccessibilityEnabled()) {
                AutonomousAccessibilityService.getInstance()?.getScreenSummary() ?: "Active Screen: Unknown"
            } else {
                "Accessibility Service: Disabled"
            }

            val detectedButtons = if (deviceActionManager.isAccessibilityEnabled()) {
                AutonomousAccessibilityService.getInstance()?.getInteractiveScreenButtons() ?: emptyList()
            } else {
                emptyList()
            }
            if (detectedButtons.isNotEmpty()) {
                lastDetectedButtons = detectedButtons
            }

            val buttonsContext = if (detectedButtons.isNotEmpty()) {
                "Interactive Screen Buttons Detected: ${detectedButtons.map { "[${it.label}]" }.joinToString(", ")}"
            } else {
                "No modal buttons detected"
            }

            val deviceContext = """
                Iteration: $iteration
                Time: ${telemetry.formattedTime}
                Battery: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})
                RAM: ${telemetry.ramUsedMb}MB / ${telemetry.ramTotalMb}MB
                Storage: Free ${telemetry.storageFreeGb}GB / Total ${telemetry.storageTotalGb}GB
                Network: ${telemetry.networkType} (${if (telemetry.isNetworkConnected) "Online" else "Offline"})
                Current Volume: ${deviceActionManager.getVolume()}%
                Music Playing: ${if (deviceActionManager.isMusicPlaying()) "YES (Active Playback)" else "NO (Idle / Stopped)"}
                Flashlight: ${if (deviceActionManager.isFlashlightActive()) "ON" else "OFF"}
                Screen Recording: ${if (screenRecorderManager.isRecording.value) "ACTIVE (${screenRecorderManager.recordingDurationSeconds.value}s)" else "INACTIVE"}
                AI Name: ${preferencesManager.aiName}
                Accessibility Enabled: ${deviceActionManager.isAccessibilityEnabled()}
                $buttonsContext
                Active Screen Content:
                $a11ySummary
            """.trimIndent()

            val stepPrompt = if (iteration == 1) {
                prompt
            } else {
                "Goal: $prompt\nCurrent iteration $iteration. Actions previously executed: ${executedActionsLog.takeLast(4).joinToString("; ")}. Check screen content and continue autonomously until the goal is fully accomplished."
            }

            val aiResult = geminiService.processAutonomousDirective(
                prompt = stepPrompt,
                deviceContext = deviceContext,
                isThinkingMode = preferencesManager.isThinkingModeEnabled,
                bitmap = currentBitmap,
                platform = preferencesManager.aiPlatform,
                model = preferencesManager.selectedModel,
                customApiKey = preferencesManager.customApiKey,
                customEndpoint = preferencesManager.customApiEndpoint,
                isNetworkAvailable = telemetry.isNetworkConnected
            )
            finalAiResult = aiResult

            // In Manual confirmation mode, pause loop if modal popup detected so user can confirm
            if (preferencesManager.isConfirmationManual && detectedButtons.any { it.isModalAction } && iteration > 1) {
                _currentStatusMessage.value = "Awaiting your confirmation on modal dialog..."
                break
            }

            if (aiResult.thought.isNotBlank()) {
                _liveThinkingStream.value = aiResult.thought
                accumulatedThoughts.add(aiResult.thought)
                _currentStatusMessage.value = aiResult.thought.take(90)
            }

            // Execute Actions with natural, user-friendly labels
            if (preferencesManager.isAutoActionsEnabled && aiResult.actionsToExecute.isNotEmpty()) {
                for (action in aiResult.actionsToExecute) {
                    val actType = action.type.uppercase().trim()
                    when (actType) {
                        "SCREEN_RECORD_START", "START_RECORDING", "RECORD_SCREEN" -> {
                            val started = screenRecorderManager.startScreenRecording()
                            executedActionsLog.add(if (started) "Started screen recording" else "Screen recording initialized")
                        }
                        "SCREEN_RECORD_STOP", "STOP_RECORDING" -> {
                            val msg = screenRecorderManager.stopScreenRecording()
                            executedActionsLog.add("Saved screen recording ($msg)")
                        }
                        "TAKE_SCREENSHOT_ANALYZE", "ANALYZE_SCREEN" -> {
                            val (success, info) = screenRecorderManager.captureAndSaveScreenshot()
                            executedActionsLog.add("Analyzed active screen")
                        }
                        "TAP_COORDINATES", "CLICK_COORDINATES" -> {
                            val x = (action.params["x"] as? Number)?.toFloat() ?: 500f
                            val y = (action.params["y"] as? Number)?.toFloat() ?: 500f
                            val a11y = AutonomousAccessibilityService.getInstance()
                            a11y?.clickCoordinates(x, y)
                            executedActionsLog.add("Tapped screen at ($x, $y)")
                            delay(400)
                        }
                        "FLASHLIGHT", "TORCH", "TOGGLE_FLASHLIGHT" -> {
                            val state = action.params["state"] as? Boolean ?: true
                            deviceActionManager.toggleFlashlight(state)
                            executedActionsLog.add(if (state) "Turned flashlight on" else "Turned flashlight off")
                        }
                        "VOLUME", "SET_VOLUME", "ADJUST_VOLUME" -> {
                            val pct = (action.params["percentage"] as? Number)?.toInt() ?: 70
                            deviceActionManager.setVolume(pct)
                            executedActionsLog.add("Set volume to $pct%")
                        }
                        "WEB_SEARCH", "GOOGLE_SEARCH", "SEARCH_WEB", "SEARCH_GOOGLE", "SEARCH" -> {
                            val q = action.params["query"] as? String ?: prompt
                            val res = deviceActionManager.performWebSearch(q)
                            executedActionsLog.add("Google Search: $q")
                            delay(600)
                        }
                        "OPEN_URL", "BROWSER", "URL" -> {
                            val url = action.params["url"] as? String ?: action.params["query"] as? String ?: "https://www.google.com"
                            val res = deviceActionManager.openUrl(url)
                            executedActionsLog.add("Opened $url")
                            delay(600)
                        }
                        "YOUTUBE_SEARCH", "PLAY_YOUTUBE", "YOUTUBE" -> {
                            val q = action.params["query"] as? String ?: prompt
                            val res = deviceActionManager.searchYouTube(q)
                            executedActionsLog.add("YouTube: $q")
                            delay(600)
                        }
                        "MAPS_SEARCH", "SEARCH_MAPS", "MAPS", "DIRECTIONS" -> {
                            val q = action.params["query"] as? String ?: prompt
                            val res = deviceActionManager.searchMaps(q)
                            executedActionsLog.add("Maps: $q")
                            delay(600)
                        }
                        "PLAY_STORE_SEARCH", "SEARCH_PLAY_STORE", "PLAYSTORE" -> {
                            val q = action.params["query"] as? String ?: prompt
                            val res = deviceActionManager.searchPlayStore(q)
                            executedActionsLog.add("Play Store: $q")
                            delay(600)
                        }
                        "SEND_SMS", "SMS", "TEXT_MESSAGE" -> {
                            val phone = action.params["phone"] as? String ?: action.params["number"] as? String ?: ""
                            val body = action.params["message"] as? String ?: action.params["body"] as? String ?: ""
                            deviceActionManager.sendSmsIntent(phone, body)
                            executedActionsLog.add("SMS to $phone: $body")
                            delay(500)
                        }
                        "APP_LAUNCH", "OPEN_APP", "LAUNCH_APP", "START_APP" -> {
                            val appName = action.params["appName"] as? String ?: ""
                            if (appName.isNotBlank()) {
                                deviceActionManager.launchAppByName(appName)
                                executedActionsLog.add("Opened $appName")
                                delay(600)
                            }
                        }
                        "MEDIA_PAUSE", "PAUSE_MUSIC", "PAUSE_PLAYBACK", "PAUSE_SONG", "STOP_MUSIC", "PAUSE" -> {
                            val res = deviceActionManager.pauseMedia()
                            executedActionsLog.add(res)
                            if (res.contains("No music", ignoreCase = true)) {
                                finalAiResult = finalAiResult?.copy(text = res) ?: AutonomousAIResult(res)
                            }
                            delay(300)
                        }
                        "MEDIA_PLAY", "PLAY_MUSIC", "RESUME_MUSIC", "PLAY_SONG", "RESUME_PLAYBACK", "PLAY", "RESUME" -> {
                            val res = deviceActionManager.playMedia()
                            executedActionsLog.add(res)
                            if (res.contains("already playing", ignoreCase = true)) {
                                finalAiResult = finalAiResult?.copy(text = res) ?: AutonomousAIResult(res)
                            }
                            delay(300)
                        }
                        "CHECK_MUSIC_STATUS", "MUSIC_STATUS", "IS_MUSIC_PLAYING" -> {
                            val isPlaying = deviceActionManager.isMusicPlaying()
                            val res = if (isPlaying) "Music is currently playing on the device." else "No music or audio is currently playing on the device."
                            executedActionsLog.add(res)
                            finalAiResult = finalAiResult?.copy(text = res) ?: AutonomousAIResult(res)
                            delay(200)
                        }
                        "MEDIA_PLAY_PAUSE", "TOGGLE_MUSIC", "MEDIA_TOGGLE" -> {
                            val res = deviceActionManager.togglePlayPause()
                            executedActionsLog.add(res)
                            delay(300)
                        }
                        "MEDIA_NEXT", "NEXT_SONG", "NEXT_TRACK", "SKIP_SONG", "SKIP_TRACK" -> {
                            val res = deviceActionManager.nextTrack()
                            executedActionsLog.add(res)
                            delay(300)
                        }
                        "MEDIA_PREVIOUS", "PREVIOUS_SONG", "PREV_SONG", "PREVIOUS_TRACK", "PREV_TRACK" -> {
                            val res = deviceActionManager.previousTrack()
                            executedActionsLog.add(res)
                            delay(300)
                        }
                        "MEDIA_STOP" -> {
                            val res = deviceActionManager.stopMedia()
                            executedActionsLog.add(res)
                            delay(300)
                        }
                        "TYPE_AND_SUBMIT", "TYPE_SUBMIT", "WRITE_AND_SEND", "SEARCH_IN_APP" -> {
                            val target = action.params["target"] as? String
                            val text = action.params["text"] as? String ?: ""
                            val res = deviceActionManager.typeAndSubmitScreenInput(target, text)
                            executedActionsLog.add(res)
                            delay(500)
                        }
                        "FOCUS_INPUT", "ACTIVATE_INPUT", "CLICK_INPUT" -> {
                            val target = action.params["target"] as? String
                            val res = deviceActionManager.focusScreenInput(target)
                            executedActionsLog.add(res)
                            delay(300)
                        }
                        "SUBMIT_INPUT", "PRESS_ENTER", "PRESS_SEND", "PRESS_SEARCH", "SUBMIT" -> {
                            val res = deviceActionManager.submitOrSendScreenInput()
                            executedActionsLog.add(res)
                            delay(400)
                        }
                        "ACCESSIBILITY_TYPE", "TYPE", "INPUT_TEXT", "WRITE_TEXT" -> {
                            val target = action.params["target"] as? String
                            val text = action.params["text"] as? String ?: ""
                            deviceActionManager.typeIntoScreenInput(target, text)
                            val fieldDesc = if (target.isNullOrBlank()) "input" else "\"$target\""
                            executedActionsLog.add("Typed \"$text\" into $fieldDesc")
                            delay(400)
                        }
                        "ACCESSIBILITY_CLICK", "CLICK", "TAP" -> {
                            val target = action.params["target"] as? String ?: ""
                            deviceActionManager.clickScreenButton(target)
                            executedActionsLog.add("Tapped \"$target\"")
                            delay(500)
                        }
                        "ACCESSIBILITY_CLEAR", "CLEAR_INPUT" -> {
                            val target = action.params["target"] as? String
                            deviceActionManager.clearScreenInput(target)
                            executedActionsLog.add("Cleared text in ${target ?: "input field"}")
                        }
                        "ACCESSIBILITY_SCROLL", "SCROLL", "SWIPE" -> {
                            val dir = action.params["direction"] as? String ?: "DOWN"
                            val service = AutonomousAccessibilityService.getInstance()
                            when {
                                dir.equals("BOTTOM", ignoreCase = true) || dir.equals("TO_BOTTOM", ignoreCase = true) -> {
                                    service?.scrollToBottom()
                                    executedActionsLog.add("Scrolled to bottom")
                                }
                                dir.equals("TOP", ignoreCase = true) || dir.equals("TO_TOP", ignoreCase = true) -> {
                                    service?.scrollToTop()
                                    executedActionsLog.add("Scrolled to top")
                                }
                                else -> {
                                    service?.scroll(dir.equals("DOWN", ignoreCase = true) || dir.equals("FORWARD", ignoreCase = true))
                                    executedActionsLog.add("Scrolled $dir")
                                }
                            }
                            delay(400)
                        }
                        "SCROLL_TO_BOTTOM" -> {
                            val service = AutonomousAccessibilityService.getInstance()
                            service?.scrollToBottom()
                            executedActionsLog.add("Scrolled to bottom")
                            delay(400)
                        }
                        "SCROLL_TO_TOP" -> {
                            val service = AutonomousAccessibilityService.getInstance()
                            service?.scrollToTop()
                            executedActionsLog.add("Scrolled to top")
                            delay(400)
                        }
                        "ACCESSIBILITY_GLOBAL" -> {
                            val subAction = action.params["action"] as? String ?: action.params["target"] as? String ?: "HOME"
                            when (subAction.uppercase()) {
                                "HOME" -> {
                                    deviceActionManager.goHome()
                                    executedActionsLog.add("Navigated Home")
                                }
                                "BACK" -> {
                                    deviceActionManager.goBack()
                                    executedActionsLog.add("Navigated Back")
                                }
                                "RECENTS", "RECENT_APPS" -> {
                                    deviceActionManager.openRecentApps()
                                    executedActionsLog.add("Opened recent apps")
                                }
                                "NOTIFICATIONS" -> {
                                    deviceActionManager.openNotifications()
                                    executedActionsLog.add("Opened notifications")
                                }
                                "QUICK_SETTINGS" -> {
                                    deviceActionManager.openQuickSettings()
                                    executedActionsLog.add("Opened quick settings")
                                }
                                "LOCK", "LOCK_SCREEN" -> {
                                    deviceActionManager.lockScreen()
                                    executedActionsLog.add("Locked device screen")
                                }
                                "SCREENSHOT" -> {
                                    deviceActionManager.takeScreenshot()
                                    executedActionsLog.add("Captured screenshot")
                                }
                                else -> {
                                    deviceActionManager.goHome()
                                    executedActionsLog.add("Navigated Home")
                                }
                            }
                            delay(400)
                        }
                        "OPEN_RECENTS", "RECENTS", "RECENT_APPS" -> {
                            deviceActionManager.openRecentApps()
                            executedActionsLog.add("Opened recent apps")
                            delay(400)
                        }
                        "GO_HOME", "HOME", "NAVIGATE_HOME" -> {
                            deviceActionManager.goHome()
                            executedActionsLog.add("Navigated Home")
                            delay(400)
                        }
                        "GO_BACK", "BACK", "NAVIGATE_BACK" -> {
                            deviceActionManager.goBack()
                            executedActionsLog.add("Navigated Back")
                            delay(400)
                        }
                        "OPEN_NOTIFICATIONS", "NOTIFICATIONS" -> {
                            deviceActionManager.openNotifications()
                            executedActionsLog.add("Opened notifications")
                        }
                        "OPEN_QUICK_SETTINGS", "QUICK_SETTINGS" -> {
                            deviceActionManager.openQuickSettings()
                            executedActionsLog.add("Opened quick settings")
                        }
                        "TAKE_SCREENSHOT", "SCREENSHOT" -> {
                            deviceActionManager.takeScreenshot()
                            executedActionsLog.add("Captured screenshot")
                        }
                        "LOCK_SCREEN", "LOCK" -> {
                            deviceActionManager.lockScreen()
                            executedActionsLog.add("Locked device screen")
                        }
                        "SEARCH_CONTACT", "FIND_CONTACT", "CONTACT_SEARCH" -> {
                            val q = action.params["query"] as? String ?: ""
                            val res = deviceActionManager.searchAndFormatContacts(q)
                            executedActionsLog.add("Searched contact: $q")
                        }
                        "CALL_CONTACT", "CALL", "DIAL", "PHONE_CALL" -> {
                            val q = action.params["query"] as? String ?: ""
                            deviceActionManager.callOrDialContact(q)
                            executedActionsLog.add("Dialed $q")
                        }
                        "BTS_DIAGNOSTIC", "DIAGNOSTIC", "BATTERY_STATUS", "SYSTEM_STATUS" -> {
                            val diag = deviceActionManager.getBtsDiagnostic()
                            executedActionsLog.add("Diagnostics: ${diag.batteryPercent}% battery, ${diag.ramUsedMb}MB RAM used")
                        }
                        "SYSTEM_SETTINGS", "OPEN_SETTINGS", "SETTINGS" -> {
                            val type = action.params["settingType"] as? String ?: "general"
                            deviceActionManager.openSystemSettings(type)
                            executedActionsLog.add("Opened $type settings")
                        }
                        "CLEAR_CLIPBOARD", "CLIPBOARD_CLEAR" -> {
                            deviceActionManager.clearClipboard()
                            executedActionsLog.add("Cleared clipboard")
                        }
                        "SET_TIMER", "TIMER", "ALARM", "SET_ALARM" -> {
                            val minutes = (action.params["minutes"] as? Number)?.toInt() ?: 5
                            val label = action.params["label"] as? String ?: "Autonomous Task"
                            deviceActionManager.setAlarmOrTimer(minutes, label)
                            executedActionsLog.add("Set timer for $minutes min")
                        }
                        "NOTE", "TAKE_NOTE", "COPY_NOTE" -> {
                            val note = action.params["content"] as? String ?: ""
                            if (note.isNotBlank()) {
                                deviceActionManager.copyToClipboard(note, "Autonomous Note")
                                executedActionsLog.add("Saved note to clipboard")
                            }
                        }
                        "SCHEDULE_TASK", "SCHEDULE" -> {
                            val title = action.params["title"] as? String ?: "Autonomous Scheduled Task"
                            val directive = action.params["prompt"] as? String ?: prompt
                            val delayMin = (action.params["delayMinutes"] as? Number)?.toInt() ?: 60
                            val repeat = action.params["repeat"] as? String ?: ScheduledTask.REPEAT_NONE
                            val scheduledTime = System.currentTimeMillis() + (delayMin * 60 * 1000L)

                            val newTask = ScheduledTask(
                                title = title,
                                prompt = directive,
                                scheduledTimeMillis = scheduledTime,
                                repeatInterval = repeat
                            )
                            val id = repository.insertTask(newTask)
                            scheduleExactAlarm(newTask.copy(id = id))
                            executedActionsLog.add("Scheduled '$title' in $delayMin min")
                        }
                        "WAIT", "DELAY", "SLEEP", "PAUSE_WAIT" -> {
                            val ms = (action.params["millis"] as? Number)?.toLong()
                                ?: ((action.params["seconds"] as? Number)?.toDouble()?.times(1000))?.toLong()
                                ?: 1000L
                            executedActionsLog.add("Waiting ${ms}ms for UI to settle")
                            delay(ms)
                        }
                        "COPY_TEXT", "COPY", "COPY_TO_CLIPBOARD" -> {
                            val content = action.params["text"] as? String ?: action.params["content"] as? String ?: ""
                            if (content.isNotBlank()) {
                                deviceActionManager.copyToClipboard(content, "Autonomous AI Copy")
                                executedActionsLog.add("Copied text to clipboard")
                            }
                        }
                        "PASTE_TEXT", "PASTE", "PASTE_CLIPBOARD" -> {
                            val clipContent = deviceActionManager.getClipboardContent()
                            if (clipContent.isNotBlank()) {
                                val target = action.params["target"] as? String
                                deviceActionManager.typeIntoScreenInput(target, clipContent)
                                executedActionsLog.add("Pasted clipboard text into input")
                            } else {
                                executedActionsLog.add("Clipboard is empty, nothing to paste")
                            }
                        }
                    }
                }
            }

            // Invalidate single-turn bitmap for next step iteration
            currentBitmap = null

            // Free will check: stop if the AI has completed its goal or needs no more actions
            if (aiResult.isGoalCompleted || aiResult.actionsToExecute.isEmpty()) {
                Log.i(tag, "Autonomous goal completed at iteration $iteration")
                break
            }

            delay(450)
        }

        val result = finalAiResult ?: AutonomousAIResult("Directive completed.")

        // Save execution log into Room Database
        val logEntry = AutonomousLog(
            source = source,
            prompt = prompt,
            aiResponse = result.text,
            actionsExecuted = executedActionsLog.joinToString(" • "),
            status = AutonomousLog.STATUS_SUCCESS
        )
        repository.insertLog(logEntry)

        // Text To Speech & Voice Alerts
        if (speakOutput && preferencesManager.isTtsEnabled) {
            val modalButtons = lastDetectedButtons.filter { it.isModalAction }
            val spokenMessage = if (modalButtons.isNotEmpty() && !result.isGoalCompleted) {
                "${result.text}. Detected options on screen: ${modalButtons.take(3).joinToString(" or ") { it.label }}. You can tap them in chat or I will continue."
            } else {
                result.text
            }

            ttsManager.speak(
                text = spokenMessage,
                pitch = preferencesManager.ttsPitch,
                rate = preferencesManager.ttsSpeed
            )
        }

        _lastResult.value = result

        // Record AI response into HUD chat history
        val aiMsg = HudChatMessage(
            isUser = false,
            text = result.text,
            timestamp = System.currentTimeMillis(),
            actionsExecuted = executedActionsLog,
            searchSources = result.searchSources,
            thought = result.thought,
            detectedButtons = lastDetectedButtons,
            isAwaitingConfirmation = lastDetectedButtons.any { it.isModalAction } && !result.isGoalCompleted
        )
        repository.insertChatMessage(aiMsg)

        _currentStatusMessage.value = if (executedActionsLog.isNotEmpty()) {
            "Completed • ${executedActionsLog.size} actions performed"
        } else {
            "Ready for your next instruction"
        }
        _isExecuting.value = false
        _isAutonomousLoopRunning.value = false

        return result
    }

    suspend fun runScheduledTask(taskId: Long): AutonomousAIResult {
        val task = repository.getTaskById(taskId)
        if (task == null || !task.isEnabled) {
            return AutonomousAIResult("Task not found or disabled")
        }

        val result = executeDirective(
            prompt = "Autonomous Scheduled Execution for '${task.title}': ${task.prompt}",
            source = AutonomousLog.SOURCE_SCHEDULE,
            speakOutput = task.actionType == ScheduledTask.ACTION_SPEAK_NOTIFY
        )

        val nextTime = when (task.repeatInterval) {
            ScheduledTask.REPEAT_HOURLY -> System.currentTimeMillis() + 3600_000L
            ScheduledTask.REPEAT_DAILY -> System.currentTimeMillis() + 86400_000L
            ScheduledTask.REPEAT_WEEKLY -> System.currentTimeMillis() + (7 * 86400_000L)
            else -> null
        }

        if (nextTime != null) {
            val updated = task.copy(
                scheduledTimeMillis = nextTime,
                lastRunAt = System.currentTimeMillis(),
                lastRunLog = result.text.take(150)
            )
            repository.updateTask(updated)
            scheduleExactAlarm(updated)
        } else {
            val updated = task.copy(
                isEnabled = false,
                lastRunAt = System.currentTimeMillis(),
                lastRunLog = result.text.take(150)
            )
            repository.updateTask(updated)
        }

        return result
    }

    fun scheduleExactAlarm(task: ScheduledTask) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
                putExtra(ScheduleAlarmReceiver.EXTRA_TASK_ID, task.id)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                task.id.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    task.scheduledTimeMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    task.scheduledTimeMillis,
                    pendingIntent
                )
            }
            Log.d(tag, "Alarm scheduled for task ${task.id} at ${task.scheduledTimeMillis}")
        } catch (e: Exception) {
            Log.e(tag, "Error setting alarm for task ${task.id}: ${e.message}")
        }
    }

    fun cancelScheduledAlarm(taskId: Long) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ScheduleAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                taskId.toInt(),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        } catch (e: Exception) {
            Log.e(tag, "Error cancelling alarm: ${e.message}")
        }
    }
}
