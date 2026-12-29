package com.example.quicknote.voice

import com.example.quicknote.data.local.InputMode

data class MergeResult(
    val newBody: String,
    val newCursorIndex: Int
)

object TranscriptMerger {

    fun insertSegment(
        currentBody: String,
        cursorIndex: Int,
        segment: String
    ): MergeResult {
        val clampedCursor = cursorIndex.coerceIn(0, currentBody.length)
        val trimmed = segment.trim()
        if (trimmed.isEmpty()) {
            return MergeResult(newBody = currentBody, newCursorIndex = clampedCursor)
        }

        val needsLeadingSpace = clampedCursor > 0 && !currentBody[clampedCursor - 1].isWhitespace()
        val needsTrailingSpace =
            clampedCursor < currentBody.length && !currentBody[clampedCursor].isWhitespace()

        val prefix = if (needsLeadingSpace) " " else ""
        val suffix = if (needsTrailingSpace) " " else ""

        val before = currentBody.substring(0, clampedCursor)
        val after = currentBody.substring(clampedCursor)
        val newBody = before + prefix + trimmed + suffix + after
        val newCursor = before.length + prefix.length + trimmed.length

        return MergeResult(newBody = newBody, newCursorIndex = newCursor)
    }

    fun nextInputMode(
        current: InputMode,
        hasExistingContent: Boolean,
        addedVia: InputMode
    ): InputMode {
        if (!hasExistingContent) return addedVia
        return if (current == addedVia) current else InputMode.MIXED
    }
}
