package com.example.device

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit

data class OfflineTtsState(
    val isDownloaded: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 0f,
    val modelSizeMb: Float = 0f,
    val isEngineLoaded: Boolean = false,
    val statusMessage: String = "Not downloaded (~36 MB)",
    val errorMessage: String? = null
)

/**
 * Fast, free, 100% offline neural TTS engine powered by ONNX Runtime and HuggingFace's
 * quantized MMS-TTS English VITS model (Xenova/mms-tts-eng).
 *
 * Pure data files (.onnx model weights + vocab.json) are downloaded on demand to app-private
 * storage. No executable code (.dex/.jar/.so) is downloaded at runtime.
 */
class OnnxTtsEngine(private val context: Context) {

    companion object {
        private const val TAG = "OnnxTtsEngine"
        private const val MODEL_DIR_NAME = "onnx_tts/mms-tts-eng"
        private const val MODEL_FILE_NAME = "model_quantized.onnx"
        private const val VOCAB_FILE_NAME = "vocab.json"
        const val SAMPLE_RATE = 16000

        private const val MODEL_URL =
            "https://huggingface.co/Xenova/mms-tts-eng/resolve/main/onnx/model_quantized.onnx"
        private const val VOCAB_URL =
            "https://huggingface.co/Xenova/mms-tts-eng/resolve/main/vocab.json"
        private const val MIN_VALID_MODEL_BYTES = 10L * 1024L * 1024L // Sanity check >= 10MB
    }

    private val modelDir: File by lazy {
        File(context.filesDir, MODEL_DIR_NAME).apply { mkdirs() }
    }
    private val modelFile: File get() = File(modelDir, MODEL_FILE_NAME)
    private val vocabFile: File get() = File(modelDir, VOCAB_FILE_NAME)

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val sessionMutex = Mutex()
    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var vocabMap: Map<Char, Long> = emptyMap()
    private var activeDownloadCall: Call? = null
    @Volatile
    private var isCancelRequested = false

    private val _state = MutableStateFlow(computeInitialState())
    val state: StateFlow<OfflineTtsState> = _state.asStateFlow()

    private fun computeInitialState(): OfflineTtsState {
        val ready = isModelReady()
        val sizeMb = if (modelFile.exists()) modelFile.length() / (1024f * 1024f) else 0f
        return OfflineTtsState(
            isDownloaded = ready,
            modelSizeMb = sizeMb,
            statusMessage = if (ready) {
                "Ready offline (${String.format(Locale.US, "%.1f", sizeMb)} MB)"
            } else {
                "Not downloaded (~36 MB)"
            }
        )
    }

    fun isModelReady(): Boolean {
        return modelFile.exists() &&
            modelFile.length() >= MIN_VALID_MODEL_BYTES &&
            vocabFile.exists() &&
            vocabFile.length() > 10L
    }

    suspend fun downloadModel(): Boolean = withContext(Dispatchers.IO) {
        if (_state.value.isDownloading) return@withContext false
        isCancelRequested = false
        modelDir.mkdirs()

        _state.value = _state.value.copy(
            isDownloading = true,
            downloadProgress = 0f,
            downloadedMb = 0f,
            totalMb = 0f,
            errorMessage = null,
            statusMessage = "Downloading vocabulary..."
        )

        try {
            // 1. Download vocab.json
            downloadFileAtomic(VOCAB_URL, vocabFile) { _, _ -> }
            if (isCancelRequested) throw InterruptedException("Download cancelled")

            // 2. Download quantized ONNX model with live progress
            _state.value = _state.value.copy(statusMessage = "Downloading MMS-TTS neural model...")
            downloadFileAtomic(MODEL_URL, modelFile) { downloaded, total ->
                val dlMb = downloaded / (1024f * 1024f)
                val totMb = if (total > 0) total / (1024f * 1024f) else 36f
                val progress = if (total > 0) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                _state.value = _state.value.copy(
                    downloadProgress = progress,
                    downloadedMb = dlMb,
                    totalMb = totMb,
                    statusMessage = "Downloading ${String.format(Locale.US, "%.1f", dlMb)} / ${String.format(Locale.US, "%.1f", totMb)} MB"
                )
            }
            if (isCancelRequested) throw InterruptedException("Download cancelled")

            if (!isModelReady()) {
                throw IllegalStateException("Downloaded model file appears incomplete.")
            }

            // Pre-load vocab and session so the very first spoken sentence is instant
            _state.value = _state.value.copy(
                downloadProgress = 1f,
                statusMessage = "Loading offline voice engine..."
            )
            ensureSessionLoaded()

            val sizeMb = modelFile.length() / (1024f * 1024f)
            _state.value = OfflineTtsState(
                isDownloaded = true,
                isDownloading = false,
                downloadProgress = 1f,
                modelSizeMb = sizeMb,
                isEngineLoaded = true,
                statusMessage = "Ready offline (${String.format(Locale.US, "%.1f", sizeMb)} MB)"
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "Offline TTS download failed: ${e.message}")
            activeDownloadCall = null
            val cancelled = isCancelRequested || e is InterruptedException
            _state.value = _state.value.copy(
                isDownloading = false,
                isDownloaded = isModelReady(),
                downloadProgress = 0f,
                errorMessage = if (cancelled) null else (e.message ?: "Download failed"),
                statusMessage = if (cancelled) "Download cancelled" else "Download failed: ${e.message ?: "network error"}"
            )
            false
        }
    }

