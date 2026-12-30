package com.example.quicknote.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface VoiceTranscriber {
    val state: StateFlow<VoiceState>
    val finalResults: Flow<String>
    fun isOnDeviceAvailable(): Boolean
    fun startListening(languageTag: String = DictationLanguage.DEFAULT_TAG)
    fun stopListening()
}
