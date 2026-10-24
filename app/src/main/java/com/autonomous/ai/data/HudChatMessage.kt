package com.autonomous.ai.data

data class HudChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actionsExecuted: List<String> = emptyList(),
    val searchSources: List<String> = emptyList(),
    val thought: String? = null,
    val detectedButtons: List<DetectedButtonAction> = emptyList(),
    val isAwaitingConfirmation: Boolean = false
)
