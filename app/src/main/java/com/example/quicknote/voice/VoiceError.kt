package com.example.quicknote.voice

import android.speech.SpeechRecognizer

enum class VoiceError {
    PERMISSION_DENIED,
    OFFLINE_UNAVAILABLE,
    RECOGNIZER_BUSY,
    AUDIO_ERROR,
    NO_MATCH,
    UNKNOWN
}

fun mapSpeechErrorCode(errorCode: Int): VoiceError = when (errorCode) {
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceError.PERMISSION_DENIED
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> VoiceError.RECOGNIZER_BUSY
    SpeechRecognizer.ERROR_AUDIO -> VoiceError.AUDIO_ERROR
    SpeechRecognizer.ERROR_NO_MATCH,
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.NO_MATCH
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceError.OFFLINE_UNAVAILABLE
    else -> VoiceError.UNKNOWN
}
