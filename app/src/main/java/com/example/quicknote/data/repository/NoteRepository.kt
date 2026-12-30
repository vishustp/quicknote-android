package com.example.quicknote.data.repository

import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.data.local.TodoEntity
import kotlinx.coroutines.flow.Flow

interface NoteRepository {
    fun observeNotes(query: String): Flow<List<NoteEntity>>
    suspend fun getNoteById(id: Long): NoteEntity?
    suspend fun upsert(note: NoteEntity): Long
    suspend fun deleteById(id: Long)
    suspend fun setPinned(id: Long, isPinned: Boolean)

    fun observeTodosForNote(noteId: Long): Flow<List<TodoEntity>>
    suspend fun upsertTodo(todo: TodoEntity): Long
    suspend fun upsertTodos(todos: List<TodoEntity>)
    suspend fun setTodoDone(id: Long, isDone: Boolean)
    suspend fun deleteTodoById(id: Long)
}
