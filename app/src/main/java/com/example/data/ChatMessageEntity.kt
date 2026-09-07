package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Entity(tableName = "chat_history")
data class ChatMessageEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionsExecutedJson: String = "[]",
    val searchSourcesJson: String = "[]",
    val thought: String? = null,
    val detectedButtonsJson: String = "[]",
    val isAwaitingConfirmation: Boolean = false
) {
    fun toHudChatMessage(): HudChatMessage {
        val actions = mutableListOf<String>()
        try {
            val arr = JSONArray(actionsExecutedJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                actions.add(arr.getString(i))
            }
        } catch (e: Exception) {
            // Ignore parse failure
        }

        val sources = mutableListOf<String>()
        try {
            val arr = JSONArray(searchSourcesJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                sources.add(arr.getString(i))
            }
        } catch (e: Exception) {
            // Ignore parse failure
        }

        val buttons = mutableListOf<DetectedButtonAction>()
        try {
            val arr = JSONArray(detectedButtonsJson.ifBlank { "[]" })
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                buttons.add(
                    DetectedButtonAction(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        label = obj.optString("label", ""),
                        viewId = obj.optString("viewId", ""),
                        centerX = obj.optDouble("centerX", 0.0).toFloat(),
                        centerY = obj.optDouble("centerY", 0.0).toFloat(),
                        isSuggested = obj.optBoolean("isSuggested", false),
                        isModalAction = obj.optBoolean("isModalAction", false)
                    )
                )
            }
        } catch (e: Exception) {
            // Ignore parse failure
        }

        return HudChatMessage(
            id = id,
            isUser = isUser,
            text = text,
            timestamp = timestamp,
            actionsExecuted = actions,
            searchSources = sources,
            thought = thought,
            detectedButtons = buttons,
            isAwaitingConfirmation = isAwaitingConfirmation
        )
    }

    companion object {
        fun fromHudChatMessage(msg: HudChatMessage): ChatMessageEntity {
            val actionsArr = JSONArray()
            msg.actionsExecuted.forEach { actionsArr.put(it) }

            val sourcesArr = JSONArray()
            msg.searchSources.forEach { sourcesArr.put(it) }

            val buttonsArr = JSONArray()
            msg.detectedButtons.forEach { btn ->
                val obj = JSONObject().apply {
                    put("id", btn.id)
                    put("label", btn.label)
                    put("viewId", btn.viewId)
                    put("centerX", btn.centerX.toDouble())
                    put("centerY", btn.centerY.toDouble())
                    put("isSuggested", btn.isSuggested)
                    put("isModalAction", btn.isModalAction)
                }
                buttonsArr.put(obj)
            }

            return ChatMessageEntity(
                id = msg.id,
                isUser = msg.isUser,
                text = msg.text,
                timestamp = msg.timestamp,
                actionsExecutedJson = actionsArr.toString(),
                searchSourcesJson = sourcesArr.toString(),
                thought = msg.thought,
                detectedButtonsJson = buttonsArr.toString(),
                isAwaitingConfirmation = msg.isAwaitingConfirmation
            )
        }
    }
}
