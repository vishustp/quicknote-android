package com.example.quicknote.ui.editor

import androidx.compose.ui.text.input.TextFieldValue
import com.example.quicknote.data.local.InputMode
import com.example.quicknote.data.local.TodoEntity
import com.example.quicknote.voice.DictationLanguage
import com.example.quicknote.voice.VoiceError

data class NoteEditorUiState(
    val noteId: Long = 0L,
    val title: String = "",
    val bodyField: TextFieldValue = TextFieldValue(""),
    val isPinned: Boolean = false,
    val lastInputMode: InputMode = InputMode.TYPED,
    val todos: List<TodoEntity> = emptyList(),
    val isExtractingTasks: Boolean = false,
    val taskMessage: String? = null,
    val isListening: Boolean = false,
    val isUsingOnlineFallback: Boolean = false,
    val partialTranscript: String = "",
    val rmsDb: Float = 0f,
    val voiceError: VoiceError? = null,
    val isPermissionPermanentlyDenied: Boolean = false,
    val isOnDeviceAvailable: Boolean = true,
    val dictationLanguageTag: String = DictationLanguage.DEFAULT_TAG,
    val isLoaded: Boolean = false
)
