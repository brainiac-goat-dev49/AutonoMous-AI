package com.example.data

import android.content.Context
import android.content.SharedPreferences

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("autonomous_ai_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_BG_SERVICE_ENABLED = "bg_service_enabled"
        private const val KEY_WAKE_LISTENER_ENABLED = "wake_listener_enabled"
        private const val KEY_OVERLAY_HUD_ENABLED = "overlay_hud_enabled"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_TTS_PITCH = "tts_pitch"
        private const val KEY_TTS_SPEED = "tts_speed"
        private const val KEY_THINKING_MODE = "thinking_mode"
        private const val KEY_AUTO_ACTIONS = "auto_actions"
        private const val KEY_CUSTOM_PROMPT = "custom_prompt"
        private const val KEY_AI_NAME = "ai_name"
        private const val KEY_CONFIRMATION_MODE = "confirmation_mode"
        private const val KEY_AI_PLATFORM = "ai_platform"
        private const val KEY_SELECTED_MODEL = "selected_model"
        private const val KEY_CUSTOM_API_KEY = "custom_api_key"
        private const val KEY_CUSTOM_API_ENDPOINT = "custom_api_endpoint"
        private const val KEY_TTS_ENGINE = "tts_engine"
        private const val KEY_GEMINI_VOICE = "gemini_voice"
        private const val KEY_ACTIVE_SESSION_ID = "active_session_id"
        private const val KEY_BUBBLE_DOCKED_LEFT = "bubble_docked_left"
        private const val KEY_BUBBLE_Y_PX = "bubble_y_px"

        const val DEFAULT_WAKE_WORD = "hey autonomous"
        const val DEFAULT_AI_NAME = "AutonoMous AI"
        const val MODE_AUTO = "AUTO"
        const val MODE_MANUAL = "MANUAL"
        const val PLATFORM_GEMINI = "GEMINI"
        const val PLATFORM_OPENAI = "OPENAI"
        const val DEFAULT_GEMINI_MODEL = "gemini-helium"
        val GEMINI_MODELS = listOf(
            "gemini-helium",
            "gemini-neon",
            "gemini-hydrogen",
            "gemini-carbon",
            "gemini-3.5-flash-lite",
            "gemini-flash-latest",
            "gemini-flash-lite-latest"
        )
        const val DEFAULT_OPENAI_MODEL = "gpt-6.2-sol"
        val OPENAI_MODELS = listOf(
            "gpt-6.3-astra",
            "gpt-6.2-sol",
            "gpt-6.1-terra",
            "gpt-6-luna"
        )
        const val TTS_ENGINE_GEMINI = "GEMINI"
        const val TTS_ENGINE_OFFLINE_NEURAL = "OFFLINE_NEURAL"
        const val TTS_ENGINE_SYSTEM = "SYSTEM"
        const val DEFAULT_GEMINI_VOICE = "Kore"

        fun modelDisplayName(modelId: String): String = when (modelId.lowercase()) {
            "gemini-helium" -> "Gemini Helium"
            "gemini-neon" -> "Gemini Neon"
            "gemini-hydrogen" -> "Gemini Hydrogen"
            "gemini-carbon" -> "Gemini Carbon"
            "gemini-3.5-flash-lite" -> "Gemini 3.5 Flash Lite"
            "gemini-flash-latest" -> "Gemini Flash Latest"
            "gemini-flash-lite-latest" -> "Gemini Flash-Lite Latest"
            "gpt-6.3-astra" -> "GPT-6.3 Astra"
            "gpt-6.2-sol" -> "GPT-6.2 Sol"
            "gpt-6.1-terra" -> "GPT-6.1 Terra"
            "gpt-6-luna" -> "GPT-6 Luna"
            else -> modelId
        }
    }

    var wakeWord: String
        get() = prefs.getString(KEY_WAKE_WORD, DEFAULT_WAKE_WORD) ?: DEFAULT_WAKE_WORD
        set(value) = prefs.edit().putString(KEY_WAKE_WORD, value).apply()

    var aiName: String
        get() = prefs.getString(KEY_AI_NAME, DEFAULT_AI_NAME) ?: DEFAULT_AI_NAME
        set(value) = prefs.edit().putString(KEY_AI_NAME, value).apply()

    var isBackgroundServiceEnabled: Boolean
        get() = prefs.getBoolean(KEY_BG_SERVICE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_BG_SERVICE_ENABLED, value).apply()

    var isWakeListenerEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_LISTENER_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_LISTENER_ENABLED, value).apply()

    var isOverlayHudEnabled: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_HUD_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY_HUD_ENABLED, value).apply()

    var isTtsEnabled: Boolean
        get() = prefs.getBoolean(KEY_TTS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_TTS_ENABLED, value).apply()

    var ttsEngine: String
        get() = prefs.getString(KEY_TTS_ENGINE, TTS_ENGINE_GEMINI) ?: TTS_ENGINE_GEMINI
        set(value) = prefs.edit().putString(KEY_TTS_ENGINE, value).apply()

    var geminiVoiceName: String
        get() = prefs.getString(KEY_GEMINI_VOICE, DEFAULT_GEMINI_VOICE) ?: DEFAULT_GEMINI_VOICE
        set(value) = prefs.edit().putString(KEY_GEMINI_VOICE, value).apply()

    var ttsPitch: Float
        get() = prefs.getFloat(KEY_TTS_PITCH, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_TTS_PITCH, value).apply()

    var ttsSpeed: Float
        get() = prefs.getFloat(KEY_TTS_SPEED, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_TTS_SPEED, value).apply()

    var isThinkingModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_THINKING_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_THINKING_MODE, value).apply()

    var isAutoActionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_ACTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_ACTIONS, value).apply()

    var customSystemPrompt: String
        get() = prefs.getString(
            KEY_CUSTOM_PROMPT,
            "You are AutonoMous AI, an advanced autonomous device assistant and executive system agent like Jarvis. You run autonomously in the background, monitor scheduled routines, execute device actions directly, and provide concise, razor-sharp voice responses."
        ) ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_PROMPT, value).apply()

    var confirmationMode: String
        get() = prefs.getString(KEY_CONFIRMATION_MODE, MODE_AUTO) ?: MODE_AUTO
        set(value) = prefs.edit().putString(KEY_CONFIRMATION_MODE, value).apply()

    val isConfirmationManual: Boolean
        get() = confirmationMode == MODE_MANUAL

    var aiPlatform: String
        get() {
            val p = prefs.getString(KEY_AI_PLATFORM, PLATFORM_GEMINI) ?: PLATFORM_GEMINI
            return if (p.equals("OFFLINE", ignoreCase = true)) PLATFORM_GEMINI else p
        }
        set(value) = prefs.edit().putString(KEY_AI_PLATFORM, value).apply()

    var selectedModel: String
        get() {
            val saved = prefs.getString(KEY_SELECTED_MODEL, DEFAULT_GEMINI_MODEL) ?: DEFAULT_GEMINI_MODEL
            // Auto-migrate retired Gemini and legacy GPT-4 model IDs to current defaults
            return when {
                saved.startsWith("gemini-", ignoreCase = true) &&
                    GEMINI_MODELS.none { it.equals(saved, ignoreCase = true) } -> {
                    prefs.edit().putString(KEY_SELECTED_MODEL, DEFAULT_GEMINI_MODEL).apply()
                    DEFAULT_GEMINI_MODEL
                }
                saved.startsWith("gpt-4", ignoreCase = true) -> {
                    prefs.edit().putString(KEY_SELECTED_MODEL, DEFAULT_OPENAI_MODEL).apply()
                    DEFAULT_OPENAI_MODEL
                }
                else -> saved
            }
        }
        set(value) = prefs.edit().putString(KEY_SELECTED_MODEL, value).apply()

    var activeSessionId: String
        get() = prefs.getString(KEY_ACTIVE_SESSION_ID, "default") ?: "default"
        set(value) = prefs.edit().putString(KEY_ACTIVE_SESSION_ID, value).apply()

    var customApiKey: String
        get() = prefs.getString(KEY_CUSTOM_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_API_KEY, value).apply()

    var customApiEndpoint: String
        get() = prefs.getString(KEY_CUSTOM_API_ENDPOINT, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_API_ENDPOINT, value).apply()

    var bubbleDockedLeft: Boolean
        get() = prefs.getBoolean(KEY_BUBBLE_DOCKED_LEFT, false)
        set(value) = prefs.edit().putBoolean(KEY_BUBBLE_DOCKED_LEFT, value).apply()

    var bubbleYOffsetPx: Int
        get() = prefs.getInt(KEY_BUBBLE_Y_PX, 280)
        set(value) = prefs.edit().putInt(KEY_BUBBLE_Y_PX, value).apply()
}
