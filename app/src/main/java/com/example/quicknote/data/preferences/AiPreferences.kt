package com.example.quicknote.data.preferences

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

interface AiPreferences {
    val proxyBaseUrl: StateFlow<String>
    fun setProxyBaseUrl(url: String)
}

@Singleton
class SharedPreferencesAiPreferences @Inject constructor(
    @ApplicationContext context: Context
) : AiPreferences {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _proxyBaseUrl = MutableStateFlow(
        prefs.getString(KEY_PROXY_URL, DEFAULT_PROXY_BASE_URL)
            ?.ifBlank { DEFAULT_PROXY_BASE_URL }
            ?: DEFAULT_PROXY_BASE_URL
    )
    override val proxyBaseUrl: StateFlow<String> = _proxyBaseUrl.asStateFlow()

    override fun setProxyBaseUrl(url: String) {
        val normalized = url.trim().trimEnd('/').ifBlank { DEFAULT_PROXY_BASE_URL }
        prefs.edit().putString(KEY_PROXY_URL, normalized).apply()
        _proxyBaseUrl.value = normalized
    }

    companion object {
        const val DEFAULT_PROXY_BASE_URL = "https://quicknote-ai-proxy.simplenote.workers.dev"
        private const val PREFS_NAME = "quicknote_prefs"
        private const val KEY_PROXY_URL = "ai_proxy_base_url"
    }
}
