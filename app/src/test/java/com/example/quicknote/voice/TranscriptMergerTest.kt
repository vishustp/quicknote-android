package com.example.quicknote.voice

import com.example.quicknote.data.local.InputMode
import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptMergerTest {

    @Test
    fun insertSegmentIntoEmptyBody() {
        val result = TranscriptMerger.insertSegment("", 0, "hello world")
        assertEquals(MergeResult("hello world", 11), result)
    }

    @Test
    fun insertSegmentAppendsWithSingleSpace() {
        val result = TranscriptMerger.insertSegment("Hello", 5, "world")
        assertEquals(MergeResult("Hello world", 11), result)
    }

    @Test
    fun insertSegmentAfterNewlineDoesNotAddSpace() {
        val result = TranscriptMerger.insertSegment("Line 1\n", 7, "Line 2")
        assertEquals(MergeResult("Line 1\nLine 2", 13), result)
    }

    @Test
    fun insertSegmentAfterSpaceDoesNotDoubleSpace() {
        val result = TranscriptMerger.insertSegment("Hello ", 6, "world")
        assertEquals(MergeResult("Hello world", 11), result)
    }

    @Test
    fun insertSegmentMidTextAndTrimmed() {
        val result = TranscriptMerger.insertSegment("Hello world", 5, "  there  ")
        assertEquals(MergeResult("Hello there world", 11), result)
    }

    @Test
    fun insertBlankSegmentLeavesBodyUnchanged() {
        val result = TranscriptMerger.insertSegment("Keep", 4, "   ")
        assertEquals(MergeResult("Keep", 4), result)
    }

    @Test
    fun nextInputModeTracksTransitions() {
        assertEquals(
            InputMode.VOICE,
            TranscriptMerger.nextInputMode(InputMode.TYPED, hasExistingContent = false, addedVia = InputMode.VOICE)
        )
        assertEquals(
            InputMode.MIXED,
            TranscriptMerger.nextInputMode(InputMode.TYPED, hasExistingContent = true, addedVia = InputMode.VOICE)
        )
        assertEquals(
            InputMode.VOICE,
            TranscriptMerger.nextInputMode(InputMode.VOICE, hasExistingContent = true, addedVia = InputMode.VOICE)
        )
        assertEquals(
            InputMode.MIXED,
            TranscriptMerger.nextInputMode(InputMode.MIXED, hasExistingContent = true, addedVia = InputMode.TYPED)
        )
    }
}
