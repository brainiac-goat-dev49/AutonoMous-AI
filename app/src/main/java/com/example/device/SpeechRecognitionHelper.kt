package com.example.device

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class SpeechRecognitionHelper(
    private val context: Context,
    private val onHotwordDetected: (String) -> Unit,
    private val onCommandReceived: (String) -> Unit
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

    var wakeWords = listOf("hey autonomous", "autonomous", "jarvis", "computer", "ai", "ella", "hey ella", "assistant")
    var isContinuousMode = false
    private var isPausedForOtherApp = false
    private var isDestroyed = false

    private var lastHandledCommand = ""
    private var lastHandledTime = 0L
    private var hasHandledUtterance = false

    // Audio Focus listener to yield mic gracefully when other apps need audio/mic
    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(tag, "Audio focus lost ($focusChange). Pausing mic for other app.")
                pauseForOtherApp()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Log.d(tag, "Audio focus gained. Checking and resuming mic listener.")
                checkAndResumeIfMicClear()
            }
        }
    }

    // Audio Recording Callback for Android N_MR1+ (API 24+)
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null

    init {
        setupAudioRecordingCallback()
    }

    private fun setupAudioRecordingCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && audioManager != null) {
            try {
                val callback = object : AudioManager.AudioRecordingCallback() {
                    override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>?) {
                        super.onRecordingConfigChanged(configs)
                        val otherAppRecording = isOtherAppRecording(configs)
                        if (otherAppRecording) {
                            Log.d(tag, "Another app started audio recording. Pausing mic access immediately.")
                            pauseForOtherApp()
                        } else if (isPausedForOtherApp && isContinuousMode) {
                            Log.d(tag, "Other app released mic. Restoring continuous wake listener.")
                            checkAndResumeIfMicClear()
                        }
                    }
                }
                recordingCallback = callback
                audioManager.registerAudioRecordingCallback(callback, mainHandler)
            } catch (e: Exception) {
                Log.w(tag, "Failed to register audio recording callback: ${e.message}")
            }
        }
    }

    private fun isOtherAppRecording(configs: List<AudioRecordingConfiguration>?): Boolean {
        val am = audioManager
        if (am != null && (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION)) {
            return true
        }
        if (configs.isNullOrEmpty()) return false
        val activeCount = configs.size
        val ourListeningCount = if (_isListening.value) 1 else 0
        return activeCount > ourListeningCount
    }

    fun checkAndResumeIfMicClear() {
        if (!isContinuousMode || isDestroyed) return
        val am = audioManager
        if (am != null && (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION)) {
            mainHandler.postDelayed({ checkAndResumeIfMicClear() }, 3000)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && am != null) {
            try {
                val configs = am.activeRecordingConfigurations
                if (isOtherAppRecording(configs)) {
                    mainHandler.postDelayed({ checkAndResumeIfMicClear() }, 3000)
                    return
                }
            } catch (e: Exception) {
                Log.w(tag, "Error checking active recording configs: ${e.message}")
            }
        }
        resumeAfterOtherApp()
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
            hasHandledUtterance = false
        }

        override fun onBeginningOfSpeech() {
            _isListening.value = true
            hasHandledUtterance = false
        }

        override fun onRmsChanged(rmsdB: Float) {
            _rmsDb.value = (rmsdB + 2f).coerceIn(0f, 10f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _isListening.value = false
            _rmsDb.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _rmsDb.value = 0f
            Log.d(tag, "SpeechRecognizer status code: $error")

            // On client/busy/audio errors, recreate recognizer clean instance
            if (error == SpeechRecognizer.ERROR_AUDIO ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT
            ) {
                try {
                    speechRecognizer?.destroy()
                } catch (_: Exception) {}
                speechRecognizer = null

                if (isContinuousMode && !isDestroyed) {
                    isPausedForOtherApp = true
                    mainHandler.postDelayed({
                        checkAndResumeIfMicClear()
                    }, 3000L)
                    return
                }
            } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                Log.w(tag, "Speech recognition lacks audio permission. Pausing listener.")
                isPausedForOtherApp = true
                return
            }

            // Normal smooth restart in continuous mode without loud audio chimes
            if (isContinuousMode && !isPausedForOtherApp && !isDestroyed) {
                val delay = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 400L else 1000L
                mainHandler.postDelayed({
                    if (isContinuousMode && !isPausedForOtherApp && !isDestroyed) {
                        startListeningInternal()
                    }
                }, delay)
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsDb.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognizedText = matches?.firstOrNull()?.trim() ?: ""

            if (recognizedText.isNotBlank() && !hasHandledUtterance) {
                val now = System.currentTimeMillis()
                val lower = recognizedText.lowercase(Locale.ROOT)

                // Deduplicate identical speech command within 2.5 seconds to avoid double execution/re-printing
                if (lower != lastHandledCommand || (now - lastHandledTime) > 2500L) {
                    lastHandledCommand = lower
                    lastHandledTime = now
                    hasHandledUtterance = true
                    _partialText.value = ""

                    val matchedWakeWord = wakeWords.firstOrNull { lower.contains(it) }

                    if (matchedWakeWord != null) {
                        onHotwordDetected(matchedWakeWord)
                        val commandAfterWakeWord = lower.substringAfter(matchedWakeWord).trim()
                        if (commandAfterWakeWord.isNotBlank()) {
                            onCommandReceived(commandAfterWakeWord)
                        }
                    } else {
                        onCommandReceived(recognizedText)
                    }
                }
            }

            if (isContinuousMode && !isPausedForOtherApp && !isDestroyed) {
                mainHandler.postDelayed({
                    if (isContinuousMode && !isPausedForOtherApp && !isDestroyed) {
                        startListeningInternal()
                    }
                }, 400L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim() ?: ""
            if (partial.isNotBlank()) {
                _partialText.value = partial
                if (!hasHandledUtterance) {
                    val lower = partial.lowercase(Locale.ROOT)
                    val matchedWakeWord = wakeWords.firstOrNull { lower.contains(it) }
                    if (matchedWakeWord != null) {
                        val commandAfter = lower.substringAfter(matchedWakeWord).trim()
                        if (commandAfter.length > 2) {
                            val now = System.currentTimeMillis()
                            if (lower != lastHandledCommand || (now - lastHandledTime) > 2500L) {
                                lastHandledCommand = lower
                                lastHandledTime = now
                                hasHandledUtterance = true
                                _partialText.value = ""
                                onHotwordDetected(matchedWakeWord)
                                onCommandReceived(commandAfter)
                            }
                        }
                    }
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun pauseForOtherApp() {
        isPausedForOtherApp = true
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                _isListening.value = false
                _rmsDb.value = 0f
            } catch (e: Exception) {
                Log.w(tag, "Error pausing speech recognizer: ${e.message}")
            }
        }
    }

    fun resumeAfterOtherApp() {
        if (!isContinuousMode || isDestroyed) return
        isPausedForOtherApp = false
        mainHandler.postDelayed({
            if (isContinuousMode && !isDestroyed) {
                startListeningInternal()
            }
        }, 300L)
    }

    fun startListening(continuous: Boolean = false) {
        isDestroyed = false
        isContinuousMode = continuous
        isPausedForOtherApp = false
        mainHandler.post {
            startListeningInternal()
        }
    }

    private fun startListeningInternal() {
        if (isPausedForOtherApp || isDestroyed) return
        val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            Log.w(tag, "Speech recognition paused: RECORD_AUDIO permission not granted.")
            _isListening.value = false
            return
        }

        try {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                Log.w(tag, "Speech recognition not available on device")
                return
            }

            if (speechRecognizer == null) {
                speechRecognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)
                ) {
                    Log.d(tag, "Creating On-Device SpeechRecognizer (Silent, no ping sound)")
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                }
                speechRecognizer?.setRecognitionListener(recognitionListener)
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra("android.speech.extra.DICTATION_MODE", true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 10000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
            }

            speechRecognizer?.startListening(intent)
            _isListening.value = true
        } catch (e: Exception) {
            Log.e(tag, "Failed to start speech recognizer: ${e.message}")
            _isListening.value = false
            try { speechRecognizer?.destroy() } catch (_: Exception) {}
            speechRecognizer = null
        }
    }

    fun stopListening() {
        isContinuousMode = false
        isPausedForOtherApp = false
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                _isListening.value = false
                _rmsDb.value = 0f
            } catch (e: Exception) {
                Log.e(tag, "Error stopping speech recognizer: ${e.message}")
            }
        }
    }

    fun destroy() {
        isDestroyed = true
        isContinuousMode = false
        isPausedForOtherApp = false
        mainHandler.post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && recordingCallback != null && audioManager != null) {
                    audioManager.unregisterAudioRecordingCallback(recordingCallback!!)
                    recordingCallback = null
                }
                speechRecognizer?.destroy()
                speechRecognizer = null
                _isListening.value = false
            } catch (e: Exception) {
                Log.e(tag, "Error destroying speech recognizer: ${e.message}")
            }
        }
    }
}
