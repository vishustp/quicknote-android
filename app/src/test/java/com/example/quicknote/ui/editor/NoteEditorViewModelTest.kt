package com.example.quicknote.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import com.example.quicknote.ai.ExtractedTask
import com.example.quicknote.ai.TaskExtractionResult
import com.example.quicknote.data.local.InputMode
import com.example.quicknote.data.local.NoteEntity
import com.example.quicknote.fakes.FakeAiPreferences
import com.example.quicknote.fakes.FakeDictationPreferences
import com.example.quicknote.fakes.FakeNoteRepository
import com.example.quicknote.fakes.FakeTaskExtractor
import com.example.quicknote.fakes.FakeVoiceTranscriber
import com.example.quicknote.fakes.MainDispatcherRule
import com.example.quicknote.voice.VoiceState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoteEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        repo: FakeNoteRepository = FakeNoteRepository(),
        voice: FakeVoiceTranscriber = FakeVoiceTranscriber(),
        dictationPrefs: FakeDictationPreferences = FakeDictationPreferences(),
        aiPrefs: FakeAiPreferences = FakeAiPreferences(),
        taskExtractor: FakeTaskExtractor = FakeTaskExtractor()
    ) = NoteEditorViewModel(savedStateHandle, repo, voice, dictationPrefs, aiPrefs, taskExtractor)

    @Test
    fun autoSavesAfter500msDebounce() = runTest {
        val repo = FakeNoteRepository()
        val viewModel = createViewModel(repo = repo)
        advanceUntilIdle()

        viewModel.onTitleChange("Meeting")
        advanceTimeBy(499L)
        assertTrue(repo.observeNotes("").first().isEmpty())

        advanceTimeBy(2L)
        advanceUntilIdle()
        val saved = repo.observeNotes("").first()
        assertEquals(1, saved.size)
        assertEquals("Meeting", saved.first().title)
    }

    @Test
    fun discardsUnsavedBlankDraftOnFlush() = runTest {
        val repo = FakeNoteRepository()
        val viewModel = createViewModel(repo = repo)
        advanceUntilIdle()

        viewModel.onTitleChange("   ")
        viewModel.onBodyChange(TextFieldValue("   "))
        viewModel.flushSave()
        advanceUntilIdle()

        assertTrue(repo.observeNotes("").first().isEmpty())
    }

    @Test
    fun flushDeletesClearedExistingNote() = runTest {
        val repo = FakeNoteRepository(
            listOf(NoteEntity(id = 1L, title = "Old", body = "Text", updatedAt = 10L))
        )
        val viewModel = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("noteId" to 1L)),
            repo = repo
        )
        advanceUntilIdle()

        viewModel.onTitleChange("")
        viewModel.onBodyChange(TextFieldValue(""))
        viewModel.flushSave()
        advanceUntilIdle()

        assertNull(repo.getNoteById(1L))
    }

    @Test
    fun partialTranscriptDoesNotMutateBody() = runTest {
        val voice = FakeVoiceTranscriber()
        val viewModel = createViewModel(voice = voice)
        advanceUntilIdle()

        viewModel.onBodyChange(TextFieldValue("Hello", selection = TextRange(5)))
        viewModel.startDictation()
        voice.emit(VoiceState.Listening(partialText = "world", rmsDb = 5f))
        advanceUntilIdle()

        assertEquals("Hello", viewModel.uiState.value.bodyField.text)
        assertEquals("world", viewModel.uiState.value.partialTranscript)
    }

    @Test
    fun finalResultCommitsAtCursorAndSetsMixedMode() = runTest {
        val voice = FakeVoiceTranscriber()
        val viewModel = createViewModel(voice = voice)
        advanceUntilIdle()

        viewModel.onBodyChange(TextFieldValue("Hello world", selection = TextRange(5)))
        viewModel.startDictation()
        voice.emitFinalResult("there")
        advanceUntilIdle()

        assertEquals("Hello there world", viewModel.uiState.value.bodyField.text)
        assertEquals(InputMode.MIXED, viewModel.uiState.value.lastInputMode)
        assertEquals(11, viewModel.uiState.value.bodyField.selection.end)
    }

    @Test
    fun ignoresRestartWhenStopped() = runTest {
        val voice = FakeVoiceTranscriber()
        val viewModel = createViewModel(voice = voice)
        advanceUntilIdle()

        viewModel.startDictation()
        viewModel.stopDictation()
        voice.emitFinalResult("late phrase")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isListening)
        assertEquals(1, voice.startCalls)
    }

    @Test
    fun flushSaveInvokesOnCompleteAfterPersist() = runTest {
        val repo = FakeNoteRepository()
        val viewModel = createViewModel(repo = repo)
        advanceUntilIdle()

        var callbackRan = false
        viewModel.onTitleChange("Saved on exit")
        viewModel.flushSave {
            callbackRan = true
        }
        advanceUntilIdle()

        assertTrue(callbackRan)
        assertEquals(1, repo.observeNotes("").first().size)
    }

    @Test
    fun languageSelectionPersistsAndRestartsListening() = runTest {
        val voice = FakeVoiceTranscriber()
        val prefs = FakeDictationPreferences()
        val viewModel = createViewModel(voice = voice, dictationPrefs = prefs)
        advanceUntilIdle()

        viewModel.startDictation()
        assertEquals("", voice.lastLanguageTag)

        viewModel.onLanguageSelected("hi-IN")
        advanceUntilIdle()

        assertEquals("hi-IN", prefs.languageTag.value)
        assertEquals("hi-IN", viewModel.uiState.value.dictationLanguageTag)
        assertEquals("hi-IN", voice.lastLanguageTag)
        assertEquals(2, voice.startCalls)
        assertEquals(1, voice.stopCalls)
    }

    @Test
    fun deleteCurrentNoteThenFlushSaveDoesNotRecreateNote() = runTest {
        val repo = FakeNoteRepository(
            listOf(NoteEntity(id = 1L, title = "Delete me", body = "Keep gone", updatedAt = 10L))
        )
        val viewModel = createViewModel(
            savedStateHandle = SavedStateHandle(mapOf("noteId" to 1L)),
            repo = repo
        )
        advanceUntilIdle()

        var deletedCallbackRan = false
        viewModel.deleteCurrentNote { deletedCallbackRan = true }
        advanceUntilIdle()
        viewModel.flushSave()
        advanceUntilIdle()

        assertTrue(deletedCallbackRan)
        assertTrue(repo.observeNotes("").first().isEmpty())
    }

    @Test
    fun extractsTasksViaProxyAndSavesTodoChecklist() = runTest {
        val repo = FakeNoteRepository()
        val extractor = FakeTaskExtractor(
            TaskExtractionResult.Success(
                listOf(
                    ExtractedTask("Doodh lana hai", "kal subah"),
                    ExtractedTask("Rahul ko call karna hai", null)
                )
            )
        )
        val viewModel = createViewModel(repo = repo, taskExtractor = extractor)
        advanceUntilIdle()

        viewModel.onBodyChange(TextFieldValue("kal subah doodh lana hai aur Rahul ko call karna hai"))
        viewModel.extractTasksFromNote()
        advanceUntilIdle()

        val todos = viewModel.uiState.value.todos
        assertEquals(2, todos.size)
        assertEquals("Doodh lana hai", todos[0].text)
        assertEquals("kal subah", todos[0].dueHint)

        viewModel.onToggleTodo(todos[0])
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.todos.first { it.id == todos[0].id }.isDone)
    }

    @Test
    fun buildShareTextFormatsTitleAndBody() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onTitleChange("Shopping")
        viewModel.onBodyChange(TextFieldValue("Milk and eggs"))
        assertEquals("Shopping\n\nMilk and eggs", viewModel.buildShareText())

        viewModel.onTitleChange("")
        assertEquals("Milk and eggs", viewModel.buildShareText())
    }
}
