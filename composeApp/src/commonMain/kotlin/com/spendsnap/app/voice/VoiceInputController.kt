package com.spendsnap.app.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface VoiceState {
    data object Idle : VoiceState
    data class Listening(val partialText: String = "") : VoiceState
    data class Result(val text: String) : VoiceState
    data class Error(val message: String) : VoiceState
}

interface VoiceInputController {
    val state: StateFlow<VoiceState>
    val isAvailable: Boolean
    fun startListening(localeTag: String = "en-US")
    fun stopListening()
    fun clearState()
}

class NoOpVoiceInputController : VoiceInputController {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state
    override val isAvailable: Boolean = false
    override fun startListening(localeTag: String) {
        _state.value = VoiceState.Error("Voice input is unavailable on this device.")
    }
    override fun stopListening() {
        _state.value = VoiceState.Idle
    }
    override fun clearState() {
        _state.value = VoiceState.Idle
    }
}
