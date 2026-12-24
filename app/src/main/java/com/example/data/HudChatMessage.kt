package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class AutonomousStep(
    val id: String = java.util.UUID.randomUUID().toString(),
    val phase: String = PHASE_THINK,
    val title: String,
    val detail: String = "",
    val status: String = STATUS_DONE,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        const val PHASE_THINK = "THINK"
        const val PHASE_OBSERVE = "OBSERVE"
        const val PHASE_ACT = "ACT"
        const val PHASE_WAIT = "WAIT"
        const val PHASE_ASK = "ASK"
        const val PHASE_OFFLINE = "OFFLINE"

        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_WAITING = "WAITING"
        const val STATUS_DONE = "DONE"
        const val STATUS_FAILED = "FAILED"
    }
}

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
    val retryPrompt: String? = null,
    val steps: List<AutonomousStep> = emptyList(),
    val followUpOptions: List<String> = emptyList(),
    val isStreaming: Boolean = false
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
    val stepsArr = JSONArray()
    for (s in steps) {
        stepsArr.put(
            JSONObject().apply {
                put("id", s.id)
                put("phase", s.phase)
                put("title", s.title)
                put("detail", s.detail)
                put("status", s.status)
                put("timestamp", s.timestamp)
            }
        )
    }
    val followUpsJson = JSONArray(followUpOptions).toString()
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
        retryPrompt = retryPrompt,
        stepsJson = stepsArr.toString(),
        followUpOptionsJson = followUpsJson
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

    val stepsList = mutableListOf<AutonomousStep>()
    try {
        if (stepsJson.isNotBlank()) {
            val arr = JSONArray(stepsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                stepsList.add(
                    AutonomousStep(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        phase = obj.optString("phase", AutonomousStep.PHASE_THINK),
                        title = obj.optString("title", "Step"),
                        detail = obj.optString("detail", ""),
                        status = obj.optString("status", AutonomousStep.STATUS_DONE),
                        timestamp = obj.optLong("timestamp", timestamp)
                    )
                )
            }
        }
    } catch (_: Exception) {}

    val followUpList = mutableListOf<String>()
    try {
        if (followUpOptionsJson.isNotBlank()) {
            val arr = JSONArray(followUpOptionsJson)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotBlank()) followUpList.add(item)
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
        retryPrompt = retryPrompt,
        steps = stepsList,
        followUpOptions = followUpList,
        isStreaming = false
    )
}
