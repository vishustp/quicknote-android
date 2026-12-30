package com.example.quicknote.fakes

import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.data.local.TodoEntity
import com.example.quicknote.data.repository.NoteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeNoteRepository(initialNotes: List<NoteEntity> = emptyList()) : NoteRepository {

    private val notesFlow = MutableStateFlow(initialNotes)
    private val todosFlow = MutableStateFlow<List<TodoEntity>>(emptyList())
    private var nextId = (initialNotes.maxOfOrNull { it.id } ?: 0L) + 1L
    private var nextTodoId = 1L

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
        todosFlow.value = todosFlow.value.filterNot { it.noteId == id }
    }

    override suspend fun setPinned(id: Long, isPinned: Boolean) {
        notesFlow.value = notesFlow.value.map { note ->
            if (note.id == id) note.copy(isPinned = isPinned) else note
        }
    }

    override fun observeTodosForNote(noteId: Long): Flow<List<TodoEntity>> =
        todosFlow.map { list ->
            list.filter { it.noteId == noteId }
                .sortedWith(compareBy<TodoEntity> { it.isDone }.thenBy { it.createdAt }.thenBy { it.id })
        }

    override suspend fun upsertTodo(todo: TodoEntity): Long {
        val current = todosFlow.value.toMutableList()
        val persisted = if (todo.id == 0L) todo.copy(id = nextTodoId++) else todo
        val index = current.indexOfFirst { it.id == persisted.id }
        if (index >= 0) current[index] = persisted else current.add(persisted)
        todosFlow.value = current
        return persisted.id
    }

    override suspend fun upsertTodos(todos: List<TodoEntity>) {
        todos.forEach { upsertTodo(it) }
    }

    override suspend fun setTodoDone(id: Long, isDone: Boolean) {
        todosFlow.value = todosFlow.value.map { todo ->
            if (todo.id == id) todo.copy(isDone = isDone) else todo
        }
    }

    override suspend fun deleteTodoById(id: Long) {
        todosFlow.value = todosFlow.value.filterNot { it.id == id }
    }
}
