package com.example.quicknote.voice

sealed interface VoiceState {
    data object Idle : VoiceState
    data class Listening(
        val partialText: String = "",
        val rmsDb: Float = 0f,
        val isOnlineFallback: Boolean = false
    ) : VoiceState
    data class Error(val error: VoiceError) : VoiceState
}

