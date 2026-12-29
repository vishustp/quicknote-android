package com.example.quicknote.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.quicknote.data.repository.RoomNoteRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoteDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var noteDao: NoteDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        noteDao = database.noteDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun upsertAndGetById() = runTest {
        val id = noteDao.upsert(
            NoteEntity(
                title = "Voice Memo",
                body = "Buy milk",
                isPinned = true,
                createdAt = 100L,
                updatedAt = 200L,
                lastInputMode = InputMode.VOICE
            )
        )
        val loaded = noteDao.getNoteById(id)
        assertEquals("Voice Memo", loaded?.title)
        assertEquals("Buy milk", loaded?.body)
        assertEquals(true, loaded?.isPinned)
        assertEquals(InputMode.VOICE, loaded?.lastInputMode)
    }

    @Test
    fun observeNotesOrdersPinnedFirstThenUpdatedAtDesc() = runTest {
        val olderPinnedId = noteDao.upsert(
            NoteEntity(title = "Pinned old", body = "", isPinned = true, updatedAt = 10L)
        )
        val newerUnpinnedId = noteDao.upsert(
            NoteEntity(title = "Unpinned new", body = "", isPinned = false, updatedAt = 100L)
        )
        val olderUnpinnedId = noteDao.upsert(
            NoteEntity(title = "Unpinned old", body = "", isPinned = false, updatedAt = 50L)
        )

        val result = noteDao.observeNotes("").first().map { it.id }
        assertEquals(listOf(olderPinnedId, newerUnpinnedId, olderUnpinnedId), result)
    }

    @Test
    fun observeNotesFiltersTitleAndBodyCaseInsensitive() = runTest {
        noteDao.upsert(NoteEntity(title = "Groceries", body = "Apples", updatedAt = 1L))
        noteDao.upsert(NoteEntity(title = "Ideas", body = "Buy groceries later", updatedAt = 2L))
        noteDao.upsert(NoteEntity(title = "Other", body = "Nothing here", updatedAt = 3L))

        val matches = noteDao.observeNotes("GROCER").first()
        assertEquals(2, matches.size)
    }

    @Test
    fun searchEscapesWildcards() = runTest {
        noteDao.upsert(NoteEntity(title = "100% done", body = "shipped", updatedAt = 1L))
        noteDao.upsert(NoteEntity(title = "1000 done", body = "other", updatedAt = 2L))

        val escaped = RoomNoteRepository.escapeLikeQuery("100%")
        val matches = noteDao.observeNotes(escaped).first()
        assertEquals(listOf("100% done"), matches.map { it.title })
    }

    @Test
    fun setPinnedAndDeleteById() = runTest {
        val id = noteDao.upsert(NoteEntity(title = "Temp", body = "Body", isPinned = false))
        noteDao.setPinned(id, true)
        assertEquals(true, noteDao.getNoteById(id)?.isPinned)

        noteDao.deleteById(id)
        assertNull(noteDao.getNoteById(id))
    }
}
