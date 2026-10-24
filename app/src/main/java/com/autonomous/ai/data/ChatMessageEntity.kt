package com.autonomous.ai.data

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
    val isAwaitingConfirmation: Boolean
)
