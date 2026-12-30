package com.example.quicknote.ai

data class ExtractedTask(
    val text: String,
    val dueHint: String? = null
)

sealed interface TaskExtractionResult {
    data class Success(val tasks: List<ExtractedTask>) : TaskExtractionResult
    data class Error(val message: String) : TaskExtractionResult
}

interface TaskExtractor {
    suspend fun extractTasks(noteText: String, proxyBaseUrl: String): TaskExtractionResult
}
