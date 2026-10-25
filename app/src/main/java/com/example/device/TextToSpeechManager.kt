package com.example.device

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.AutonomousApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

class TextToSpeechManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val tag = "TTSManager"
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var mediaPlayer: MediaPlayer? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(tag, "TTS English missing, fallback default")
                tts?.setLanguage(Locale.getDefault())
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }
            })
            isInitialized = true
        } else {
            Log.e(tag, "TTS Initialization failed with code: $status")
        }
    }

    fun speak(text: String, pitch: Float? = null, rate: Float? = null) {
        if (text.isBlank()) return
        val prefs = AutonomousApp.preferencesManager
        val effectivePitch = pitch ?: prefs.ttsPitch
        val effectiveRate = rate ?: prefs.ttsSpeed
        val engine = prefs.ttsEngine
        val geminiVoice = prefs.geminiVoiceName

        stop()

        if (engine.equals("GEMINI", ignoreCase = true)) {
            // Attempt Gemini Cloud TTS API with selected prebuilt voice
            CoroutineScope(Dispatchers.IO).launch {
                val success = speakWithGeminiTts(text, geminiVoice)
                if (!success) {
                    // Fallback to system TTS on network error or offline mode
                    withContext(Dispatchers.Main) {
                        speakSystemTts(text, effectivePitch, effectiveRate)
                    }
                }
            }
        } else {
            speakSystemTts(text, effectivePitch, effectiveRate)
        }
    }

    private suspend fun speakWithGeminiTts(text: String, voiceName: String): Boolean {
        try {
            val cleanText = text.replace(Regex("[*#_`~]"), "")
            val audioBytes = AutonomousApp.geminiService.generateSpeechTtsAudio(cleanText, voiceName)
            if (audioBytes != null && audioBytes.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    playAudioBytes(audioBytes)
                }
                return true
            }
        } catch (e: Exception) {
            Log.w(tag, "Gemini TTS error: ${e.message}, falling back to system TTS")
        }
        return false
    }

    private fun playAudioBytes(audioBytes: ByteArray) {
        try {
            val tempFile = File.createTempFile("gemini_tts_", ".mp3", context.cacheDir)
            FileOutputStream(tempFile).use { it.write(audioBytes) }

            mediaPlayer = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                setOnPreparedListener {
                    _isSpeaking.value = true
                    start()
                }
                setOnCompletionListener {
                    _isSpeaking.value = false
                    tempFile.delete()
                }
                setOnErrorListener { _, _, _ ->
                    _isSpeaking.value = false
                    tempFile.delete()
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(tag, "Error playing audio bytes: ${e.message}")
            _isSpeaking.value = false
        }
    }

    private fun speakSystemTts(text: String, pitch: Float, rate: Float) {
        if (!isInitialized || tts == null) return
        tts?.setPitch(pitch)
        tts?.setSpeechRate(rate)
        val cleanText = text.replace(Regex("[*#_`~]"), "") // Strip markdown
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "autonomous_ai_${System.currentTimeMillis()}")
    }

    fun stop() {
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.stop()
            }
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) {
            Log.w(tag, "Error stopping mediaPlayer: ${e.message}")
        }

        if (isInitialized) {
            tts?.stop()
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        try {
            stop()
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            Log.e(tag, "Error shutting down TTS: ${e.message}")
        }
    }
}
