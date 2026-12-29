package com.example.quicknote.data.repository

import com.example.quicknote.data.local.NoteDao
import com.example.quicknote.data.local.NoteEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomNoteRepository @Inject constructor(
    private val noteDao: NoteDao
) : NoteRepository {

    override fun observeNotes(query: String): Flow<List<NoteEntity>> {
        val trimmed = query.trim()
        val escaped = if (trimmed.isEmpty()) "" else escapeLikeQuery(trimmed)
        return noteDao.observeNotes(escaped)
    }

    override suspend fun getNoteById(id: Long): NoteEntity? = noteDao.getNoteById(id)

    override suspend fun upsert(note: NoteEntity): Long = noteDao.upsert(note)

    override suspend fun deleteById(id: Long) = noteDao.deleteById(id)

    override suspend fun setPinned(id: Long, isPinned: Boolean) = noteDao.setPinned(id, isPinned)

    companion object {
        fun escapeLikeQuery(raw: String): String =
            raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
    }
}
