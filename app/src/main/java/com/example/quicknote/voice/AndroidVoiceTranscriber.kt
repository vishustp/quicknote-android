package com.example.quicknote.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidVoiceTranscriber @Inject constructor(
    @ApplicationContext private val context: Context
) : VoiceTranscriber {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _finalResults = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 16
    )
    override val finalResults: Flow<String> = _finalResults.asSharedFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var keepListening = false
    private var latestRmsDb = 0f
    private var activeLanguageTag: String = DictationLanguage.SYSTEM_DEFAULT_TAG

    override fun isOnDeviceAvailable(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            SpeechRecognizer.isRecognitionAvailable(context)
        }
    }

    override fun startListening(languageTag: String) {
        runOnMain {
            activeLanguageTag = languageTag
            keepListening = true
            startSessionInternal()
        }
    }

    override fun stopListening() {
        runOnMain {
            keepListening = false
            mainHandler.removeCallbacksAndMessages(null)
            destroyRecognizerInternal()
            _state.value = VoiceState.Idle
        }
    }

    private fun startSessionInternal() {
        if (!keepListening) return

        destroyRecognizerInternal()

        val recognizer = createRecognizer()
        if (recognizer == null) {
            keepListening = false
            _state.value = VoiceState.Error(VoiceError.OFFLINE_UNAVAILABLE)
            return
        }

        speechRecognizer = recognizer
        recognizer.setRecognitionListener(listener)
        latestRmsDb = 0f
        _state.value = VoiceState.Listening(partialText = "", rmsDb = 0f)

        runCatching {
            recognizer.startListening(createRecognizerIntent())
        }.onFailure {
            keepListening = false
            destroyRecognizerInternal()
            _state.value = VoiceState.Error(VoiceError.UNKNOWN)
        }
    }

    private fun createRecognizer(): SpeechRecognizer? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context) -> {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            }
            SpeechRecognizer.isRecognitionAvailable(context) -> {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            else -> null
        }
    }

    private fun createRecognizerIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                DictationLanguage.resolveTag(activeLanguageTag)
            )
        }
    }

    private fun destroyRecognizerInternal() {
        speechRecognizer?.let { recognizer ->
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
        }
        speechRecognizer = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (keepListening) {
                _state.value = VoiceState.Listening(partialText = "", rmsDb = latestRmsDb)
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            latestRmsDb = rmsdB.coerceIn(0f, 12f)
            val current = _state.value
            if (keepListening && current is VoiceState.Listening) {
                _state.value = current.copy(rmsDb = latestRmsDb)
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            val mapped = mapSpeechErrorCode(error)
            if (mapped == VoiceError.NO_MATCH && keepListening) {
                mainHandler.postDelayed({ startSessionInternal() }, 150L)
                return
            }
            keepListening = false
            destroyRecognizerInternal()
            _state.value = VoiceState.Error(mapped)
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            if (transcript.isNotEmpty()) {
                _finalResults.tryEmit(transcript)
            }
            if (keepListening) {
                mainHandler.postDelayed({ startSessionInternal() }, 100L)
            } else {
                destroyRecognizerInternal()
                _state.value = VoiceState.Idle
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!keepListening) return
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            _state.value = VoiceState.Listening(partialText = partial, rmsDb = latestRmsDb)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
