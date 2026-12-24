package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_history")
data class ChatMessageEntity(
    @PrimaryKey
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long,
    val actionsExecutedJson: String,
    val searchSourcesJson: String,
    val thought: String?,
    val detectedButtonsJson: String,
    val isAwaitingConfirmation: Boolean,
    val sessionId: String = "default",
    val isError: Boolean = false,
    val retryPrompt: String? = null,
    val stepsJson: String = "[]",
    val followUpOptionsJson: String = "[]",
    val timelineBlocksJson: String = "[]"
)
