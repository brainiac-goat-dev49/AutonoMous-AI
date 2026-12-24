package com.example.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class SpeechRecognitionHelper(
    private val context: Context,
    private val onHotwordDetected: (String) -> Unit,
    private val onCommandReceived: (String) -> Unit,
    private val onPartialText: ((String) -> Unit)? = null,
    private val onSessionFinished: (() -> Unit)? = null
) {
    private val tag = "SpeechRecognizerHelper"
    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    var wakeWords = listOf("hey autonomous", "autonomous", "jarvis", "computer", "ella", "hey ella", "assistant")
    var isContinuousMode = false
    /**
     * When true (used by the always-on background wake service), continuous recognition
     * ONLY reacts when an actual wake word is spoken and never forwards unrelated speech
     * as commands.
     */
    var wakeWordOnly = false
    var onWakeCommand: ((wakeWord: String, trailingCommand: String) -> Unit)? = null

    // Distinguish explicit pause vs temporary pause for call/other app/TTS
    private var isPausedExternally = false
    private var isPausedForOtherApp = false
    private var isDestroyed = false
    private var isStartPending = false
    private var isRecognizerActive = false

    // Beep muting state (strictly paired so we never leave the device muted)
    private val mutedStreams = mutableListOf<Int>()
    private val restoreBeepRunnable = Runnable { unmuteRecognitionBeep() }

    // Restart backoff to prevent rapid ping loops
    private var consecutiveErrors = 0
    private var lastStartAttemptMs = 0L
    private var pendingRestartRunnable: Runnable? = null
    private var pendingResumeCheckRunnable: Runnable? = null

    private var lastHandledCommand = ""
    private var lastHandledTime = 0L
    private var lastHotwordTriggerTime = 0L
    private var hasHandledUtterance = false
    private var hasTriggeredHotwordInSession = false

    private var recordingCallback: AudioManager.AudioRecordingCallback? = null
    private var modeChangedListener: AudioManager.OnModeChangedListener? = null

    init {
        setupAudioCallbacks()
    }

    private fun setupAudioCallbacks() {
        val am = audioManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val listener = AudioManager.OnModeChangedListener { mode ->
                    val inCall = isCallMode(mode)
                    MicSessionCoordinator.setPhoneCallActive(inCall)
                    if (inCall) {
                        Log.d(tag, "Call/VoIP mode detected ($mode). Pausing speech listener.")
                        pauseForOtherApp()
                    } else if (isPausedForOtherApp && isContinuousMode && !isPausedExternally) {
                        Log.d(tag, "Call/VoIP ended ($mode). Scheduling mic resume.")
                        scheduleResumeCheck(1200L)
                    }
                }
                modeChangedListener = listener
                am.addOnModeChangedListener(ContextCompat.getMainExecutor(context), listener)
            } catch (e: Exception) {
                Log.w(tag, "Failed to register mode listener: ${e.message}")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            try {
                val callback = object : AudioManager.AudioRecordingCallback() {
                    override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>?) {
                        super.onRecordingConfigChanged(configs)
                        if (isCallAudioActive()) {
                            MicSessionCoordinator.setPhoneCallActive(true)
                            pauseForOtherApp()
                            return
                        }
                        MicSessionCoordinator.setPhoneCallActive(false)
                        if (isOtherAppRecording(configs)) {
                            Log.d(tag, "Another app is actively recording. Pausing listener.")
                            pauseForOtherApp()
                        } else if (isPausedForOtherApp && isContinuousMode && !isPausedExternally) {
                            scheduleResumeCheck(900L)
                        }
                    }
                }
                recordingCallback = callback
                am.registerAudioRecordingCallback(callback, mainHandler)
            } catch (e: Exception) {
                Log.w(tag, "Failed to register audio recording callback: ${e.message}")
            }
        }
    }

    private fun isCallMode(mode: Int): Boolean {
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    private fun isCallAudioActive(): Boolean {
        val am = audioManager ?: return false
        return isCallMode(am.mode)
    }

    private fun isOtherAppRecording(configs: List<AudioRecordingConfiguration>?): Boolean {
        if (isCallAudioActive()) return true
        // Only treat an external recording config as a blocker when we are NOT already holding the mic.
        // Checking configs.size > 1 previously deadlocked some devices whose speech service shares audio sessions.
        if (configs.isNullOrEmpty()) return false
        return if (isRecognizerActive || isStartPending) {
            configs.size >= 3
        } else {
            false
        }
    }

    private fun cancelScheduledRestarts() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        pendingResumeCheckRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingResumeCheckRunnable = null
    }

    private fun findMatchingWakeWord(lowerText: String): String? {
        val sorted = wakeWords
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.length >= 3 }
            .sortedByDescending { it.length }
        for (word in sorted) {
            val pattern = Regex("(?<!\\p{L})${Regex.escape(word)}(?!\\p{L})")
            if (pattern.containsMatchIn(lowerText)) {
                return word
            }
        }
        return null
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!isContinuousMode || isPausedExternally || isPausedForOtherApp || isDestroyed) return
        cancelScheduledRestarts()
        val minGapFromLastStart = if (isContinuousMode) 1100L else 300L
        val elapsedSinceStart = System.currentTimeMillis() - lastStartAttemptMs
        val gapDelay = (minGapFromLastStart - elapsedSinceStart).coerceAtLeast(0L)
        val cooldownDelay = MicSessionCoordinator.remainingCooldownMs(550L)
        val effectiveDelay = maxOf(delayMs, gapDelay, cooldownDelay)

        val runnable = Runnable {
            pendingRestartRunnable = null
            if (isContinuousMode && !isPausedExternally && !isPausedForOtherApp && !isDestroyed) {
                if (isCallAudioActive()) {
                    MicSessionCoordinator.setPhoneCallActive(true)
                    isPausedForOtherApp = true
                    scheduleResumeCheck(2500L)
                } else {
                    startListeningInternal()
                }
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, effectiveDelay)
    }

    private fun scheduleResumeCheck(delayMs: Long) {
        if (!isContinuousMode || isPausedExternally || isDestroyed) return
        pendingResumeCheckRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingResumeCheckRunnable = null
            checkAndResumeIfMicClear()
        }
        pendingResumeCheckRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun checkAndResumeIfMicClear() {
        if (!isContinuousMode || isPausedExternally || isDestroyed) return
        if (isCallAudioActive()) {
            MicSessionCoordinator.setPhoneCallActive(true)
            scheduleResumeCheck(2500L)
            return
        }
        MicSessionCoordinator.setPhoneCallActive(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && audioManager != null) {
            try {
                if (isOtherAppRecording(audioManager.activeRecordingConfigurations)) {
                    scheduleResumeCheck(2500L)
                    return
                }
            } catch (e: Exception) {
                Log.w(tag, "Error checking active recording configs: ${e.message}")
            }
        }
        resumeAfterOtherApp()
    }

    /**
     * Suppresses Android's system mic chime during recognizer startup/restart in continuous mode.
     * Strictly restores only the streams we muted, never throws on DND restrictions.
     */
    private fun muteRecognitionBeepTemporarily() {
        if (!isContinuousMode) return
        val am = audioManager ?: return
        mainHandler.removeCallbacks(restoreBeepRunnable)

        if (mutedStreams.isEmpty()) {
            // Only briefly mute STREAM_SYSTEM (the mic start chime) — never silence user notifications
            val stream = AudioManager.STREAM_SYSTEM
            try {
                val alreadyMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.isStreamMute(stream)
                } else {
                    am.getStreamVolume(stream) == 0
                }
                if (!alreadyMuted && !am.isVolumeFixed) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                    } else {
                        @Suppress("DEPRECATION")
                        am.setStreamMute(stream, true)
                    }
                    mutedStreams.add(stream)
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }

        // Safety restore so system audio is never left muted
        mainHandler.postDelayed(restoreBeepRunnable, 1100L)
    }

    private fun unmuteRecognitionBeep() {
        mainHandler.removeCallbacks(restoreBeepRunnable)
        val am = audioManager ?: return
        if (mutedStreams.isEmpty()) return

        for (stream in mutedStreams) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
                } else {
                    @Suppress("DEPRECATION")
                    am.setStreamMute(stream, false)
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        mutedStreams.clear()
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isStartPending = false
            isRecognizerActive = true
            _isListening.value = true
            hasHandledUtterance = false
            hasTriggeredHotwordInSession = false
            consecutiveErrors = 0
            // Unmute shortly after recognizer settles so chime is swallowed
            mainHandler.postDelayed(restoreBeepRunnable, 220L)
        }

        override fun onBeginningOfSpeech() {
            isStartPending = false
            isRecognizerActive = true
            _isListening.value = true
            hasHandledUtterance = false
            unmuteRecognitionBeep()
        }

        override fun onRmsChanged(rmsdB: Float) {
            _rmsDb.value = (rmsdB + 2f).coerceIn(0f, 10f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            isRecognizerActive = false
            _rmsDb.value = 0f
        }

        override fun onError(error: Int) {
            isStartPending = false
            isRecognizerActive = false
            _isListening.value = false
            _rmsDb.value = 0f
            unmuteRecognitionBeep()

            Log.d(tag, "SpeechRecognizer error code: $error (continuous=$isContinuousMode)")

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                Log.w(tag, "Missing RECORD_AUDIO permission. Pausing listener.")
                isPausedExternally = true
                if (!isContinuousMode) onSessionFinished?.invoke()
                return
            }

            if (!isContinuousMode) {
                // Single-shot dictation finished (error/silence/cancel) — never auto-restart
                _partialText.value = ""
                onSessionFinished?.invoke()
                return
            }

            // Continuous mode error handling: calm recovery so we don't thrash/ping the mic
            when (error) {
                SpeechRecognizer.ERROR_AUDIO,
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT -> {
                    consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(4)
                    destroyRecognizerInstance()
                    if (!isPausedExternally && !isDestroyed) {
                        isPausedForOtherApp = false
                        val backoff = (1600L * consecutiveErrors).coerceAtMost(6000L)
                        scheduleRestart(backoff)
                    }
                }
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    // Normal silence cycle — re-arm silently without rapid ping thrashing
                    consecutiveErrors = 0
                    scheduleRestart(900L)
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(4)
                    val backoff = (2000L * consecutiveErrors).coerceAtMost(8000L)
                    scheduleRestart(backoff)
                }
                else -> {
                    consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(4)
                    val backoff = (1500L * consecutiveErrors).coerceAtMost(5000L)
                    scheduleRestart(backoff)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isStartPending = false
            isRecognizerActive = false
            _isListening.value = false
            _rmsDb.value = 0f
            unmuteRecognitionBeep()
            consecutiveErrors = 0

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognizedText = matches?.firstOrNull()?.trim() ?: ""

            if (recognizedText.isNotBlank() && !hasHandledUtterance) {
                val now = System.currentTimeMillis()
                val lower = recognizedText.lowercase(Locale.ROOT)

                if (lower != lastHandledCommand || (now - lastHandledTime) > 2500L) {
                    lastHandledCommand = lower
                    lastHandledTime = now
                    hasHandledUtterance = true
                    _partialText.value = ""

                    if (!isContinuousMode) {
                        // Single-shot dictation: deliver raw transcribed text
                        onCommandReceived(recognizedText)
                    } else if (wakeWordOnly) {
                        // Strict wake-word isolation: NEVER forward ordinary speech!
                        val matchedWakeWord = findMatchingWakeWord(lower)
                        if (matchedWakeWord != null) {
                            val pattern = Regex("(?<!\\p{L})${Regex.escape(matchedWakeWord)}(?!\\p{L})", RegexOption.IGNORE_CASE)
                            val match = pattern.find(recognizedText)
                            val commandAfterWakeWord = if (match != null) {
                                recognizedText.substring(match.range.last + 1)
                                    .trimStart(',', '.', ' ', ':', ';', '-', '!')
                                    .trim()
                            } else {
                                ""
                            }

                            if (!hasTriggeredHotwordInSession && (now - lastHotwordTriggerTime) > 3500L) {
                                hasTriggeredHotwordInSession = true
                                lastHotwordTriggerTime = now
                                val callback = onWakeCommand
                                if (callback != null) {
                                    callback(matchedWakeWord, commandAfterWakeWord)
                                } else {
                                    onHotwordDetected(matchedWakeWord)
                                }
                            }
                        } else {
                            Log.d(tag, "Wake-only mode ignored non-wake speech.")
                        }
                    } else {
                        val matchedWakeWord = findMatchingWakeWord(lower)
                        if (matchedWakeWord != null) {
                            if (!hasTriggeredHotwordInSession && (now - lastHotwordTriggerTime) > 3500L) {
                                hasTriggeredHotwordInSession = true
                                lastHotwordTriggerTime = now
                                onHotwordDetected(matchedWakeWord)
                            }
                            val commandAfterWakeWord = lower.substringAfter(matchedWakeWord).trim()
                            if (commandAfterWakeWord.isNotBlank()) {
                                onCommandReceived(commandAfterWakeWord)
                            }
                        } else {
                            onCommandReceived(recognizedText)
                        }
                    }
                }
            }

            if (isContinuousMode) {
                scheduleRestart(900L)
            } else {
                onSessionFinished?.invoke()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim() ?: ""
            if (partial.isBlank()) return

            _partialText.value = partial
            onPartialText?.invoke(partial)

            // Instant Siri-like wake-word trigger on partial speech without waiting for silence timeout
            if (isContinuousMode && !hasTriggeredHotwordInSession) {
                val now = System.currentTimeMillis()
                val lower = partial.lowercase(Locale.ROOT)
                val matchedWakeWord = findMatchingWakeWord(lower)
                if (matchedWakeWord != null && (now - lastHotwordTriggerTime) > 3500L) {
                    // In wake-word-only mode, if the user already started saying extra words after the wake word,
                    // wait briefly for final result so we can forward the full trailing command cleanly.
                    val pattern = Regex("(?<!\\p{L})${Regex.escape(matchedWakeWord)}(?!\\p{L})")
                    val match = pattern.find(lower)
                    val trailing = if (match != null) lower.substring(match.range.last + 1).trim() else ""
                    if (wakeWordOnly && onWakeCommand != null && trailing.isNotBlank()) {
                        return
                    }
                    hasTriggeredHotwordInSession = true
                    lastHotwordTriggerTime = now
                    onHotwordDetected(matchedWakeWord)
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    /**
     * Pauses listening externally (e.g. while TTS speaks, HUD dictation is active,
     * or overlay took over the mic). Will NOT auto-resume until resume() is called.
     */
    fun pause() {
        isPausedExternally = true
        cancelScheduledRestarts()
        mainHandler.post {
            destroyRecognizerInstance()
        }
    }

    fun resume() {
        isPausedExternally = false
        isPausedForOtherApp = false
        if (!isContinuousMode || isDestroyed) return
        if (isCallAudioActive()) {
            MicSessionCoordinator.setPhoneCallActive(true)
            isPausedForOtherApp = true
            scheduleResumeCheck(2500L)
            return
        }
        scheduleRestart(650L)
    }

    fun pauseForOtherApp() {
        isPausedForOtherApp = true
        cancelScheduledRestarts()
        mainHandler.post {
            stopRecognizerNow()
        }
    }

    fun resumeAfterOtherApp() {
        if (!isContinuousMode || isPausedExternally || isDestroyed) return
        isPausedForOtherApp = false
        scheduleRestart(400L)
    }

    fun startListening(continuous: Boolean = false) {
        isDestroyed = false
        isContinuousMode = continuous
        isPausedExternally = false
        isPausedForOtherApp = false
        cancelScheduledRestarts()
        mainHandler.post {
            if (isCallAudioActive()) {
                MicSessionCoordinator.setPhoneCallActive(true)
                if (continuous) {
                    isPausedForOtherApp = true
                    scheduleResumeCheck(2500L)
                } else {
                    onSessionFinished?.invoke()
                }
                return@post
            }
            if (!isRecognizerActive && !isStartPending) {
                val cooldown = MicSessionCoordinator.remainingCooldownMs(550L)
                if (cooldown > 0L) {
                    if (continuous) {
                        scheduleRestart(cooldown)
                    } else {
                        mainHandler.postDelayed({ startListeningInternal() }, cooldown)
                    }
                } else {
                    startListeningInternal()
                }
            }
        }
    }

    private fun stopRecognizerNow() {
        val hadActive = isStartPending || isRecognizerActive || speechRecognizer != null
        isStartPending = false
        isRecognizerActive = false
        unmuteRecognitionBeep()
        try {
            speechRecognizer?.cancel()
            _isListening.value = false
            _rmsDb.value = 0f
            _partialText.value = ""
        } catch (e: Exception) {
            Log.w(tag, "Error cancelling speech recognizer: ${e.message}")
        }
        if (hadActive) {
            MicSessionCoordinator.markMicReleased()
        }
    }

    private fun destroyRecognizerInstance() {
        val hadActive = isStartPending || isRecognizerActive || speechRecognizer != null
        isStartPending = false
        isRecognizerActive = false
        unmuteRecognitionBeep()
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        _isListening.value = false
        _rmsDb.value = 0f
        _partialText.value = ""
        if (hadActive) {
            MicSessionCoordinator.markMicReleased()
        }
    }

    private fun startListeningInternal() {
        if (isPausedExternally || isPausedForOtherApp || isDestroyed) return
        if (isRecognizerActive || isStartPending) return

        val cooldown = MicSessionCoordinator.remainingCooldownMs(550L)
        if (cooldown > 0L) {
            if (isContinuousMode) {
                scheduleRestart(cooldown)
            } else {
                mainHandler.postDelayed({ startListeningInternal() }, cooldown)
            }
            return
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            Log.w(tag, "RECORD_AUDIO permission not granted.")
            _isListening.value = false
            if (!isContinuousMode) onSessionFinished?.invoke()
            return
        }

        if (isCallAudioActive()) {
            MicSessionCoordinator.setPhoneCallActive(true)
            if (isContinuousMode) {
                isPausedForOtherApp = true
                scheduleResumeCheck(2500L)
            } else {
                onSessionFinished?.invoke()
            }
            return
        }

        try {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                Log.w(tag, "Speech recognition not available on device")
                if (!isContinuousMode) onSessionFinished?.invoke()
                return
            }

            if (speechRecognizer == null) {
                // Always prefer standard SpeechRecognizer which reliably handles both online & offline packs
                // (createOnDeviceSpeechRecognizer can fail silently on devices without preinstalled packs).
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                speechRecognizer?.setRecognitionListener(recognitionListener)
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                if (isContinuousMode) {
                    // Responsive silence timeouts so wake word & commands fire promptly like Siri
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2800L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
                } else {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                }
            }

            // Briefly mute system mic chime on continuous restarts
            if (isContinuousMode) {
                muteRecognitionBeepTemporarily()
            }

            isStartPending = true
            hasTriggeredHotwordInSession = false
            lastStartAttemptMs = System.currentTimeMillis()
            speechRecognizer?.startListening(intent)
            _isListening.value = true
        } catch (e: Exception) {
            Log.e(tag, "Failed to start speech recognizer: ${e.message}")
            isStartPending = false
            isRecognizerActive = false
            _isListening.value = false
            unmuteRecognitionBeep()
            destroyRecognizerInstance()
            if (isContinuousMode) {
                consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                scheduleRestart((2000L * consecutiveErrors).coerceAtMost(8000L))
            } else {
                onSessionFinished?.invoke()
            }
        }
    }

    fun stopListening() {
        isContinuousMode = false
        isPausedExternally = false
        isPausedForOtherApp = false
        cancelScheduledRestarts()
        mainHandler.post {
            stopRecognizerNow()
        }
    }

    fun destroy() {
        isDestroyed = true
        isContinuousMode = false
        isPausedExternally = true
        isPausedForOtherApp = false
        cancelScheduledRestarts()
        mainHandler.post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modeChangedListener != null && audioManager != null) {
                    audioManager.removeOnModeChangedListener(modeChangedListener!!)
                    modeChangedListener = null
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && recordingCallback != null && audioManager != null) {
                    audioManager.unregisterAudioRecordingCallback(recordingCallback!!)
                    recordingCallback = null
                }
                destroyRecognizerInstance()
                _isListening.value = false
            } catch (e: Exception) {
                Log.e(tag, "Error destroying speech recognizer: ${e.message}")
            }
        }
    }
}
