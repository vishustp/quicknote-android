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
    private var activeLanguageTag: String = DictationLanguage.DEFAULT_TAG
    private var consecutiveTransientErrors = 0
    private var usingOnlineFallback = false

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
            consecutiveTransientErrors = 0
            usingOnlineFallback = false
            keepListening = true
            startSessionInternal(recreateRecognizer = false)
        }
    }

    override fun stopListening() {
        runOnMain {
            keepListening = false
            consecutiveTransientErrors = 0
            usingOnlineFallback = false
            mainHandler.removeCallbacksAndMessages(null)
            destroyRecognizerInternal()
            _state.value = VoiceState.Idle
        }
    }

    private fun startSessionInternal(recreateRecognizer: Boolean) {
        if (!keepListening) return

        if (recreateRecognizer) {
            destroyRecognizerInternal()
        }

        val recognizer = speechRecognizer ?: createRecognizer()?.also { created ->
            created.setRecognitionListener(listener)
            speechRecognizer = created
        }

        if (recognizer == null) {
            if (!usingOnlineFallback && SpeechRecognizer.isRecognitionAvailable(context)) {
                usingOnlineFallback = true
                startSessionInternal(recreateRecognizer = true)
                return
            }
            keepListening = false
            _state.value = VoiceState.Error(VoiceError.OFFLINE_UNAVAILABLE)
            return
        }

        latestRmsDb = 0f
        _state.value = VoiceState.Listening(
            partialText = "",
            rmsDb = 0f,
            isOnlineFallback = usingOnlineFallback
        )

        runCatching {
            recognizer.startListening(createRecognizerIntent())
        }.onFailure {
            if (!usingOnlineFallback && SpeechRecognizer.isRecognitionAvailable(context)) {
                usingOnlineFallback = true
                mainHandler.postDelayed({ startSessionInternal(recreateRecognizer = true) }, 150L)
            } else if (consecutiveTransientErrors < MAX_TRANSIENT_RETRIES) {
                consecutiveTransientErrors++
                mainHandler.postDelayed({ startSessionInternal(recreateRecognizer = true) }, 450L)
            } else {
                keepListening = false
                destroyRecognizerInternal()
                _state.value = VoiceState.Error(VoiceError.UNKNOWN)
            }
        }
    }

    private fun createRecognizer(): SpeechRecognizer? {
        val tryOnDevice = !usingOnlineFallback &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        return when {
            tryOnDevice -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            SpeechRecognizer.isRecognitionAvailable(context) -> {
                usingOnlineFallback = true
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            else -> null
        }
    }

    private fun createRecognizerIntent(): Intent {
        val resolvedTag = DictationLanguage.resolveTag(activeLanguageTag)
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !usingOnlineFallback)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, resolvedTag)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                1_800L
            )
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_000L)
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
                _state.value = VoiceState.Listening(
                    partialText = "",
                    rmsDb = latestRmsDb,
                    isOnlineFallback = usingOnlineFallback
                )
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

            // If offline/on-device pack is unavailable, switch seamlessly to online recognition.
            if (keepListening &&
                !usingOnlineFallback &&
                mapped == VoiceError.OFFLINE_UNAVAILABLE &&
                SpeechRecognizer.isRecognitionAvailable(context)
            ) {
                usingOnlineFallback = true
                consecutiveTransientErrors = 0
                mainHandler.postDelayed({ startSessionInternal(recreateRecognizer = true) }, 150L)
                return
            }

            if (keepListening && mapped == VoiceError.NO_MATCH) {
                mainHandler.postDelayed({ startSessionInternal(recreateRecognizer = false) }, 300L)
                return
            }

            if (keepListening && isTransientError(mapped) && consecutiveTransientErrors < MAX_TRANSIENT_RETRIES) {
                consecutiveTransientErrors++
                val delayMs = 400L * consecutiveTransientErrors
                mainHandler.postDelayed(
                    { startSessionInternal(recreateRecognizer = mapped == VoiceError.CLIENT_ERROR) },
                    delayMs
                )
                return
            }

            keepListening = false
            destroyRecognizerInternal()
            _state.value = VoiceState.Error(mapped)
        }

        override fun onResults(results: Bundle?) {
            consecutiveTransientErrors = 0
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
            if (transcript.isNotEmpty()) {
                _finalResults.tryEmit(transcript)
            }
            if (keepListening) {
                mainHandler.postDelayed({ startSessionInternal(recreateRecognizer = false) }, 200L)
            } else {
                destroyRecognizerInternal()
                _state.value = VoiceState.Idle
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!keepListening) return
            consecutiveTransientErrors = 0
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            _state.value = VoiceState.Listening(
                partialText = partial,
                rmsDb = latestRmsDb,
                isOnlineFallback = usingOnlineFallback
            )
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun isTransientError(error: VoiceError): Boolean = when (error) {
        VoiceError.RECOGNIZER_BUSY,
        VoiceError.CLIENT_ERROR -> true
        else -> false
    }

    companion object {
        private const val MAX_TRANSIENT_RETRIES = 3
    }
}
