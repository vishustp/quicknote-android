package com.example.quicknote.voice

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceErrorMapperTest {

    @Test
    fun mapsPermissionDenied() {
        assertEquals(
            VoiceError.PERMISSION_DENIED,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        )
    }

    @Test
    fun mapsRecognizerBusy() {
        assertEquals(
            VoiceError.RECOGNIZER_BUSY,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
        )
    }

    @Test
    fun mapsAudioError() {
        assertEquals(
            VoiceError.AUDIO_ERROR,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_AUDIO)
        )
    }

    @Test
    fun mapsNoMatchAndTimeout() {
        assertEquals(
            VoiceError.NO_MATCH,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_NO_MATCH)
        )
        assertEquals(
            VoiceError.NO_MATCH,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        )
    }

    @Test
    fun mapsOfflineUnavailable() {
        assertEquals(
            VoiceError.OFFLINE_UNAVAILABLE,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        )
        assertEquals(
            VoiceError.OFFLINE_UNAVAILABLE,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
        )
    }

    @Test
    fun mapsClientAndNetworkErrors() {
        assertEquals(VoiceError.CLIENT_ERROR, mapSpeechErrorCode(SpeechRecognizer.ERROR_CLIENT))
        assertEquals(VoiceError.NETWORK_ERROR, mapSpeechErrorCode(SpeechRecognizer.ERROR_NETWORK))
        assertEquals(
            VoiceError.NETWORK_ERROR,
            mapSpeechErrorCode(SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
        )
        assertEquals(VoiceError.NETWORK_ERROR, mapSpeechErrorCode(SpeechRecognizer.ERROR_SERVER))
    }

    @Test
    fun mapsUnknownErrorCode() {
        assertEquals(VoiceError.UNKNOWN, mapSpeechErrorCode(-1))
    }
}
