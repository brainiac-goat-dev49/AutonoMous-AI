package com.example.device

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Single source of truth coordinating microphone access across the background
 * wake listener, the floating HUD overlay, HUD chat dictation, Dashboard voice input,
 * TTS playback, and active phone/VoIP calls.
 *
 * Prevents two SpeechRecognizer instances from ever fighting over the microphone
 * (which causes constant looping ping sounds and ERROR_RECOGNIZER_BUSY).
 */
object MicSessionCoordinator {

    private val _isHudOverlayOpen = MutableStateFlow(false)
    val isHudOverlayOpen: StateFlow<Boolean> = _isHudOverlayOpen.asStateFlow()

    private val _isHudDictationActive = MutableStateFlow(false)
    val isHudDictationActive: StateFlow<Boolean> = _isHudDictationActive.asStateFlow()

    private val _isAppVoiceActive = MutableStateFlow(false)
    val isAppVoiceActive: StateFlow<Boolean> = _isAppVoiceActive.asStateFlow()

    private val _isTtsSpeaking = MutableStateFlow(false)
    val isTtsSpeaking: StateFlow<Boolean> = _isTtsSpeaking.asStateFlow()

    private val _isPhoneCallActive = MutableStateFlow(false)
    val isPhoneCallActive: StateFlow<Boolean> = _isPhoneCallActive.asStateFlow()

    private val _isAttachmentPickerOpen = MutableStateFlow(false)
    val isAttachmentPickerOpen: StateFlow<Boolean> = _isAttachmentPickerOpen.asStateFlow()

    @Volatile
    var lastMicReleaseMs: Long = 0L
        private set

    fun markMicReleased() {
        lastMicReleaseMs = System.currentTimeMillis()
    }

    fun remainingCooldownMs(minGapMs: Long = 550L): Long {
        val elapsed = System.currentTimeMillis() - lastMicReleaseMs
        return (minGapMs - elapsed).coerceAtLeast(0L)
    }

    fun setHudOverlayOpen(open: Boolean) {
        _isHudOverlayOpen.value = open
        if (!open) {
            _isHudDictationActive.value = false
        }
    }

    fun setHudDictationActive(active: Boolean) {
        _isHudDictationActive.value = active
    }

    fun setAppVoiceActive(active: Boolean) {
        _isAppVoiceActive.value = active
    }

    fun setTtsSpeaking(speaking: Boolean) {
        _isTtsSpeaking.value = speaking
    }

    fun setPhoneCallActive(active: Boolean) {
        _isPhoneCallActive.value = active
    }

    fun setAttachmentPickerOpen(open: Boolean) {
        _isAttachmentPickerOpen.value = open
    }

    fun canBackgroundWakeListen(): Boolean {
        return !_isHudOverlayOpen.value &&
            !_isHudDictationActive.value &&
            !_isAppVoiceActive.value &&
            !_isTtsSpeaking.value &&
            !_isPhoneCallActive.value &&
            !_isAttachmentPickerOpen.value
    }

    fun canHudContinuousListen(): Boolean {
        return _isHudOverlayOpen.value &&
            !_isHudDictationActive.value &&
            !_isAppVoiceActive.value &&
            !_isTtsSpeaking.value &&
            !_isPhoneCallActive.value &&
            !_isAttachmentPickerOpen.value
    }

    fun observeBackgroundAllowed() = combine(
        combine(_isHudOverlayOpen, _isHudDictationActive, _isAppVoiceActive) { hudOpen, hudDictation, appVoice ->
            !hudOpen && !hudDictation && !appVoice
        },
        combine(_isTtsSpeaking, _isPhoneCallActive, _isAttachmentPickerOpen) { ttsSpeaking, inCall, pickerOpen ->
            !ttsSpeaking && !inCall && !pickerOpen
        }
    ) { noUiMic, noAudioBlocker ->
        noUiMic && noAudioBlocker
    }
}
