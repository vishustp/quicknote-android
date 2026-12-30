package com.example.quicknote.data.preferences

import android.content.Context
import com.example.quicknote.voice.DictationLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

interface DictationPreferences {
    val languageTag: StateFlow<String>
    fun setLanguageTag(tag: String)
}

@Singleton
class SharedPreferencesDictationPreferences @Inject constructor(
    @ApplicationContext context: Context
) : DictationPreferences {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _languageTag = MutableStateFlow(
        prefs.getString(KEY_LANGUAGE_TAG, DictationLanguage.DEFAULT_TAG)
            ?: DictationLanguage.DEFAULT_TAG
    )
    override val languageTag: StateFlow<String> = _languageTag.asStateFlow()

    override fun setLanguageTag(tag: String) {
        val normalized = DictationLanguage.findByTag(tag).tag
        prefs.edit().putString(KEY_LANGUAGE_TAG, normalized).apply()
        _languageTag.value = normalized
    }

    companion object {
        private const val PREFS_NAME = "quicknote_prefs"
        private const val KEY_LANGUAGE_TAG = "dictation_language_tag"
    }
}
