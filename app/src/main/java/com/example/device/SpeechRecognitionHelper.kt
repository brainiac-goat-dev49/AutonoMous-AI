package com.example.device

import android.content.Context
import android.content.Intent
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

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    var wakeWords = listOf("hey autonomous", "autonomous", "jarvis", "computer", "ai")
    var isContinuousMode = false

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _rmsDb.value = (rmsdB + 2f).coerceIn(0f, 10f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _rmsDb.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _rmsDb.value = 0f
            // If continuous mode is enabled and error was no match or timeout, restart listening smoothly
            if (isContinuousMode) {
                mainHandler.postDelayed({
                    if (isContinuousMode) {
                        startListeningInternal()
                    }
                }, 1000)
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsDb.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognizedText = matches?.firstOrNull() ?: ""
            _partialText.value = recognizedText

            if (recognizedText.isNotBlank()) {
                val lower = recognizedText.lowercase(Locale.ROOT)
                val matchedWakeWord = wakeWords.firstOrNull { lower.contains(it) }

                if (matchedWakeWord != null) {
                    onHotwordDetected(matchedWakeWord)
                    // If there's command text after the wake word, pass it too
                    val commandAfterWakeWord = lower.substringAfter(matchedWakeWord).trim()
                    if (commandAfterWakeWord.isNotBlank()) {
                        onCommandReceived(commandAfterWakeWord)
                    }
                } else {
                    onCommandReceived(recognizedText)
                }
            }

            if (isContinuousMode) {
                mainHandler.postDelayed({
                    if (isContinuousMode) {
                        startListeningInternal()
                    }
                }, 500)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull() ?: ""
            if (partial.isNotBlank()) {
                _partialText.value = partial
                val lower = partial.lowercase(Locale.ROOT)
                val matchedWakeWord = wakeWords.firstOrNull { lower.contains(it) }
                if (matchedWakeWord != null) {
                    onHotwordDetected(matchedWakeWord)
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun startListening(continuous: Boolean = false) {
        isContinuousMode = continuous
        mainHandler.post {
            startListeningInternal()
        }
    }

    private fun startListeningInternal() {
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                Log.w(tag, "Speech recognition not available on device")
                return
            }

            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(recognitionListener)
                }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }

            speechRecognizer?.startListening(intent)
            _isListening.value = true
        } catch (e: Exception) {
            Log.e(tag, "Failed to start speech recognizer: ${e.message}")
            _isListening.value = false
        }
    }

    fun stopListening() {
        isContinuousMode = false
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                _isListening.value = false
                _rmsDb.value = 0f
            } catch (e: Exception) {
                Log.e(tag, "Error stopping speech recognizer: ${e.message}")
            }
        }
    }

    fun destroy() {
        isContinuousMode = false
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
                _isListening.value = false
            } catch (e: Exception) {
                Log.e(tag, "Error destroying speech recognizer: ${e.message}")
            }
        }
    }
}
