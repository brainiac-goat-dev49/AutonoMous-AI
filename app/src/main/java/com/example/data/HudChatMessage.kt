package com.example.data

import java.util.UUID

data class HudChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionsExecuted: List<String> = emptyList(),
    val searchSources: List<String> = emptyList(),
    val thought: String? = null,
    val detectedButtons: List<DetectedButtonAction> = emptyList(),
    val isAwaitingConfirmation: Boolean = false
)

