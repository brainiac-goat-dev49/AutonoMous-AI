package com.example.device

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.AutonomousApp
import com.example.data.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

class TextToSpeechManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val tag = "TTSManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var mediaPlayer: MediaPlayer? = null
    private var currentTempFile: File? = null
    private var speakJob: Job? = null

    val onnxTtsEngine = OnnxTtsEngine(context.applicationContext)

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lastStatusMessage = MutableStateFlow<String?>(null)
    val lastStatusMessage: StateFlow<String?> = _lastStatusMessage.asStateFlow()

    private val _lastStatusSuccess = MutableStateFlow<Boolean?>(null)
    val lastStatusSuccess: StateFlow<Boolean?> = _lastStatusSuccess.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    private fun setSpeakingState(speaking: Boolean) {
        _isSpeaking.value = speaking
        MicSessionCoordinator.setTtsSpeaking(speaking)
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
                    setSpeakingState(true)
                }

                override fun onDone(utteranceId: String?) {
                    setSpeakingState(false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    setSpeakingState(false)
                }
            })
            isInitialized = true
        } else {
            Log.e(tag, "TTS Initialization failed with code: $status")
        }
    }

    fun speak(
        text: String,
        pitch: Float? = null,
        rate: Float? = null,
        onComplete: ((success: Boolean, message: String) -> Unit)? = null
    ) {
        if (text.isBlank()) return
        val prefs = AutonomousApp.preferencesManager
        val effectivePitch = (pitch ?: prefs.ttsPitch).coerceIn(0.5f, 2.0f)
        val effectiveRate = (rate ?: prefs.ttsSpeed).coerceIn(0.5f, 2.0f)
        val engine = prefs.ttsEngine
        val geminiVoice = prefs.geminiVoiceName

        stop()

        val cleanText = text.replace(Regex("[*#_`~]"), "").trim()
        if (cleanText.isEmpty()) return

        when {
            engine.equals(PreferencesManager.TTS_ENGINE_GEMINI, ignoreCase = true) -> {
                setSpeakingState(true)
                speakJob = scope.launch {
                    val result = AutonomousApp.geminiService.generateSpeechTtsAudio(
                        text = cleanText,
                        voiceName = geminiVoice,
                        customApiKey = prefs.customApiKey
                    )
                    val bytes = result.audioBytes
                    if (bytes != null && bytes.isNotEmpty()) {
                        val playable = ensurePlayableAudio(bytes, result.mimeType)
                        val played = withContext(Dispatchers.Main) {
                            playAudioFile(playable.first, playable.second, effectivePitch, effectiveRate)
                        }
                        if (played) {
                            val msg = "Playing Gemini voice ($geminiVoice via ${result.modelUsed})"
                            _lastStatusSuccess.value = true
                            _lastStatusMessage.value = msg
                            onComplete?.invoke(true, msg)
                            return@launch
                        }
                    }

                    // Fallback to offline neural if downloaded, else system TTS
                    val errDetail = result.errorMessage ?: "Gemini TTS unavailable"
                    Log.w(tag, "Gemini TTS failed ($errDetail), falling back")
                    _lastStatusSuccess.value = false
                    _lastStatusMessage.value = "Gemini voice failed ($errDetail). Using fallback voice."
                    onComplete?.invoke(false, "Gemini failed: $errDetail. Using fallback.")

                    if (onnxTtsEngine.isModelReady()) {
                        val pcm = onnxTtsEngine.synthesizeToPcm16(cleanText)
                        if (pcm != null && pcm.isNotEmpty()) {
                            val wav = wrapPcmAsWav(pcm, OnnxTtsEngine.SAMPLE_RATE, 1, 16)
                            val ok = withContext(Dispatchers.Main) {
                                playAudioFile(wav, ".wav", effectivePitch, effectiveRate)
                            }
                            if (ok) return@launch
                        }
                    }
                    withContext(Dispatchers.Main) {
                        speakSystemTts(cleanText, effectivePitch, effectiveRate)
                    }
                }
            }

            engine.equals(PreferencesManager.TTS_ENGINE_OFFLINE_NEURAL, ignoreCase = true) -> {
                setSpeakingState(true)
                speakJob = scope.launch {
                    if (!onnxTtsEngine.isModelReady()) {
                        val msg = "Offline neural model not downloaded yet. Using System TTS fallback."
                        _lastStatusSuccess.value = false
                        _lastStatusMessage.value = msg
                        onComplete?.invoke(false, msg)
                        withContext(Dispatchers.Main) {
                            speakSystemTts(cleanText, effectivePitch, effectiveRate)
                        }
                        return@launch
                    }

                    val startMs = System.currentTimeMillis()
                    val pcm = onnxTtsEngine.synthesizeToPcm16(cleanText)
                    val synthMs = System.currentTimeMillis() - startMs
                    if (pcm != null && pcm.isNotEmpty()) {
                        val wav = wrapPcmAsWav(pcm, OnnxTtsEngine.SAMPLE_RATE, 1, 16)
                        val played = withContext(Dispatchers.Main) {
                            playAudioFile(wav, ".wav", effectivePitch, effectiveRate)
                        }
                        if (played) {
                            val msg = "Offline Neural TTS ready in ${synthMs}ms (100% offline)"
                            _lastStatusSuccess.value = true
                            _lastStatusMessage.value = msg
                            onComplete?.invoke(true, msg)
                            return@launch
                        }
                    }
                    val errMsg = "Offline neural synthesis failed. Using System TTS fallback."
                    _lastStatusSuccess.value = false
                    _lastStatusMessage.value = errMsg
                    onComplete?.invoke(false, errMsg)
                    withContext(Dispatchers.Main) {
                        speakSystemTts(cleanText, effectivePitch, effectiveRate)
                    }
                }
            }

            else -> {
                val msg = "Playing System offline voice"
                _lastStatusSuccess.value = true
                _lastStatusMessage.value = msg
                speakSystemTts(cleanText, effectivePitch, effectiveRate)
                onComplete?.invoke(true, msg)
            }
        }
    }

    /**
     * Converts raw PCM returned by Gemini TTS (typically audio/L16;codec=pcm;rate=24000)
     * into a valid RIFF WAV container so Android MediaPlayer plays it reliably.
     * Leaves already-encapsulated WAV or MP3 streams untouched.
     */
    private fun ensurePlayableAudio(audioBytes: ByteArray, mimeType: String): Pair<ByteArray, String> {
        // Already a RIFF WAVE file
        if (audioBytes.size >= 12 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        ) {
            return audioBytes to ".wav"
        }

        // MP3 (ID3 tag or MPEG sync frame)
        val lowerMime = mimeType.lowercase(Locale.ROOT)
        val looksLikeMp3 = lowerMime.contains("mp3") || lowerMime.contains("mpeg") ||
            (audioBytes.size >= 3 &&
                audioBytes[0] == 'I'.code.toByte() &&
                audioBytes[1] == 'D'.code.toByte() &&
                audioBytes[2] == '3'.code.toByte()) ||
            (audioBytes.size >= 2 &&
                (audioBytes[0].toInt() and 0xFF) == 0xFF &&
                (audioBytes[1].toInt() and 0xE0) == 0xE0)
        if (looksLikeMp3 && !lowerMime.contains("pcm") && !lowerMime.contains("l16")) {
            return audioBytes to ".mp3"
        }

        // OGG / Opus
        if (lowerMime.contains("ogg") || lowerMime.contains("opus")) {
            return audioBytes to ".ogg"
        }

        // Raw Linear PCM from Gemini TTS (e.g. "audio/L16;codec=pcm;rate=24000")
        val sampleRate = Regex("rate=(\\d+)").find(lowerMime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
        val wavBytes = wrapPcmAsWav(audioBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        return wavBytes to ".wav"
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put('R'.code.toByte()).put('I'.code.toByte()).put('F'.code.toByte()).put('F'.code.toByte())
        header.putInt(chunkSize)
        header.put('W'.code.toByte()).put('A'.code.toByte()).put('V'.code.toByte()).put('E'.code.toByte())
        header.put('f'.code.toByte()).put('m'.code.toByte()).put('t'.code.toByte()).put(' '.code.toByte())
        header.putInt(16) // Subchunk1Size for PCM
        header.putShort(1) // AudioFormat 1 = PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put('d'.code.toByte()).put('a'.code.toByte()).put('t'.code.toByte()).put('a'.code.toByte())
        header.putInt(dataSize)

        val out = ByteArrayOutputStream(44 + dataSize)
        out.write(header.array())
        out.write(pcmData)
        return out.toByteArray()
    }

    private fun playAudioFile(
        audioBytes: ByteArray,
        extension: String,
        pitch: Float,
        rate: Float
    ): Boolean {
        return try {
            cleanupTempFile()
            val tempFile = File.createTempFile("tts_audio_", extension, context.cacheDir)
            currentTempFile = tempFile
            FileOutputStream(tempFile).use { it.write(audioBytes) }

            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                setOnPreparedListener { player ->
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && (pitch != 1.0f || rate != 1.0f)) {
                            player.playbackParams = PlaybackParams().apply {
                                setSpeed(rate.coerceIn(0.5f, 2.0f))
                                setPitch(pitch.coerceIn(0.5f, 2.0f))
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(tag, "PlaybackParams not supported: ${e.message}")
                    }
                    setSpeakingState(true)
                    player.start()
                }
                setOnCompletionListener {
                    setSpeakingState(false)
                    cleanupTempFile()
                    releasePlayer()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(tag, "MediaPlayer error: what=$what extra=$extra")
                    setSpeakingState(false)
                    cleanupTempFile()
                    releasePlayer()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            true
        } catch (e: Exception) {
            Log.e(tag, "Error playing synthesized audio: ${e.message}", e)
            setSpeakingState(false)
            cleanupTempFile()
            releasePlayer()
            false
        }
    }

    private fun speakSystemTts(text: String, pitch: Float, rate: Float) {
        if (!isInitialized || tts == null) {
            setSpeakingState(false)
            return
        }
        setSpeakingState(true)
        tts?.setPitch(pitch)
        tts?.setSpeechRate(rate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "autonomous_ai_${System.currentTimeMillis()}")
    }

    private fun cleanupTempFile() {
        try {
            currentTempFile?.delete()
        } catch (_: Exception) {
        }
        currentTempFile = null
    }

    private fun releasePlayer() {
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun stop() {
        speakJob?.cancel()
        speakJob = null
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.stop()
            }
        } catch (_: Exception) {
        }
        releasePlayer()
        cleanupTempFile()

        if (isInitialized) {
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
        }
        setSpeakingState(false)
    }

    fun shutdown() {
        try {
            stop()
            onnxTtsEngine.release()
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            Log.e(tag, "Error shutting down TTS: ${e.message}")
        }
    }
}
