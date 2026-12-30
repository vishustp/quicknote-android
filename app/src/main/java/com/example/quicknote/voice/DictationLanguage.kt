package com.example.quicknote.voice

import java.util.Locale

data class DictationLanguage(
    val tag: String,
    val label: String,
    val shortLabel: String
) {
    companion object {
        const val SYSTEM_DEFAULT_TAG = ""
        const val DEFAULT_TAG = "en-IN"

        val SUPPORTED: List<DictationLanguage> = listOf(
            DictationLanguage(tag = "en-IN", label = "English (India)", shortLabel = "EN-IN"),
            DictationLanguage(tag = SYSTEM_DEFAULT_TAG, label = "System default", shortLabel = "Auto"),
            DictationLanguage(tag = "en-US", label = "English (US)", shortLabel = "EN-US"),
            DictationLanguage(tag = "en-GB", label = "English (UK)", shortLabel = "EN-GB"),
            DictationLanguage(tag = "hi-IN", label = "Hindi", shortLabel = "HI"),
            DictationLanguage(tag = "bn-IN", label = "Bengali", shortLabel = "BN"),
            DictationLanguage(tag = "or-IN", label = "Odia (Oria)", shortLabel = "OR"),
            DictationLanguage(tag = "ta-IN", label = "Tamil", shortLabel = "TA"),
            DictationLanguage(tag = "te-IN", label = "Telugu", shortLabel = "TE"),
            DictationLanguage(tag = "mr-IN", label = "Marathi", shortLabel = "MR"),
            DictationLanguage(tag = "es-ES", label = "Spanish", shortLabel = "ES"),
            DictationLanguage(tag = "fr-FR", label = "French", shortLabel = "FR"),
            DictationLanguage(tag = "de-DE", label = "German", shortLabel = "DE"),
            DictationLanguage(tag = "pt-BR", label = "Portuguese (Brazil)", shortLabel = "PT-BR"),
            DictationLanguage(tag = "ja-JP", label = "Japanese", shortLabel = "JA"),
            DictationLanguage(tag = "ko-KR", label = "Korean", shortLabel = "KO"),
            DictationLanguage(tag = "zh-CN", label = "Chinese (Mandarin)", shortLabel = "ZH"),
            DictationLanguage(tag = "ar-SA", label = "Arabic", shortLabel = "AR")
        )

        fun findByTag(tag: String): DictationLanguage =
            SUPPORTED.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: SUPPORTED.first()

        fun resolveTag(tag: String, fallback: Locale = Locale.getDefault()): String =
            tag.trim().ifEmpty { fallback.toLanguageTag() }
    }
}
