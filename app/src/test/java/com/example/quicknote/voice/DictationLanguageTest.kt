package com.example.quicknote.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class DictationLanguageTest {

    @Test
    fun resolveTagUsesFallbackWhenBlank() {
        assertEquals("en-GB", DictationLanguage.resolveTag("", Locale.UK))
        assertEquals("en-GB", DictationLanguage.resolveTag("   ", Locale.UK))
    }

    @Test
    fun resolveTagReturnsExplicitTagWhenProvided() {
        assertEquals("hi-IN", DictationLanguage.resolveTag("hi-IN", Locale.US))
    }

    @Test
    fun findByTagFallsBackToDefaultIndianEnglish() {
        assertEquals(DictationLanguage.DEFAULT_TAG, DictationLanguage.findByTag("xx-YY").tag)
        assertEquals("EN-IN", DictationLanguage.findByTag("en-IN").shortLabel)
        assertEquals("HI", DictationLanguage.findByTag("hi-IN").shortLabel)
        assertEquals("Auto", DictationLanguage.findByTag("").shortLabel)
    }
}
