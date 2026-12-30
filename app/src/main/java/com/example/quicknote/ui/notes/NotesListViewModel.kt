package com.example.quicknote.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.data.preferences.AiPreferences
import com.example.quicknote.data.repository.NoteRepository
import com.example.quicknote.update.AppUpdateChecker
import com.example.quicknote.update.AppUpdateInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotesListViewModel @Inject constructor(
    private val repository: NoteRepository,
    private val aiPreferences: AiPreferences,
    private val updateChecker: AppUpdateChecker
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val undoAvailableFlow = MutableStateFlow(false)
    private val availableUpdateFlow = MutableStateFlow<AppUpdateInfo?>(null)
    private var lastDeletedNote: NoteEntity? = null

    init {
        viewModelScope.launch {
            availableUpdateFlow.value = updateChecker.checkForUpdate()
        }
    }

    val uiState: StateFlow<NotesListUiState> = combine(
        queryFlow,
        queryFlow.flatMapLatest { repository.observeNotes(it) },
        undoAvailableFlow,
        aiPreferences.proxyBaseUrl,
        availableUpdateFlow
    ) { query, notes, undoAvailable, proxyUrl, updateInfo ->
        val (pinned, others) = notes.partition { it.isPinned }
        NotesListUiState(
            query = query,
            pinnedNotes = pinned,
            otherNotes = others,
            aiProxyBaseUrl = proxyUrl,
            availableUpdate = updateInfo,
            isLoading = false,
            undoAvailable = undoAvailable
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = NotesListUiState()
    )

    fun onQueryChange(query: String) {
        queryFlow.value = query
    }

    fun onTogglePin(note: NoteEntity) {
        viewModelScope.launch {
            repository.setPinned(note.id, !note.isPinned)
        }
    }

    fun onDeleteNote(note: NoteEntity) {
        lastDeletedNote = note
        undoAvailableFlow.value = true
        viewModelScope.launch {
            repository.deleteById(note.id)
        }
    }

    fun onUndoDelete() {
        val noteToRestore = lastDeletedNote ?: return
        lastDeletedNote = null
        undoAvailableFlow.value = false
        viewModelScope.launch {
            repository.upsert(noteToRestore)
        }
    }

    fun onUndoDismissed() {
        lastDeletedNote = null
        undoAvailableFlow.value = false
    }

    fun onSaveAiProxyUrl(url: String) {
        aiPreferences.setProxyBaseUrl(url)
    }

    fun onDismissUpdateDialog() {
        availableUpdateFlow.value = null
    }
}
