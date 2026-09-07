package com.example.data

data class DetectedButtonAction(
    val id: String = java.util.UUID.randomUUID().toString(),
    val label: String,
    val viewId: String = "",
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val isSuggested: Boolean = false,
    val isModalAction: Boolean = false
)

