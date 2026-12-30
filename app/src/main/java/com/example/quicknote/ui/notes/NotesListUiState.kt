package com.example.quicknote.ui.notes

import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.update.AppUpdateInfo

data class NotesListUiState(
    val query: String = "",
    val pinnedNotes: List<NoteEntity> = emptyList(),
    val otherNotes: List<NoteEntity> = emptyList(),
    val aiProxyBaseUrl: String = "",
    val availableUpdate: AppUpdateInfo? = null,
    val isLoading: Boolean = true,
    val undoAvailable: Boolean = false
)
