package com.example.quicknote.voice

import android.speech.SpeechRecognizer

enum class VoiceError {
    PERMISSION_DENIED,
    OFFLINE_UNAVAILABLE,
    RECOGNIZER_BUSY,
    AUDIO_ERROR,
    NO_MATCH,
    CLIENT_ERROR,
    NETWORK_ERROR,
    UNKNOWN
}

fun mapSpeechErrorCode(errorCode: Int): VoiceError = when (errorCode) {
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceError.PERMISSION_DENIED
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> VoiceError.RECOGNIZER_BUSY
    SpeechRecognizer.ERROR_AUDIO -> VoiceError.AUDIO_ERROR
    SpeechRecognizer.ERROR_NO_MATCH,
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.NO_MATCH
    SpeechRecognizer.ERROR_CLIENT -> VoiceError.CLIENT_ERROR
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
    SpeechRecognizer.ERROR_SERVER,
    SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> VoiceError.NETWORK_ERROR
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceError.OFFLINE_UNAVAILABLE
    else -> VoiceError.UNKNOWN
}
