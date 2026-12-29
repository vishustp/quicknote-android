package com.example.quicknote.voice

import kotlinx.coroutines.flow.StateFlow

interface VoiceTranscriber {
    val state: StateFlow<VoiceState>
    fun isOnDeviceAvailable(): Boolean
    fun startListening()
    fun stopListening()
}
