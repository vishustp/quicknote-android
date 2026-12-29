package com.example.quicknote.data.repository

import com.example.quicknote.data.local.NoteEntity
import kotlinx.coroutines.flow.Flow

interface NoteRepository {
    fun observeNotes(query: String): Flow<List<NoteEntity>>
    suspend fun getNoteById(id: Long): NoteEntity?
    suspend fun upsert(note: NoteEntity): Long
    suspend fun deleteById(id: Long)
    suspend fun setPinned(id: Long, isPinned: Boolean)
}
