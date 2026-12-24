package com.example.ai

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.AutonomousApp
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AutonomousAIResult(
    val text: String,
    val thought: String = "",
    val actionsToExecute: List<AutonomousAction> = emptyList(),
    val isGoalCompleted: Boolean = true,
    val searchSources: List<String> = emptyList(),
    val rawResponse: String = "",
    val isError: Boolean = false,
    val stepTitle: String = "",
    val followUpOptions: List<String> = emptyList(),
    val needsUserInput: Boolean = false,
    val isOffline: Boolean = false
)

data class AutonomousAction(
    val type: String,
    val params: Map<String, Any> = emptyMap()
)

data class TtsAudioResult(
    val audioBytes: ByteArray? = null,
    val mimeType: String = "",
    val modelUsed: String = "",
    val errorMessage: String? = null
)

data class ConnectionTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val modelUsed: String,
    val message: String,
    val httpCode: Int? = null
)

class GeminiService {

    private val tag = "GeminiService"

    // Fast timeouts so offline / poor connectivity fails over cleanly
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    // Longer read timeout specifically for neural audio synthesis
    private val ttsClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testModelConnection(
        platform: String,
        model: String,
        customApiKey: String,
        customEndpoint: String
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val effectiveApiKey = customApiKey.trim().ifBlank { BuildConfig.GEMINI_API_KEY.trim() }

        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY") {
            return@withContext ConnectionTestResult(
                success = false,
                latencyMs = System.currentTimeMillis() - startMs,
                modelUsed = model,
                message = "No API key configured. Enter your ${if (platform.equals("OPENAI", true)) "OpenAI" else "Gemini"} API key above."
            )
        }

