package com.example.quicknote.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskResponseParserTest {

    @Test
    fun parsesMultilingualTasksWithOptionalDueHint() {
        val json = """
            {
              "tasks": [
                { "text": "Doodh lana hai", "due": "kal subah" },
                { "text": "রাহুলকে কল করতে হবে", "due": null },
                { "text": "   ", "due": "ignore" }
              ]
            }
        """.trimIndent()

        val parsed = TaskResponseParser.parseTasksResponse(json)
        assertEquals(2, parsed.size)
        assertEquals("Doodh lana hai", parsed[0].text)
        assertEquals("kal subah", parsed[0].dueHint)
        assertEquals("রাহুলকে কল করতে হবে", parsed[1].text)
        assertNull(parsed[1].dueHint)
    }

    @Test
    fun escapesRequestBodySafely() {
        val body = TaskResponseParser.buildRequestBody("Line 1\n\"quoted\"\\slash")
        assertEquals("""{"text":"Line 1\n\"quoted\"\\slash"}""", body)
    }
}