    fun cancelDownload() {
        isCancelRequested = true
        try {
            activeDownloadCall?.cancel()
        } catch (_: Exception) {
        }
    }

    suspend fun deleteModel() = withContext(Dispatchers.IO) {
        cancelDownload()
        sessionMutex.withLock {
            releaseSessionLocked()
            try {
                if (modelDir.exists()) {
                    modelDir.deleteRecursively()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error deleting model files: ${e.message}")
            }
        }
        _state.value = OfflineTtsState(
            isDownloaded = false,
            isDownloading = false,
            statusMessage = "Not downloaded (~36 MB)"
        )
    }

    private fun downloadFileAtomic(
        url: String,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ) {
        val tempFile = File(destFile.parentFile, "${destFile.name}.part")
        if (tempFile.exists()) tempFile.delete()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AutonoMousAI-Android")
            .build()
        val call = downloadClient.newCall(request)
        activeDownloadCall = call

        val response = call.execute()
        response.use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} downloading ${destFile.name}")
            }
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            var lastEmitTime = 0L

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        if (isCancelRequested) {
                            tempFile.delete()
                            throw InterruptedException("Download cancelled")
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime > 120L || downloadedBytes == totalBytes) {
                            lastEmitTime = now
                            onProgress(downloadedBytes, totalBytes)
                        }
                    }
                    output.flush()
                }
            }
        }
        activeDownloadCall = null

        if (destFile.exists()) destFile.delete()
        if (!tempFile.renameTo(destFile)) {
            tempFile.copyTo(destFile, overwrite = true)
            tempFile.delete()
        }
    }

    private suspend fun ensureSessionLoaded(): Boolean = sessionMutex.withLock {
        if (ortSession != null && vocabMap.isNotEmpty()) return@withLock true
        if (!isModelReady()) return@withLock false

        return@withLock try {
            // Load vocab.json
            val vocabJson = JSONObject(vocabFile.readText(Charsets.UTF_8))
            val parsed = HashMap<Char, Long>(vocabJson.length())
            val keys = vocabJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key.length == 1) {
                    parsed[key[0]] = vocabJson.getLong(key)
                }
            }
            vocabMap = parsed

            // Initialize ONNX Runtime session
            val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
            val opts = OrtSession.SessionOptions().apply {
                val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
                setIntraOpNumThreads(cores)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            ortSession = env.createSession(modelFile.absolutePath, opts)
            opts.close()

            _state.value = _state.value.copy(isEngineLoaded = true)
            Log.i(TAG, "Loaded MMS-TTS ONNX model. Inputs=${ortSession?.inputNames}, Outputs=${ortSession?.outputNames}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load ONNX TTS model: ${e.message}", e)
            releaseSessionLocked()
            _state.value = _state.value.copy(
                isEngineLoaded = false,
                errorMessage = "Load failed: ${e.message}"
            )
            false
        }
    }

    /**
     * Synthesizes English speech offline into raw 16-bit mono PCM bytes at 16kHz.
     * Returns null if the model isn't downloaded or synthesis fails.
     */
    suspend fun synthesizeToPcm16(text: String): ByteArray? = withContext(Dispatchers.Default) {
        if (text.isBlank()) return@withContext null
        if (!ensureSessionLoaded()) return@withContext null

        val session = ortSession ?: return@withContext null
        val env = ortEnv ?: return@withContext null

        try {
            val chunks = splitIntoChunks(normalizeText(text), maxLen = 170)
            if (chunks.isEmpty()) return@withContext null

            val pcmOut = ByteArrayOutputStream()
            val pauseBytes = ByteArray((SAMPLE_RATE * 0.14f).toInt() * 2) // 140ms silence between sentences

            for ((index, chunk) in chunks.withIndex()) {
                val ids = tokenizeWithBlanks(chunk)
                if (ids.size < 3) continue

                val waveform = runInferenceLocked(env, session, ids)
                if (waveform != null && waveform.isNotEmpty()) {
                    if (index > 0) pcmOut.write(pauseBytes)
                    pcmOut.write(floatArrayToPcm16(waveform))
                }
            }

            val bytes = pcmOut.toByteArray()
            if (bytes.isEmpty()) null else bytes
        } catch (e: Exception) {
            Log.e(TAG, "Offline TTS synthesis error: ${e.message}", e)
            null
        }
    }

    private suspend fun runInferenceLocked(
        env: OrtEnvironment,
        session: OrtSession,
        tokenIds: LongArray
    ): FloatArray? = sessionMutex.withLock {
        val tensorsToClose = mutableListOf<OnnxTensor>()
        var result: OrtSession.Result? = null
        try {
            val seqLen = tokenIds.size.toLong()
            val inputs = HashMap<String, OnnxTensor>()
            val inputNames = session.inputNames

            val inputIdsTensor = OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(tokenIds),
                longArrayOf(1L, seqLen)
            )
            tensorsToClose.add(inputIdsTensor)
            val idsKey = when {
                "input_ids" in inputNames -> "input_ids"
                "x" in inputNames -> "x"
                else -> inputNames.first()
            }
            inputs[idsKey] = inputIdsTensor

            if ("attention_mask" in inputNames) {
                val mask = LongArray(tokenIds.size) { 1L }
                val maskTensor = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(mask),
                    longArrayOf(1L, seqLen)
                )
                tensorsToClose.add(maskTensor)
                inputs["attention_mask"] = maskTensor
            }

            if ("input_lengths" in inputNames) {
                val lenTensor = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(longArrayOf(seqLen)),
                    longArrayOf(1L)
                )
                tensorsToClose.add(lenTensor)
                inputs["input_lengths"] = lenTensor
            }

            result = session.run(inputs)
            val optionalWaveform = result.get("waveform")
            val outValue = when {
                optionalWaveform.isPresent -> optionalWaveform.get()
                result.size() > 0 -> result.get(0)
                else -> return@withLock null
            }
            extractWaveform(outValue.value)
        } finally {
            try {
                result?.close()
            } catch (_: Exception) {
            }
            tensorsToClose.forEach { tensor ->
                try {
                    tensor.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun extractWaveform(value: Any?): FloatArray? {
        return when (value) {
            is FloatArray -> value
            is Array<*> -> {
                val first = value.firstOrNull()
                when (first) {
                    is FloatArray -> first
                    is Array<*> -> (first.firstOrNull() as? FloatArray)
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun tokenizeWithBlanks(text: String): LongArray {
        val rawIds = ArrayList<Long>(text.length)
        val spaceId = vocabMap[' ']
        for (ch in text) {
            val id = vocabMap[ch]
            if (id != null) {
                rawIds.add(id)
            } else if (ch.isWhitespace() && spaceId != null) {
                rawIds.add(spaceId)
            }
        }
        // MMS-TTS VITS requires blank token (0) interspersed between every token ID
        val interspersed = LongArray(rawIds.size * 2 + 1)
        var pos = 0
        for (id in rawIds) {
            interspersed[pos++] = 0L
            interspersed[pos++] = id
        }
        interspersed[pos] = 0L
        return interspersed
    }

    private fun normalizeText(input: String): String {
        val cleaned = input
            .replace(Regex("[*#_`~\"()\\[\\]{}]"), " ")
            .replace("%", " percent ")
            .replace("&", " and ")
            .replace("@", " at ")
            .replace("=", " equals ")
            .replace("+", " plus ")
            .replace("/", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.US)
        return cleaned
    }

    private fun splitIntoChunks(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text).filter { it.isNotBlank() }
        val result = mutableListOf<String>()
        val sentences = text.split(Regex("(?<=[.!?])\\s+"))
        val current = StringBuilder()
        for (sentence in sentences) {
            val s = sentence.trim()
            if (s.isEmpty()) continue
            if (current.isNotEmpty() && current.length + s.length + 1 > maxLen) {
                result.add(current.toString().trim())
                current.clear()
            }
            if (s.length > maxLen) {
                val words = s.split(" ")
                for (w in words) {
                    if (current.isNotEmpty() && current.length + w.length + 1 > maxLen) {
                        result.add(current.toString().trim())
                        current.clear()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(w)
                }
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(s)
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString().trim())
        }
        return result
    }

    private fun floatArrayToPcm16(samples: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            val clamped = sample.coerceIn(-1f, 1f)
            val pcm = (clamped * 32767f).toInt().toShort()
            buffer.putShort(pcm)
        }
        return buffer.array()
    }

    private fun releaseSessionLocked() {
        try {
            ortSession?.close()
        } catch (_: Exception) {
        }
        ortSession = null
        vocabMap = emptyMap()
    }

    fun release() {
        cancelDownload()
        try {
            ortSession?.close()
            ortSession = null
            ortEnv?.close()
            ortEnv = null
        } catch (_: Exception) {
        }
    }
}