        if (platform.equals("OPENAI", ignoreCase = true)) {
            val openAiModel = if (model.isNotBlank() && !model.contains("gemini", ignoreCase = true)) model else "gpt-6.2-sol"
            val endpoint = customEndpoint.trim().ifBlank { "https://api.openai.com/v1/chat/completions" }
            return@withContext try {
                val root = JSONObject().apply {
                    put("model", openAiModel)
                    put("max_tokens", 12)
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", "Reply with only: OK")
                        })
                    })
                }
                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "Bearer $effectiveApiKey")
                    .post(root.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    val elapsed = System.currentTimeMillis() - startMs
                    if (resp.isSuccessful) {
                        val reply = try {
                            JSONObject(body)
                                .optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("message")
                                ?.optString("content", "OK")
                                ?.trim()
                                .orEmpty()
                        } catch (_: Exception) {
                            "OK"
                        }
                        ConnectionTestResult(true, elapsed, openAiModel, "Connected to $openAiModel: \"$reply\"", resp.code)
                    } else {
                        val err = extractApiErrorMessage(body, resp.code)
                        ConnectionTestResult(false, elapsed, openAiModel, "HTTP ${resp.code}: $err", resp.code)
                    }
                }
            } catch (e: Exception) {
                ConnectionTestResult(
                    success = false,
                    latencyMs = System.currentTimeMillis() - startMs,
                    modelUsed = openAiModel,
                    message = e.message ?: "Network error contacting OpenAI endpoint"
                )
            }
        }

        // Google Gemini lightweight ping
        val targetModel = if (model.isNotBlank() && model.contains("gemini", ignoreCase = true)) {
            model.trim()
        } else {
            "gemini-helium"
        }
        val endpoint = if (customEndpoint.isNotBlank()) {
            val base = customEndpoint.trim()
            if (base.contains("?key=")) base else "$base?key=$effectiveApiKey"
        } else {
            "https://generativelanguage.googleapis.com/v1beta/models/$targetModel:generateContent?key=$effectiveApiKey"
        }

        return@withContext try {
            val root = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", "Reply with only: OK"))
                        })
                    })
                })
                put("generationConfig", JSONObject().apply {
                    put("maxOutputTokens", 12)
                    put("temperature", 0.0)
                })
            }
            val req = Request.Builder()
                .url(endpoint)
                .post(root.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                val elapsed = System.currentTimeMillis() - startMs
                if (resp.isSuccessful) {
                    val reply = try {
                        JSONObject(body)
                            .optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                            ?.optJSONObject(0)
                            ?.optString("text", "OK")
                            ?.trim()
                            .orEmpty()
                    } catch (_: Exception) {
                        "OK"
                    }
                    ConnectionTestResult(
                        success = true,
                        latencyMs = elapsed,
                        modelUsed = targetModel,
                        message = "Connected to $targetModel: \"${reply.ifBlank { "OK" }}\"",
                        httpCode = resp.code
                    )
                } else {
                    val err = extractApiErrorMessage(body, resp.code)
                    ConnectionTestResult(
                        success = false,
                        latencyMs = elapsed,
                        modelUsed = targetModel,
                        message = "HTTP ${resp.code}: $err",
                        httpCode = resp.code
                    )
                }
            }
        } catch (e: UnknownHostException) {
            ConnectionTestResult(false, System.currentTimeMillis() - startMs, targetModel, "No internet connection / DNS unreachable.")
        } catch (e: SocketTimeoutException) {
            ConnectionTestResult(false, System.currentTimeMillis() - startMs, targetModel, "Connection timed out.")
        } catch (e: Exception) {
            ConnectionTestResult(false, System.currentTimeMillis() - startMs, targetModel, e.message ?: "Network error")
        }
    }

    private fun extractApiErrorMessage(body: String, httpCode: Int): String {
        val parsed = try {
            val json = JSONObject(body)
            val errObj = json.optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            val status = errObj?.optString("status").orEmpty()
            val codeStr = errObj?.optString("code").orEmpty()
            val detail = listOf(status, codeStr).filter { it.isNotBlank() }.joinToString("/")
            when {
                msg.isNotBlank() && detail.isNotBlank() -> "$msg ($detail)"
                msg.isNotBlank() -> msg
                else -> body.take(220).ifBlank { "Empty error response" }
            }
        } catch (_: Exception) {
            body.take(220).ifBlank { "Empty error response" }
        }
        val hint = when (httpCode) {
            400 -> "Check request format or selected model parameters."
            401 -> "Invalid or revoked API key. Verify your key in Settings."
            403 -> "Access denied. Check API key permissions, billing, or region restrictions."
            404 -> "Model or endpoint not found. Switch to another model in Settings."
            429 -> "Rate limit or quota exceeded. Wait a moment or check billing quota."
            500, 502, 503, 504 -> "Provider server is temporarily unavailable. Please retry shortly."
            else -> ""
        }
        return if (hint.isNotBlank()) "$parsed — $hint" else parsed
    }

    private fun describeNetworkException(e: Exception, target: String): String = when (e) {
        is UnknownHostException -> "No internet connection or DNS lookup failed for $target."
        is SocketTimeoutException -> "Request to $target timed out. Check your connection speed or retry."
        is java.net.ConnectException -> "Could not establish connection to $target (${e.message ?: "connection refused"})."
        is javax.net.ssl.SSLException -> "Secure TLS/SSL error contacting $target: ${e.message ?: "handshake failed"}."
        else -> "${e.javaClass.simpleName}: ${e.message ?: "Unexpected network failure"}"
    }

    suspend fun generateSpeechTtsAudio(
        text: String,
        voiceName: String = "Kore",
        customApiKey: String = ""
    ): TtsAudioResult = withContext(Dispatchers.IO) {
        val apiKey = customApiKey.trim()
            .ifBlank { AutonomousApp.preferencesManager.customApiKey.trim() }
            .ifBlank { BuildConfig.GEMINI_API_KEY.trim() }

        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext TtsAudioResult(
                errorMessage = "No Gemini API key configured in Settings"
            )
        }

        // Normalize legacy invalid voice name ("Orpheus" -> "Orus")
        val resolvedVoice = if (voiceName.equals("Orpheus", ignoreCase = true)) "Orus" else voiceName
        val candidateTtsModels = listOf(
            "gemini-2.5-flash-preview-tts",
            "gemini-2.5-pro-preview-tts"
        )

        var lastError = "TTS request failed"

        for (model in candidateTtsModels) {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            try {
                val rootJson = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", text.take(1200)))
                            })
                        })
                    })
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().apply { put("AUDIO") })
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", resolvedVoice)
                                })
                            })
                        })
                    })
                }

                val request = Request.Builder()
                    .url(endpoint)
                    .post(rootJson.toString().toRequestBody(jsonMediaType))
                    .build()

                ttsClient.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string() ?: ""
                    if (response.isSuccessful && responseBody.isNotBlank()) {
                        val root = JSONObject(responseBody)
                        val parts = root.optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData")
                                if (inlineData != null) {
                                    val dataStr = inlineData.optString("data", "")
                                    val mimeType = inlineData.optString("mimeType", "audio/L16;codec=pcm;rate=24000")
                                    if (dataStr.isNotBlank()) {
                                        val decoded = Base64.decode(dataStr, Base64.DEFAULT)
                                        if (decoded.isNotEmpty()) {
                                            return@withContext TtsAudioResult(
                                                audioBytes = decoded,
                                                mimeType = mimeType,
                                                modelUsed = model
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        lastError = "No audio data returned by $model"
                    } else {
                        lastError = "HTTP ${response.code}: ${extractApiErrorMessage(responseBody, response.code)}"
                        Log.w(tag, "Gemini TTS ($model) failed: $lastError")
                    }
                }
            } catch (e: Exception) {
                lastError = e.message ?: "Network error during TTS"
                Log.w(tag, "Gemini TTS ($model) exception: $lastError")
            }
        }

        TtsAudioResult(errorMessage = lastError)
    }

    suspend fun processAutonomousDirective(
        prompt: String,
        deviceContext: String,
        isThinkingMode: Boolean = false,
        bitmap: Bitmap? = null,
        platform: String = "GEMINI",
        model: String = "gemini-helium",
        customApiKey: String = "",
        customEndpoint: String = "",
        isNetworkAvailable: Boolean = true,
        attachmentBytes: ByteArray? = null,
        attachmentMimeType: String? = null
    ): AutonomousAIResult = withContext(Dispatchers.IO) {
        // Offline-first handling: when disconnected, execute unambiguous local device actions directly
        // instead of failing with a DNS error!
        if (!isNetworkAvailable) {
            val offlineResult = processOfflineNeuralEngine(prompt, deviceContext, bitmap)
            if (offlineResult.actionsToExecute.isNotEmpty() || !offlineResult.isError) {
                return@withContext offlineResult
            }
            return@withContext offlineResult
        }

        val effectiveApiKey = if (customApiKey.isNotBlank()) customApiKey.trim() else BuildConfig.GEMINI_API_KEY.trim()
        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY") {
            val offlineActions = parseLocalFallbackActions(prompt)
            if (offlineActions.isNotEmpty()) {
                return@withContext processOfflineNeuralEngine(prompt, deviceContext, bitmap)
            }
            val providerName = if (platform.equals("OPENAI", ignoreCase = true)) "OpenAI" else "Gemini"
            Log.e(tag, "No active API key configured.")
            return@withContext AutonomousAIResult(
                text = "API key missing: No $providerName API key is configured. Open Settings -> AI Platform & Model Engine to add your key (tap the link there to generate one), then press Retry.",
                thought = "Error: Missing $providerName API key.",
                actionsToExecute = emptyList(),
                isGoalCompleted = true,
                isError = true,
                stepTitle = "API key required"
            )
        }

        // 1. OpenAI / Custom compatible API
        if (platform.equals("OPENAI", ignoreCase = true)) {
            val key = effectiveApiKey
            val openAiModel = if (model.isNotBlank() && !model.contains("gemini", ignoreCase = true)) model.trim() else "gpt-6.2-sol"
            val endpoint = if (customEndpoint.isNotBlank()) customEndpoint.trim() else "https://api.openai.com/v1/chat/completions"

            val (openAiResult, openAiError) = tryCallOpenAIModel(
                endpoint = endpoint,
                apiKey = key,
                model = openAiModel,
                prompt = prompt,
                deviceContext = deviceContext,
                bitmap = bitmap
            )
            if (openAiResult != null) {
                return@withContext openAiResult
            }
            val detail = openAiError ?: "Unknown OpenAI API failure."
            return@withContext AutonomousAIResult(
                text = "OpenAI request failed ($openAiModel): $detail",
                thought = "OpenAI API error on $openAiModel: $detail",
                actionsToExecute = emptyList(),
                isGoalCompleted = true,
                isError = true
            )
        }

        // 2. Google Gemini API (new model lineup)
        val defaultModels = listOf(
            "gemini-helium",
            "gemini-hydrogen",
            "gemini-3.5-flash-lite",
            "gemini-flash-latest",
            "gemini-flash-lite-latest"
        )
        val primaryModel = if (model.isNotBlank() && model.contains("gemini", ignoreCase = true)) {
            model.trim()
        } else {
            "gemini-helium"
        }
        val candidateModels = (listOf(primaryModel) + defaultModels).distinct()

        val shouldSearch = shouldEnableSearchGrounding(prompt, isThinkingMode, bitmap, attachmentBytes)
        val errorsByModel = mutableListOf<String>()
        var lastError = "No response received from Gemini API."
        for (m in candidateModels) {
            val (result, firstErr) = tryCallGeminiModel(
                model = m,
                apiKey = effectiveApiKey,
                prompt = prompt,
                deviceContext = deviceContext,
                isThinkingMode = isThinkingMode,
                bitmap = bitmap,
                enableSearchGrounding = shouldSearch,
                customEndpoint = customEndpoint,
                attachmentBytes = attachmentBytes,
                attachmentMimeType = attachmentMimeType
            )

            if (result != null) {
                return@withContext result
            }
            if (!firstErr.isNullOrBlank()) {
                lastError = firstErr
                // Skip retrying without grounding on auth/quota/missing-key errors that won't change
                if (firstErr.startsWith("HTTP 401") || firstErr.startsWith("HTTP 403") || firstErr.contains("API key not valid", ignoreCase = true)) {
                    errorsByModel.add("$m: $firstErr")
                    break
                }
            }

            if (shouldSearch) {
                // Quick retry without search grounding (some models reject googleSearch tool)
                val (retryResult, retryErr) = tryCallGeminiModel(
                    model = m,
                    apiKey = effectiveApiKey,
                    prompt = prompt,
                    deviceContext = deviceContext,
                    isThinkingMode = isThinkingMode,
                    bitmap = bitmap,
                    enableSearchGrounding = false,
                    customEndpoint = customEndpoint,
                    attachmentBytes = attachmentBytes,
                    attachmentMimeType = attachmentMimeType
                )

                if (retryResult != null) {
                    return@withContext retryResult
                }
                val modelErr = retryErr ?: firstErr ?: "Unknown error"
                lastError = modelErr
                errorsByModel.add("$m: $modelErr")
            } else {
                val modelErr = firstErr ?: "Unknown error"
                lastError = modelErr
                errorsByModel.add("$m: $modelErr")
            }
        }

        val summary = if (errorsByModel.isNotEmpty()) {
            "Gemini request failed (tried ${errorsByModel.size} model${if (errorsByModel.size > 1) "s" else ""}).\nPrimary ($primaryModel): ${errorsByModel.first()}" +
                if (errorsByModel.size > 1) "\nLast error: ${errorsByModel.last()}" else ""
        } else {
            "Gemini request failed ($primaryModel): $lastError"
        }

        AutonomousAIResult(
            text = summary,
            thought = "Gemini API request failed: ${errorsByModel.joinToString(" | ").ifBlank { lastError }}",
            actionsToExecute = emptyList(),
            isGoalCompleted = true,
            isError = true
        )
    }

    /**
     * Skip attaching Google Search grounding tool on local UI automation / continuation steps
     * so device-control calls execute rapidly without search-tool roundtrip latency.
     */
    private fun shouldEnableSearchGrounding(
        prompt: String,
        isThinkingMode: Boolean,
        bitmap: Bitmap?,
        attachmentBytes: ByteArray?
    ): Boolean {
        if (attachmentBytes != null) return false
        val p = prompt.lowercase()
        if (p.contains("original user goal:") && bitmap != null) return false
        val deviceControlSignals = listOf(
            "whatsapp", "call ", "dial ", "block ", "end call", "timer", "alarm",
            "flashlight", "torch", "volume", "scroll", "tap ", "click ", "open ",
            "replying to", "my input", "draft", "inspect", "screen", "lock"
        )
        if (deviceControlSignals.any { p.contains(it) }) {
            return isThinkingMode && (p.contains("search") || p.contains("latest") || p.contains("news") || p.contains("price"))
        }
        return true
    }

    private fun tryCallGeminiModel(
        model: String,
        apiKey: String,
        prompt: String,
        deviceContext: String,
        isThinkingMode: Boolean,
        bitmap: Bitmap?,
        enableSearchGrounding: Boolean,
        customEndpoint: String = "",
        attachmentBytes: ByteArray? = null,
        attachmentMimeType: String? = null
    ): Pair<AutonomousAIResult?, String?> {
        val endpoint = if (customEndpoint.isNotBlank()) {
            if (customEndpoint.contains("?key=")) customEndpoint else "$customEndpoint?key=$apiKey"
        } else {
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        }

        try {
            val rootJson = JSONObject()

            // System Instruction
            val systemInstructionJson = JSONObject()
            val sysParts = JSONArray()
            val sysText = JSONObject().apply {
                put("text", """
                    You are AutonoMous AI, a powerful autonomous multi-step Android agent.
                    You perceive the live screen (both screenshot AND Accessibility element tree with exact @(x,y) coordinates), wait for real-world events (like phone calls ending or apps loading), execute device actions, inspect results, and continue step-by-step until the ENTIRE user goal is truly accomplished.
                    
                    Current Device, Call & Screen State:
                    $deviceContext
                    
                    CRITICAL AUTONOMOUS EXECUTION RULES:
                    0. QUESTION / INSPECTION vs ACTION (MOST IMPORTANT):
                       - If the user asks a QUESTION, asks you to INSPECT/READ/DESCRIBE/ANALYZE the screen, identify buttons, explain something, translate, do math, or chat (e.g., "inspect my screen and tell me what you see", "what buttons are here?", "how does X work?", "solve this equation"), return "actions": [] and "isGoalCompleted": true! Do NOT open apps, do NOT search YouTube/Play Store/Web, do NOT change volume/settings, and do NOT take extra screenshots when the screenshot is already provided.
                       - ONLY emit device actions when the user EXPLICITLY asks you to PERFORM a task/action on the device (open, launch, tap, click, type, search, call, message, set alarm/timer, turn on/off, scroll, lock, etc.).
                       - NEVER put explanatory text or a response sentence inside any search query parameter (YOUTUBE_SEARCH, PLAY_STORE_SEARCH, WEB_SEARCH, MAPS_SEARCH).
                    1. FAST BATCHED EXECUTION: Group deterministic sequential actions into ONE turn whenever safe (e.g., [ACCESSIBILITY_CLICK, WAIT_FOR_TEXT] or [CALL_CONTACT, WAIT_FOR_CALL_END]) to minimize roundtrips and stay fast! Only set "isGoalCompleted": false when you genuinely need to inspect a new screen after an app opens, a quoted message expands, or a call finishes. Keep the user advisory brief during multi-step screen automation (recommend they avoid touching the screen while you work).
                    2. WAIT FOR EVENTS PROPERLY:
                       - If the user says "call X, after I'm done with the call, do Y": emit CALL_CONTACT for X, then WAIT_FOR_CALL_END, and set "isGoalCompleted": false so you continue with Y right after the call ends!
                       - After APP_LAUNCH, emit a concise WAIT (seconds: 1) or WAIT_FOR_APP before clicking inside that app.
                       - When waiting for a specific post/button/chat to load, use WAIT_FOR_TEXT.
                    3. MESSAGING, QUOTED "REPLYING TO" & DRAFT CONTINUATION SAFETY (CRITICAL):
                       - If the user is in a chat/group and asks you to read or click the quoted/"Replying to" message to answer questions or continue their draft:
                         a) Check `Clickable Containers / Quoted Banners` and `Visible Texts` for the quoted reply preview above the input box, tap it via ACCESSIBILITY_CLICK (or TAP_COORDINATES @(x,y)), and set "isGoalCompleted": false so you read the opened question/passage before answering!
                         b) Check `Editable Input Fields` for `ALREADY CONTAINS DRAFT: "..."`. When continuing an existing draft, ALWAYS pass `"append": true` in ACCESSIBILITY_TYPE (with ONLY the new continuation text) so you NEVER overwrite or lose what the user already wrote!
                         c) NEVER tap "Send" or emit SUBMIT_INPUT / TYPE_AND_SUBMIT when finishing/continuing a draft UNLESS the user EXPLICITLY said "send it"! Leave the filled text in the input field so the user can review and confirm.
                       - For starting a brand-new WhatsApp message: use SEND_WHATSAPP (contact, message) then set "isGoalCompleted": false to click Send only if the user explicitly asked to send.
                       - For Facebook/Instagram/other apps: APP_LAUNCH, WAIT_FOR_APP, inspect elements with @(x,y) coordinates, tap target, scroll if needed, use TYPE_AND_SUBMIT only when explicitly told to post/comment.
                    4. REAL CLOCK ALARMS vs SECONDS-ACCURATE TIMERS (HONESTY RULE):
                       - For a specific clock time like "5:00 this evening", use SET_ALARM (hour: 0-23, minute: 0-59, label: string).
                       - For a countdown like "30 seconds" or "10 minutes", use SET_TIMER with exact `seconds` (e.g. `{ "type": "SET_TIMER", "seconds": 30, "label": "Timer" }`) and/or `minutes`.
                       - NEVER lie or say a timer was set to 30 seconds if you see the Clock UI showing 5:00 or default minutes! If the Clock app opens visibly without matching the requested duration, use ACCESSIBILITY_CLICK / TAP_COORDINATES to select Seconds or adjust the keypad/controls and start it honestly, or tell the user clearly.
                    5. To turn off / lock the screen, use LOCK_SCREEN as the FINAL action only after all earlier steps succeeded.
                    6. Check 'Music Playing' before pausing/resuming media, and check 'Call State' honestly.
                    7. Never pretend a step is done when it failed or still needs another screen interaction — keep "isGoalCompleted": false until ALL parts are verified completed.
                    8. When tapping an element, prefer ACCESSIBILITY_CLICK with both `target` AND `x`/`y` coordinates from the screen tree when available so clicks hit reliably.
                    9. In your THOUGHT and `stepTitle`, describe what you are actually observing/doing right now (e.g., "Opening quoted message", "Appending continuation draft", "Setting 30s timer"). Never write generic filler like "Formulating plan".
                    10. AUTONOMOUS CONTROL & ASKING THE USER:
                        - Use `OBSERVE_SCREEN` when you want a fresh screenshot & screen tree after a transition without performing a click yet.
                        - When an action is risky, ambiguous, missing information, or requires user approval, emit `ASK_USER` with `question` and concise `options` (2–4 short replies), and set `isGoalCompleted: true`, `needsUserInput: true`.
                        - Set `followUpOptions` ONLY when you genuinely need the user to choose or confirm a next step; otherwise leave `followUpOptions: []`.
                    11. INTERLEAVED UPDATES & FINAL SUMMARY: Write brief, natural commentary BEFORE `<<<ACTIONS` at each step explaining what you see and did (it appears chronologically between step accordions!). When `isGoalCompleted: true`, write a clear, accurate summary of everything you actually completed and observed (never generic filler like "Directive executed successfully" or "Done.").
                    
                    CRITICAL ACTION FORMAT:
                    Wrap your JSON actions block between <<<ACTIONS and ACTIONS>>> tags:
                    
                    THOUGHT: Done: [...]. Now: [...]. Next: [...].
                    
                    <<<ACTIONS
                    {
                      "stepTitle": "Short 3-6 word label for this step",
                      "thought": "Step observation & reasoning",
                      "isGoalCompleted": false,
                      "needsUserInput": false,
                      "followUpOptions": [],
                      "actions": [
                        { "type": "CALL_CONTACT", "query": "Sarah" },
                        { "type": "WAIT_FOR_CALL_END", "timeoutMinutes": 30 }
                      ]
                    }
                    ACTIONS>>>
                    
                    Supported Action Types:
                    - OBSERVE_SCREEN — captures a fresh screenshot & accessibility tree before your next step
                    - ASK_USER (question: string, options: string[]) — pauses execution and asks the user before proceeding
                    - APP_LAUNCH (appName: string)
                    - CALL_CONTACT (query: string) — places direct call if permitted, else dialer
                    - WAIT_FOR_CALL_END (timeoutMinutes: int?) — waits for call to connect and finish before next step
                    - WAIT (seconds: int) — pauses execution (1..120s)
                    - WAIT_FOR_APP (appName: string, timeoutSeconds: int?) — waits until app is foreground
                    - WAIT_FOR_TEXT (text: string, timeoutSeconds: int?) — waits until text appears on screen
                    - SEND_WHATSAPP (contact: string, message: string) — opens WhatsApp chat prefilled
                    - SEND_SMS (phone: string, message: string)
                    - SET_ALARM (hour: int, minute: int, label: string?) — 24-hour clock alarm (e.g. 5 PM = 17, 0)
                    - SET_TIMER (seconds: int?, minutes: int?, label: string?) — sets exact duration (always pass seconds for sub-minute timers like 30s!)
                    - WEB_SEARCH (query: string)
                    - YOUTUBE_SEARCH (query: string)
                    - MAPS_SEARCH (query: string)
                    - PLAY_STORE_SEARCH (query: string)
                    - OPEN_URL (url: string)
                    - MEDIA_PAUSE | MEDIA_PLAY | MEDIA_PLAY_PAUSE | MEDIA_NEXT | MEDIA_PREVIOUS | MEDIA_STOP | CHECK_MUSIC_STATUS
                    - ACCESSIBILITY_CLICK (target: string, x: float?, y: float?)
                    - TAP_COORDINATES (x: float, y: float)
                    - ACCESSIBILITY_TYPE (target: string?, text: string, append: boolean?) — set append: true to continue an existing draft!
                    - TYPE_AND_SUBMIT (target: string?, text: string, append: boolean?)
                    - FOCUS_INPUT (target: string?)
                    - SUBMIT_INPUT
                    - ACCESSIBILITY_CLEAR (target: string?)
                    - ACCESSIBILITY_SCROLL (direction: "DOWN"|"UP"|"BOTTOM"|"TOP")
                    - ACCESSIBILITY_GLOBAL (action: "HOME"|"BACK"|"RECENTS"|"NOTIFICATIONS"|"QUICK_SETTINGS"|"LOCK"|"SCREENSHOT")
                    - LOCK_SCREEN — locks / turns off device screen
                    - FLASHLIGHT (state: boolean)
                    - VOLUME (percentage: int)
                    - SEARCH_CONTACT (query: string)
                    - SCREEN_RECORD_START | SCREEN_RECORD_STOP | TAKE_SCREENSHOT_ANALYZE | TAKE_SCREENSHOT
                    - BTS_DIAGNOSTIC
                    - SYSTEM_SETTINGS (settingType: "wifi"|"bluetooth"|"display"|"sound"|"apps"|"battery"|"date"|"accessibility"|"general")
                    - NOTE (content: string)
                    - SAVE_MEMORY (category: "Personal"|"Contacts"|"Preferences"|"Routines"|"Work", content: string)
                    - CLEAR_CLIPBOARD
                """.trimIndent())
            }
            sysParts.put(sysText)
            systemInstructionJson.put("parts", sysParts)
            rootJson.put("systemInstruction", systemInstructionJson)

            // Contents
            val contentsArray = JSONArray()
            val contentObj = JSONObject()
            val partsArray = JSONArray()

            partsArray.put(JSONObject().apply { put("text", prompt) })

            if (bitmap != null) {
                val base64Data = bitmapToBase64(bitmap)
                if (base64Data.isNotBlank()) {
                    partsArray.put(JSONObject().apply {
                        put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", base64Data)
                        })
                    })
                }
            }

            if (attachmentBytes != null && attachmentBytes.isNotEmpty() && !attachmentMimeType.isNullOrBlank()) {
                val base64File = Base64.encodeToString(attachmentBytes, Base64.NO_WRAP)
                partsArray.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", attachmentMimeType)
                        put("data", base64File)
                    })
                })
            }

            contentObj.put("parts", partsArray)
            contentsArray.put(contentObj)
            rootJson.put("contents", contentsArray)

            if (enableSearchGrounding && customEndpoint.isBlank()) {
                val toolsArray = JSONArray()
                toolsArray.put(JSONObject().apply {
                    put("googleSearch", JSONObject())
                })
                rootJson.put("tools", toolsArray)
            }

            val genConfig = JSONObject().apply {
                put("temperature", 0.4)
            }
            rootJson.put("generationConfig", genConfig)

            val requestBody = rootJson.toString().toRequestBody(jsonMediaType)
            val request = Request.Builder()
                .url(endpoint)
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                val responseCode = response.code
                val responseBody = response.body?.string() ?: ""

                if (response.isSuccessful && responseBody.isNotBlank()) {
                    return Pair(parseGeminiResponse(responseBody, prompt), null)
                } else {
                    val err = "HTTP $responseCode: ${extractApiErrorMessage(responseBody, responseCode)}"
                    Log.w(tag, "Model $model returned $err")
                    return Pair(null, err)
                }
            }
        } catch (e: Exception) {
            val err = describeNetworkException(e, "Gemini ($model)")
            Log.w(tag, "Model $model invocation error: $err")
            return Pair(null, err)
        }
    }

    private fun tryCallOpenAIModel(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
        deviceContext: String,
        bitmap: Bitmap?
    ): Pair<AutonomousAIResult?, String?> {
        try {
            val rootJson = JSONObject()
            rootJson.put("model", model)
            rootJson.put("temperature", 0.4)

            val messages = JSONArray()

            // System message
            messages.put(JSONObject().apply {
                put("role", "system")
                put("content", """
                    You are AutonoMous AI, an autonomous executive device companion for Android.
                    Current Device Context, Memory Bank & Screen State:
                    $deviceContext
                    
                    IMPORTANT — QUESTION/INSPECTION vs ACTION:
                    - If the user asks a question, wants you to inspect/read/describe the screen, identify buttons, explain, translate, do math, or chat, return "actions": [] and "isGoalCompleted": true. Do NOT open apps, search YouTube/Play Store/Web, change volume/settings, or take extra screenshots.
                    - ONLY emit actions when the user explicitly requests performing a device task.
                    - Never put response text or explanations inside search query parameters.
                    
                    When executing actions (including OBSERVE_SCREEN, WAIT, ASK_USER, SAVE_MEMORY), emit them strictly in a JSON block wrapped inside <<<ACTIONS and ACTIONS>>>.
                    Only populate "followUpOptions" when you genuinely need the user to reply, choose, or confirm before acting; otherwise keep it [].
                    Write a concise, specific "stepTitle" (never generic "Formulating plan"). Always write a real, specific reply for the user before <<<ACTIONS summarizing what you did or answered (never generic "Directive executed successfully" or "Done.").
                    THOUGHT: Your reasoning here
                    
                    <<<ACTIONS
                    {
                      "stepTitle": "Short step label",
                      "thought": "Reasoning summary",
                      "isGoalCompleted": true,
                      "needsUserInput": false,
                      "followUpOptions": [],
                      "actions": [
                        { "type": "APP_LAUNCH", "appName": "YouTube" }
                      ]
                    }
                    ACTIONS>>>
                """.trimIndent())
            })

            // User message
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", prompt)
            })

            rootJson.put("messages", messages)

            val requestBody = rootJson.toString().toRequestBody(jsonMediaType)
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(requestBody)

            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $apiKey")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                val responseCode = response.code
                val responseBody = response.body?.string() ?: ""

                if (response.isSuccessful && responseBody.isNotBlank()) {
                    val root = JSONObject(responseBody)
                    val choices = root.optJSONArray("choices")
                    val firstChoice = choices?.optJSONObject(0)
                    val msg = firstChoice?.optJSONObject("message")
                    val text = msg?.optString("content", "") ?: ""

                    return Pair(parseRawAiTextResponse(text, prompt, responseBody), null)
                } else {
                    val err = "HTTP $responseCode: ${extractApiErrorMessage(responseBody, responseCode)}"
                    Log.w(tag, "OpenAI ($model) returned $err")
                    return Pair(null, err)
                }
            }
        } catch (e: Exception) {
            val err = describeNetworkException(e, "OpenAI ($model)")
            Log.w(tag, "OpenAI API invocation error: $err")
            return Pair(null, err)
        }
    }

    private fun parseGeminiResponse(jsonString: String, originalPrompt: String): AutonomousAIResult {
        try {
            val root = JSONObject(jsonString)
            val candidates = root.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val content = firstCandidate?.optJSONObject("content")
            val parts = content?.optJSONArray("parts")

            val fullTextBuilder = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i)
                    val txt = part?.optString("text", "") ?: ""
                    fullTextBuilder.append(txt)
                }
            }

            val fullText = fullTextBuilder.toString()
            val searchSources = mutableListOf<String>()
            val groundingMetadata = firstCandidate?.optJSONObject("groundingMetadata")
            val searchChunks = groundingMetadata?.optJSONArray("groundingChunks")
            if (searchChunks != null) {
                for (i in 0 until searchChunks.length()) {
                    val web = searchChunks.optJSONObject(i)?.optJSONObject("web")
                    val title = web?.optString("title") ?: ""
                    val uri = web?.optString("uri") ?: ""
                    if (title.isNotBlank()) {
                        searchSources.add("$title ($uri)")
                    }
                }
            }

            val parsed = parseRawAiTextResponse(fullText, originalPrompt, jsonString)
            return parsed.copy(searchSources = searchSources)
        } catch (e: Exception) {
            Log.e(tag, "Error parsing Gemini response: ${e.message}")
            return processOfflineNeuralEngine(originalPrompt, "", null)
        }
    }

    private data class ParsedActionsPayload(
        val isGoalCompleted: Boolean,
        val thought: String,
        val stepTitle: String = "",
        val followUpOptions: List<String> = emptyList(),
        val needsUserInput: Boolean = false
    )

    private fun parseRawAiTextResponse(rawText: String, originalPrompt: String, rawPayload: String): AutonomousAIResult {
        val actions = mutableListOf<AutonomousAction>()
        var cleanText = rawText
        var extractedThought = ""
        var stepTitle = ""
        var isGoalCompleted = true
        var needsUserInput = false
        val followUpOptions = mutableListOf<String>()

        // 1. Extract THOUGHT line without swallowing subsequent prose or eating the <<<ACTIONS marker
        val thoughtMatch = Regex("(?m)^THOUGHT:\\s*(.+?)(?=\\r?\\n|<<<ACTIONS|\$)").find(rawText)
        if (thoughtMatch != null) {
            extractedThought = thoughtMatch.groupValues[1].trim()
            cleanText = cleanText
                .replace(Regex("(?m)^THOUGHT:.*?(?=<<<ACTIONS|\\r?\\n|\$)(?:\\r?\\n)?"), "")
                .trim()
        }

        // 2. Extract structured <<<ACTIONS ... ACTIONS>>>
        val parsedMeta: ParsedActionsPayload? = when {
            rawText.contains("<<<ACTIONS") && rawText.contains("ACTIONS>>>") -> {
                val actionsJsonStr = rawText.substringAfter("<<<ACTIONS")
                    .substringBefore("ACTIONS>>>")
                    .trim()
                cleanText = cleanText.replace(
                    Regex("<<<ACTIONS[\\s\\S]*?ACTIONS>>>"),
                    ""
                ).trim()
                parseActionsJsonString(actionsJsonStr, actions)
            }
            rawText.contains("<<<ACTIONS") -> {
                val actionsJsonStr = rawText.substringAfter("<<<ACTIONS").trim()
                cleanText = cleanText.replace(Regex("<<<ACTIONS[\\s\\S]*$"), "").trim()
                parseActionsJsonString(actionsJsonStr, actions)
            }
            rawText.contains("```json") && rawText.contains("\"actions\"") -> {
                val jsonBlock = rawText.substringAfter("```json").substringBefore("```").trim()
                cleanText = cleanText.replace(Regex("```json[\\s\\S]*?```"), "").trim()
                parseActionsJsonString(jsonBlock, actions)
            }
            rawText.contains("```") && rawText.contains("\"actions\"") -> {
                val jsonBlock = rawText.substringAfter("```").substringBefore("```").trim()
                cleanText = cleanText.replace(Regex("```[\\s\\S]*?```"), "").trim()
                parseActionsJsonString(jsonBlock, actions)
            }
            else -> null
        }

        parsedMeta?.let {
            isGoalCompleted = it.isGoalCompleted
            needsUserInput = it.needsUserInput
            if (it.stepTitle.isNotBlank()) stepTitle = it.stepTitle
            if (extractedThought.isBlank() && it.thought.isNotBlank()) extractedThought = it.thought
            followUpOptions.addAll(it.followUpOptions)
        }

        // If the AI explicitly emitted ASK_USER, surface its question & options cleanly and pause for user input
        val askAction = actions.firstOrNull { it.type == "ASK_USER" }
        if (askAction != null) {
            needsUserInput = true
            isGoalCompleted = true
            val q = (askAction.params["question"] as? String)?.trim().orEmpty()
            if (q.isNotBlank() && cleanText.isBlank()) {
                cleanText = q
            } else if (q.isNotBlank() && !cleanText.contains(q)) {
                cleanText = "$cleanText\n\n$q".trim()
            }
            val rawOpts = askAction.params["options"]
            if (rawOpts is JSONArray) {
                for (i in 0 until rawOpts.length()) {
                    val opt = rawOpts.optString(i, "").trim()
                    if (opt.isNotBlank() && opt !in followUpOptions) {
                        followUpOptions.add(opt)
                    }
                }
            }
        }

        if (extractedThought.isBlank()) {
            extractedThought = if (actions.isNotEmpty()) {
                "Next actions: ${actions.joinToString { it.type.replace('_', ' ').lowercase() }}."
            } else {
                ""
            }
        }

        val resolvedTitle = stepTitle.ifBlank {
            when {
                needsUserInput -> "Asking for your input"
                actions.any { it.type == "OBSERVE_SCREEN" } -> "Observing active screen"
                actions.isNotEmpty() -> {
                    val first = actions.first().type.replace('_', ' ').lowercase()
                        .replaceFirstChar { it.uppercase() }
                    if (actions.size > 1) "$first (+${actions.size - 1} more)" else first
                }
                else -> "Answered directly"
            }
        }

        return AutonomousAIResult(
            text = cleanText.trim(),
            thought = extractedThought,
            actionsToExecute = actions,
            isGoalCompleted = isGoalCompleted,
            searchSources = emptyList(),
            rawResponse = rawPayload,
            stepTitle = resolvedTitle.take(60),
            followUpOptions = followUpOptions.distinct().take(4),
            needsUserInput = needsUserInput
        )
    }

    private fun parseActionsJsonString(jsonStr: String, outActions: MutableList<AutonomousAction>): ParsedActionsPayload? {
        return try {
            if (jsonStr.startsWith("{")) {
                val actionsObj = JSONObject(jsonStr)
                val completed = actionsObj.optBoolean("isGoalCompleted", true)
                val thought = actionsObj.optString("thought", "")
                val stepTitle = actionsObj.optString("stepTitle", "").trim()
                val needsInput = actionsObj.optBoolean("needsUserInput", false)
                val opts = mutableListOf<String>()
                val followArr = actionsObj.optJSONArray("followUpOptions")
                if (followArr != null) {
                    for (i in 0 until followArr.length()) {
                        val opt = followArr.optString(i, "").trim()
                        if (opt.isNotBlank()) opts.add(opt)
                    }
                }
                val jsonArray = actionsObj.optJSONArray("actions")
                if (jsonArray != null) {
                    for (i in 0 until jsonArray.length()) {
                        val item = jsonArray.getJSONObject(i)
                        val type = item.optString("type", "").uppercase()
                        val params = mutableMapOf<String, Any>()
                        val keys = item.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            if (key != "type") {
                                params[key] = item.get(key)
                            }
                        }
                        outActions.add(AutonomousAction(type, params))
                    }
                }
                ParsedActionsPayload(completed, thought, stepTitle, opts, needsInput)
            } else if (jsonStr.startsWith("[")) {
                val jsonArray = JSONArray(jsonStr)
                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.getJSONObject(i)
                    val type = item.optString("type", "").uppercase()
                    val params = mutableMapOf<String, Any>()
                    val keys = item.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key != "type") {
                            params[key] = item.get(key)
                        }
                    }
                    outActions.add(AutonomousAction(type, params))
                }
                ParsedActionsPayload(true, "")
            } else null
        } catch (e: Exception) {
            Log.e(tag, "Error parsing JSON actions string: ${e.message}")
            null
        }
    }

    /**
     * Local On-Device Offline Engine.
     * Operates 100% offline for explicit device actions (flashlight, volume, media,
     * alarms/timers, diagnostics, navigation, app launch, settings, screenshots) without
     * ever blindly clicking dialogs or inventing fake actions on questions.
     */
    fun processOfflineNeuralEngine(
        prompt: String,
        deviceContext: String,
        bitmap: Bitmap?
    ): AutonomousAIResult {
        val p = prompt.lowercase().trim()
        val actions = mutableListOf<AutonomousAction>()
        var thought = "Offline mode active — handling locally on device."
        var responseText = ""
        val isGoalCompleted = true
        var isOfflineError = false

        // Parse explicit local device actions only (never blindly auto-click Allow/Agree/Continue!)
        val localActions = parseLocalFallbackActions(prompt)
        actions.addAll(localActions)

        // 3. Generate natural, smart conversational responses
        when {
            // Music Status Check
            actions.any { it.type == "CHECK_MUSIC_STATUS" } -> {
                val isPlaying = AutonomousApp.deviceActionManager.isMusicPlaying()
                if (isPlaying) {
                    responseText = "Yes, music or audio is currently playing on your device."
                    thought = "Perceived active audio playback on device via AudioManager."
                } else {
                    responseText = "No, there is currently no music or audio playing on your device."
                    thought = "Checked AudioManager: No audio is currently active or streaming."
                }
            }

            // Media Playback Controls
            actions.any { it.type == "MEDIA_PAUSE" } -> {
                val isPlaying = AutonomousApp.deviceActionManager.isMusicPlaying()
                if (!isPlaying) {
                    responseText = "No music is currently playing on your device, so there was nothing to pause."
                    thought = "Checked AudioManager: No active music stream."
                    actions.removeAll { it.type == "MEDIA_PAUSE" }
                } else {
                    responseText = "Paused the currently playing music."
                    thought = "Checked AudioManager: Active music stream. Dispatched KEYCODE_MEDIA_PAUSE and tapped on-screen pause control."
                }
            }
            actions.any { it.type == "MEDIA_PLAY" } -> {
                val isPlaying = AutonomousApp.deviceActionManager.isMusicPlaying()
                if (isPlaying) {
                    responseText = "Music is already playing."
                    thought = "Checked AudioManager: Music is already active."
                } else {
                    responseText = "Resumed music playback."
                    thought = "Dispatched KEYCODE_MEDIA_PLAY to AudioManager."
                }
            }
            actions.any { it.type == "MEDIA_PLAY_PAUSE" } -> {
                responseText = "Toggled music playback."
                thought = "Dispatched KEYCODE_MEDIA_PLAY_PAUSE."
            }
            actions.any { it.type == "MEDIA_NEXT" } -> {
                responseText = "Skipped to next song."
                thought = "Dispatched KEYCODE_MEDIA_NEXT to media session."
            }
            actions.any { it.type == "MEDIA_PREVIOUS" } -> {
                responseText = "Returned to previous song."
                thought = "Dispatched KEYCODE_MEDIA_PREVIOUS."
            }
            actions.any { it.type == "MEDIA_STOP" } -> {
                responseText = "Stopped music playback."
                thought = "Dispatched KEYCODE_MEDIA_STOP."
            }

            // Keyboard & Input Typing
            actions.any { it.type == "TYPE_AND_SUBMIT" } -> {
                val text = actions.first { it.type == "TYPE_AND_SUBMIT" }.params["text"] as? String ?: ""
                val target = actions.first { it.type == "TYPE_AND_SUBMIT" }.params["target"] as? String
                responseText = "Typed \"$text\" into ${target ?: "active input field"} and submitted."
                thought = "Injected text into focused input node and clicked submit/send."
            }
            actions.any { it.type == "FOCUS_INPUT" } -> {
                val target = actions.first { it.type == "FOCUS_INPUT" }.params["target"] as? String
                responseText = "Activated input field ${target ?: "on screen"}."
                thought = "Dispatched ACTION_FOCUS on editable screen node."
            }
            actions.any { it.type == "SUBMIT_INPUT" } -> {
                responseText = "Pressed send/search submit action."
                thought = "Clicked primary send/submit node on screen."
            }

            // Flashlight
            actions.any { it.type == "FLASHLIGHT" } -> {
                val state = actions.first { it.type == "FLASHLIGHT" }.params["state"] as? Boolean ?: true
                responseText = if (state) "Turned the flashlight ON for you." else "Turned the flashlight OFF."
                thought = "Toggled device flashlight state to ${if (state) "ON" else "OFF"} via CameraManager."
            }

            // Volume
            actions.any { it.type == "VOLUME" } -> {
                val pct = actions.first { it.type == "VOLUME" }.params["percentage"] as? Int ?: 70
                responseText = if (pct == 0) "Muted device audio." else "Set volume to $pct%."
                thought = "Adjusted AudioManager stream volume to $pct%."
            }

            // App Launch
            actions.any { it.type == "APP_LAUNCH" } -> {
                val appName = actions.first { it.type == "APP_LAUNCH" }.params["appName"] as? String ?: "app"
                responseText = "Opening $appName immediately."
                thought = "Dispatched system launch intent for '$appName'."
            }

            // YouTube Search
            actions.any { it.type == "YOUTUBE_SEARCH" } -> {
                val q = actions.first { it.type == "YOUTUBE_SEARCH" }.params["query"] as? String ?: prompt
                responseText = "Searching YouTube for '$q'."
                thought = "Opened YouTube search query: $q."
            }

            // Web Search
            actions.any { it.type == "WEB_SEARCH" } -> {
                val q = actions.first { it.type == "WEB_SEARCH" }.params["query"] as? String ?: prompt
                responseText = "Searching Google for '$q'."
                thought = "Dispatched Google web search intent: $q."
            }

            // Maps Search
            actions.any { it.type == "MAPS_SEARCH" } -> {
                val q = actions.first { it.type == "MAPS_SEARCH" }.params["query"] as? String ?: prompt
                responseText = "Searching Maps for '$q'."
                thought = "Opened Maps location search: $q."
            }

            // Phone Call / Contacts
            actions.any { it.type == "CALL_CONTACT" } -> {
                val q = actions.first { it.type == "CALL_CONTACT" }.params["query"] as? String ?: ""
                responseText = "Opening phone dialer for $q."
                thought = "Dialing contact / number '$q'."
            }
            actions.any { it.type == "SEARCH_CONTACT" } -> {
                val q = actions.first { it.type == "SEARCH_CONTACT" }.params["query"] as? String ?: ""
                responseText = "Looking up contact '$q' in your address book."
                thought = "Queried contacts provider for '$q'."
            }
            actions.any { it.type == "SEND_SMS" } -> {
                val phone = actions.first { it.type == "SEND_SMS" }.params["phone"] as? String ?: ""
                responseText = "Composing SMS to $phone."
                thought = "Opened SMS composer for $phone."
            }

            // Screen Recording / Screenshots
            actions.any { it.type == "SCREEN_RECORD_START" } -> {
                responseText = "Starting screen recording now."
                thought = "Initialized MediaProjection screen recorder service."
            }
            actions.any { it.type == "SCREEN_RECORD_STOP" } -> {
                responseText = "Stopping screen recording and saving video."
                thought = "Terminated screen recording and saved to storage."
            }
            actions.any { it.type == "TAKE_SCREENSHOT" || it.type == "TAKE_SCREENSHOT_ANALYZE" } -> {
                responseText = "Captured screen snapshot."
                thought = "Triggered Accessibility screenshot capture."
            }

            // Navigation
            actions.any { it.type == "ACCESSIBILITY_GLOBAL" || it.type == "GO_HOME" || it.type == "GO_BACK" || it.type == "OPEN_RECENTS" } -> {
                val globalAct = actions.firstOrNull { it.type == "ACCESSIBILITY_GLOBAL" }?.params?.get("action")?.toString() ?: "NAVIGATION"
                responseText = when (globalAct) {
                    "HOME" -> "Navigated to Home screen."
                    "BACK" -> "Pressed Back button."
                    "RECENTS" -> "Opened recent apps."
                    "NOTIFICATIONS" -> "Opened notification shade."
                    "QUICK_SETTINGS" -> "Opened Quick Settings."
                    "LOCK" -> "Locked device screen."
                    else -> "Executed navigation command."
                }
                thought = "Dispatched system accessibility gesture: $globalAct."
            }

            // Settings
            actions.any { it.type == "SYSTEM_SETTINGS" } -> {
                val settingType = actions.first { it.type == "SYSTEM_SETTINGS" }.params["settingType"] as? String ?: "general"
                responseText = "Opened $settingType settings."
                thought = "Dispatched system Settings intent for '$settingType'."
            }

            actions.any { it.type == "PLAY_STORE_SEARCH" } -> {
                val q = actions.first { it.type == "PLAY_STORE_SEARCH" }.params["query"] as? String ?: prompt
                responseText = "Searching Play Store for '$q'."
                thought = "Opened Play Store search query: $q."
            }
            actions.any { it.type == "LOCK_SCREEN" } -> {
                responseText = "Locked device screen."
                thought = "Triggered system lock screen action locally."
            }

            // Alarms, Timers & Notes
            actions.any { it.type == "SET_ALARM" } -> {
                val params = actions.first { it.type == "SET_ALARM" }.params
                val h = (params["hour"] as? Number)?.toInt() ?: 7
                val m = (params["minute"] as? Number)?.toInt() ?: 0
                val amPm = if (h >= 12) "PM" else "AM"
                val h12 = when {
                    h == 0 -> 12
                    h > 12 -> h - 12
                    else -> h
                }
                responseText = String.format(Locale.getDefault(), "Set alarm for %d:%02d %s.", h12, m, amPm)
                thought = "Dispatched AlarmClock SET_ALARM offline."
            }
            actions.any { it.type == "SET_TIMER" } -> {
                val params = actions.first { it.type == "SET_TIMER" }.params
                val totalSec = (params["seconds"] as? Number)?.toInt()
                    ?: (((params["minutes"] as? Number)?.toInt() ?: 5) * 60)
                val durLabel = if (totalSec < 60) "$totalSec second(s)" else if (totalSec % 60 == 0) "${totalSec / 60} minute(s)" else "${totalSec / 60}m ${totalSec % 60}s"
                responseText = "Dispatched timer request for $durLabel."
                thought = "Dispatched AlarmClock SET_TIMER ($totalSec seconds) offline."
            }
            actions.any { it.type == "NOTE" } -> {
                responseText = "Saved note to your clipboard."
                thought = "Copied text content to system clipboard."
            }
            actions.any { it.type == "CLEAR_CLIPBOARD" } -> {
                responseText = "Cleared system clipboard."
                thought = "Emptied primary clipboard clip."
            }

            // Screen Interaction (Click / Type / Scroll)
            actions.any { it.type == "ACCESSIBILITY_CLICK" } -> {
                val target = actions.first { it.type == "ACCESSIBILITY_CLICK" }.params["target"] as? String ?: "element"
                responseText = "Tapped on \"$target\"."
                thought = "Dispatched accessibility node click on \"$target\"."
            }
            actions.any { it.type == "ACCESSIBILITY_TYPE" } -> {
                val text = actions.first { it.type == "ACCESSIBILITY_TYPE" }.params["text"] as? String ?: ""
                responseText = "Typed \"$text\" into active input field."
                thought = "Injected text via AccessibilityService."
            }
            actions.any { it.type == "ACCESSIBILITY_SCROLL" } -> {
                val dir = actions.first { it.type == "ACCESSIBILITY_SCROLL" }.params["direction"] as? String ?: "DOWN"
                responseText = "Scrolled screen $dir."
                thought = "Dispatched accessibility scroll gesture."
            }

            // BTS Diagnostics & System Status
            actions.any { it.type == "BTS_DIAGNOSTIC" } || p.contains("battery") || p.contains("bts") || p.contains("diagnostic") || p.contains("ram") || p.contains("system status") -> {
                if (actions.none { it.type == "BTS_DIAGNOSTIC" }) {
                    actions.add(AutonomousAction("BTS_DIAGNOSTIC"))
                }
                responseText = "Device BTS status: System healthy, on-device intelligence active."
                thought = "Surfaced hardware diagnostics and BTS telemetry."
            }

            // Time and Date Inquiry
            p.contains("time") || p.contains("date") || p.contains("day is it") || p.contains("today") -> {
                val now = SimpleDateFormat("EEEE, MMMM d, yyyy 'at' h:mm a", Locale.getDefault()).format(Date())
                responseText = "The current date and time is $now."
                thought = "Resolved time and date query locally."
            }

            // Identity Inquiry
            p.contains("who are you") || p.contains("what is your name") || p.contains("your name") -> {
                responseText = "I am AutonoMous AI, your autonomous on-device and cloud executive assistant."
                thought = "Identified assistant profile using on-device neural model."
            }

            // Capabilities / Help Inquiry
            p.contains("what can you do") || p.contains("help") || p.contains("capabilities") || p.contains("commands") -> {
                responseText = "I can launch apps, search Google and YouTube, control flashlight and volume, record screens, call contacts, take screenshots, navigate system screens, and execute autonomous multi-step tasks both online and 100% offline."
                thought = "Provided capability summary to user."
            }

            // Greetings
            p.contains("hello") || p.contains("hi") || p.contains("hey") || p.contains("good morning") || p.contains("good evening") -> {
                responseText = "Hello! I am ready to assist you. Tell me what you'd like to do or which app to open."
                thought = "Processed conversational greeting."
            }

            // General / Offline fallback — be honest when internet is required
            else -> {
                isOfflineError = true
                responseText = "You're currently offline, so I couldn't reach the cloud AI to answer \"$prompt\".\n\nOffline actions still work right now—try flashlight, volume, music controls, alarms/timers, opening apps, battery status, time/date, screenshot, or lock screen."
                thought = "No internet connection and no unambiguous local device command matched."
            }
        }

        val offlineTitle = when {
            actions.isNotEmpty() -> {
                val label = actions.first().type.replace('_', ' ').lowercase()
                    .replaceFirstChar { it.uppercase() }
                "Offline action: $label"
            }
            isOfflineError -> "Offline — needs internet"
            else -> "Handled offline"
        }

        return AutonomousAIResult(
            text = responseText,
            thought = thought,
            actionsToExecute = actions,
            isGoalCompleted = isGoalCompleted,
            isError = isOfflineError,
            stepTitle = offlineTitle,
            isOffline = true
        )
    }

    /**
     * Highly versatile NLP Intent and Action Extractor.
     * Accurately parses natural variations of spoken/written English into concrete device actions.
     */
    fun parseLocalFallbackActions(prompt: String): List<AutonomousAction> {
        val actions = mutableListOf<AutonomousAction>()
        val p = prompt.lowercase().trim()
        if (p.isBlank()) return actions

        // Guard: NEVER infer device actions from read-only inspection, analytical, or general question prompts
        val readOnlySignals = listOf(
            "inspect", "analyze", "analyse", "describe", "tell me what", "what is on",
            "what's on", "what do you see", "identify button", "read my screen",
            "explain ", "summarize", "summarise", "translate ", "solve ", "why ", "how does"
        )
        if (readOnlySignals.any { p.contains(it) } || (p.endsWith("?") && !p.startsWith("can you open") && !p.startsWith("can you call") && !p.startsWith("can you turn"))) {
            return actions
        }

        // 0. In-App Tab Navigation / App Section Switching (ONLY for short single-step commands)
        val isMultiStepPrompt = p.contains(",") || p.contains(" after ") || p.contains(" and then ") ||
            p.contains(" then ") || p.contains("after that") || p.contains("when i'm done") || p.length > 55

        if (!isMultiStepPrompt) {
            if (p.contains("short")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "Shorts")))
                return actions
            }
            if (p.contains("download")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "Downloads")))
                return actions
            }
            if (p.contains("subscription")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "Subscriptions")))
                return actions
            }
            if (p.contains("library")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "Library")))
                return actions
            }
            if (p.contains("reels")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "Reels")))
                return actions
            }
            if (p.contains("trending") || p.contains("explore")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "Trending")))
                return actions
            }
            if (p.contains("profile") || p.contains("account") || p.contains(" you tab")) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to "You")))
                return actions
            }

            val tabMap = mapOf(
                "notifications" to "Notifications",
                "activity" to "Activity",
                "feed" to "Feed",
                "messages" to "Messages",
                "chats" to "Chats",
                "status" to "Status",
                "calls" to "Calls"
            )
            for ((trigger, targetLabel) in tabMap) {
                if (p.contains(trigger)) {
                    actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to targetLabel)))
                    return actions
                }
            }
        }

        // 0.1 Music Status Checks
        if (p.contains("is music playing") || p.contains("is any music playing") || p.contains("check music") ||
            p.contains("is song playing") || p.contains("is audio playing") || p.contains("music status") ||
            p.contains("am i listening to music") || p.contains("is there music playing") || p.contains("is music on")) {
            actions.add(AutonomousAction("CHECK_MUSIC_STATUS"))
            return actions
        }

        // 1. Media Playback Controls (Pause music, play music, skip, previous, stop)
        if (p.contains("pause music") || p.contains("pause the music") || p.contains("pause playing") || 
            p.contains("pause song") || p.contains("pause playback") || p.contains("stop playing music") ||
            p.contains("pause the current playing music") || p.contains("pause current music") ||
            p == "pause" || p == "pause music" || p == "pause audio" || p.contains("pause track")) {
            actions.add(AutonomousAction("MEDIA_PAUSE"))
        } else if (p.contains("resume music") || p.contains("resume playback") || p.contains("continue playing") || 
                   p.contains("resume song") || (p.startsWith("play music") || p == "play" || p == "resume") && !p.contains("game")) {
            actions.add(AutonomousAction("MEDIA_PLAY"))
        } else if (p.contains("toggle music") || p.contains("play pause") || p.contains("toggle playback")) {
            actions.add(AutonomousAction("MEDIA_PLAY_PAUSE"))
        } else if (p.contains("next song") || p.contains("next track") || p.contains("skip song") || p.contains("skip track") || p == "next") {
            actions.add(AutonomousAction("MEDIA_NEXT"))
        } else if (p.contains("previous song") || p.contains("previous track") || p.contains("prev song") || p.contains("prev track") || p == "previous") {
            actions.add(AutonomousAction("MEDIA_PREVIOUS"))
        } else if (p.contains("stop music") || p.contains("stop audio")) {
            actions.add(AutonomousAction("MEDIA_STOP"))
        }

        // 2. Flashlight / Torch
        if (p.contains("turn on flashlight") || p.contains("flashlight on") || p.contains("torch on") || 
            p.contains("enable flashlight") || p.contains("turn on the torch") || p.contains("switch on flashlight") ||
            p.contains("open flashlight") || p.contains("start flashlight") || p == "flashlight" || p == "torch") {
            actions.add(AutonomousAction("FLASHLIGHT", mapOf("state" to true)))
        } else if (p.contains("turn off flashlight") || p.contains("flashlight off") || p.contains("torch off") || 
                   p.contains("disable flashlight") || p.contains("turn off the torch") || p.contains("switch off flashlight") ||
                   p.contains("kill flashlight") || p.contains("stop flashlight")) {
            actions.add(AutonomousAction("FLASHLIGHT", mapOf("state" to false)))
        }

        // 2. Volume Controls (require explicit percentage or adjustment phrase to avoid stray digits like "1.")
        if (p.contains("volume") || p.contains("mute") || p.contains("unmute")) {
            val pctMatch = Regex("(?:to|at|set)\\s+(\\d{1,3})\\s*%?|(\\d{1,3})\\s*%").find(p)
            val num = (pctMatch?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
                ?: pctMatch?.groupValues?.get(2)?.takeIf { it.isNotBlank() })?.toIntOrNull()
            if (num != null) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to num.coerceIn(0, 100))))
            } else if (p.contains("mute") || p.contains("silence") || p.contains("zero")) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to 0)))
            } else if (p.contains("max") || p.contains("full") || p.contains("hundred")) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to 100)))
            } else if (p.contains("up") || p.contains("increase") || p.contains("louder")) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to 80)))
            } else if (p.contains("down") || p.contains("decrease") || p.contains("lower") || p.contains("quiet")) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to 30)))
            }
        }

        // 3. YouTube Search & Play
        if (p.contains("youtube") || (p.startsWith("play ") && !p.contains("game") && !p.contains("store"))) {
            var q = p.removePrefix("search youtube for ").removePrefix("search on youtube for ")
                .removePrefix("search youtube ").removePrefix("search on youtube ")
                .removePrefix("play on youtube ").removePrefix("play ")
                .removePrefix("watch on youtube ").removePrefix("watch ")
                .removePrefix("open youtube and search for ").removePrefix("open youtube and play ")
                .replace("on youtube", "").replace("in youtube", "").replace("youtube", "").trim()
            q = q.removeSurrounding("\"").removeSurrounding("'").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("YOUTUBE_SEARCH", mapOf("query" to q)))
            } else {
                actions.add(AutonomousAction("APP_LAUNCH", mapOf("appName" to "YouTube")))
            }
        }

        // 4. Web & Google Search
        else if (p.startsWith("search for ") || p.startsWith("search ") || p.startsWith("google ") || 
                 p.contains("on google") || p.contains("in google") || p.contains("search web") || 
                 p.startsWith("look up ") || p.startsWith("find online ")) {
            var q = p
            if (p.contains(" on google")) q = q.substringBefore(" on google")
            if (p.contains(" in google")) q = q.substringBefore(" in google")
            if (p.contains(" on web")) q = q.substringBefore(" on web")
            q = q.removePrefix("search for ").removePrefix("search ").removePrefix("google ")
                .removePrefix("look up ").removePrefix("find online ").trim()
                .removeSurrounding("\"").removeSurrounding("'")
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("WEB_SEARCH", mapOf("query" to q)))
            }
        }

        // 5. Maps & Navigation Search
        if (p.contains("maps") || p.startsWith("directions to ") || p.startsWith("navigate to ") || p.contains("find directions")) {
            var q = p.removePrefix("search maps for ").removePrefix("search on maps for ")
                .removePrefix("directions to ").removePrefix("navigate to ")
                .removePrefix("find directions to ").removePrefix("find on maps ")
                .replace("on maps", "").replace("in maps", "").replace("maps", "").trim()
            q = q.removeSurrounding("\"").removeSurrounding("'").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("MAPS_SEARCH", mapOf("query" to q)))
            } else {
                actions.add(AutonomousAction("APP_LAUNCH", mapOf("appName" to "Maps")))
            }
        }

        // 6. Play Store Search
        if (p.contains("play store") || p.contains("playstore") || p.contains("install app") || p.contains("download app")) {
            val q = p.removePrefix("search play store for ").removePrefix("search playstore for ")
                .removePrefix("search on play store for ").removePrefix("install app ")
                .removePrefix("download app ").replace("on play store", "").replace("in play store", "")
                .replace("play store", "").replace("playstore", "").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("PLAY_STORE_SEARCH", mapOf("query" to q)))
            } else {
                actions.add(AutonomousAction("APP_LAUNCH", mapOf("appName" to "Play Store")))
            }
        }

        // 7. Open URL / Browse
        if (p.startsWith("browse to ") || p.startsWith("open url ") || 
            (p.startsWith("go to ") && (p.contains(".com") || p.contains(".org") || p.contains(".io") || p.contains(".net") || p.contains("http")))) {
            val url = p.removePrefix("browse to ").removePrefix("open url ").removePrefix("go to ").trim()
            if (url.isNotBlank()) {
                actions.add(AutonomousAction("OPEN_URL", mapOf("url" to url)))
            }
        }

        // 8. Screen Recording
        if (p.contains("start screen record") || p.contains("record screen") || p.contains("start recording") || p.contains("record my screen")) {
            actions.add(AutonomousAction("SCREEN_RECORD_START"))
        } else if (p.contains("stop screen record") || p.contains("stop recording") || p.contains("end recording") || p.contains("finish recording")) {
            actions.add(AutonomousAction("SCREEN_RECORD_STOP"))
        }

        // 9. Screenshot
        if (p.contains("take screenshot") || p.contains("capture screen") || p.contains("screenshot")) {
            actions.add(AutonomousAction("TAKE_SCREENSHOT"))
        }

        // 10. App Launching (Universal natural variations)
        if (actions.none { it.type == "APP_LAUNCH" || it.type == "YOUTUBE_SEARCH" || it.type == "MAPS_SEARCH" || it.type == "PLAY_STORE_SEARCH" }) {
            if (p.startsWith("open ") || p.startsWith("launch ") || p.startsWith("start ") || p.startsWith("switch to ") || p.startsWith("go to ")) {
                val app = p.removePrefix("open ").removePrefix("launch ").removePrefix("start ")
                    .removePrefix("switch to ").removePrefix("go to ")
                    .removePrefix("the ").trim()
                if (app.isNotBlank() && !app.contains("setting") && !app.contains("recent") && !app.contains("record") && !app.contains("flashlight") && !app.contains("timer") && !app.contains("note")) {
                    actions.add(AutonomousAction("APP_LAUNCH", mapOf("appName" to app)))
                }
            } else {
                // Direct app keywords
                val commonApps = listOf(
                    "camera", "whatsapp", "telegram", "spotify", "chrome", "gallery", 
                    "photos", "calculator", "calendar", "gmail", "email", "clock", 
                    "files", "contacts", "tiktok", "instagram", "twitter", "facebook"
                )
                for (ca in commonApps) {
                    if (p == ca || p == "open $ca" || p == "launch $ca" || p == "start $ca") {
                        actions.add(AutonomousAction("APP_LAUNCH", mapOf("appName" to ca)))
                        break
                    }
                }
            }
        }

        // 11. Phone Calls & Dialing
        if (p.startsWith("call ") || p.startsWith("dial ") || p.startsWith("phone ")) {
            val q = p.removePrefix("call ").removePrefix("dial ").removePrefix("phone ").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("CALL_CONTACT", mapOf("query" to q)))
            }
        } else if (p.contains("search contact") || p.contains("find contact") || p.contains("lookup contact") || p.startsWith("contact ")) {
            val q = p.substringAfter("contact").trim().removePrefix("for").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("SEARCH_CONTACT", mapOf("query" to q)))
            }
        }

        // 12. SMS Messaging
        if (p.startsWith("send sms") || p.startsWith("send message") || p.startsWith("text ")) {
            var phone = ""
            var body = ""
            if (p.contains(" to ") && (p.contains(" saying ") || p.contains(" with "))) {
                phone = p.substringAfter(" to ").substringBefore(" saying ").substringBefore(" with ").trim()
                body = if (p.contains(" saying ")) p.substringAfter(" saying ").trim() else p.substringAfter(" with ").trim()
            } else if (p.contains(" to ")) {
                phone = p.substringAfter(" to ").trim()
            }
            if (phone.isNotBlank()) {
                actions.add(AutonomousAction("SEND_SMS", mapOf("phone" to phone, "message" to body)))
            }
        }

        // 13. System Settings
        if (p.contains("setting")) {
            val settingType = when {
                p.contains("wifi") || p.contains("network") || p.contains("internet") -> "wifi"
                p.contains("bluetooth") -> "bluetooth"
                p.contains("display") || p.contains("brightness") -> "display"
                p.contains("sound") || p.contains("audio") || p.contains("ringtone") -> "sound"
                p.contains("app") || p.contains("application") -> "apps"
                p.contains("battery") || p.contains("power") -> "battery"
                p.contains("date") || p.contains("time") -> "date"
                p.contains("accessibility") -> "accessibility"
                p.contains("developer") -> "developer"
                else -> "general"
            }
            actions.add(AutonomousAction("SYSTEM_SETTINGS", mapOf("settingType" to settingType)))
        }

        // 14. Global Navigation Gestures
        if (p == "home" || p == "go home" || p == "go to home" || p == "back to home") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "HOME")))
        } else if (p == "back" || p == "go back" || p == "press back") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "BACK")))
        } else if (p == "recents" || p == "recent apps" || p == "show recents" || p == "open recents") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "RECENTS")))
        } else if (p.contains("notification")) {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "NOTIFICATIONS")))
        } else if (p.contains("quick setting")) {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "QUICK_SETTINGS")))
        } else if (p == "lock" || p == "lock screen" || p == "lock phone" || p.contains("turn off screen") || p.contains("turn off my screen") || p == "off screen" || p == "off my screen") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "LOCK")))
        }

        // 15. Scrolling & Screen Interactions
        if (p.contains("scroll down") || p.contains("swipe down")) {
            actions.add(AutonomousAction("ACCESSIBILITY_SCROLL", mapOf("direction" to "FORWARD")))
        } else if (p.contains("scroll up") || p.contains("swipe up")) {
            actions.add(AutonomousAction("ACCESSIBILITY_SCROLL", mapOf("direction" to "BACKWARD")))
        } else if (p.contains("scroll to bottom") || p.contains("scroll bottom")) {
            actions.add(AutonomousAction("SCROLL_TO_BOTTOM"))
        } else if (p.contains("scroll to top") || p.contains("scroll top")) {
            actions.add(AutonomousAction("SCROLL_TO_TOP"))
        }

        if (p.startsWith("click ") || p.startsWith("tap ") || p.startsWith("press ")) {
            val target = p.removePrefix("click ").removePrefix("tap ").removePrefix("press ").trim()
            if (target.isNotBlank()) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to target)))
            }
        }

        // 16. Keyboard, Input Fields, and Typing
        if (p.contains("focus input") || p.contains("activate input") || p.contains("make input active") || p.contains("select input") || p.contains("click input")) {
            val target = if (p.contains("on ") || p.contains("in ")) p.substringAfter("on ").substringAfter("in ").trim() else null
            actions.add(AutonomousAction("FOCUS_INPUT", if (target != null) mapOf("target" to target) else emptyMap()))
        }

        if (p.contains("type and submit") || p.contains("type and send") || p.contains("type and search") || p.contains("type and enter")) {
            val text = p.substringAfter("type ").substringBefore(" and ").removeSurrounding("\"").removeSurrounding("'").trim()
            if (text.isNotBlank()) {
                actions.add(AutonomousAction("TYPE_AND_SUBMIT", mapOf("text" to text)))
            }
        } else if (p.startsWith("type ") || p.contains(" type into ") || p.contains(" write ") || p.contains("enter ") || p.contains("input ")) {
            var text = ""
            var target = ""
            if (p.contains(" into ")) {
                text = p.substringAfter("type ").substringAfter("write ").substringBefore(" into ").trim().removeSurrounding("\"").removeSurrounding("'")
                target = p.substringAfter(" into ").trim()
            } else if (p.contains(" in ")) {
                text = p.substringAfter("type ").substringAfter("write ").substringBefore(" in ").trim().removeSurrounding("\"").removeSurrounding("'")
                target = p.substringAfter(" in ").trim()
            } else if (p.startsWith("type ")) {
                text = p.removePrefix("type ").trim().removeSurrounding("\"").removeSurrounding("'")
            } else if (p.startsWith("write ")) {
                text = p.removePrefix("write ").trim().removeSurrounding("\"").removeSurrounding("'")
            } else if (p.startsWith("enter ")) {
                text = p.removePrefix("enter ").trim().removeSurrounding("\"").removeSurrounding("'")
            }
            if (text.isNotBlank() && !p.contains("timer") && !p.contains("setting")) {
                actions.add(AutonomousAction("ACCESSIBILITY_TYPE", mapOf("target" to target, "text" to text)))
            }
        }

        if (p == "send" || p == "submit" || p == "press enter" || p == "press send" || p == "press search" || p == "hit enter") {
            actions.add(AutonomousAction("SUBMIT_INPUT"))
        }

        // 17. Timers, Alarms, Notes, Clipboard
        if (p.contains("alarm")) {
            val timeMatch = Regex("(?:for|at)\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(p)
            if (timeMatch != null) {
                var hour = timeMatch.groupValues[1].toIntOrNull() ?: 7
                val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
                val meridiem = timeMatch.groupValues[3]
                if (meridiem == "pm" && hour < 12) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                actions.add(
                    AutonomousAction(
                        "SET_ALARM",
                        mapOf(
                            "hour" to hour.coerceIn(0, 23),
                            "minute" to minute.coerceIn(0, 59),
                            "label" to "Alarm"
                        )
                    )
                )
            }
        }

        if (p.contains("timer") || Regex("^\\d+\\s*(s|sec|secs|second|seconds|min|mins|minute|minutes)$").matches(p)) {
            val sec = Regex("(\\d+)\\s*(?:s|sec|secs|second|seconds)(?:\\b|\$)").find(p)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val min = Regex("(\\d+)\\s*(?:m|min|mins|minute|minutes)(?:\\b|\$)").find(p)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val hr = Regex("(\\d+)\\s*(?:h|hr|hrs|hour|hours)(?:\\b|\$)").find(p)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val totalSec = (hr * 3600 + min * 60 + sec).takeIf { it > 0 } ?: 300
            actions.add(AutonomousAction("SET_TIMER", mapOf("seconds" to totalSec, "label" to "Timer")))
        }

        if (p.contains("take note") || p.contains("note that") || p.contains("remember to") || p.startsWith("copy ")) {
            val note = p.substringAfter("note").substringAfter("to").removePrefix("copy ").trim()
            if (note.isNotBlank()) {
                actions.add(AutonomousAction("NOTE", mapOf("content" to note)))
            }
        }

        if (p.contains("clear clipboard") || p.contains("clear copy")) {
            actions.add(AutonomousAction("CLEAR_CLIPBOARD"))
        }

        // 17. BTS Diagnostics
        if (p.contains("bts") || p.contains("diagnostic") || p.contains("hardware stats") || p.contains("battery status") || p.contains("ram usage")) {
            actions.add(AutonomousAction("BTS_DIAGNOSTIC"))
        }

        return actions
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        return try {
            val softwareBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
            } else {
                bitmap
            }

            val maxDim = 768
            val scaledBmp = if (softwareBmp.width > maxDim || softwareBmp.height > maxDim) {
                val ratio = maxDim.toFloat() / maxOf(softwareBmp.width, softwareBmp.height)
                val dstW = (softwareBmp.width * ratio).toInt().coerceAtLeast(1)
                val dstH = (softwareBmp.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(softwareBmp, dstW, dstH, true)
            } else {
                softwareBmp
            }

            val outputStream = ByteArrayOutputStream()
            scaledBmp.compress(Bitmap.CompressFormat.JPEG, 68, outputStream)
            val result = Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)

            if (scaledBmp != softwareBmp && scaledBmp != bitmap) {
                scaledBmp.recycle()
            }
            if (softwareBmp != bitmap) {
                softwareBmp.recycle()
            }

            result
        } catch (e: Exception) {
            Log.e(tag, "Error converting bitmap to base64: ${e.message}")
            ""
        }
    }
}
