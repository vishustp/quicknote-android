package com.example.quicknote.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProxyTaskExtractor @Inject constructor() : TaskExtractor {

    override suspend fun extractTasks(
        noteText: String,
        proxyBaseUrl: String
    ): TaskExtractionResult = withContext(Dispatchers.IO) {
        val baseUrl = proxyBaseUrl.trim().trimEnd('/')
        if (baseUrl.isEmpty()) {
            return@withContext TaskExtractionResult.Error(
                "Set your AI Proxy URL in Settings (gear icon on home screen) first."
            )
        }
        val trimmedNote = noteText.trim()
        if (trimmedNote.isEmpty()) {
            return@withContext TaskExtractionResult.Success(emptyList())
        }

        val endpoint = "$baseUrl/extract-tasks"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(TaskResponseParser.buildRequestBody(trimmedNote))
                writer.flush()
            }

            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()

            if (statusCode !in 200..299) {
                return@withContext TaskExtractionResult.Error(
                    "AI proxy returned HTTP $statusCode. Check your Worker deployment."
                )
            }

            TaskExtractionResult.Success(TaskResponseParser.parseTasksResponse(body))
        } catch (e: Exception) {
            TaskExtractionResult.Error(
                "Could not reach AI proxy. Check internet connection and Proxy URL."
            )
        } finally {
            connection?.disconnect()
        }
    }
}
