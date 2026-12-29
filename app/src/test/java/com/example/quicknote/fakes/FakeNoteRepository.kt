package com.example.quicknote.fakes

import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.data.repository.NoteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeNoteRepository(initialNotes: List<NoteEntity> = emptyList()) : NoteRepository {

    private val notesFlow = MutableStateFlow(initialNotes)
    private var nextId = (initialNotes.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeNotes(query: String): Flow<List<NoteEntity>> {
        val trimmed = query.trim()
        return notesFlow.map { notes ->
            notes
                .filter { note ->
                    trimmed.isEmpty() ||
                        note.title.contains(trimmed, ignoreCase = true) ||
                        note.body.contains(trimmed, ignoreCase = true)
                }
                .sortedWith(compareByDescending<NoteEntity> { it.isPinned }.thenByDescending { it.updatedAt })
        }
    }

    override suspend fun getNoteById(id: Long): NoteEntity? =
        notesFlow.value.firstOrNull { it.id == id }

    override suspend fun upsert(note: NoteEntity): Long {
        val current = notesFlow.value.toMutableList()
        val persisted = if (note.id == 0L) {
            note.copy(id = nextId++)
        } else {
            note
        }
        val existingIndex = current.indexOfFirst { it.id == persisted.id }
        if (existingIndex >= 0) {
            current[existingIndex] = persisted
        } else {
            current.add(persisted)
        }
        notesFlow.value = current
        return persisted.id
    }

    override suspend fun deleteById(id: Long) {
        notesFlow.value = notesFlow.value.filterNot { it.id == id }
    }

    override suspend fun setPinned(id: Long, isPinned: Boolean) {
        notesFlow.value = notesFlow.value.map { note ->
            if (note.id == id) note.copy(isPinned = isPinned) else note
        }
    }
}
