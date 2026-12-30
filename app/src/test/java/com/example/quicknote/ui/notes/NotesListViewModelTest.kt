package com.example.quicknote.ui.notes

import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.fakes.FakeAiPreferences
import com.example.quicknote.fakes.FakeAppUpdateChecker
import com.example.quicknote.fakes.FakeNoteRepository
import com.example.quicknote.fakes.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotesListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun splitsPinnedAndOtherNotes() = runTest {
        val repo = FakeNoteRepository(
            listOf(
                NoteEntity(id = 1L, title = "Pinned", body = "a", isPinned = true, updatedAt = 1L),
                NoteEntity(id = 2L, title = "Other", body = "b", isPinned = false, updatedAt = 2L)
            )
        )
        val viewModel = NotesListViewModel(repo, FakeAiPreferences(), FakeAppUpdateChecker())
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(listOf(1L), viewModel.uiState.value.pinnedNotes.map { it.id })
        assertEquals(listOf(2L), viewModel.uiState.value.otherNotes.map { it.id })
        assertFalse(viewModel.uiState.value.isLoading)
        job.cancel()
    }

    @Test
    fun filtersNotesByQuery() = runTest {
        val repo = FakeNoteRepository(
            listOf(
                NoteEntity(id = 1L, title = "Groceries", body = "Milk", updatedAt = 1L),
                NoteEntity(id = 2L, title = "Work", body = "Email boss", updatedAt = 2L)
            )
        )
        val viewModel = NotesListViewModel(repo, FakeAiPreferences(), FakeAppUpdateChecker())
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onQueryChange("milk")
        advanceUntilIdle()

        assertEquals(listOf(1L), viewModel.uiState.value.otherNotes.map { it.id })
        job.cancel()
    }

    @Test
    fun togglePinUpdatesRepository() = runTest {
        val note = NoteEntity(id = 1L, title = "Memo", body = "Hi", isPinned = false, updatedAt = 1L)
        val repo = FakeNoteRepository(listOf(note))
        val viewModel = NotesListViewModel(repo, FakeAiPreferences(), FakeAppUpdateChecker())
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onTogglePin(note)
        advanceUntilIdle()

        assertTrue(repo.getNoteById(1L)?.isPinned == true)
        job.cancel()
    }

    @Test
    fun undoRestoresMostRecentlyDeletedNote() = runTest {
        val noteA = NoteEntity(id = 1L, title = "A", body = "first", updatedAt = 1L)
        val noteB = NoteEntity(id = 2L, title = "B", body = "second", updatedAt = 2L)
        val repo = FakeNoteRepository(listOf(noteA, noteB))
        val viewModel = NotesListViewModel(repo, FakeAiPreferences(), FakeAppUpdateChecker())
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onDeleteNote(noteA)
        advanceUntilIdle()
        viewModel.onDeleteNote(noteB)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.undoAvailable)

        viewModel.onUndoDelete()
        advanceUntilIdle()

        assertNull(repo.getNoteById(1L))
        assertEquals("B", repo.getNoteById(2L)?.title)
        assertFalse(viewModel.uiState.value.undoAvailable)
        job.cancel()
    }
}
