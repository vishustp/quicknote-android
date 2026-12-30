package com.example.quicknote.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.quicknote.ai.TaskExtractionResult
import com.example.quicknote.ai.TaskExtractor
import com.example.quicknote.data.local.InputMode
import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.data.local.TodoEntity
import com.example.quicknote.data.preferences.AiPreferences
import com.example.quicknote.data.preferences.DictationPreferences
import com.example.quicknote.data.repository.NoteRepository
import com.example.quicknote.voice.DictationLanguage
import com.example.quicknote.voice.TranscriptMerger
import com.example.quicknote.voice.VoiceError
import com.example.quicknote.voice.VoiceState
import com.example.quicknote.voice.VoiceTranscriber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: NoteRepository,
    private val voiceTranscriber: VoiceTranscriber,
    private val dictationPreferences: DictationPreferences,
    private val aiPreferences: AiPreferences,
    private val taskExtractor: TaskExtractor
) : ViewModel() {

    private val initialNoteId: Long = savedStateHandle.get<Long>("noteId") ?: 0L
    private var createdAt: Long = System.currentTimeMillis()
    private var saveJob: Job? = null
    private var todosJob: Job? = null
    private var hasUnsavedChanges = false
    private var isDeleted = false
    private val dbMutex = Mutex()

    private val _uiState = MutableStateFlow(
        NoteEditorUiState(
            noteId = initialNoteId,
            isOnDeviceAvailable = voiceTranscriber.isOnDeviceAvailable(),
            dictationLanguageTag = dictationPreferences.languageTag.value
        )
    )
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    init {
        loadInitialNote()
        observeVoiceState()
        observeLanguagePreference()
    }

    private fun observeLanguagePreference() {
        viewModelScope.launch {
            dictationPreferences.languageTag.collect { tag ->
                _uiState.update { it.copy(dictationLanguageTag = tag) }
            }
        }
    }

    private fun observeTodosForNote(noteId: Long) {
        if (noteId == 0L) return
        todosJob?.cancel()
        todosJob = viewModelScope.launch {
            repository.observeTodosForNote(noteId).collect { todos ->
                _uiState.update { it.copy(todos = todos) }
            }
        }
    }

    private fun loadInitialNote() {
        viewModelScope.launch {
            if (initialNoteId != 0L) {
                val existing = repository.getNoteById(initialNoteId)
                if (existing != null) {
                    createdAt = existing.createdAt
                    _uiState.update {
                        it.copy(
                            noteId = existing.id,
                            title = existing.title,
                            bodyField = TextFieldValue(
                                text = existing.body,
                                selection = TextRange(existing.body.length)
                            ),
                            isPinned = existing.isPinned,
                            lastInputMode = existing.lastInputMode,
                            isLoaded = true
                        )
                    }
                    observeTodosForNote(existing.id)
                    return@launch
                }
            }
            _uiState.update { it.copy(isLoaded = true) }
        }
    }

    private fun observeVoiceState() {
        viewModelScope.launch {
            voiceTranscriber.state.collect { voiceState ->
                when (voiceState) {
                    VoiceState.Idle -> {
                        _uiState.update {
                            it.copy(
                                isListening = false,
                                isUsingOnlineFallback = false,
                                partialTranscript = "",
                                rmsDb = 0f
                            )
                        }
                    }

                    is VoiceState.Listening -> {
                        _uiState.update {
                            it.copy(
                                isListening = true,
                                isUsingOnlineFallback = voiceState.isOnlineFallback,
                                partialTranscript = voiceState.partialText,
                                rmsDb = voiceState.rmsDb,
                                voiceError = null,
                                isPermissionPermanentlyDenied = false
                            )
                        }
                    }

                    is VoiceState.Error -> {
                        _uiState.update {
                            it.copy(
                                isListening = false,
                                isUsingOnlineFallback = false,
                                partialTranscript = "",
                                rmsDb = 0f,
                                voiceError = voiceState.error
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            voiceTranscriber.finalResults.collect { transcript ->
                commitTranscript(transcript)
            }
        }
    }

    private fun commitTranscript(segment: String) {
        val current = _uiState.value
        val hasExisting = current.title.isNotBlank() || current.bodyField.text.isNotBlank()
        val mergeResult = TranscriptMerger.insertSegment(
            currentBody = current.bodyField.text,
            cursorIndex = current.bodyField.selection.end,
            segment = segment
        )
        if (mergeResult.newBody == current.bodyField.text) {
            _uiState.update { it.copy(partialTranscript = "") }
            return
        }

        val updatedMode = TranscriptMerger.nextInputMode(
            current = current.lastInputMode,
            hasExistingContent = hasExisting,
            addedVia = InputMode.VOICE
        )
        _uiState.update { state ->
            state.copy(
                bodyField = TextFieldValue(
                    text = mergeResult.newBody,
                    selection = TextRange(mergeResult.newCursorIndex)
                ),
                lastInputMode = updatedMode,
                partialTranscript = ""
            )
        }
        hasUnsavedChanges = true
        scheduleDebouncedSave()
    }

    fun onTitleChange(title: String) {
        val current = _uiState.value
        if (title == current.title) return

        val hasExisting = current.title.isNotBlank() || current.bodyField.text.isNotBlank()
        val updatedMode = TranscriptMerger.nextInputMode(
            current = current.lastInputMode,
            hasExistingContent = hasExisting,
            addedVia = InputMode.TYPED
        )
        _uiState.update {
            it.copy(
                title = title,
                lastInputMode = updatedMode
            )
        }
        hasUnsavedChanges = true
        scheduleDebouncedSave()
    }

    fun onBodyChange(value: TextFieldValue) {
        val current = _uiState.value
        val textChanged = value.text != current.bodyField.text
        if (!textChanged) {
            _uiState.update { it.copy(bodyField = value) }
            return
        }

        val hasExisting = current.title.isNotBlank() || current.bodyField.text.isNotBlank()
        val updatedMode = TranscriptMerger.nextInputMode(
            current = current.lastInputMode,
            hasExistingContent = hasExisting,
            addedVia = InputMode.TYPED
        )
        _uiState.update {
            it.copy(
                bodyField = value,
                lastInputMode = updatedMode
            )
        }
        hasUnsavedChanges = true
        scheduleDebouncedSave()
    }

    fun onTogglePin() {
        _uiState.update { it.copy(isPinned = !it.isPinned) }
        hasUnsavedChanges = true
        scheduleDebouncedSave()
    }

    fun startDictation() {
        val languageTag = _uiState.value.dictationLanguageTag
        _uiState.update {
            it.copy(
                voiceError = null,
                isPermissionPermanentlyDenied = false,
                isListening = true
            )
        }
        voiceTranscriber.startListening(languageTag)
    }

    fun onLanguageSelected(tag: String) {
        val normalized = DictationLanguage.findByTag(tag).tag
        dictationPreferences.setLanguageTag(normalized)
        val wasListening = _uiState.value.isListening
        _uiState.update { it.copy(dictationLanguageTag = normalized) }
        if (wasListening) {
            voiceTranscriber.stopListening()
            voiceTranscriber.startListening(normalized)
        }
    }

    fun stopDictation() {
        _uiState.update {
            it.copy(
                isListening = false,
                partialTranscript = "",
                rmsDb = 0f
            )
        }
        voiceTranscriber.stopListening()
    }

    fun onPermissionDenied(permanentlyDenied: Boolean) {
        _uiState.update {
            it.copy(
                isListening = false,
                partialTranscript = "",
                rmsDb = 0f,
                voiceError = VoiceError.PERMISSION_DENIED,
                isPermissionPermanentlyDenied = permanentlyDenied
            )
        }
    }

    fun dismissVoiceError() {
        _uiState.update {
            it.copy(
                voiceError = null,
                isPermissionPermanentlyDenied = false
            )
        }
    }

    fun extractTasksFromNote() {
        val current = _uiState.value
        val fullText = buildShareText()
        if (fullText.isBlank()) {
            _uiState.update { it.copy(taskMessage = "Write or dictate a note first.") }
            return
        }
        if (current.isExtractingTasks) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingTasks = true, taskMessage = null) }
            persistNow()
            val noteId = _uiState.value.noteId
            if (noteId == 0L) {
                _uiState.update { it.copy(isExtractingTasks = false) }
                return@launch
            }
            observeTodosForNote(noteId)

            when (val result = taskExtractor.extractTasks(fullText, aiPreferences.proxyBaseUrl.value)) {
                is TaskExtractionResult.Success -> {
                    if (result.tasks.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isExtractingTasks = false,
                                taskMessage = "No tasks found in this note."
                            )
                        }
                    } else {
                        val existingTexts = _uiState.value.todos
                            .map { it.text.trim().lowercase() }
                            .toSet()
                        val newEntities = result.tasks
                            .filter { it.text.trim().lowercase() !in existingTexts }
                            .map { extracted ->
                                TodoEntity(
                                    noteId = noteId,
                                    text = extracted.text,
                                    dueHint = extracted.dueHint
                                )
                            }
                        if (newEntities.isNotEmpty()) {
                            repository.upsertTodos(newEntities)
                        }
                        val message = if (newEntities.isEmpty()) {
                            "Those tasks are already in your checklist."
                        } else {
                            "Added ${newEntities.size} task(s)."
                        }
                        _uiState.update {
                            it.copy(
                                isExtractingTasks = false,
                                taskMessage = message
                            )
                        }
                    }
                }

                is TaskExtractionResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isExtractingTasks = false,
                            taskMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun onToggleTodo(todo: TodoEntity) {
        viewModelScope.launch {
            repository.setTodoDone(todo.id, !todo.isDone)
        }
    }

    fun onDeleteTodo(todo: TodoEntity) {
        viewModelScope.launch {
            repository.deleteTodoById(todo.id)
        }
    }

    fun onAddManualTodo(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (_uiState.value.noteId == 0L) {
                persistNow()
            }
            val noteId = _uiState.value.noteId
            if (noteId == 0L) {
                _uiState.update { it.copy(taskMessage = "Add some note text before adding a task.") }
                return@launch
            }
            observeTodosForNote(noteId)
            repository.upsertTodo(TodoEntity(noteId = noteId, text = trimmed))
        }
    }

    fun dismissTaskMessage() {
        _uiState.update { it.copy(taskMessage = null) }
    }

    private fun scheduleDebouncedSave() {
        if (isDeleted) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            persistNow()
        }
    }

    fun flushSave(onComplete: (() -> Unit)? = null) {
        saveJob?.cancel()
        if (isDeleted || (!hasUnsavedChanges && _uiState.value.noteId != 0L)) {
            onComplete?.invoke()
            return
        }
        viewModelScope.launch {
            withContext(NonCancellable) {
                persistNow()
            }
            onComplete?.invoke()
        }
    }

    private suspend fun persistNow() {
        dbMutex.withLock {
            if (isDeleted) return
            val current = _uiState.value
            val isEmpty = current.title.isBlank() && current.bodyField.text.isBlank()
            if (isEmpty) {
                if (current.noteId != 0L) {
                    repository.deleteById(current.noteId)
                    _uiState.update { it.copy(noteId = 0L) }
                }
                hasUnsavedChanges = false
                return
            }

            val now = System.currentTimeMillis()
            if (current.noteId == 0L) {
                createdAt = now
            }
            val persistedId = repository.upsert(
                NoteEntity(
                    id = current.noteId,
                    title = current.title,
                    body = current.bodyField.text,
                    isPinned = current.isPinned,
                    createdAt = createdAt,
                    updatedAt = now,
                    lastInputMode = current.lastInputMode
                )
            )
            hasUnsavedChanges = false
            if (persistedId != current.noteId) {
                _uiState.update { it.copy(noteId = persistedId) }
                observeTodosForNote(persistedId)
            }
        }
    }

    fun deleteCurrentNote(onDeleted: () -> Unit) {
        isDeleted = true
        saveJob?.cancel()
        stopDictation()
        hasUnsavedChanges = false
        viewModelScope.launch {
            withContext(NonCancellable) {
                dbMutex.withLock {
                    val id = _uiState.value.noteId
                    if (id != 0L) {
                        repository.deleteById(id)
                        _uiState.update { it.copy(noteId = 0L) }
                    }
                }
            }
            onDeleted()
        }
    }

    fun buildShareText(): String {
        val current = _uiState.value
        val title = current.title.trim()
        val body = current.bodyField.text.trim()
        return when {
            title.isNotEmpty() && body.isNotEmpty() -> "$title\n\n$body"
            title.isNotEmpty() -> title
            else -> body
        }
    }

    override fun onCleared() {
        voiceTranscriber.stopListening()
        super.onCleared()
    }

    companion object {
        const val SAVE_DEBOUNCE_MS = 500L
    }
}
