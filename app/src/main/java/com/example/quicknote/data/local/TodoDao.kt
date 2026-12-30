package com.example.quicknote.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoDao {

    @Query("SELECT * FROM todos WHERE noteId = :noteId ORDER BY isDone ASC, createdAt ASC, id ASC")
    fun observeTodosForNote(noteId: Long): Flow<List<TodoEntity>>

    @Upsert
    suspend fun upsert(todo: TodoEntity): Long

    @Upsert
    suspend fun upsertAll(todos: List<TodoEntity>)

    @Query("UPDATE todos SET isDone = :isDone WHERE id = :id")
    suspend fun setDone(id: Long, isDone: Boolean)

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun deleteById(id: Long)
}
