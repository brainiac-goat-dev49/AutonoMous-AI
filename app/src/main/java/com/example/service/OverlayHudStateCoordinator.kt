package com.example.service

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OverlayDisplayMode {
    HIDDEN,
    COLLAPSED_BUBBLE,
    EXPANDED_HUD
}

/**
 * Coordinates the shared visibility & dock state across the Floating Bubble,
 * Expanded HUD, Quick Settings Tile, and Accessibility screenshot passthrough.
 */
object OverlayHudStateCoordinator {
    private val _displayMode = MutableStateFlow(OverlayDisplayMode.HIDDEN)
    val displayMode: StateFlow<OverlayDisplayMode> = _displayMode.asStateFlow()

    private val _dismissedMiniCardMessageId = MutableStateFlow<String?>(null)
    val dismissedMiniCardMessageId: StateFlow<String?> = _dismissedMiniCardMessageId.asStateFlow()

    private val _isTemporarilyHiddenForPerception = MutableStateFlow(false)
    val isTemporarilyHiddenForPerception: StateFlow<Boolean> = _isTemporarilyHiddenForPerception.asStateFlow()

    fun setDisplayMode(mode: OverlayDisplayMode, context: Context? = null) {
        if (_displayMode.value != mode) {
            _displayMode.value = mode
            context?.let { HudQuickSettingsTileService.requestTileSync(it) }
        }
    }

    fun isVisibleToUser(): Boolean = _displayMode.value != OverlayDisplayMode.HIDDEN

    fun dismissMiniCardFor(messageId: String) {
        _dismissedMiniCardMessageId.value = messageId
    }

    fun resetMiniCardDismissal() {
        _dismissedMiniCardMessageId.value = null
    }

    fun setTemporarilyHiddenForPerception(hidden: Boolean) {
        _isTemporarilyHiddenForPerception.value = hidden
    }
}
