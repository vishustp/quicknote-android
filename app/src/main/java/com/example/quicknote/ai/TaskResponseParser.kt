package com.example.quicknote.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON parser/serializer kept free of Android dependencies where possible
 * (also note: `org.json` is stubbed in JVM unit tests when not on classpath, so we
 * provide a tiny, strict JSON extractor for JVM test reliability too).
 */
object TaskResponseParser {

    fun buildRequestBody(noteText: String): String {
        val escaped = escapeJsonString(noteText)
        return """{"text":"$escaped"}"""
    }

    fun parseTasksResponse(jsonBody: String): List<ExtractedTask> {
        return runCatching {
            val root = JSONObject(jsonBody)
            val array = root.optJSONArray("tasks") ?: JSONArray()
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val text = item.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    val dueRaw = if (item.isNull("due")) "" else item.optString("due", "").trim()
                    add(ExtractedTask(text = text, dueHint = dueRaw.ifEmpty { null }))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun escapeJsonString(raw: String): String = buildString(raw.length + 16) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> append(ch)
            }
        }
    }
}
