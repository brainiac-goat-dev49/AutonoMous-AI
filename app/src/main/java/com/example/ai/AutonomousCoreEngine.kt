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
import com.example.data.AutonomousStep
import com.example.data.ChatSession
import com.example.data.DetectedButtonAction
import com.example.data.HudChatMessage
import com.example.data.MemoryEntry
import com.example.data.PreferencesManager
import com.example.data.ScheduledTask
import com.example.data.TimelineBlock
import com.example.device.DeviceActionManager
import com.example.device.ScreenRecorderManager
import com.example.device.TextToSpeechManager
import com.example.receiver.ScheduleAlarmReceiver
import com.example.service.AutonomousAccessibilityService
import com.example.service.AutonomousOverlayService
import com.example.service.OverlayDisplayMode
import com.example.service.OverlayHudStateCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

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

    private val _maxStepCount = MutableStateFlow(40)
    val maxStepCount: StateFlow<Int> = _maxStepCount.asStateFlow()

    @Volatile
    private var cancelRequested = false

    fun cancelExecution() {
        cancelRequested = true
        _currentStatusMessage.value = "Stopping autonomous execution..."
    }

    private val _liveThinkingStream = MutableStateFlow("")
    val liveThinkingStream: StateFlow<String> = _liveThinkingStream.asStateFlow()

    private val _currentStatusMessage = MutableStateFlow("Autonomous AI Core Ready")
    val currentStatusMessage: StateFlow<String> = _currentStatusMessage.asStateFlow()

    private val _lastResult = MutableStateFlow<AutonomousAIResult?>(null)
    val lastResult: StateFlow<AutonomousAIResult?> = _lastResult.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<HudChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<HudChatMessage>> = _chatMessages.asStateFlow()

    private val _chatSessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val chatSessions: StateFlow<List<ChatSession>> = _chatSessions.asStateFlow()

    private val _currentSessionId = MutableStateFlow(preferencesManager.activeSessionId.ifBlank { "default" })
    val currentSessionId: StateFlow<String> = _currentSessionId.asStateFlow()

    private var sessionObserverJob: Job? = null

    init {
        engineScope.launch {
            repository.allSessions.collect { sessions ->
                _chatSessions.value = sessions
            }
        }
        observeSession(_currentSessionId.value)
    }

    private fun observeSession(sessionId: String) {
        sessionObserverJob?.cancel()
        sessionObserverJob = engineScope.launch {
            repository.messagesForSession(sessionId).collect { messages ->
                if (messages.isEmpty()) {
                    val initialGreeting = HudChatMessage(
                        sessionId = sessionId,
                        isUser = false,
                        text = "Hello! I am your autonomous AI companion. Give me any instruction—I can interact with your apps, type and tap on screen, remember facts in Memory Bank, or manage device settings.",
                        actionsExecuted = listOf("Autonomous Core Ready", "Memory Bank Linked")
                    )
                    repository.upsertSession(
                        ChatSession(
                            id = sessionId,
                            title = "New Chat",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    repository.insertChatMessage(initialGreeting)
                } else {
                    _chatMessages.value = messages
                }
            }
        }
    }

    fun startNewChat() {
        val newId = "chat_${UUID.randomUUID().toString().take(8)}"
        preferencesManager.activeSessionId = newId
        _currentSessionId.value = newId
        _chatMessages.value = emptyList()
        engineScope.launch {
            repository.upsertSession(
                ChatSession(
                    id = newId,
                    title = "New Chat",
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            observeSession(newId)
        }
    }

    fun selectSession(sessionId: String) {
        if (sessionId == _currentSessionId.value) return
        preferencesManager.activeSessionId = sessionId
        _currentSessionId.value = sessionId
        observeSession(sessionId)
    }

    fun deleteSession(sessionId: String) {
        engineScope.launch {
            repository.deleteSession(sessionId)
            if (sessionId == _currentSessionId.value) {
                val remaining = _chatSessions.value.firstOrNull { it.id != sessionId }
                if (remaining != null) {
                    selectSession(remaining.id)
                } else {
                    startNewChat()
                }
            }
        }
    }

    fun clearAllSessions() {
        engineScope.launch {
            repository.clearAllSessions()
            startNewChat()
        }
    }

    fun clearChatHistory() {
        val sessionId = _currentSessionId.value
        engineScope.launch {
            repository.deleteMessagesForSession(sessionId)
            repository.upsertSession(
                ChatSession(
                    id = sessionId,
                    title = "New Chat",
                    updatedAt = System.currentTimeMillis()
                )
            )
            val resetGreeting = HudChatMessage(
                sessionId = sessionId,
                isUser = false,
                text = "Chat cleared. I'm ready for your next instruction."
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
        val withSession = if (msg.sessionId.isBlank()) msg.copy(sessionId = _currentSessionId.value) else msg
        engineScope.launch {
            repository.insertChatMessage(withSession)
        }
    }

    fun retryMessage(errorMsg: HudChatMessage) {
        val promptToRetry = errorMsg.retryPrompt?.takeIf { it.isNotBlank() } ?: run {
            val msgs = _chatMessages.value
            val idx = msgs.indexOfFirst { it.id == errorMsg.id }
            if (idx > 0) msgs.subList(0, idx).lastOrNull { it.isUser }?.text else null
        } ?: return

        engineScope.launch {
            repository.deleteChatMessageById(errorMsg.id)
            executeDirective(
                prompt = promptToRetry,
                source = AutonomousLog.SOURCE_DIRECT,
                speakOutput = true
            )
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
            sessionId = _currentSessionId.value,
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
        bitmap: Bitmap? = null,
        attachmentBytes: ByteArray? = null,
        attachmentMimeType: String? = null
    ): AutonomousAIResult {
        val activeSessionId = _currentSessionId.value
        val existingUserMessages = _chatMessages.value.any { it.isUser && it.sessionId == activeSessionId }
        val userMsg = HudChatMessage(
            sessionId = activeSessionId,
            isUser = true,
            text = prompt,
            timestamp = System.currentTimeMillis()
        )
        repository.insertChatMessage(userMsg)
        // Auto-title session on the first user message
        val existingSession = _chatSessions.value.firstOrNull { it.id == activeSessionId }
        val sessionTitle = if (!existingUserMessages || existingSession == null || existingSession.title == "New Chat") {
            prompt.trim().replace("\n", " ").take(42).ifBlank { "New Chat" }
        } else {
            existingSession.title
        }
        repository.upsertSession(
            ChatSession(
                id = activeSessionId,
                title = sessionTitle,
                createdAt = existingSession?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

        cancelRequested = false
        _isExecuting.value = true
        _isAutonomousLoopRunning.value = true
        _currentStatusMessage.value = "Reading device context..."

        // Ensure HUD window drops focus so underlying apps retain keyboard and input focus
        AutonomousOverlayService.getInstance()?.setOverlayFocusable(false)

        val liveMessageId = UUID.randomUUID().toString()
        val liveSteps = mutableListOf<AutonomousStep>()
        val liveBlocks = mutableListOf<TimelineBlock>()
        val executedActionsLog = mutableListOf<String>()
        val accumulatedThoughts = mutableListOf<String>()
        val commentaryLines = mutableListOf<String>()
        var finalAiResult: AutonomousAIResult? = null
        var currentBitmap = bitmap
        var lastDetectedButtons = emptyList<DetectedButtonAction>()

        // Clear previous mini-card dismissal since a fresh AI reply is starting
        OverlayHudStateCoordinator.resetMiniCardDismissal()

        suspend fun publishLiveMessage(
            text: String,
            isStreaming: Boolean = true,
            isError: Boolean = false,
            followUpOptions: List<String> = emptyList(),
            detectedButtons: List<DetectedButtonAction> = emptyList(),
            isAwaitingConfirmation: Boolean = false,
            searchSources: List<String> = emptyList(),
            thought: String? = null,
            retryPrompt: String? = null
        ) {
            val compactSoFar = executedActionsLog.map { raw ->
                val singleLine = raw.replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim()
                if (singleLine.length > 56) singleLine.take(53) + "..." else singleLine
            }
            val msg = HudChatMessage(
                id = liveMessageId,
                sessionId = activeSessionId,
                isUser = false,
                text = text,
                timestamp = System.currentTimeMillis(),
                actionsExecuted = compactSoFar,
                searchSources = searchSources,
                thought = thought,
                detectedButtons = detectedButtons,
                isAwaitingConfirmation = isAwaitingConfirmation,
                isError = isError,
                retryPrompt = retryPrompt,
                steps = liveSteps.toList(),
                followUpOptions = followUpOptions,
                isStreaming = isStreaming,
                timelineBlocks = liveBlocks.toList()
            )
            // Update StateFlow immediately for instant UI feedback and persist in SQLite
            val currentList = _chatMessages.value
            val idx = currentList.indexOfFirst { it.id == liveMessageId }
            _chatMessages.value = if (idx >= 0) {
                currentList.toMutableList().also { it[idx] = msg }
            } else {
                currentList + msg
            }
            repository.insertChatMessage(msg)
        }

        fun upsertStep(step: AutonomousStep) {
            val idx = liveSteps.indexOfFirst { it.id == step.id }
            if (idx >= 0) {
                liveSteps[idx] = step
            } else {
                liveSteps.add(step)
            }
            val bIdx = liveBlocks.indexOfFirst { it.kind == TimelineBlock.KIND_STEP && it.step?.id == step.id }
            if (bIdx >= 0) {
                liveBlocks[bIdx] = liveBlocks[bIdx].copy(step = step)
            } else {
                liveBlocks.add(TimelineBlock(id = "step_${step.id}", kind = TimelineBlock.KIND_STEP, step = step))
            }
        }

        fun appendCommentaryBlock(text: String, isSummary: Boolean = false) {
            val trimmed = text.trim()
            if (trimmed.isBlank() || isGenericFillerText(trimmed)) return
            val targetKind = if (isSummary) TimelineBlock.KIND_SUMMARY else TimelineBlock.KIND_TEXT
            val lastTextBlock = liveBlocks.lastOrNull { it.kind == TimelineBlock.KIND_TEXT || it.kind == TimelineBlock.KIND_SUMMARY }
            if (lastTextBlock?.text == trimmed && lastTextBlock.kind == targetKind) return
            liveBlocks.add(
                TimelineBlock(
                    kind = targetKind,
                    text = trimmed
                )
            )
        }

        // Immediately insert the live streaming assistant card (no generic "Formulating plan" filler)
        publishLiveMessage(text = "", isStreaming = true)

        val maxSafetyIterations = 40
        var iteration = 0

        while (iteration < maxSafetyIterations && !cancelRequested) {
            iteration++
            _currentStepNumber.value = iteration

            val observeStep = AutonomousStep(
                phase = AutonomousStep.PHASE_OBSERVE,
                title = if (iteration == 1) "Checking active screen (keep device idle)" else "Observing updated screen (step $iteration)",
                status = AutonomousStep.STATUS_RUNNING
            )
            upsertStep(observeStep)
            _currentStatusMessage.value = observeStep.title
            publishLiveMessage(
                text = commentaryLines.joinToString("\n\n"),
                isStreaming = true
            )

            val overlaySvc = AutonomousOverlayService.getInstance()
            val shouldHideForCapture = overlaySvc != null &&
                OverlayHudStateCoordinator.displayMode.value == OverlayDisplayMode.EXPANDED_HUD

            var a11ySummary = "Accessibility Service: Disabled"
            var detectedButtons = emptyList<DetectedButtonAction>()

            try {
                if (shouldHideForCapture) {
                    OverlayHudStateCoordinator.setTemporarilyHiddenForPerception(true)
                    overlaySvc?.setPerceptionHidden(true)
                    delay(110)
                }

                // Silent screenshot capture for visual perception (with HUD hidden!)
                if (currentBitmap == null && deviceActionManager.isAccessibilityEnabled()) {
                    currentBitmap = AutonomousAccessibilityService.getInstance()?.captureScreenBitmap()
                }

                if (deviceActionManager.isAccessibilityEnabled()) {
                    val a11y = AutonomousAccessibilityService.getInstance()
                    a11ySummary = a11y?.getScreenSummary() ?: "Active Screen: Unknown"
                    detectedButtons = a11y?.getInteractiveScreenButtons() ?: emptyList()
                }
            } finally {
                if (shouldHideForCapture) {
                    overlaySvc?.setPerceptionHidden(false)
                    OverlayHudStateCoordinator.setTemporarilyHiddenForPerception(false)
                }
            }

            val telemetry = deviceActionManager.getTelemetry()
            if (detectedButtons.isNotEmpty()) {
                lastDetectedButtons = detectedButtons
            }

            val activePkgShort = AutonomousAccessibilityService.currentActivePackage.value
                .substringAfterLast('.')
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "Device" }
            val netLabel = if (telemetry.isNetworkConnected) telemetry.networkType else "Offline"
            upsertStep(
                observeStep.copy(
                    title = if (telemetry.isNetworkConnected) {
                        "Observed $activePkgShort • ${telemetry.batteryPercent}% • $netLabel"
                    } else {
                        "Offline mode • ${telemetry.batteryPercent}% battery"
                    },
                    detail = buildString {
                        append("Screen: $activePkgShort\n")
                        append("Network: $netLabel\n")
                        append("Call State: ${deviceActionManager.getCurrentCallModeName()}\n")
                        append("Battery: ${telemetry.batteryPercent}% | Volume: ${deviceActionManager.getVolume()}%")
                    },
                    status = AutonomousStep.STATUS_DONE
                )
            )
            publishLiveMessage(
                text = commentaryLines.joinToString("\n\n"),
                isStreaming = true
            )

            val buttonsContext = if (detectedButtons.isNotEmpty()) {
                "Interactive Screen Buttons Detected: ${detectedButtons.map { "[${it.label}]" }.joinToString(", ")}"
            } else {
                "No modal buttons detected"
            }

            val enabledMemories = try {
                repository.getEnabledMemories()
            } catch (_: Exception) {
                emptyList()
            }
            val memoryContext = if (enabledMemories.isNotEmpty()) {
                enabledMemories.joinToString("\n") { "- [${it.category}] ${it.content}" }
            } else {
                "None saved yet. Use SAVE_MEMORY whenever the user shares lasting personal preferences, contacts, or routines."
            }

            val deviceContext = """
                Iteration: $iteration / $maxSafetyIterations
                Time: ${telemetry.formattedTime}
                Call State: ${deviceActionManager.getCurrentCallModeName()}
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
                Contacts Permission: ${deviceActionManager.contactsHelper.hasContactsPermission()}
                Direct Call Permission: ${deviceActionManager.contactsHelper.hasCallPhonePermission()}
                USER MEMORY BANK (Persistent Facts — always respect without re-asking):
                $memoryContext
                $buttonsContext
                Active Screen Content:
                $a11ySummary
            """.trimIndent()

            val stepPrompt = if (iteration == 1) {
                prompt
            } else {
                val history = if (executedActionsLog.isEmpty()) "None yet" else executedActionsLog.takeLast(18).mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("\n")
                val lastPlan = accumulatedThoughts.lastOrNull()?.take(300) ?: ""
                """
                ORIGINAL USER GOAL: $prompt
                CURRENT ITERATION: $iteration / $maxSafetyIterations
                LAST PLAN/THOUGHT: $lastPlan
                COMPLETED ACTIONS SO FAR:
                $history
                Inspect the UPDATED screen & call state above and execute ONLY the next pending step(s). Keep isGoalCompleted=false until ALL parts of the original goal are actually done. If you need user approval or clarification, use ASK_USER.
                """.trimIndent()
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
                isNetworkAvailable = telemetry.isNetworkConnected,
                attachmentBytes = if (iteration == 1) attachmentBytes else null,
                attachmentMimeType = if (iteration == 1) attachmentMimeType else null
            )
            finalAiResult = aiResult

            if (aiResult.thought.isNotBlank()) {
                _liveThinkingStream.value = aiResult.thought
                accumulatedThoughts.add(aiResult.thought)
            }

            val stepPhase = when {
                aiResult.isOffline -> AutonomousStep.PHASE_OFFLINE
                aiResult.needsUserInput -> AutonomousStep.PHASE_ASK
                aiResult.isError -> AutonomousStep.PHASE_THINK
                else -> AutonomousStep.PHASE_THINK
            }
            val aiTitle = aiResult.stepTitle.ifBlank {
                aiResult.thought.substringBefore(".").trim().take(54).ifBlank { "AI response ready" }
            }
            upsertStep(
                AutonomousStep(
                    phase = stepPhase,
                    title = aiTitle,
                    detail = aiResult.thought,
                    status = if (aiResult.isError) AutonomousStep.STATUS_FAILED else AutonomousStep.STATUS_DONE
                )
            )

            // Stream the AI's own progress text chronologically inside timelineBlocks!
            val cleanedStepText = aiResult.text.trim()
            val isTerminalStep = !aiResult.isError &&
                (aiResult.needsUserInput || aiResult.isGoalCompleted || aiResult.actionsToExecute.isEmpty())
            val isSummaryTurn = isTerminalStep && (executedActionsLog.isNotEmpty() || iteration > 1)
            if (cleanedStepText.isNotBlank() &&
                !isGenericFillerText(cleanedStepText) &&
                cleanedStepText != commentaryLines.lastOrNull()
            ) {
                commentaryLines.add(cleanedStepText)
                appendCommentaryBlock(cleanedStepText, isSummary = isSummaryTurn)
            }
            _currentStatusMessage.value = if (!isTerminalStep && aiResult.actionsToExecute.isNotEmpty()) {
                "$aiTitle • Keep screen idle while running"
            } else {
                aiTitle
            }
            publishLiveMessage(
                text = commentaryLines.joinToString("\n\n"),
                isStreaming = !aiResult.isGoalCompleted && aiResult.actionsToExecute.isNotEmpty(),
                isError = aiResult.isError,
                followUpOptions = aiResult.followUpOptions,
                searchSources = aiResult.searchSources,
                thought = accumulatedThoughts.joinToString("\n\n").ifBlank { null },
                retryPrompt = if (aiResult.isError) prompt else null
            )

            // In Manual confirmation mode, pause loop if modal popup detected so user can confirm
            if (preferencesManager.isConfirmationManual && detectedButtons.any { it.isModalAction } && iteration > 1) {
                upsertStep(
                    AutonomousStep(
                        phase = AutonomousStep.PHASE_ASK,
                        title = "Awaiting your confirmation on screen dialog",
                        detail = "Detected buttons: ${detectedButtons.joinToString { it.label }}",
                        status = AutonomousStep.STATUS_WAITING
                    )
                )
                _currentStatusMessage.value = "Awaiting your confirmation on modal dialog..."
                break
            }

            // Execute Actions with live per-action step accordions!
            if (preferencesManager.isAutoActionsEnabled && aiResult.actionsToExecute.isNotEmpty()) {
                for (action in aiResult.actionsToExecute) {
                    if (cancelRequested) break
                    val actType = action.type.uppercase().trim()
                    if (actType == "ASK_USER") {
                        val q = (action.params["question"] as? String)?.trim().orEmpty()
                        upsertStep(
                            AutonomousStep(
                                phase = AutonomousStep.PHASE_ASK,
                                title = "Paused — waiting for your reply",
                                detail = q,
                                status = AutonomousStep.STATUS_WAITING
                            )
                        )
                        publishLiveMessage(
                            text = commentaryLines.joinToString("\n\n"),
                            isStreaming = false,
                            followUpOptions = aiResult.followUpOptions,
                            thought = accumulatedThoughts.joinToString("\n\n").ifBlank { null }
                        )
                        break
                    }
                    if (actType == "OBSERVE_SCREEN") {
                        val obs = AutonomousStep(
                            phase = AutonomousStep.PHASE_OBSERVE,
                            title = "Capturing fresh screen snapshot",
                            status = AutonomousStep.STATUS_RUNNING
                        )
                        upsertStep(obs)
                        publishLiveMessage(text = commentaryLines.joinToString("\n\n"), isStreaming = true)
                        currentBitmap = AutonomousAccessibilityService.getInstance()?.captureScreenBitmap()
                        upsertStep(obs.copy(title = "Fresh screen captured", status = AutonomousStep.STATUS_DONE))
                        executedActionsLog.add("Observed screen")
                        publishLiveMessage(text = commentaryLines.joinToString("\n\n"), isStreaming = true)
                        continue
                    }

                    val isWaitAction = actType in setOf("WAIT", "DELAY", "SLEEP", "WAIT_FOR_CALL_END", "WAIT_CALL_END", "WAIT_FOR_APP", "WAIT_FOR_TEXT")
                    val actionStartCount = executedActionsLog.size
                    val liveActionStep = AutonomousStep(
                        phase = if (isWaitAction) AutonomousStep.PHASE_WAIT else if (aiResult.isOffline) AutonomousStep.PHASE_OFFLINE else AutonomousStep.PHASE_ACT,
                        title = actionTypeLabel(actType, action.params),
                        status = if (isWaitAction) AutonomousStep.STATUS_WAITING else AutonomousStep.STATUS_RUNNING
                    )
                    upsertStep(liveActionStep)
                    _currentStatusMessage.value = liveActionStep.title
                    publishLiveMessage(
                        text = commentaryLines.joinToString("\n\n"),
                        isStreaming = true,
                        thought = accumulatedThoughts.joinToString("\n\n").ifBlank { null }
                    )
                    when (actType) {
                        "WAIT", "DELAY", "SLEEP" -> {
                            val seconds = ((action.params["seconds"] as? Number)?.toInt() ?: 2).coerceIn(1, 120)
                            for (s in seconds downTo 1) {
                                if (cancelRequested) break
                                _currentStatusMessage.value = "Waiting ${s}s before next step..."
                                delay(1000)
                            }
                            executedActionsLog.add("Waited ${seconds}s")
                        }
                        "WAIT_FOR_CALL_END", "WAIT_CALL_END" -> {
                            val timeoutMin = ((action.params["timeoutMinutes"] as? Number)?.toInt() ?: 30).coerceIn(1, 120)
                            val deadlineMs = System.currentTimeMillis() + timeoutMin * 60_000L
                            var sawCallActive = deviceActionManager.isInPhoneCall()
                            // Allow up to 18s for outgoing call to transition to ringing/connected
                            val connectDeadlineMs = System.currentTimeMillis() + 18_000L
                            _currentStatusMessage.value = if (sawCallActive) {
                                "Waiting for your call to end..."
                            } else {
                                "Waiting for call to connect..."
                            }
                            while (!cancelRequested && System.currentTimeMillis() < deadlineMs) {
                                val inCall = deviceActionManager.isInPhoneCall()
                                if (inCall) {
                                    sawCallActive = true
                                    _currentStatusMessage.value = "On call — waiting until you hang up to continue..."
                                } else if (sawCallActive) {
                                    // Call transitioned from active -> idle! Brief settle then resume.
                                    delay(1200)
                                    break
                                } else if (System.currentTimeMillis() > connectDeadlineMs) {
                                    // Call never started (e.g. user didn't tap Call in dialer)
                                    break
                                }
                                delay(1000)
                            }
                            executedActionsLog.add(
                                when {
                                    cancelRequested -> "Cancelled while waiting for call"
                                    sawCallActive -> "Call ended — resumed autonomous workflow"
                                    else -> "No active call detected — proceeding"
                                }
                            )
                        }
                        "WAIT_FOR_APP" -> {
                            val targetApp = (action.params["appName"] as? String
                                ?: action.params["packageName"] as? String ?: "").trim().lowercase()
                            val timeoutSec = ((action.params["timeoutSeconds"] as? Number)?.toInt() ?: 12).coerceIn(2, 60)
                            val deadlineMs = System.currentTimeMillis() + timeoutSec * 1000L
                            var matched = false
                            _currentStatusMessage.value = "Waiting for $targetApp to open..."
                            while (!cancelRequested && System.currentTimeMillis() < deadlineMs && targetApp.isNotBlank()) {
                                val pkg = AutonomousAccessibilityService.currentActivePackage.value.lowercase()
                                if (pkg.contains(targetApp) || (targetApp.contains("facebook") && pkg.contains("katana"))) {
                                    matched = true
                                    delay(700)
                                    break
                                }
                                delay(500)
                            }
                            executedActionsLog.add(if (matched) "App '$targetApp' ready" else "Waited for '$targetApp'")
                        }
                        "WAIT_FOR_TEXT" -> {
                            val targetText = (action.params["text"] as? String ?: "").trim()
                            val timeoutSec = ((action.params["timeoutSeconds"] as? Number)?.toInt() ?: 10).coerceIn(2, 45)
                            val deadlineMs = System.currentTimeMillis() + timeoutSec * 1000L
                            var found = false
                            _currentStatusMessage.value = "Waiting for \"$targetText\" on screen..."
                            while (!cancelRequested && System.currentTimeMillis() < deadlineMs && targetText.isNotBlank()) {
                                if (AutonomousAccessibilityService.getInstance()?.hasTextOnScreen(targetText) == true) {
                                    found = true
                                    break
                                }
                                delay(600)
                            }
                            executedActionsLog.add(if (found) "Detected \"$targetText\" on screen" else "Timed out waiting for \"$targetText\"")
                        }
                        "SEND_WHATSAPP", "WHATSAPP_MESSAGE", "WHATSAPP" -> {
                            val contact = action.params["contact"] as? String
                                ?: action.params["phone"] as? String
                                ?: action.params["to"] as? String ?: ""
                            val message = action.params["message"] as? String
                                ?: action.params["text"] as? String ?: ""
                            val res = deviceActionManager.openWhatsAppMessage(contact, message)
                            executedActionsLog.add(res)
                            delay(900)
                        }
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
                            val q = (action.params["query"] as? String ?: "").trim()
                            if (q.isNotBlank() && !q.contains("\n") && q.length <= 120) {
                                deviceActionManager.performWebSearch(q)
                                executedActionsLog.add("Google Search: ${q.take(40)}")
                                delay(600)
                            }
                        }
                        "OPEN_URL", "BROWSER", "URL" -> {
                            val url = action.params["url"] as? String ?: action.params["query"] as? String ?: "https://www.google.com"
                            deviceActionManager.openUrl(url)
                            executedActionsLog.add("Opened ${url.take(42)}")
                            delay(600)
                        }
                        "YOUTUBE_SEARCH", "PLAY_YOUTUBE", "YOUTUBE" -> {
                            val q = (action.params["query"] as? String ?: "").trim()
                            if (q.isNotBlank() && !q.contains("\n") && q.length <= 120) {
                                deviceActionManager.searchYouTube(q)
                                executedActionsLog.add("YouTube: ${q.take(40)}")
                                delay(600)
                            }
                        }
                        "MAPS_SEARCH", "SEARCH_MAPS", "MAPS", "DIRECTIONS" -> {
                            val q = (action.params["query"] as? String ?: "").trim()
                            if (q.isNotBlank() && !q.contains("\n") && q.length <= 120) {
                                deviceActionManager.searchMaps(q)
                                executedActionsLog.add("Maps: ${q.take(40)}")
                                delay(600)
                            }
                        }
                        "PLAY_STORE_SEARCH", "SEARCH_PLAY_STORE", "PLAYSTORE" -> {
                            val q = (action.params["query"] as? String ?: "").trim()
                            if (q.isNotBlank() && !q.contains("\n") && q.length <= 100) {
                                deviceActionManager.searchPlayStore(q)
                                executedActionsLog.add("Play Store: ${q.take(40)}")
                                delay(600)
                            }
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
                            val append = action.params["append"] as? Boolean ?: false
                            val res = deviceActionManager.typeAndSubmitScreenInput(target, text, append)
                            executedActionsLog.add(res)
                            delay(280)
                        }
                        "FOCUS_INPUT", "ACTIVATE_INPUT", "CLICK_INPUT" -> {
                            val target = action.params["target"] as? String
                            val res = deviceActionManager.focusScreenInput(target)
                            executedActionsLog.add(res)
                            delay(180)
                        }
                        "SUBMIT_INPUT", "PRESS_ENTER", "PRESS_SEND", "PRESS_SEARCH", "SUBMIT" -> {
                            val res = deviceActionManager.submitOrSendScreenInput()
                            executedActionsLog.add(res)
                            delay(280)
                        }
                        "ACCESSIBILITY_TYPE", "ACCESSIBILITY_APPEND", "TYPE", "INPUT_TEXT", "WRITE_TEXT" -> {
                            val target = action.params["target"] as? String
                            val text = action.params["text"] as? String ?: ""
                            val append = (action.params["append"] as? Boolean)
                                ?: (actType == "ACCESSIBILITY_APPEND")
                            val res = deviceActionManager.typeIntoScreenInput(target, text, append)
                            executedActionsLog.add(res)
                            delay(220)
                        }
                        "ACCESSIBILITY_CLICK", "CLICK", "TAP" -> {
                            val target = action.params["target"] as? String ?: ""
                            val cx = (action.params["x"] as? Number)?.toFloat()
                            val cy = (action.params["y"] as? Number)?.toFloat()
                            val a11y = AutonomousAccessibilityService.getInstance()
                            var outcome = if (target.isNotBlank()) {
                                deviceActionManager.clickScreenButton(target)
                            } else {
                                "No target"
                            }
                            if (outcome.startsWith("Could not find", ignoreCase = true) && cx != null && cy != null && a11y != null) {
                                a11y.clickCoordinates(cx, cy)
                                outcome = "Tapped \"$target\" at (${cx.toInt()}, ${cy.toInt()})"
                            }
                            executedActionsLog.add(outcome)
                            delay(280)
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
                            val res = deviceActionManager.callOrDialContact(q)
                            executedActionsLog.add(res)
                            delay(1200)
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
                        "SET_ALARM", "ALARM" -> {
                            val hour = (action.params["hour"] as? Number)?.toInt()
                            val minute = (action.params["minute"] as? Number)?.toInt() ?: 0
                            val label = action.params["label"] as? String ?: "Alarm"
                            if (hour != null) {
                                val res = deviceActionManager.setClockAlarm(hour, minute, label)
                                executedActionsLog.add(res)
                            } else {
                                val minutes = (action.params["minutes"] as? Number)?.toInt() ?: 5
                                val res = deviceActionManager.setAlarmOrTimer(minutes, label)
                                executedActionsLog.add(res)
                            }
                            delay(800)
                        }
                        "SET_TIMER", "TIMER" -> {
                            val sec = (action.params["seconds"] as? Number)?.toInt() ?: 0
                            val min = (action.params["minutes"] as? Number)?.toInt() ?: 0
                            val label = action.params["label"] as? String ?: "Autonomous Task"
                            val totalSec = when {
                                sec > 0 && min > 0 -> min * 60 + sec
                                sec > 0 -> sec
                                min > 0 -> min * 60
                                else -> 300
                            }
                            val res = deviceActionManager.setTimerDurationSeconds(totalSec, label)
                            executedActionsLog.add(res)
                            delay(350)
                        }
                        "NOTE", "TAKE_NOTE", "COPY_NOTE" -> {
                            val note = action.params["content"] as? String ?: ""
                            if (note.isNotBlank()) {
                                deviceActionManager.copyToClipboard(note, "Autonomous Note")
                                executedActionsLog.add("Saved note to clipboard")
                            }
                        }
                        "SAVE_MEMORY", "REMEMBER", "ADD_MEMORY" -> {
                            val content = (action.params["content"] as? String
                                ?: action.params["fact"] as? String
                                ?: action.params["memory"] as? String ?: "").trim()
                            val category = (action.params["category"] as? String ?: "Personal").trim()
                                .ifBlank { "Personal" }
                            if (content.isNotBlank()) {
                                repository.insertMemory(
                                    MemoryEntry(
                                        category = category,
                                        content = content,
                                        isEnabled = true
                                    )
                                )
                                executedActionsLog.add("Saved to Memory ($category): ${content.take(40)}")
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
                    }
                    val actionOutcome = if (executedActionsLog.size > actionStartCount) {
                        executedActionsLog.last()
                    } else {
                        "Completed"
                    }
                    upsertStep(
                        liveActionStep.copy(
                            title = actionOutcome.replace(Regex("[\\r\\n]+"), " ").trim().take(54),
                            detail = if (actionOutcome.length > 54) actionOutcome else "",
                            status = if (cancelRequested) AutonomousStep.STATUS_FAILED else AutonomousStep.STATUS_DONE
                        )
                    )
                    publishLiveMessage(
                        text = commentaryLines.joinToString("\n\n"),
                        isStreaming = true,
                        thought = accumulatedThoughts.joinToString("\n\n").ifBlank { null }
                    )
                }
            }

            // Invalidate single-turn bitmap for next step iteration
            currentBitmap = null

            // Free will check: stop if cancelled, asked user, or if the AI completed its goal / needs no more actions
            if (cancelRequested) {
                Log.i(tag, "Autonomous execution cancelled by user at iteration $iteration")
                break
            }
            if (aiResult.needsUserInput || aiResult.isGoalCompleted || aiResult.actionsToExecute.isEmpty()) {
                Log.i(tag, "Autonomous goal finished/paused at iteration $iteration (needsUserInput=${aiResult.needsUserInput})")
                break
            }

            // Allow newly opened apps / transitions to settle before capturing next screen state
            delay(320)
        }

        val result = if (cancelRequested) {
            val cancelMsg = "Stopped autonomous execution after ${executedActionsLog.size} completed action(s)."
            appendCommentaryBlock(cancelMsg, isSummary = true)
            AutonomousAIResult(
                text = cancelMsg,
                thought = "Cancelled by user.",
                isGoalCompleted = true
            )
        } else {
            val base = finalAiResult ?: AutonomousAIResult("")
            val meaningfulBaseText = base.text.trim().takeUnless { isGenericFillerText(it) }.orEmpty()
            val accumulatedText = commentaryLines
                .filterNot { isGenericFillerText(it) }
                .joinToString("\n\n")
                .trim()
            val combinedText = when {
                accumulatedText.isNotBlank() -> accumulatedText
                meaningfulBaseText.isNotBlank() -> meaningfulBaseText
                executedActionsLog.isNotEmpty() -> {
                    val distinctActions = executedActionsLog.distinct().take(6)
                    if (distinctActions.size == 1) {
                        distinctActions.first().let { if (it.endsWith(".")) it else "$it." }
                    } else {
                        "Completed ${distinctActions.size} steps: ${distinctActions.joinToString("; ")}."
                    }
                }
                accumulatedThoughts.isNotEmpty() -> accumulatedThoughts.last().trim()
                else -> "Ready — no screen changes were needed."
            }
            if (liveBlocks.none { it.kind == TimelineBlock.KIND_TEXT || it.kind == TimelineBlock.KIND_SUMMARY }) {
                appendCommentaryBlock(combinedText, isSummary = executedActionsLog.isNotEmpty())
            }
            base.copy(text = combinedText)
        }

        val compactActionsLog = executedActionsLog.map { raw ->
            val singleLine = raw.replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim()
            if (singleLine.length > 56) singleLine.take(53) + "..." else singleLine
        }

        // Save execution log into Room Database
        val logEntry = AutonomousLog(
            source = source,
            prompt = prompt,
            aiResponse = result.text,
            actionsExecuted = compactActionsLog.joinToString(" • "),
            status = if (result.isError) AutonomousLog.STATUS_FAILED else AutonomousLog.STATUS_SUCCESS
        )
        repository.insertLog(logEntry)

        // Text To Speech & Voice Alerts (strip markdown formatting so voice sounds natural)
        if (speakOutput && preferencesManager.isTtsEnabled) {
            val modalButtons = lastDetectedButtons.filter { it.isModalAction }
            val rawSpoken = if (modalButtons.isNotEmpty() && !result.isGoalCompleted && result.needsUserInput) {
                "${result.text}. Detected options on screen: ${modalButtons.take(3).joinToString(" or ") { it.label }}."
            } else {
                result.text
            }
            val spokenMessage = rawSpoken
                .replace(Regex("```[\\s\\S]*?```"), " code block ")
                .replace(Regex("[#*_`~]+"), "")
                .replace(Regex("\\$\\$?"), "")
                .replace(Regex("\\s+"), " ")
                .trim()

            ttsManager.speak(
                text = spokenMessage,
                pitch = preferencesManager.ttsPitch,
                rate = preferencesManager.ttsSpeed
            )
        }

        _lastResult.value = result

        // Action buttons appear ONLY when the AI actually needs the user's on-screen follow-up!
        val relevantButtons = if (
            (result.needsUserInput || (preferencesManager.isConfirmationManual && !result.isGoalCompleted)) &&
            lastDetectedButtons.any { it.isModalAction }
        ) {
            lastDetectedButtons
        } else {
            emptyList()
        }

        // Finalize the SAME live streaming chat message in place with all step accordions preserved
        publishLiveMessage(
            text = result.text,
            isStreaming = false,
            isError = result.isError,
            followUpOptions = result.followUpOptions,
            detectedButtons = relevantButtons,
            isAwaitingConfirmation = relevantButtons.isNotEmpty() || result.needsUserInput,
            searchSources = result.searchSources,
            thought = accumulatedThoughts.joinToString("\n\n").ifBlank { result.thought.ifBlank { null } },
            retryPrompt = if (result.isError) prompt else null
        )
        repository.upsertSession(
            ChatSession(
                id = activeSessionId,
                title = sessionTitle,
                createdAt = existingSession?.createdAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

        _currentStatusMessage.value = if (executedActionsLog.isNotEmpty()) {
            "Completed • ${executedActionsLog.size} action(s) performed"
        } else {
            "Ready for your next instruction"
        }
        _isExecuting.value = false
        _isAutonomousLoopRunning.value = false

        return result
    }

    private fun actionTypeLabel(actType: String, params: Map<String, Any>): String = when (actType) {
        "WAIT", "DELAY", "SLEEP" -> "Waiting ${(params["seconds"] as? Number)?.toInt() ?: 2}s..."
        "WAIT_FOR_CALL_END", "WAIT_CALL_END" -> "Waiting for call to end..."
        "WAIT_FOR_APP" -> "Waiting for ${params["appName"] ?: "app"}..."
        "WAIT_FOR_TEXT" -> "Waiting for \"${params["text"] ?: "text"}\"..."
        "APP_LAUNCH", "OPEN_APP", "LAUNCH_APP", "START_APP" -> "Opening ${params["appName"] ?: "app"}..."
        "CALL_CONTACT", "CALL", "DIAL", "PHONE_CALL" -> "Calling ${params["query"] ?: "contact"}..."
        "SEND_WHATSAPP", "WHATSAPP_MESSAGE", "WHATSAPP" -> "Opening WhatsApp for ${params["contact"] ?: "contact"}..."
        "SEND_SMS", "SMS", "TEXT_MESSAGE" -> "Preparing SMS..."
        "FLASHLIGHT", "TORCH", "TOGGLE_FLASHLIGHT" -> if (params["state"] as? Boolean != false) "Turning flashlight on..." else "Turning flashlight off..."
        "VOLUME", "SET_VOLUME", "ADJUST_VOLUME" -> "Setting volume to ${(params["percentage"] as? Number)?.toInt() ?: 70}%..."
        "SET_ALARM", "ALARM" -> "Setting alarm..."
        "SET_TIMER", "TIMER" -> "Setting timer..."
        "LOCK_SCREEN", "LOCK" -> "Locking screen..."
        "TAKE_SCREENSHOT", "SCREENSHOT" -> "Taking screenshot..."
        "BTS_DIAGNOSTIC", "DIAGNOSTIC", "BATTERY_STATUS", "SYSTEM_STATUS" -> "Running device diagnostic..."
        "ACCESSIBILITY_CLICK", "CLICK", "TAP" -> "Tapping \"${params["target"] ?: "control"}\"..."
        "ACCESSIBILITY_TYPE", "TYPE", "INPUT_TEXT", "WRITE_TEXT" -> "Typing text..."
        "TYPE_AND_SUBMIT", "TYPE_SUBMIT", "WRITE_AND_SEND", "SEARCH_IN_APP" -> "Typing & submitting..."
        "ACCESSIBILITY_SCROLL", "SCROLL", "SWIPE" -> "Scrolling ${params["direction"] ?: "down"}..."
        else -> actType.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } + "..."
    }

    private fun isGenericFillerText(text: String): Boolean {
        val norm = text.trim().lowercase().trimEnd('.', '!')
        return norm.isBlank() || norm in setOf(
            "done",
            "working on it",
            "working on it...",
            "directive completed",
            "directive executed successfully",
            "task completed",
            "completed",
            "ok"
        )
    }

    private fun computeNextRunTime(baseTimeMillis: Long, repeatInterval: String, now: Long = System.currentTimeMillis()): Long? {
        val stepMillis = when (repeatInterval) {
            ScheduledTask.REPEAT_HOURLY -> 3600_000L
            ScheduledTask.REPEAT_DAILY -> 86400_000L
            ScheduledTask.REPEAT_WEEKLY -> 7 * 86400_000L
            else -> return null
        }
        var next = baseTimeMillis + stepMillis
        while (next <= now + 5_000L) {
            next += stepMillis
        }
        return next
    }

    suspend fun rescheduleAllEnabledTasks() {
        val enabledTasks = repository.enabledTasks.first()
        val now = System.currentTimeMillis()
        for (task in enabledTasks) {
            if (task.scheduledTimeMillis > now) {
                scheduleExactAlarm(task)
            } else {
                val nextSlot = computeNextRunTime(task.scheduledTimeMillis, task.repeatInterval, now)
                if (nextSlot != null) {
                    val updated = task.copy(scheduledTimeMillis = nextSlot)
                    repository.updateTask(updated)
                    scheduleExactAlarm(updated)
                }
            }
        }
    }

    suspend fun runScheduledTask(taskId: Long): AutonomousAIResult {
        val task = repository.getTaskById(taskId)
        if (task == null || !task.isEnabled) {
            return AutonomousAIResult("Task not found or disabled")
        }

        val isOnline = deviceActionManager.getTelemetry().isNetworkConnected
        val result = if (!isOnline || task.actionType == ScheduledTask.ACTION_DEVICE_ACTION && geminiService.parseLocalFallbackActions(task.prompt).isNotEmpty()) {
            // Execute directly (works offline and online, zero latency for scheduled device actions)
            executeDirective(
                prompt = task.prompt,
                source = AutonomousLog.SOURCE_SCHEDULE,
                speakOutput = task.actionType == ScheduledTask.ACTION_SPEAK_NOTIFY
            )
        } else {
            executeDirective(
                prompt = "Autonomous Scheduled Task '${task.title}': ${task.prompt}",
                source = AutonomousLog.SOURCE_SCHEDULE,
                speakOutput = task.actionType == ScheduledTask.ACTION_SPEAK_NOTIFY
            )
        }

        val now = System.currentTimeMillis()
        val nextTime = computeNextRunTime(task.scheduledTimeMillis, task.repeatInterval, now)

        if (nextTime != null) {
            val updated = task.copy(
                scheduledTimeMillis = nextTime,
                lastRunAt = now,
                lastRunLog = result.text.replace(Regex("\\s+"), " ").trim().take(150)
            )
            repository.updateTask(updated)
            scheduleExactAlarm(updated)
        } else {
            val updated = task.copy(
                isEnabled = false,
                lastRunAt = now,
                lastRunLog = result.text.replace(Regex("\\s+"), " ").trim().take(150)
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

            val triggerAt = task.scheduledTimeMillis.coerceAtLeast(System.currentTimeMillis() + 2_000L)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent
                    )
                    Log.d(tag, "Exact alarm scheduled for task ${task.id} at $triggerAt")
                } else {
                    // Graceful fallback so alarms ALWAYS trigger even without exact alarm permission!
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent
                    )
                    Log.w(tag, "Exact alarm permission denied; scheduled inexact idle-safe alarm for task ${task.id} at $triggerAt")
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            }
        } catch (se: SecurityException) {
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
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    task.scheduledTimeMillis.coerceAtLeast(System.currentTimeMillis() + 2_000L),
                    pendingIntent
                )
                Log.w(tag, "Fallback alarm set after SecurityException for task ${task.id}: ${se.message}")
            } catch (inner: Exception) {
                Log.e(tag, "Fallback alarm failed for task ${task.id}: ${inner.message}")
            }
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
