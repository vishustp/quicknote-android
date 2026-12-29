package com.example.quicknote.fakes

import com.example.quicknote.data.preferences.DictationPreferences
import com.example.quicknote.voice.DictationLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeDictationPreferences(
    initialTag: String = DictationLanguage.SYSTEM_DEFAULT_TAG
) : DictationPreferences {

    private val _languageTag = MutableStateFlow(initialTag)
    override val languageTag: StateFlow<String> = _languageTag.asStateFlow()

    override fun setLanguageTag(tag: String) {
        _languageTag.value = DictationLanguage.findByTag(tag).tag
    }
}
