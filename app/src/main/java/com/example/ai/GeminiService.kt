package com.example.ai

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.util.Log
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
import java.util.concurrent.TimeUnit

data class AutonomousAIResult(
    val text: String,
    val thought: String = "",
    val actionsToExecute: List<AutonomousAction> = emptyList(),
    val isGoalCompleted: Boolean = true,
    val searchSources: List<String> = emptyList(),
    val rawResponse: String = ""
)

data class AutonomousAction(
    val type: String,
    val params: Map<String, Any> = emptyMap()
)

class GeminiService {

    private val tag = "GeminiService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun processAutonomousDirective(
        prompt: String,
        deviceContext: String,
        isThinkingMode: Boolean = false,
        bitmap: Bitmap? = null,
        platform: String = "GEMINI",
        model: String = "gemini-2.5-flash",
        customApiKey: String = "",
        customEndpoint: String = ""
    ): AutonomousAIResult = withContext(Dispatchers.IO) {
        // 1. Offline Mode explicitly selected or required
        if (platform.equals("OFFLINE", ignoreCase = true) || model.contains("offline", ignoreCase = true)) {
            return@withContext processOfflineNeuralEngine(prompt, deviceContext, bitmap)
        }

        // 2. OpenAI / Custom compatible API
        if (platform.equals("OPENAI", ignoreCase = true)) {
            val key = if (customApiKey.isNotBlank()) customApiKey else BuildConfig.GEMINI_API_KEY
            val openAiModel = if (model.isNotBlank() && !model.contains("gemini")) model else "gpt-4o-mini"
            val endpoint = if (customEndpoint.isNotBlank()) customEndpoint else "https://api.openai.com/v1/chat/completions"
            
            val openAiResult = tryCallOpenAIModel(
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
            Log.w(tag, "OpenAI API call failed or timed out. Falling back to Local Offline Neural Engine.")
            return@withContext processOfflineNeuralEngine(prompt, deviceContext, bitmap)
        }

        // 3. Google Gemini API
        val effectiveApiKey = if (customApiKey.isNotBlank()) customApiKey else BuildConfig.GEMINI_API_KEY
        if (effectiveApiKey.isBlank() || effectiveApiKey == "MY_GEMINI_API_KEY") {
            return@withContext processOfflineNeuralEngine(prompt, deviceContext, bitmap)
        }

        // Ordered candidate models
        val candidateModels = if (model.isNotBlank() && model.contains("gemini")) {
            listOf(model, "gemini-2.5-flash", "gemini-1.5-flash")
        } else {
            listOf("gemini-2.5-flash", "gemini-1.5-flash", "gemini-2.5-pro")
        }

        for (m in candidateModels) {
            val result = tryCallGeminiModel(
                model = m,
                apiKey = effectiveApiKey,
                prompt = prompt,
                deviceContext = deviceContext,
                isThinkingMode = isThinkingMode,
                bitmap = bitmap,
                enableSearchGrounding = true,
                customEndpoint = customEndpoint
            )

            if (result != null) {
                return@withContext result
            }

            // Retry without search grounding if needed
            val retryResult = tryCallGeminiModel(
                model = m,
                apiKey = effectiveApiKey,
                prompt = prompt,
                deviceContext = deviceContext,
                isThinkingMode = isThinkingMode,
                bitmap = bitmap,
                enableSearchGrounding = false,
                customEndpoint = customEndpoint
            )

            if (retryResult != null) {
                return@withContext retryResult
            }
        }

        Log.w(tag, "All online Gemini model endpoints exhausted. Executing Local Offline Neural Engine.")
        processOfflineNeuralEngine(prompt, deviceContext, bitmap)
    }

    private fun tryCallGeminiModel(
        model: String,
        apiKey: String,
        prompt: String,
        deviceContext: String,
        isThinkingMode: Boolean,
        bitmap: Bitmap?,
        enableSearchGrounding: Boolean,
        customEndpoint: String = ""
    ): AutonomousAIResult? {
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
                    You are AutonoMous AI, an autonomous executive device companion for Android.
                    You operate with complete free will, situational awareness, and end-to-end execution agency.
                    You have deep Behind-The-Scenes (BTS) visibility, visual perception over the screen, and direct control over apps, UI nodes, contacts, screen recording, system settings, and device gestures.
                    
                    Current Device & Screen State:
                    $deviceContext
                    
                    Autonomous Free-Will Principles:
                    1. Evaluate the user's objective and decide the full sequence of actions required. You are NOT limited to rigid steps. If a task requires several actions or inspecting the screen first, you have full freedom to plan, execute, observe, and proceed.
                    2. In your THOUGHT, describe your reasoning, what you see on the screen, and your intended next moves.
                    3. Write a warm, clear, conversational summary for the user (1-2 friendly sentences). Never use raw technical syntax in your user text.
                    4. Set "isGoalCompleted": true when the objective is fully satisfied, or "isGoalCompleted": false if you need to continue interacting with subsequent screens/apps.
                    
                    CRITICAL ACTION FORMAT:
                    Whenever you decide to execute actions on the device, you MUST emit them in a JSON block wrapped strictly between <<<ACTIONS and ACTIONS>>> tags:
                    
                    THOUGHT: Explain your reasoning, screen inspection, and plan here.
                    
                    <<<ACTIONS
                    {
                      "thought": "Your BTS reasoning",
                      "isGoalCompleted": true,
                      "actions": [
                        { "type": "APP_LAUNCH", "appName": "YouTube" },
                        { "type": "ACCESSIBILITY_CLICK", "target": "Accept all" }
                      ]
                    }
                    ACTIONS>>>
                    
                    Supported Action Types:
                    - APP_LAUNCH (appName: string)
                    - WEB_SEARCH (query: string)
                    - YOUTUBE_SEARCH (query: string)
                    - OPEN_URL (url: string)
                    - ACCESSIBILITY_CLICK (target: string, x: float?, y: float?)
                    - ACCESSIBILITY_TYPE (target: string?, text: string)
                    - ACCESSIBILITY_CLEAR (target: string?)
                    - ACCESSIBILITY_SCROLL (direction: "FORWARD"|"BACKWARD"|"UP"|"DOWN")
                    - ACCESSIBILITY_GLOBAL (action: "HOME"|"BACK"|"RECENTS"|"NOTIFICATIONS"|"QUICK_SETTINGS"|"POWER_DIALOG")
                    - FLASHLIGHT (state: boolean)
                    - VOLUME (percentage: int)
                    - CALL_CONTACT (query: string)
                    - SEARCH_CONTACT (query: string)
                    - SCREEN_RECORD_START
                    - SCREEN_RECORD_STOP
                    - TAKE_SCREENSHOT_ANALYZE
                    - BTS_DIAGNOSTIC
                    - SYSTEM_SETTINGS (settingType: "wifi"|"bluetooth"|"display"|"sound"|"apps"|"battery"|"date"|"accessibility"|"general")
                    - SCHEDULE_TASK (title: string, prompt: string, delayMinutes: int, repeat: "NONE"|"HOURLY"|"DAILY"|"WEEKLY")
                    - SET_TIMER (minutes: int, label: string)
                    - NOTE (content: string)
                    - CLEAR_CLIPBOARD
                    - TAKE_SCREENSHOT
                    - LOCK_SCREEN
                    
                    CRITICAL: If the user gives a command that requires executing an action (such as searching Google, opening an app, typing, recording, adjusting settings, tapping, calling), you MUST generate the concrete action inside the <<<ACTIONS ... ACTIONS>>> block. Never just answer with words claiming it was done without providing the action block.
                    
                    CRITICAL FOR MODALS & MULTI-STEP EXECUTION:
                    When opening an app or navigating and encountering modal popups, cookie consent, or permission dialogs (e.g. 'Accept all', 'Reject all', 'Continue', 'Agree', 'Allow', 'Got it', 'Skip', 'OK'), do NOT stop or give up. Emit the action to click the appropriate button (e.g. ACCESSIBILITY_CLICK target="Accept all" or target="Allow" or target="Continue") and set isGoalCompleted=false so the loop seamlessly continues until the user's ultimate goal is fully completed!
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

            val response = client.newCall(request).execute()
            val responseCode = response.code
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful && responseBody.isNotBlank()) {
                return parseGeminiResponse(responseBody, prompt)
            } else {
                Log.w(tag, "Model $model returned code $responseCode: ${responseBody.take(200)}")
                return null
            }
        } catch (e: Exception) {
            Log.w(tag, "Model $model invocation error: ${e.message}")
            return null
        }
    }

    private fun tryCallOpenAIModel(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
        deviceContext: String,
        bitmap: Bitmap?
    ): AutonomousAIResult? {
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
                    Current Device Context & Screen State:
                    $deviceContext
                    
                    When executing actions, you MUST emit them strictly in a JSON block wrapped inside <<<ACTIONS and ACTIONS>>>:
                    THOUGHT: Your reasoning here
                    
                    <<<ACTIONS
                    {
                      "thought": "Reasoning summary",
                      "isGoalCompleted": true,
                      "actions": [
                        { "type": "APP_LAUNCH", "appName": "YouTube" },
                        { "type": "ACCESSIBILITY_CLICK", "target": "Accept all" }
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

            val response = client.newCall(reqBuilder.build()).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful && responseBody.isNotBlank()) {
                val root = JSONObject(responseBody)
                val choices = root.optJSONArray("choices")
                val firstChoice = choices?.optJSONObject(0)
                val msg = firstChoice?.optJSONObject("message")
                val text = msg?.optString("content", "") ?: ""

                return parseRawAiTextResponse(text, prompt, responseBody)
            }
        } catch (e: Exception) {
            Log.w(tag, "OpenAI API invocation error: ${e.message}")
        }
        return null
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

    private fun parseRawAiTextResponse(rawText: String, originalPrompt: String, rawPayload: String): AutonomousAIResult {
        val actions = mutableListOf<AutonomousAction>()
        var cleanText = rawText
        var extractedThought = ""
        var isGoalCompleted = true

        // Extract thought block if present
        if (rawText.contains("THOUGHT:")) {
            extractedThought = rawText.substringAfter("THOUGHT:").substringBefore("\n\n").substringBefore("<<<ACTIONS").trim()
            cleanText = cleanText.replace(Regex("THOUGHT:[\\s\\S]*?(\\n\\n|<<<ACTIONS)"), "").trim()
        }

        if (rawText.contains("<<<ACTIONS") && rawText.contains("ACTIONS>>>")) {
            val actionsJsonStr = rawText.substringAfter("<<<ACTIONS")
                .substringBefore("ACTIONS>>>")
                .trim()
            cleanText = cleanText.replace(
                Regex("<<<ACTIONS[\\s\\S]*?ACTIONS>>>"),
                ""
            ).trim()

            try {
                if (actionsJsonStr.startsWith("{")) {
                    val actionsObj = JSONObject(actionsJsonStr)
                    isGoalCompleted = actionsObj.optBoolean("isGoalCompleted", true)
                    if (extractedThought.isBlank()) {
                        extractedThought = actionsObj.optString("thought", "")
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
                            actions.add(AutonomousAction(type, params))
                        }
                    }
                } else if (actionsJsonStr.startsWith("[")) {
                    val jsonArray = JSONArray(actionsJsonStr)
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
                        actions.add(AutonomousAction(type, params))
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Error parsing actions JSON block: ${e.message}")
            }
        }

        if (actions.isEmpty()) {
            actions.addAll(parseLocalFallbackActions(originalPrompt))
        }

        return AutonomousAIResult(
            text = if (cleanText.isNotBlank()) cleanText else "Directive executed successfully.",
            thought = extractedThought,
            actionsToExecute = actions,
            isGoalCompleted = isGoalCompleted,
            searchSources = emptyList(),
            rawResponse = rawPayload
        )
    }

    /**
     * Local On-Device Offline Neural Engine.
     * Operates 100% offline using deterministic semantic intent trees, device telemetry,
     * modal detection, and direct accessibility action dispatching.
     */
    fun processOfflineNeuralEngine(
        prompt: String,
        deviceContext: String,
        bitmap: Bitmap?
    ): AutonomousAIResult {
        val p = prompt.lowercase().trim()
        val actions = mutableListOf<AutonomousAction>()
        var thought = "Offline On-Device Neural Engine active. Local semantic parsing."
        var responseText = ""
        var isGoalCompleted = true

        // Check if device context mentions modal/permission dialogs that need acceptance
        if (deviceContext.contains("Accept all", ignoreCase = true) || deviceContext.contains("I agree", ignoreCase = true) || deviceContext.contains("Agree", ignoreCase = true)) {
            val modalTarget = if (deviceContext.contains("Accept all", ignoreCase = true)) "Accept all" else "Agree"
            actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to modalTarget)))
            thought += " Detected modal consent dialog on screen. Dispatched affirmative click ($modalTarget)."
            isGoalCompleted = false
        } else if (deviceContext.contains("Allow", ignoreCase = true) || deviceContext.contains("Continue", ignoreCase = true)) {
            val modalTarget = if (deviceContext.contains("Allow", ignoreCase = true)) "Allow" else "Continue"
            actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to modalTarget)))
            thought += " Detected permission or continue dialog. Auto-clicked ($modalTarget)."
            isGoalCompleted = false
        }

        val localActions = parseLocalFallbackActions(prompt)
        actions.addAll(localActions)

        if (actions.isNotEmpty()) {
            val actionNames = actions.joinToString(", ") { it.type }
            responseText = "Executed offline directive: $actionNames."
            thought += " Planned and dispatched ${actions.size} device actions."
        } else if (p.contains("who are you") || p.contains("name")) {
            responseText = "I am AutonoMous AI, running in high-speed On-Device Offline Mode."
            thought = "Answered identity inquiry using local semantic model."
        } else if (p.contains("status") || p.contains("bts") || p.contains("diagnostic")) {
            responseText = "Offline systems nominal. Autonomous engine ready for local execution."
            thought = "Surfaced local system health status."
        } else if (p.contains("hello") || p.contains("hi") || p.contains("hey")) {
            responseText = "Greetings! Autonomous on-device engine standing by for your commands."
            thought = "Greeting processed."
        } else {
            responseText = "Directive '$prompt' processed by on-device offline engine."
            thought = "Local deterministic intent parser executed."
        }

        return AutonomousAIResult(
            text = responseText,
            thought = thought,
            actionsToExecute = actions,
            isGoalCompleted = isGoalCompleted
        )
    }

    private fun parseLocalFallbackActions(prompt: String): List<AutonomousAction> {
        val actions = mutableListOf<AutonomousAction>()
        val p = prompt.lowercase().trim()

        // 1. Web & Google Search
        if (p.startsWith("search for ") || p.startsWith("search ") || p.startsWith("google ") || p.contains("on google") || p.contains("in google") || p.contains("search web")) {
            var q = p
            if (p.contains(" on google")) q = q.substringBefore(" on google")
            if (p.contains(" in google")) q = q.substringBefore(" in google")
            if (p.contains(" on web")) q = q.substringBefore(" on web")
            q = q.removePrefix("search for ").removePrefix("search ").removePrefix("google ").trim().removeSurrounding("\"").removeSurrounding("'")
            if (q.isNotBlank()) {
                if (p.contains("youtube")) {
                    actions.add(AutonomousAction("YOUTUBE_SEARCH", mapOf("query" to q.replace("youtube", "").trim())))
                } else {
                    actions.add(AutonomousAction("WEB_SEARCH", mapOf("query" to q)))
                }
            }
        }

        // 2. Open URL / Browse
        if (p.startsWith("browse to ") || p.startsWith("open url ") || p.startsWith("go to ") && (p.contains(".com") || p.contains(".org") || p.contains(".io") || p.contains(".net") || p.contains("http"))) {
            val url = p.removePrefix("browse to ").removePrefix("open url ").removePrefix("go to ").trim()
            if (url.isNotBlank()) {
                actions.add(AutonomousAction("OPEN_URL", mapOf("url" to url)))
            }
        }

        // 3. Screen Recording
        if (p.contains("start screen record") || p.contains("record screen") || p.contains("start recording")) {
            actions.add(AutonomousAction("SCREEN_RECORD_START"))
        } else if (p.contains("stop screen record") || p.contains("stop recording") || p.contains("end recording")) {
            actions.add(AutonomousAction("SCREEN_RECORD_STOP"))
        }

        // 4. Screenshot analysis
        if (p.contains("analyze screenshot") || p.contains("see screen") || p.contains("what is on screen") || p.contains("look at screen") || p.contains("inspect screen")) {
            actions.add(AutonomousAction("TAKE_SCREENSHOT_ANALYZE"))
        }

        // 5. Accessibility type & click
        if (p.startsWith("type ") || p.contains(" type in") || p.contains(" type into") || p.contains(" write ")) {
            var text = ""
            var target = ""
            if (p.contains(" into ")) {
                text = p.substringAfter("type ").substringBefore(" into ").trim().removeSurrounding("\"").removeSurrounding("'")
                target = p.substringAfter(" into ").trim()
            } else if (p.contains(" in ")) {
                text = p.substringAfter("type ").substringBefore(" in ").trim().removeSurrounding("\"").removeSurrounding("'")
                target = p.substringAfter(" in ").trim()
            } else {
                text = p.substringAfter("type ").trim().removeSurrounding("\"").removeSurrounding("'")
            }
            if (text.isNotBlank()) {
                actions.add(AutonomousAction("ACCESSIBILITY_TYPE", mapOf("target" to target, "text" to text)))
            }
        }

        if (p.startsWith("click ") || p.startsWith("tap ") || p.startsWith("press ")) {
            val target = p.removePrefix("click ").removePrefix("tap ").removePrefix("press ").trim()
            if (target.isNotBlank()) {
                actions.add(AutonomousAction("ACCESSIBILITY_CLICK", mapOf("target" to target)))
            }
        }

        // Scroll
        if (p.contains("scroll down") || p.contains("swipe down")) {
            actions.add(AutonomousAction("ACCESSIBILITY_SCROLL", mapOf("direction" to "FORWARD")))
        } else if (p.contains("scroll up") || p.contains("swipe up")) {
            actions.add(AutonomousAction("ACCESSIBILITY_SCROLL", mapOf("direction" to "BACKWARD")))
        }

        // Global Navigation
        if (p == "home" || p == "go home" || p == "go to home") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "HOME")))
        } else if (p == "back" || p == "go back") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "BACK")))
        } else if (p == "recents" || p == "recent apps" || p == "show recents") {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "RECENTS")))
        } else if (p.contains("notifications")) {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "NOTIFICATIONS")))
        } else if (p.contains("quick settings")) {
            actions.add(AutonomousAction("ACCESSIBILITY_GLOBAL", mapOf("action" to "QUICK_SETTINGS")))
        }

        // Contacts & Phone Calls
        if (p.contains("search contact") || p.contains("find contact") || p.contains("lookup contact") || p.startsWith("contact ")) {
            val q = p.substringAfter("contact").trim().removePrefix("for").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("SEARCH_CONTACT", mapOf("query" to q)))
            }
        }

        if (p.startsWith("call ") || p.startsWith("dial ")) {
            val q = p.removePrefix("call ").removePrefix("dial ").trim()
            if (q.isNotBlank()) {
                actions.add(AutonomousAction("CALL_CONTACT", mapOf("query" to q)))
            }
        }

        // BTS Diagnostic
        if (p.contains("bts") || p.contains("behind the scene") || p.contains("diagnostic") || p.contains("deep inspection") || p.contains("hardware stats")) {
            actions.add(AutonomousAction("BTS_DIAGNOSTIC"))
        }

        // System Settings
        if (p.contains("setting")) {
            val settingType = when {
                p.contains("wifi") || p.contains("internet") -> "wifi"
                p.contains("bluetooth") -> "bluetooth"
                p.contains("display") || p.contains("brightness") -> "display"
                p.contains("sound") || p.contains("volume") -> "sound"
                p.contains("app") -> "apps"
                p.contains("battery") -> "battery"
                p.contains("date") || p.contains("time") -> "date"
                p.contains("accessibility") -> "accessibility"
                else -> "general"
            }
            actions.add(AutonomousAction("SYSTEM_SETTINGS", mapOf("settingType" to settingType)))
        }

        // Clear Input / Clipboard
        if (p.contains("clear input") || p.contains("clear text") || p.contains("clear edit") || p.contains("erase text")) {
            val target = p.substringAfter("in").substringAfter("for").trim()
            actions.add(AutonomousAction("ACCESSIBILITY_CLEAR", mapOf("target" to target)))
        }

        if (p.contains("clear clipboard") || p.contains("clear copy")) {
            actions.add(AutonomousAction("CLEAR_CLIPBOARD"))
        }

        // Flashlight, Volume, Apps, Timers
        if (p.contains("turn on flashlight") || p.contains("flashlight on") || p.contains("torch on") || p.contains("enable flashlight")) {
            actions.add(AutonomousAction("FLASHLIGHT", mapOf("state" to true)))
        } else if (p.contains("turn off flashlight") || p.contains("flashlight off") || p.contains("torch off") || p.contains("disable flashlight")) {
            actions.add(AutonomousAction("FLASHLIGHT", mapOf("state" to false)))
        }

        if (p.contains("volume")) {
            val num = Regex("\\d+").find(p)?.value?.toIntOrNull()
            if (num != null) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to num)))
            } else if (p.contains("mute") || p.contains("zero") || p.contains("silence")) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to 0)))
            } else if (p.contains("max") || p.contains("full") || p.contains("hundred")) {
                actions.add(AutonomousAction("VOLUME", mapOf("percentage" to 100)))
            }
        }

        if (p.startsWith("open ") || p.startsWith("launch ") || p.startsWith("start ")) {
            val app = p.removePrefix("open ").removePrefix("launch ").removePrefix("start ").trim()
            if (app.isNotBlank() && !app.contains("setting") && !app.contains("recent") && !app.contains("record")) {
                actions.add(AutonomousAction("APP_LAUNCH", mapOf("appName" to app)))
            }
        }

        if (p.contains("timer for ") || p.contains("set timer") || p.contains("minute timer")) {
            val minutes = Regex("(\\d+)\\s*(min|minute)").find(p)?.groupValues?.get(1)?.toIntOrNull() ?: 5
            actions.add(AutonomousAction("SET_TIMER", mapOf("minutes" to minutes, "label" to "Autonomous AI Timer")))
        }

        if (p.contains("take note") || p.contains("note that") || p.contains("remember to")) {
            val note = p.substringAfter("note").substringAfter("to").trim()
            if (note.isNotBlank()) {
                actions.add(AutonomousAction("NOTE", mapOf("content" to note)))
            }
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

            val maxDim = 1024
            val scaledBmp = if (softwareBmp.width > maxDim || softwareBmp.height > maxDim) {
                val ratio = maxDim.toFloat() / maxOf(softwareBmp.width, softwareBmp.height)
                val dstW = (softwareBmp.width * ratio).toInt().coerceAtLeast(1)
                val dstH = (softwareBmp.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(softwareBmp, dstW, dstH, true)
            } else {
                softwareBmp
            }

            val outputStream = ByteArrayOutputStream()
            scaledBmp.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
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
