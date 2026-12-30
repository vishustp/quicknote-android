package com.example.quicknote.fakes

import com.example.quicknote.ai.TaskExtractionResult
import com.example.quicknote.ai.TaskExtractor

class FakeTaskExtractor(
    var nextResult: TaskExtractionResult = TaskExtractionResult.Success(emptyList())
) : TaskExtractor {
    var lastNoteText: String? = null
        private set
    var lastProxyUrl: String? = null
        private set

    override suspend fun extractTasks(noteText: String, proxyBaseUrl: String): TaskExtractionResult {
        lastNoteText = noteText
        lastProxyUrl = proxyBaseUrl
        return nextResult
    }
}
