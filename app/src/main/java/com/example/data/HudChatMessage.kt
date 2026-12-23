package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class HudChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionsExecuted: List<String> = emptyList(),
    val searchSources: List<String> = emptyList(),
    val thought: String? = null,
    val detectedButtons: List<DetectedButtonAction> = emptyList(),
    val isAwaitingConfirmation: Boolean = false,
    val sessionId: String = "default",
    val isError: Boolean = false,
    val retryPrompt: String? = null
)

fun HudChatMessage.toEntity(): ChatMessageEntity {
    val actionsJson = JSONArray(actionsExecuted).toString()
    val searchJson = JSONArray(searchSources).toString()
    val buttonsArr = JSONArray()
    for (b in detectedButtons) {
        val obj = JSONObject().apply {
            put("id", b.id)
            put("label", b.label)
            put("viewId", b.viewId)
            put("centerX", b.centerX.toDouble())
            put("centerY", b.centerY.toDouble())
            put("isModalAction", b.isModalAction)
        }
        buttonsArr.put(obj)
    }
    return ChatMessageEntity(
        id = id,
        isUser = isUser,
        text = text,
        timestamp = timestamp,
        actionsExecutedJson = actionsJson,
        searchSourcesJson = searchJson,
        thought = thought,
        detectedButtonsJson = buttonsArr.toString(),
        isAwaitingConfirmation = isAwaitingConfirmation,
        sessionId = sessionId,
        isError = isError,
        retryPrompt = retryPrompt
    )
}

fun ChatMessageEntity.toHudChatMessage(): HudChatMessage {
    val actionsList = mutableListOf<String>()
    try {
        if (actionsExecutedJson.isNotBlank()) {
            val arr = JSONArray(actionsExecutedJson)
            for (i in 0 until arr.length()) {
                actionsList.add(arr.getString(i))
            }
        }
    } catch (_: Exception) {}

    val searchList = mutableListOf<String>()
    try {
        if (searchSourcesJson.isNotBlank()) {
            val arr = JSONArray(searchSourcesJson)
            for (i in 0 until arr.length()) {
                searchList.add(arr.getString(i))
            }
        }
    } catch (_: Exception) {}

    val buttonsList = mutableListOf<DetectedButtonAction>()
    try {
        if (detectedButtonsJson.isNotBlank()) {
            val arr = JSONArray(detectedButtonsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                buttonsList.add(
                    DetectedButtonAction(
                        id = obj.optString("id", ""),
                        label = obj.optString("label", ""),
                        viewId = obj.optString("viewId", ""),
                        centerX = obj.optDouble("centerX", 0.0).toFloat(),
                        centerY = obj.optDouble("centerY", 0.0).toFloat(),
                        isModalAction = obj.optBoolean("isModalAction", false)
                    )
                )
            }
        }
    } catch (_: Exception) {}

    return HudChatMessage(
        id = id,
        isUser = isUser,
        text = text,
        timestamp = timestamp,
        actionsExecuted = actionsList,
        searchSources = searchList,
        thought = thought,
        detectedButtons = buttonsList,
        isAwaitingConfirmation = isAwaitingConfirmation,
        sessionId = sessionId,
        isError = isError,
        retryPrompt = retryPrompt
    )
}
