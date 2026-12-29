package com.example.quicknote.fakes

import com.example.quicknote.voice.VoiceState
import com.example.quicknote.voice.VoiceTranscriber
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeVoiceTranscriber(
    private val onDeviceAvailable: Boolean = true
) : VoiceTranscriber {

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _finalResults = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 16
    )
    override val finalResults: Flow<String> = _finalResults.asSharedFlow()

    var startCalls = 0
        private set
    var stopCalls = 0
        private set

    override fun isOnDeviceAvailable(): Boolean = onDeviceAvailable

    override fun startListening() {
        startCalls++
        _state.value = VoiceState.Listening()
    }

    override fun stopListening() {
        stopCalls++
        _state.value = VoiceState.Idle
    }

    fun emit(newState: VoiceState) {
        _state.value = newState
    }

    fun emitFinalResult(text: String) {
        _finalResults.tryEmit(text)
    }
}
